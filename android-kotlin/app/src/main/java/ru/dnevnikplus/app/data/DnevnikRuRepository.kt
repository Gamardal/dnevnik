package ru.dnevnikplus.app.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import ru.dnevnikplus.app.model.Attachment
import ru.dnevnikplus.app.model.AuthSession
import ru.dnevnikplus.app.model.DaySchedule
import ru.dnevnikplus.app.model.Grade
import ru.dnevnikplus.app.model.HomeworkItem
import ru.dnevnikplus.app.model.Lesson
import ru.dnevnikplus.app.model.RegionSystemId
import java.net.HttpURLConnection
import java.net.URL
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

data class LiveLoadResult(
    val snapshot: DiarySnapshot,
    val studentName: String? = null,
    val schoolName: String? = null,
    val className: String? = null,
    val errorMessage: String? = null,
)

object DnevnikRuRepository {
    private const val USER_AGENT =
        "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36"

    suspend fun fetchLive(session: AuthSession): LiveLoadResult = withContext(Dispatchers.IO) {
        if (session.isDemo || session.systemId == RegionSystemId.DEMO) {
            return@withContext LiveLoadResult(snapshot = DemoData.build())
        }

        val bearerToken = extractBearerToken(session)
        val cookies = session.cookies.orEmpty()

        if (bearerToken.isNullOrBlank() && cookies.isBlank()) {
            return@withContext LiveLoadResult(
                snapshot = DiarySnapshot(emptyList(), emptyList(), emptyList()),
                errorMessage = "Не получены cookies от Госуслуг. Войдите ещё раз и дождитесь загрузки ленты дневника.",
            )
        }

        try {
            if (!bearerToken.isNullOrBlank()) {
                val apiResult = runCatching { fetchViaDnevnikApiV2(bearerToken, cookies) }.getOrNull()
                if (apiResult != null) return@withContext apiResult
            }

            if (cookies.isBlank()) {
                return@withContext LiveLoadResult(
                    snapshot = DiarySnapshot(emptyList(), emptyList(), emptyList()),
                    errorMessage = "Не получены cookies от Госуслуг. Войдите ещё раз и дождитесь загрузки ленты дневника.",
                )
            }

            if (session.systemId == RegionSystemId.DNEVNIK_RU) {
                val webApiResult = runCatching { fetchViaWebDiaryApi(cookies, session) }.getOrNull()
                if (webApiResult != null) return@withContext webApiResult
            }

            return@withContext fetchViaWebPages(session, cookies, bearerToken)
        } catch (e: Exception) {
            return@withContext LiveLoadResult(
                snapshot = DiarySnapshot(emptyList(), emptyList(), emptyList()),
                errorMessage = "Не удалось загрузить данные (${session.regionName}): ${e.message ?: "ошибка сети"}",
            )
        }
    }

    private fun normalizeIsoDate(raw: String?): String {
        val s = raw?.trim().orEmpty()
        if (s.isBlank() || s == "null") return ""
        if (Regex("^\\d{4}-\\d{2}-\\d{2}").containsMatchIn(s)) return s.take(10)
        val digits = Regex("/Date\\((\\d+)").find(s)?.groupValues?.getOrNull(1)
            ?: Regex("^\\d{9,13}$").find(s)?.value
        if (!digits.isNullOrBlank()) {
            val num = digits.toLongOrNull() ?: return ""
            val millis = if (digits.length >= 13) num else num * 1000L
            return runCatching {
                java.time.Instant.ofEpochMilli(millis)
                    .atZone(java.time.ZoneId.systemDefault())
                    .toLocalDate()
                    .toString()
            }.getOrDefault("")
        }
        return ""
    }

    private suspend fun fetchViaWebDiaryApi(cookies: String, session: AuthSession): LiveLoadResult? {
        val feedConn = (URL("https://dnevnik.ru/userfeed").openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", USER_AGENT)
            setRequestProperty("Cookie", cookies)
            connectTimeout = 10_000
            readTimeout = 10_000
        }
        val finalFeedUrl = feedConn.url?.toString().orEmpty()
        val feedHtml = runCatching { feedConn.inputStream.bufferedReader().use { it.readText() } }.getOrDefault("")
        feedConn.disconnect()

        if (finalFeedUrl.contains("login.dnevnik.ru", ignoreCase = true) && !feedHtml.contains("userfeed", ignoreCase = true)) {
            return null
        }

        val regionPrefix = Regex("/r/([^/]+)").find(finalFeedUrl)?.groupValues?.getOrNull(1)?.let { "/r/$it" }.orEmpty()
        var contextHtml = feedHtml
        fun findId(pattern: String): String =
            Regex(pattern).find(contextHtml)?.groupValues?.getOrNull(1)?.takeIf { it.isNotBlank() && it != "0" }.orEmpty()

        var personId = findId("\"personId\"\\s*[:=]\\s*\"?(\\d+)\"?")
            .ifBlank { findId("personId=(\\d+)") }
        var schoolId = findId("\"schoolId\"\\s*[:=]\\s*\"?(\\d+)\"?")
            .ifBlank { findId("schoolId=(\\d+)") }
        var groupId = findId("\"groupId\"\\s*[:=]\\s*\"?(\\d+)\"?")
            .ifBlank { findId("groupId=(\\d+)") }

        if (personId.isBlank() || schoolId.isBlank()) {
            val marksPage = runCatching { httpGet("https://dnevnik.ru$regionPrefix/marks", cookies, null) }.getOrNull().orEmpty()
            if (marksPage.isNotBlank()) {
                contextHtml = "$feedHtml\n$marksPage"
                if (personId.isBlank()) personId = findId("\"personId\"\\s*[:=]\\s*\"?(\\d+)\"?").ifBlank { findId("personId=(\\d+)") }
                if (schoolId.isBlank()) schoolId = findId("\"schoolId\"\\s*[:=]\\s*\"?(\\d+)\"?").ifBlank { findId("schoolId=(\\d+)") }
                if (groupId.isBlank()) groupId = findId("\"groupId\"\\s*[:=]\\s*\"?(\\d+)\"?").ifBlank { findId("groupId=(\\d+)") }
            }
        }
        if (personId.isBlank() || schoolId.isBlank()) return null

        val studentName = Regex("\"shortName\"\\s*:\\s*\"([^\"]+)\"").find(contextHtml)?.groupValues?.getOrNull(1)
            ?: Regex("class=\"user-name[^\"]*\"[^>]*>([^<]+)<").find(contextHtml)?.groupValues?.getOrNull(1)?.trim()
            ?: session.studentName

        val nowSec = System.currentTimeMillis() / 1000L
        val startSec = nowSec - 14L * 86400L
        val endSec = nowSec + 21L * 86400L
        val diaryRaw = runCatching {
            httpGet("https://dnevnik.ru$regionPrefix/api/v2/marks/diary?personId=$personId&schoolId=$schoolId&startDate=$startSec&finishDate=$endSec", cookies, null)
        }.getOrNull().orEmpty()
        val diaryRoot = runCatching { JSONObject(diaryRaw) }.getOrNull() ?: return null
        val daysArr = diaryRoot.optJSONArray("days") ?: JSONArray()

        val marksRaw = if (groupId.isNotBlank()) {
            runCatching {
                httpGet("https://dnevnik.ru$regionPrefix/api/v2/marks/school/$schoolId/person/$personId?groupId=$groupId&timestamp=${System.currentTimeMillis()}", cookies, null)
            }.getOrNull().orEmpty()
        } else {
            ""
        }
        val marksRoot = runCatching { JSONObject(marksRaw) }.getOrNull()
        val workTypesMap = mutableMapOf<String, Pair<String, Int>>()
        val grades = mutableListOf<Grade>()
        val gradeByMarkId = mutableMapOf<String, Grade>()
        if (marksRoot != null) {
            val wtArr = marksRoot.optJSONArray("workTypes") ?: JSONArray()
            for (i in 0 until wtArr.length()) {
                val wt = wtArr.optJSONObject(i) ?: continue
                val id = wt.optString("id_str").ifBlank { wt.optString("id") }
                val name = wt.optString("name").trim()
                val weight = wt.optInt("weight", 1).coerceAtLeast(1)
                if (id.isNotBlank() && name.isNotBlank()) workTypesMap[id] = name to weight
            }
            val subjArr = marksRoot.optJSONArray("subjects") ?: JSONArray()
            for (i in 0 until subjArr.length()) {
                val s = subjArr.optJSONObject(i) ?: continue
                val subjName = s.optString("name").ifBlank { "Предмет" }
                val workById = mutableMapOf<String, JSONObject>()
                val works = s.optJSONArray("works") ?: JSONArray()
                for (j in 0 until works.length()) {
                    val w = works.optJSONObject(j) ?: continue
                    val wid = w.optString("id_str").ifBlank { w.optString("id") }
                    if (wid.isNotBlank()) workById[wid] = w
                }
                val marks = s.optJSONArray("marks") ?: JSONArray()
                for (j in 0 until marks.length()) {
                    val m = marks.optJSONObject(j) ?: continue
                    val v = m.optString("textValue").toIntOrNull() ?: m.optInt("value", 0)
                    if (v !in 1..5) continue
                    val wid = m.optString("work_str").ifBlank { m.optString("work") }
                    val w = workById[wid]
                    val wtId = w?.optString("workTypeId")?.ifBlank { w.optString("workType") }.orEmpty()
                    val wText = w?.optString("text").orEmpty().trim()
                    val wtName = w?.optString("workTypeName")?.trim()?.takeIf { it.isNotBlank() }
                        ?: workTypesMap[wtId]?.first
                        ?: "Работа на уроке"
                    val weight = (w?.optInt("weight", 0) ?: 0).takeIf { it > 0 }
                        ?: workTypesMap[wtId]?.second
                        ?: 1
                    val weightLabel = when (weight) {
                        5 -> "Итоговая / КР"
                        4 -> "Контрольная / Тема"
                        3 -> "Практическая"
                        2 -> "Опрос / Самост."
                        else -> "Работа на уроке"
                    }
                    val gid = m.optString("id_str").ifBlank { m.optString("id", "wm-$i-$j") }
                    val lid = m.optString("lesson_str").ifBlank { m.optString("lesson") }.takeIf { it.isNotBlank() }
                    val g = Grade(
                        id = gid,
                        subject = subjName,
                        value = v,
                        date = normalizeIsoDate(m.optString("date")).ifBlank { normalizeIsoDate(w?.optString("date")) },
                        reason = if (wText.isNotBlank()) "$wtName: $wText" else wtName,
                        weight = weight,
                        weightLabel = weightLabel,
                        comment = m.optString("comment").takeIf { it.isNotBlank() && it != "null" },
                        lessonId = lid,
                    )
                    grades.add(g)
                    gradeByMarkId[gid] = g
                }
            }
        }

        val ruLocale = Locale("ru")
        val schedule = mutableListOf<DaySchedule>()
        val hwList = mutableListOf<HomeworkItem>()
        for (i in 0 until daysArr.length()) {
            val d = daysArr.optJSONObject(i) ?: continue
            val iso = normalizeIsoDate(d.optString("date"))
            if (iso.isBlank()) continue
            val localDate = runCatching { LocalDate.parse(iso) }.getOrNull() ?: continue
            val lessonsArr = d.optJSONArray("lessons") ?: JSONArray()
            val dayLessons = mutableListOf<Lesson>()
            for (j in 0 until lessonsArr.length()) {
                val l = lessonsArr.optJSONObject(j) ?: continue
                val lid = l.optString("id").ifBlank { "wd-$i-$j" }
                val subject = l.optJSONObject("subject")?.optString("name")?.takeIf { it.isNotBlank() }
                    ?: l.optString("subjectName").takeIf { it.isNotBlank() }
                    ?: "Урок"
                val num = l.optInt("number", j + 1).let { if (it > 0) it else j + 1 }
                val startT = clockTimes(l.optString("startTime").ifBlank { l.optString("start") }).firstOrNull()
                val endT = clockTimes(l.optString("endTime").ifBlank { l.optString("finishTime").ifBlank { l.optString("finish") } }).firstOrNull()
                val hrs = clockTimes(l.optString("hours").ifBlank { l.optString("time") })
                val startTime = startT ?: hrs.firstOrNull() ?: "Урок $num"
                val endTime = endT ?: hrs.getOrNull(1).orEmpty()
                val room = l.optString("place").trim().ifBlank { "—" }
                val topic = l.optString("theme").ifBlank { l.optString("title") }.takeIf { it.isNotBlank() && it != "null" }
                val hwObj = l.optJSONObject("homework")
                val hwText = hwObj?.optString("text")?.takeIf { it.isNotBlank() && it != "null" }
                val attachReq = if (hwObj != null) {
                    if (hwObj.optBoolean("workIsAttachRequired", false)) "required" else "none"
                } else {
                    "unknown"
                }
                if (hwText != null) {
                    hwList.add(
                        HomeworkItem(
                            id = "wd-hw-$lid",
                            subject = subject,
                            dateAssigned = iso,
                            dueDate = iso,
                            text = hwText,
                            isCompleted = hwObj?.optBoolean("isDone", false) ?: false,
                            lessonId = lid,
                            topic = topic,
                            attachStatus = attachReq,
                        ),
                    )
                }
                val lessonGrades = grades.filter { it.lessonId == lid }
                dayLessons.add(
                    Lesson(
                        id = lid,
                        number = num,
                        startTime = startTime,
                        endTime = endTime,
                        subject = subject,
                        room = room,
                        teacher = l.optString("teacherName", ""),
                        topic = topic,
                        homeworkSummary = hwText,
                        grades = lessonGrades,
                    ),
                )
            }
            val dayName = localDate.dayOfWeek.getDisplayName(TextStyle.FULL, ruLocale).replaceFirstChar { it.uppercase() }
            val shortName = localDate.dayOfWeek.getDisplayName(TextStyle.SHORT, ruLocale).replaceFirstChar { it.uppercase() }
            schedule.add(DaySchedule(date = iso, dayOfWeek = dayName, shortDay = shortName, lessons = dayLessons.sortedBy { it.number }))
        }
        if (schedule.isEmpty() && grades.isEmpty()) return null

        val personalSubjects = schedule.flatMap { it.lessons }.map { it.subject.trim() }.filter { it.isNotBlank() }.distinct().sorted()
        return LiveLoadResult(
            snapshot = DiarySnapshot(schedule = schedule.sortedBy { it.date }, grades = grades, homework = hwList.sortedBy { it.dueDate }, allSubjects = personalSubjects),
            studentName = studentName,
            schoolName = session.schoolName,
            className = session.className,
        )
    }

    private fun extractBearerToken(session: AuthSession): String? {
        if (!session.accessToken.isNullOrBlank()) return session.accessToken
        val cookies = session.cookies ?: return null
        val match = Regex("(?:^|;\\s*)(?:a_t|t0|access_token)=([^;]+)").find(cookies)
        return match?.groupValues?.getOrNull(1)?.trim()
    }

    private suspend fun fetchViaWebPages(
        session: AuthSession,
        cookies: String,
        bearerToken: String?,
    ): LiveLoadResult {
        val baseUrl = (session.serverUrl ?: "https://dnevnik.ru").trimEnd('/')
        val feedUrl = if (session.systemId == RegionSystemId.DNEVNIK_RU) {
            "https://dnevnik.ru/userfeed"
        } else {
            baseUrl
        }

        val (feedFinalUrl, feedHtml) = httpGetWithFinalUrl(feedUrl, cookies, bearerToken)
        if (feedFinalUrl.contains("login.dnevnik.ru", ignoreCase = true) ||
            (feedHtml.contains("login.dnevnik.ru", ignoreCase = true) &&
                !feedHtml.contains("userfeed", ignoreCase = true) &&
                !feedHtml.contains("contextRegionUrl", ignoreCase = true))
        ) {
            return LiveLoadResult(
                snapshot = DiarySnapshot(emptyList(), emptyList(), emptyList()),
                errorMessage = "Сессия истекла — нажмите «Сменить регион или выйти» и войдите через Госуслуги заново.",
            )
        }

        val regionPrefix = extractRegionPrefix(feedFinalUrl, feedHtml)
        val marksCandidates = listOf(
            "https://dnevnik.ru$regionPrefix/marks",
            "https://dnevnik.ru/marks",
            "https://dnevnik.ru/v2/marks",
        ).distinct()

        var marksFinalUrl = ""
        var marksHtml = ""
        for (candidate in marksCandidates) {
            val res = runCatching { httpGetWithFinalUrl(candidate, cookies, bearerToken) }.getOrNull() ?: continue
            if (res.first.contains("login.dnevnik.ru", ignoreCase = true)) {
                return LiveLoadResult(
                    snapshot = DiarySnapshot(emptyList(), emptyList(), emptyList()),
                    errorMessage = "Сессия истекла — нажмите «Сменить регион или выйти» и войдите через Госуслуги заново.",
                )
            }
            if (res.second.isNotBlank()) {
                marksFinalUrl = res.first
                marksHtml = res.second
                break
            }
        }

        var extraHtml = ""
        var ctx = extractWebContext(listOf(feedFinalUrl, marksFinalUrl), listOf(marksHtml, feedHtml))
        if (ctx.personId.isBlank() || ctx.schoolId.isBlank()) {
            for (extraUrl in listOf("https://schools.dnevnik.ru/v2/schedules/", "https://schools.dnevnik.ru/v2/homework")) {
                val res = runCatching { httpGetWithFinalUrl(extraUrl, cookies, bearerToken) }.getOrNull() ?: continue
                if (!res.first.contains("login.dnevnik.ru", ignoreCase = true) && res.second.isNotBlank()) {
                    extraHtml += "\n" + res.second
                    ctx = extractWebContext(listOf(feedFinalUrl, marksFinalUrl, res.first), listOf(marksHtml, feedHtml, extraHtml))
                    if (ctx.personId.isNotBlank() && ctx.schoolId.isBlank().not()) break
                }
            }
        }

        val studentName = ctx.studentName ?: session.studentName
        val schoolName = ctx.schoolName ?: session.schoolName
        val className = ctx.className ?: session.className

        if (ctx.personId.isNotBlank() && ctx.schoolId.isNotBlank()) {
            val nowSec = System.currentTimeMillis() / 1000L
            val startSec = nowSec - 21L * 86400L
            val endSec = nowSec + 21L * 86400L
            val diaryRaw = runCatching {
                httpGet(
                    "https://dnevnik.ru$regionPrefix/api/v2/marks/diary?personId=${ctx.personId}&schoolId=${ctx.schoolId}&startDate=$startSec&finishDate=$endSec",
                    cookies,
                    null,
                )
            }.getOrNull().orEmpty()

            val resolvedGroupId = ctx.groupId.ifBlank {
                extractRegexFirst(
                    listOf(
                        Regex("\"groupId\"\\s*:\\s*\"?(\\d+)\"?"),
                        Regex("\"eduGroupId\"\\s*:\\s*\"?(\\d+)\"?"),
                    ),
                    diaryRaw,
                ).orEmpty()
            }

            val marksJsonUrl = buildString {
                append("https://dnevnik.ru$regionPrefix/api/v2/marks/school/${ctx.schoolId}/person/${ctx.personId}")
                append("?timestamp=${System.currentTimeMillis()}")
                if (resolvedGroupId.isNotBlank()) append("&groupId=$resolvedGroupId")
            }
            val marksJsonRaw = runCatching { httpGet(marksJsonUrl, cookies, null) }.getOrNull().orEmpty()

            val schoolMarksParsed = parseWebMarksSchoolJson(marksJsonRaw)
            val diaryParsed = parseWebDiaryJson(diaryRaw, schoolMarksParsed.grades, schoolMarksParsed.workTypes)
            val grades = if (schoolMarksParsed.grades.isNotEmpty()) schoolMarksParsed.grades else diaryParsed.fallbackGrades

            val todayMinus14 = LocalDate.now().minusDays(14).toString()
            val recentLessonIds = diaryParsed.schedule
                .filter { it.date >= todayMinus14 }
                .flatMap { it.lessons }
                .map { it.id }
            val targetLessonIds = (diaryParsed.homework.mapNotNull { it.lessonId } + recentLessonIds).distinct()
            val lessonFilesMap = if (targetLessonIds.isNotEmpty()) {
                fetchLessonAttachments(
                    schoolId = ctx.schoolId,
                    lessonIds = targetLessonIds,
                    cookies = cookies,
                )
            } else {
                emptyMap()
            }

            val existingHwLessonIds = diaryParsed.homework.mapNotNull { it.lessonId }.toSet()
            val extraHomeworkFromLessons = diaryParsed.schedule.flatMap { day ->
                day.lessons.mapNotNull { l ->
                    val files = lessonFilesMap[l.id].orEmpty()
                    if (files.isEmpty() || l.id in existingHwLessonIds) {
                        null
                    } else {
                        HomeworkItem(
                            id = "lesson-hw-${l.id}",
                            subject = l.subject,
                            dateAssigned = day.date,
                            dueDate = day.date,
                            text = l.homeworkSummary?.takeIf { it.isNotBlank() } ?: (l.topic ?: "Материалы урока"),
                            isCompleted = false,
                            attachments = files,
                            lessonId = l.id,
                            topic = l.topic,
                            attachStatus = diaryParsed.attachStatusByLessonId[l.id] ?: "unknown",
                        )
                    }
                }
            }

            val homework = (diaryParsed.homework.map { item ->
                val extra = item.lessonId?.let { lessonFilesMap[it] }.orEmpty()
                val status = item.lessonId?.let { diaryParsed.attachStatusByLessonId[it] } ?: item.attachStatus
                if (extra.isEmpty()) {
                    item.copy(attachStatus = status)
                } else {
                    val existingUrls = item.attachments.map { it.url }.toSet()
                    item.copy(attachments = item.attachments + extra.filter { it.url !in existingUrls }, attachStatus = status)
                }
            } + extraHomeworkFromLessons).sortedByDescending { it.dueDate }

            val hwByLessonId = homework.filter { !it.lessonId.isNullOrBlank() }.associateBy { it.lessonId!! }
            val schedule = diaryParsed.schedule.map { day ->
                day.copy(
                    lessons = day.lessons.map { l ->
                        val hwMatch = hwByLessonId[l.id]
                        val extra = lessonFilesMap[l.id].orEmpty() + hwMatch?.attachments.orEmpty()
                        val resolvedHw = l.homeworkSummary?.takeIf { it.isNotBlank() } ?: hwMatch?.text?.takeIf { it.isNotBlank() }
                        val lessonGrades = if (l.grades.isNotEmpty()) {
                            l.grades
                        } else {
                            grades.filter { g ->
                                if (!g.lessonId.isNullOrBlank()) g.lessonId == l.id else g.date == day.date && g.subject == l.subject
                            }
                        }
                        if (extra.isEmpty()) {
                            l.copy(homeworkSummary = resolvedHw, grades = lessonGrades)
                        } else {
                            val existingUrls = l.attachments.map { it.url }.toSet()
                            l.copy(
                                homeworkSummary = resolvedHw,
                                hasAttachments = true,
                                attachments = l.attachments + extra.distinctBy { it.url }.filter { it.url !in existingUrls },
                                grades = lessonGrades,
                            )
                        }
                    },
                )
            }

            val personalSubjects = schedule.flatMap { it.lessons }.map { it.subject.trim() }.filter { it.isNotBlank() }.distinct().sorted()
            val allSubjects = if (personalSubjects.isNotEmpty()) personalSubjects else schoolMarksParsed.subjects
            if (schedule.isNotEmpty() || grades.isNotEmpty() || homework.isNotEmpty()) {
                return LiveLoadResult(
                    snapshot = DiarySnapshot(schedule = schedule, grades = grades, homework = homework, allSubjects = allSubjects),
                    studentName = studentName,
                    schoolName = schoolName,
                    className = className,
                )
            }
        }

        val scheduleHtml = runCatching {
            val schedUrl = Regex("href=\"(https?://[^\"]*schedules[^\"]*)\"")
                .find(feedHtml)?.groupValues?.getOrNull(1)
                ?: "https://schools.dnevnik.ru/v2/schedules/"
            httpGet(schedUrl, cookies, bearerToken)
        }.getOrNull().orEmpty()

        val homeworkHtml = runCatching {
            val hwUrl = Regex("href=\"(https?://[^\"]*homework[^\"]*)\"")
                .find(feedHtml)?.groupValues?.getOrNull(1)
                ?: "https://schools.dnevnik.ru/v2/homework"
            httpGet(hwUrl, cookies, bearerToken)
        }.getOrNull().orEmpty()

        val grades = parseGradesFromHtml(marksHtml)
        val homework = parseHomeworkFromHtml(homeworkHtml)
        val schedule = parseScheduleFromHtml(scheduleHtml, grades)

        val hasAnyData = schedule.isNotEmpty() || grades.isNotEmpty() || homework.isNotEmpty()
        val notice = if (!hasAnyData) {
            "Вход выполнен ($studentName), но формат страницы этого региона отличается. Откройте «Живой портал» ниже, чтобы увидеть дневник напрямую."
        } else {
            null
        }

        return LiveLoadResult(
            snapshot = DiarySnapshot(schedule = schedule, grades = grades, homework = homework),
            studentName = studentName,
            schoolName = schoolName,
            className = className,
            errorMessage = notice,
        )
    }

    private data class WebAuthContext(
        val personId: String = "",
        val schoolId: String = "",
        val groupId: String = "",
        val studentName: String? = null,
        val schoolName: String? = null,
        val className: String? = null,
    )

    private fun extractRegionPrefix(finalUrl: String, html: String): String {
        Regex("/r/([^/?#\"'\\s]+)").find(finalUrl)?.groupValues?.getOrNull(1)?.let {
            return "/r/$it"
        }
        Regex("\"contextRegionUrl\"\\s*:\\s*\"([^\"]+)\"").find(html)?.groupValues?.getOrNull(1)?.let { ctxUrl ->
            Regex("/r/([^/?#\"'\\s]+)").find(ctxUrl)?.groupValues?.getOrNull(1)?.let {
                return "/r/$it"
            }
        }
        Regex("/r/([^/?#\"'\\s]+)/marks").find(html)?.groupValues?.getOrNull(1)?.let {
            return "/r/$it"
        }
        return ""
    }

    private fun extractRegexFirst(patterns: List<Regex>, text: String): String? {
        for (p in patterns) {
            val v = p.find(text)?.groupValues?.getOrNull(1)?.trim()
            if (!v.isNullOrBlank()) return v
        }
        return null
    }

    private fun extractWebContext(urls: List<String>, htmlList: List<String>): WebAuthContext {
        val combinedUrls = urls.joinToString(" ")
        val combinedHtml = htmlList.joinToString("\n")
        val stateJsons = htmlList.mapNotNull { extractInitialState(it) }

        var personId = ""
        var schoolId = ""
        var groupId = ""
        var studentName: String? = null
        var schoolName: String? = null
        var className: String? = null

        for (state in stateJsons) {
            if (personId.isBlank()) {
                personId = state.optString("personId").ifBlank { state.optString("personId_str") }
                    .ifBlank { state.optJSONObject("person")?.let { it.optString("id_str").ifBlank { it.optString("id") } }.orEmpty() }
                    .ifBlank { state.optJSONObject("user")?.let { it.optString("personId_str").ifBlank { it.optString("personId") } }.orEmpty() }
            }
            if (schoolId.isBlank()) {
                schoolId = state.optString("schoolId").ifBlank { state.optString("schoolId_str") }
                    .ifBlank { state.optJSONObject("school")?.let { it.optString("id_str").ifBlank { it.optString("id") } }.orEmpty() }
            }
            if (groupId.isBlank()) {
                groupId = state.optString("groupId").ifBlank { state.optString("eduGroupId") }
                    .ifBlank { state.optJSONObject("eduGroup")?.let { it.optString("id_str").ifBlank { it.optString("id") } }.orEmpty() }
                    .ifBlank { state.optJSONObject("group")?.let { it.optString("id_str").ifBlank { it.optString("id") } }.orEmpty() }
            }
            if (studentName.isNullOrBlank()) {
                studentName = state.optJSONObject("person")?.optString("shortName")?.takeIf { it.isNotBlank() }
                    ?: state.optJSONObject("user")?.optString("shortName")?.takeIf { it.isNotBlank() }
            }
            if (schoolName.isNullOrBlank()) {
                schoolName = state.optJSONObject("school")?.optString("name")?.takeIf { it.isNotBlank() }
            }
            if (className.isNullOrBlank()) {
                className = state.optJSONObject("eduGroup")?.optString("name")?.takeIf { it.isNotBlank() }
                    ?: state.optJSONObject("group")?.optString("name")?.takeIf { it.isNotBlank() }
            }
        }

        if (personId.isBlank()) {
            personId = extractRegexFirst(
                listOf(
                    Regex("\"personId(?:_str)?\"\\s*:\\s*\"?(\\d+)\"?"),
                    Regex("[?&]person(?:Id)?=(\\d+)"),
                    Regex("\"person\"\\s*:\\s*\\{[^}]*\"id(?:_str)?\"\\s*:\\s*\"?(\\d+)\"?"),
                ),
                combinedUrls + "\n" + combinedHtml,
            ).orEmpty()
        }
        if (schoolId.isBlank()) {
            schoolId = extractRegexFirst(
                listOf(
                    Regex("\"schoolId(?:_str)?\"\\s*:\\s*\"?(\\d+)\"?"),
                    Regex("\"contextSchoolId\"\\s*:\\s*\"?(\\d+)\"?"),
                    Regex("[?&]school(?:Id)?=(\\d+)"),
                    Regex("\"school\"\\s*:\\s*\\{[^}]*\"id(?:_str)?\"\\s*:\\s*\"?(\\d+)\"?"),
                ),
                combinedUrls + "\n" + combinedHtml,
            ).orEmpty()
        }
        if (groupId.isBlank()) {
            groupId = extractRegexFirst(
                listOf(
                    Regex("\"(?:eduGroup|group)Id(?:_str)?\"\\s*:\\s*\"?(\\d+)\"?"),
                    Regex("[?&](?:eduGroup|group)(?:Id)?=(\\d+)"),
                    Regex("\"(?:eduGroup|group)\"\\s*:\\s*\\{[^}]*\"id(?:_str)?\"\\s*:\\s*\"?(\\d+)\"?"),
                ),
                combinedUrls + "\n" + combinedHtml,
            ).orEmpty()
        }
        if (studentName.isNullOrBlank()) {
            studentName = extractRegexFirst(
                listOf(
                    Regex("class=\"user-name[^\"]*\"[^>]*>([^<]+)<"),
                    Regex("\"shortName\"\\s*:\\s*\"([^\"]+)\""),
                    Regex("\"fullName\"\\s*:\\s*\"([^\"]+)\""),
                ),
                combinedHtml,
            )
        }
        if (schoolName.isNullOrBlank()) {
            schoolName = extractRegexFirst(
                listOf(
                    Regex("\"schoolName\"\\s*:\\s*\"([^\"]+)\""),
                    Regex("\"school\"\\s*:\\s*\\{[^}]*\"name\"\\s*:\\s*\"([^\"]+)\""),
                ),
                combinedHtml,
            )
        }
        if (className.isNullOrBlank()) {
            className = extractRegexFirst(
                listOf(
                    Regex("\"groupName\"\\s*:\\s*\"([^\"]+)\""),
                    Regex("\"(?:eduGroup|group)\"\\s*:\\s*\\{[^}]*\"name\"\\s*:\\s*\"([^\"]+)\""),
                ),
                combinedHtml,
            )
        }

        return WebAuthContext(
            personId = personId,
            schoolId = schoolId,
            groupId = groupId,
            studentName = studentName,
            schoolName = schoolName,
            className = className,
        )
    }

    private data class WebSchoolMarksResult(
        val workTypes: Map<String, Pair<String, Int>> = emptyMap(),
        val grades: List<Grade> = emptyList(),
        val subjects: List<String> = emptyList(),
    )

    private fun parseWebMarksSchoolJson(raw: String): WebSchoolMarksResult {
        if (raw.isBlank()) return WebSchoolMarksResult()
        val root = runCatching { JSONObject(raw) }.getOrNull() ?: return WebSchoolMarksResult()
        val workTypesMap = mutableMapOf<String, Pair<String, Int>>()
        val wtArr = root.optJSONArray("workTypes") ?: JSONArray()
        for (i in 0 until wtArr.length()) {
            val wt = wtArr.optJSONObject(i) ?: continue
            val id = wt.optString("id_str").ifBlank { wt.optString("id") }
            val name = wt.optString("name").trim()
            val weight = wt.optInt("weight", 1).coerceAtLeast(1)
            if (id.isNotBlank() && name.isNotBlank()) workTypesMap[id] = name to weight
        }

        val grades = mutableListOf<Grade>()
        val subjects = mutableListOf<String>()
        val subjArr = root.optJSONArray("subjects") ?: JSONArray()
        for (i in 0 until subjArr.length()) {
            val s = subjArr.optJSONObject(i) ?: continue
            val subjName = s.optString("name").trim().ifBlank { "Предмет" }
            if (subjName.isNotBlank()) subjects.add(subjName)
            val works = s.optJSONArray("works") ?: JSONArray()
            for (j in 0 until works.length()) {
                val w = works.optJSONObject(j) ?: continue
                val lid = w.optString("lessonId_str").ifBlank {
                    w.optString("lessonId").ifBlank { w.optString("lesson_str").ifBlank { w.optString("lesson") } }
                }
                val wtId = w.optString("workTypeId_str").ifBlank { w.optString("workTypeId").ifBlank { w.optString("workType") } }
                val wtName = w.optString("workTypeName").trim()
                val wWeight = w.optInt("weight", 0)
                if (wtId.isNotBlank() && wtName.isNotBlank() && wWeight > 0) {
                    workTypesMap.putIfAbsent(wtId, wtName to wWeight)
                }
                val wText = w.optString("text").ifBlank { w.optString("title") }.trim()
                val wDate = w.optString("date").ifBlank { w.optString("targetDate").ifBlank { w.optString("sentDate") } }.take(10)
                val (resolvedName, inferredWeight) = resolveWorkTypeAndWeight(null, wText, wtId, workTypesMap)
                val displayType = if (wtName.isNotBlank() && workTypesMap[wtId] == null) wtName else resolvedName
                val reason = if (wText.isNotBlank()) "$displayType: $wText" else displayType

                val marksList = mutableListOf<JSONObject>()
                val mArr = w.optJSONArray("marks")
                if (mArr != null) {
                    for (k in 0 until mArr.length()) mArr.optJSONObject(k)?.let { marksList.add(it) }
                } else {
                    w.optJSONObject("mark")?.let { marksList.add(it) }
                }

                for ((k, m) in marksList.withIndex()) {
                    val value = m.optString("textValue").toIntOrNull() ?: m.optInt("value", 0)
                    if (value !in 1..5) continue
                    val apiWeight = m.optInt("weight", 0).takeIf { it > 0 } ?: wWeight
                    val weight = if (apiWeight > 0) apiWeight else inferredWeight
                    val weightLabel = when (weight) {
                        5 -> "Итоговая / КР"
                        4 -> "Контрольная / Тема"
                        3 -> "Практическая"
                        2 -> "Опрос / Самост."
                        else -> "Работа на уроке"
                    }
                    val date = m.optString("date").take(10).ifBlank { wDate }
                    val comment = m.optString("comment").takeIf { it.isNotBlank() && it != "null" }
                    grades.add(
                        Grade(
                            id = m.optString("id_str").ifBlank { m.optString("id", "ws-$i-$j-$k") },
                            subject = subjName,
                            value = value,
                            date = date,
                            reason = reason,
                            weight = weight,
                            weightLabel = weightLabel,
                            comment = comment,
                            lessonId = lid.takeIf { it.isNotBlank() },
                        ),
                    )
                }
            }
        }
        return WebSchoolMarksResult(workTypesMap, grades, subjects.distinct().sorted())
    }

    private data class WebDiaryParseResult(
        val schedule: List<DaySchedule> = emptyList(),
        val homework: List<HomeworkItem> = emptyList(),
        val fallbackGrades: List<Grade> = emptyList(),
        val attachStatusByLessonId: Map<String, String> = emptyMap(),
    )

    private fun parseWebDiaryJson(
        raw: String,
        grades: List<Grade>,
        workTypesMap: Map<String, Pair<String, Int>>,
    ): WebDiaryParseResult {
        if (raw.isBlank()) return WebDiaryParseResult()
        val root = runCatching { JSONObject(raw) }.getOrNull() ?: return WebDiaryParseResult()
        val daysArr = root.optJSONArray("days") ?: return WebDiaryParseResult()
        val ruLocale = Locale("ru")
        val daySchedules = mutableListOf<DaySchedule>()
        val homeworkList = mutableListOf<HomeworkItem>()
        val fallbackGrades = mutableListOf<Grade>()
        val attachMap = mutableMapOf<String, String>()

        for (i in 0 until daysArr.length()) {
            val dayObj = daysArr.optJSONObject(i) ?: continue
            val rawLessons = dayObj.optJSONArray("lessons") ?: continue
            var dayIso = normalizeIsoDate(dayObj.optString("date")).ifBlank { normalizeIsoDate(dayObj.optString("day")) }
            if (dayIso.isBlank() && rawLessons.length() > 0) {
                dayIso = normalizeIsoDate(rawLessons.optJSONObject(0)?.optString("date"))
            }
            if (dayIso.isBlank()) continue

            val lessons = mutableListOf<Lesson>()
            for (j in 0 until rawLessons.length()) {
                val l = rawLessons.optJSONObject(j) ?: continue
                if (l.optBoolean("isCanceled", false) || l.optString("status").equals("Canceled", ignoreCase = true)) {
                    continue
                }
                val lid = l.optString("id_str").ifBlank { l.optString("id", "wd-$i-$j") }
                val rawNum = l.optInt("number", 0)
                val displayNum = if (rawNum > 0) rawNum else lessons.size + 1
                val subj = l.optJSONObject("subject")?.optString("name")?.takeIf { it.isNotBlank() }
                    ?: l.optString("subjectName").takeIf { it.isNotBlank() }
                    ?: l.optString("subject").takeIf { it.isNotBlank() && !it.startsWith("{") }
                    ?: "Урок"
                val startT = clockTimes(l.optString("startTime").ifBlank { l.optString("start") }).firstOrNull()
                val endT = clockTimes(l.optString("endTime").ifBlank { l.optString("finishTime").ifBlank { l.optString("finish") } }).firstOrNull()
                val hrs = clockTimes(l.optString("hours").ifBlank { l.optString("time") })
                val resolvedStart = startT ?: hrs.firstOrNull() ?: "Урок $displayNum"
                val resolvedEnd = endT ?: hrs.getOrNull(1).orEmpty()
                val room = l.optString("place").trim().ifBlank { "—" }
                val topic = l.optString("title").takeIf { it.isNotBlank() && it != "null" }
                val teacher = l.optString("teacherName").takeIf { it.isNotBlank() }
                    ?: l.optJSONObject("teacher")?.let { it.optString("shortName").ifBlank { it.optString("name") } }.orEmpty()

                var hwText: String? = null
                val hwObj = l.optJSONObject("homework")
                if (hwObj != null) {
                    hwText = hwObj.optString("text").takeIf { it.isNotBlank() && it != "null" }
                    val reqAttach = hwObj.optBoolean("workIsAttachRequired", false)
                    val attachStatus = if (reqAttach) "required" else "none"
                    attachMap[lid] = attachStatus
                    if (!hwText.isNullOrBlank() || reqAttach) {
                        homeworkList.add(
                            HomeworkItem(
                                id = hwObj.optString("id_str").ifBlank { hwObj.optString("id", "hw-$lid") },
                                subject = subj,
                                dateAssigned = hwObj.optString("sentDate").take(10).ifBlank { dayIso },
                                dueDate = hwObj.optString("targetDate").take(10).ifBlank { dayIso },
                                text = hwText ?: "Прикрепить файл к заданию",
                                teacher = teacher.takeIf { it.isNotBlank() },
                                isCompleted = hwObj.optBoolean("isDone", false),
                                attachments = emptyList(),
                                lessonId = lid,
                                topic = topic,
                                attachStatus = attachStatus,
                            ),
                        )
                    }
                } else {
                    val hwStr = l.optString("homework").takeIf { it.isNotBlank() && it != "null" && !it.startsWith("{") }
                    if (!hwStr.isNullOrBlank()) {
                        hwText = hwStr
                        homeworkList.add(
                            HomeworkItem(
                                id = "hw-$lid",
                                subject = subj,
                                dateAssigned = dayIso,
                                dueDate = dayIso,
                                text = hwStr,
                                teacher = teacher.takeIf { it.isNotBlank() },
                                isCompleted = false,
                                attachments = emptyList(),
                                lessonId = lid,
                                topic = topic,
                            ),
                        )
                    }
                }

                val marksArr = l.optJSONArray("marks") ?: l.optJSONArray("workMarks")
                if (marksArr != null) {
                    for (k in 0 until marksArr.length()) {
                        val m = marksArr.optJSONObject(k) ?: continue
                        val valNum = m.optString("textValue").toIntOrNull() ?: m.optInt("value", 0)
                        if (valNum !in 1..5) continue
                        val wtId = m.optString("workTypeId").ifBlank { m.optString("workType") }
                        val (typeName, inferredWeight) = resolveWorkTypeAndWeight(null, "", wtId, workTypesMap)
                        val w = m.optInt("weight", 0).takeIf { it > 0 } ?: inferredWeight
                        fallbackGrades.add(
                            Grade(
                                id = m.optString("id_str").ifBlank { m.optString("id", "wdm-$lid-$k") },
                                subject = subj,
                                value = valNum,
                                date = m.optString("date").take(10).ifBlank { dayIso },
                                reason = typeName,
                                weight = w,
                                weightLabel = if (w >= 4) "Контрольная / Тема" else if (w == 3) "Практическая" else if (w == 2) "Опрос / Самост." else "Работа на уроке",
                                comment = m.optString("comment").takeIf { it.isNotBlank() && it != "null" },
                                lessonId = lid,
                            ),
                        )
                    }
                }

                val lessonGrades = grades.filter { g ->
                    if (!g.lessonId.isNullOrBlank()) g.lessonId == lid else g.date == dayIso && g.subject == subj
                }
                lessons.add(
                    Lesson(
                        id = lid,
                        number = displayNum,
                        startTime = resolvedStart,
                        endTime = resolvedEnd,
                        subject = subj,
                        room = room,
                        teacher = teacher,
                        topic = topic,
                        homeworkSummary = hwText,
                        hasAttachments = false,
                        grades = lessonGrades,
                    ),
                )
            }

            if (lessons.isNotEmpty()) {
                val parsedDate = runCatching { LocalDate.parse(dayIso) }.getOrNull()
                val dayName = parsedDate?.dayOfWeek?.getDisplayName(TextStyle.FULL, ruLocale)?.replaceFirstChar { it.uppercase() } ?: dayIso
                val shortName = parsedDate?.dayOfWeek?.getDisplayName(TextStyle.SHORT, ruLocale)?.replaceFirstChar { it.uppercase() } ?: dayIso
                daySchedules.add(
                    DaySchedule(
                        date = dayIso,
                        dayOfWeek = dayName,
                        shortDay = shortName,
                        lessons = lessons.sortedBy { it.number },
                    ),
                )
            }
        }

        return WebDiaryParseResult(
            schedule = daySchedules.sortedBy { it.date },
            homework = homeworkList.sortedByDescending { it.dueDate },
            fallbackGrades = fallbackGrades,
            attachStatusByLessonId = attachMap,
        )
    }

    private fun parseScheduleFromHtml(html: String, grades: List<Grade>): List<DaySchedule> {
        if (html.isBlank()) return emptyList()
        val stateJson = extractInitialState(html)
        if (stateJson != null) {
            val lessonsArr = stateJson.optJSONArray("lessons")
                ?: stateJson.optJSONObject("schedule")?.optJSONArray("lessons")
            if (lessonsArr != null && lessonsArr.length() > 0) {
                return parseLessons(lessonsArr.toString(), LocalDate.now().with(DayOfWeek.MONDAY), grades)
            }
        }

        // Parse standard Dnevnik.ru schedule rows if present
        val subjectMatches = Regex("<td[^>]*class=\"[^\"]*s2[^\"]*\"[^>]*>\\s*<a[^>]*>([^<]+)</a>")
            .findAll(html)
            .map { it.groupValues[1].trim() }
            .filter { it.isNotBlank() }
            .toList()

        if (subjectMatches.isEmpty()) return emptyList()

        val today = LocalDate.now()
        val ruLocale = Locale("ru")
        val lessons = subjectMatches.take(8).mapIndexed { idx, subj ->
            Lesson(
                id = "web-l-$idx",
                number = idx + 1,
                startTime = "${8 + idx}:30",
                endTime = "${9 + idx}:15",
                subject = subj,
                room = "—",
                teacher = "",
                grades = grades.filter { it.subject == subj },
            )
        }
        return listOf(
            DaySchedule(
                date = today.toString(),
                dayOfWeek = today.dayOfWeek.getDisplayName(TextStyle.FULL, ruLocale)
                    .replaceFirstChar { it.uppercase() },
                shortDay = today.dayOfWeek.getDisplayName(TextStyle.SHORT, ruLocale)
                    .replaceFirstChar { it.uppercase() },
                lessons = lessons,
            ),
        )
    }

    private fun parseGradesFromHtml(html: String): List<Grade> {
        if (html.isBlank()) return emptyList()
        val stateJson = extractInitialState(html) ?: return emptyList()
        val marksArr = stateJson.optJSONArray("marks")
            ?: stateJson.optJSONObject("marks")?.optJSONArray("items")
            ?: return emptyList()
        return parseMarks(marksArr.toString())
    }

    private fun parseHomeworkFromHtml(html: String): List<HomeworkItem> {
        if (html.isBlank()) return emptyList()
        val stateJson = extractInitialState(html) ?: return emptyList()
        val hwArr = stateJson.optJSONArray("homeworks")
            ?: stateJson.optJSONObject("homework")?.optJSONArray("items")
            ?: return emptyList()
        return parseHomeworks(hwArr.toString())
    }

    private fun extractInitialState(html: String): JSONObject? {
        val match = Regex("window\\.__INITIAL_STATE__\\s*=\\s*(\\{.*?\\});", RegexOption.DOT_MATCHES_ALL)
            .find(html)?.groupValues?.getOrNull(1) ?: return null
        return runCatching { JSONObject(match) }.getOrNull()
    }

    private suspend fun fetchViaDnevnikApiV2(token: String, cookies: String): LiveLoadResult? {
        val meRaw = runCatching {
            httpGet("https://api.dnevnik.ru/v2/users/me", "", token)
        }.getOrNull() ?: return null

        val me = runCatching { JSONObject(meRaw) }.getOrNull() ?: return null
        val personId = me.optLong("personId", 0L)
        if (personId == 0L) return null

        val fullName = me.optString("shortName").takeIf { it.isNotBlank() }
            ?: me.optString("login", "Ученик")

        val membershipsRaw = httpGet(
            "https://api.dnevnik.ru/v2/persons/$personId/school-memberships",
            "",
            token,
        )
        val memberships = JSONArray(membershipsRaw)
        val firstMembership = memberships.optJSONObject(0) ?: return LiveLoadResult(
            snapshot = DiarySnapshot(emptyList(), emptyList(), emptyList()),
            studentName = fullName,
            errorMessage = "Профиль найден ($fullName), но не найдена привязка к школе.",
        )

        val schoolObj = firstMembership.optJSONObject("school")
        val schoolId = schoolObj?.optString("id_str").orEmpty()
        val schoolName = schoolObj?.optString("name") ?: "Школа"
        val eduMembershipsArr = firstMembership.optJSONArray("eduGroupMemberships") ?: JSONArray()
        val myGroupIds = mutableSetOf<String>()
        var mainEduGroup: JSONObject? = null
        for (i in 0 until eduMembershipsArr.length()) {
            val g = eduMembershipsArr.optJSONObject(i)?.optJSONObject("eduGroup") ?: continue
            val gid = g.optString("id_str").ifBlank { g.optString("id") }
            if (gid.isNotBlank()) myGroupIds.add(gid)
            val gType = g.optString("type")
            if (mainEduGroup == null || gType.equals("Group", ignoreCase = true)) {
                mainEduGroup = g
            }
        }
        val eduGroup = mainEduGroup ?: firstMembership.optJSONObject("group")
        val groupId = eduGroup?.optString("id_str")?.ifBlank { eduGroup.optString("id") }.orEmpty()
        if (groupId.isNotBlank()) myGroupIds.add(groupId)
        val className = eduGroup?.optString("name") ?: "Класс"
        runCatching {
            val pGroupsRaw = httpGet("https://api.dnevnik.ru/v2/persons/$personId/edu-groups", "", token)
            val pGroupsArr = JSONArray(pGroupsRaw)
            for (i in 0 until pGroupsArr.length()) {
                val g = pGroupsArr.optJSONObject(i) ?: continue
                val gid = g.optString("id_str").ifBlank { g.optString("id") }
                if (gid.isNotBlank()) myGroupIds.add(gid)
            }
        }
        val subjectsArr = eduGroup?.optJSONArray("subjects") ?: JSONArray()
        val fallbackCurriculumSubjects = (0 until subjectsArr.length())
            .mapNotNull { subjectsArr.optJSONObject(it)?.optString("name")?.takeIf { n -> n.isNotBlank() } }
            .distinct()
            .sorted()

        val (semStart, semEnd) = resolveSemesterBounds(groupId, token)

        val marksRaw = runCatching {
            httpGet(
                "https://api.dnevnik.ru/v2/persons/$personId/edu-groups/$groupId/marks/$semStart/$semEnd",
                "",
                token,
            )
        }.getOrNull()

        val lessonsRaw = runCatching {
            httpGet(
                "https://api.dnevnik.ru/v2/edu-groups/$groupId/lessons/$semStart/$semEnd",
                "",
                token,
            )
        }.getOrNull()

        val homeworksRaw = runCatching {
            httpGet(
                "https://api.dnevnik.ru/v2/persons/$personId/school/$schoolId/homeworks?startDate=$semStart&endDate=$semEnd",
                "",
                token,
            )
        }.getOrNull()

        val groupTtRaw = runCatching {
            httpGet("https://api.dnevnik.ru/v2/edu-groups/$groupId/timetables", "", token)
        }.getOrNull()
        val schoolTtRaw = if (schoolId.isNotBlank()) {
            runCatching {
                httpGet("https://api.dnevnik.ru/v2/schools/$schoolId/timetables", "", token)
            }.getOrNull()
        } else {
            null
        }

        val bellMap = buildMap {
            putAll(parseTimetable(schoolTtRaw))
            putAll(parseTimetable(groupTtRaw))
        }
        val lessonSubjectById = mutableMapOf<String, String>()
        val lessonTopicById = mutableMapOf<String, String>()
        val workInfoById = mutableMapOf<String, Triple<String, String, String>>()
        val lessonsArr = runCatching { JSONArray(lessonsRaw.orEmpty()) }.getOrNull() ?: JSONArray()
        for (i in 0 until lessonsArr.length()) {
            val l = lessonsArr.optJSONObject(i) ?: continue
            val lid = l.optString("id_str").ifBlank { l.optString("id") }
            val subj = l.optJSONObject("subject")?.optString("name") ?: "Предмет"
            val title = l.optString("title", "").takeIf { it.isNotBlank() && it != "null" } ?: ""
            if (lid.isNotBlank()) {
                lessonSubjectById[lid] = subj
                if (title.isNotBlank()) lessonTopicById[lid] = title
            }
            val works = l.optJSONArray("works") ?: JSONArray()
            for (j in 0 until works.length()) {
                val w = works.optJSONObject(j) ?: continue
                val wid = w.optString("id_str").ifBlank { w.optString("id") }
                val wType = w.optString("type", "DefaultNewLessonWork")
                val wText = w.optString("text", "").takeIf { it.isNotBlank() && it != "null" }.orEmpty()
                val wTypeId = w.optString("workType", "").takeIf { it.isNotBlank() && it != "null" }.orEmpty()
                if (wid.isNotBlank()) workInfoById[wid] = Triple(wType, wText, wTypeId)
            }
        }

        val webDiary = if (cookies.isNotBlank() && schoolId.isNotBlank()) {
            fetchWebDiaryMetadata(
                personId = personId.toString(),
                schoolId = schoolId,
                groupId = groupId,
                cookies = cookies,
            )
        } else {
            WebDiaryMetadata()
        }
        val grades = parseMarks(marksRaw, lessonSubjectById, workInfoById, webDiary.workTypesById)
        val rawHomework = parseHomeworks(homeworksRaw, lessonTopicById).sortedByDescending { it.dueDate }
        val rawBaseSchedule = parseLessons(lessonsRaw, LocalDate.parse(semStart), grades, bellMap, myGroupIds)
        val todayDate = LocalDate.now()
        val diaryFilterStart = todayDate.minusDays(13).toString()
        val diaryFilterEnd = todayDate.plusDays(20).toString()
        val baseSchedule = if (webDiary.personalLessonIds.isNotEmpty()) {
            rawBaseSchedule.map { day ->
                if (day.date in diaryFilterStart..diaryFilterEnd) {
                    day.copy(lessons = day.lessons.filter { it.id in webDiary.personalLessonIds })
                } else {
                    day
                }
            }
        } else {
            rawBaseSchedule
        }
        val todayMinus14 = LocalDate.now().minusDays(14).toString()
        val recentLessonIds = baseSchedule
            .filter { it.date >= todayMinus14 }
            .flatMap { it.lessons }
            .map { it.id }
        val allTargetLessonIds = (rawHomework.mapNotNull { it.lessonId } + recentLessonIds).distinct()
        val lessonFilesMap = if (cookies.isNotBlank() && schoolId.isNotBlank()) {
            fetchLessonAttachments(
                schoolId = schoolId,
                lessonIds = allTargetLessonIds,
                cookies = cookies,
            )
        } else {
            emptyMap()
        }
        val roomByLessonId = webDiary.roomByLessonId
        val attachByLessonId = webDiary.attachStatusByLessonId
        val existingHwLessonIds = rawHomework.mapNotNull { it.lessonId }.toSet()
        val extraHomeworkFromLessons = baseSchedule.flatMap { day ->
            day.lessons.mapNotNull { l ->
                val files = lessonFilesMap[l.id].orEmpty()
                if (files.isEmpty() || l.id in existingHwLessonIds) {
                    null
                } else {
                    HomeworkItem(
                        id = "lesson-hw-${l.id}",
                        subject = l.subject,
                        dateAssigned = day.date,
                        dueDate = day.date,
                        text = l.homeworkSummary?.takeIf { it.isNotBlank() } ?: (l.topic ?: "Материалы урока"),
                        isCompleted = false,
                        attachments = files,
                        lessonId = l.id,
                        topic = l.topic,
                        attachStatus = attachByLessonId[l.id] ?: "unknown",
                    )
                }
            }
        }
        val homework = (rawHomework.map { item ->
            val extra = item.lessonId?.let { lessonFilesMap[it] }.orEmpty()
            val status = item.lessonId?.let { attachByLessonId[it] } ?: item.attachStatus
            if (extra.isEmpty()) {
                item.copy(attachStatus = status)
            } else {
                val existingUrls = item.attachments.map { it.url }.toSet()
                val merged = item.attachments + extra.filter { it.url !in existingUrls }
                item.copy(attachments = merged, attachStatus = status)
            }
        } + extraHomeworkFromLessons).sortedByDescending { it.dueDate }
        val hwByLessonId = homework.filter { !it.lessonId.isNullOrBlank() }.associateBy { it.lessonId!! }
        val schedule = baseSchedule.map { day ->
            day.copy(
                lessons = day.lessons.map { l ->
                    val hwMatch = hwByLessonId[l.id]
                    val extra = lessonFilesMap[l.id].orEmpty() + hwMatch?.attachments.orEmpty()
                    val resolvedRoom = roomByLessonId[l.id]?.takeIf { it.isNotBlank() } ?: l.room
                    val resolvedHw = l.homeworkSummary?.takeIf { it.isNotBlank() }
                        ?: hwMatch?.text?.takeIf { it.isNotBlank() }
                    val webTimes = webDiary.timesByLessonId[l.id]
                    val resolvedStart = webTimes?.first?.takeIf { it.isNotBlank() } ?: l.startTime
                    val resolvedEnd = webTimes?.second?.takeIf { it.isNotBlank() } ?: l.endTime
                    if (extra.isEmpty()) {
                        l.copy(startTime = resolvedStart, endTime = resolvedEnd, room = resolvedRoom, homeworkSummary = resolvedHw)
                    } else {
                        val existingUrls = l.attachments.map { it.url }.toSet()
                        val merged = l.attachments + extra.distinctBy { it.url }.filter { it.url !in existingUrls }
                        l.copy(
                            startTime = resolvedStart,
                            endTime = resolvedEnd,
                            room = resolvedRoom,
                            homeworkSummary = resolvedHw,
                            hasAttachments = true,
                            attachments = merged,
                        )
                    }
                },
            )
        }

        val personalSubjects = schedule
            .flatMap { it.lessons }
            .map { it.subject.trim() }
            .filter { it.isNotBlank() }
            .distinct()
            .sorted()
        val allSubjects = if (personalSubjects.isNotEmpty()) personalSubjects else fallbackCurriculumSubjects

        return LiveLoadResult(
            snapshot = DiarySnapshot(schedule = schedule, grades = grades, homework = homework, allSubjects = allSubjects),
            studentName = fullName,
            schoolName = schoolName,
            className = className,
        )
    }

    private fun resolveSemesterBounds(groupId: String, token: String): Pair<String, String> {
        val todayStr = LocalDate.now().toString()
        val raw = runCatching {
            httpGet("https://api.dnevnik.ru/v2/edu-groups/$groupId/reporting-periods", "", token)
        }.getOrNull()
        val arr = runCatching { JSONArray(raw.orEmpty()) }.getOrNull()
        if (arr != null && arr.length() > 0) {
            for (i in 0 until arr.length()) {
                val p = arr.optJSONObject(i) ?: continue
                val s = p.optString("start").take(10)
                val f = p.optString("finish").take(10)
                if (s.isNotBlank() && f.isNotBlank() && s <= todayStr && todayStr <= f) {
                    return s to f
                }
            }
            val first = arr.optJSONObject(0)
            val s = first?.optString("start")?.take(10).orEmpty()
            val f = first?.optString("finish")?.take(10).orEmpty()
            if (s.isNotBlank() && f.isNotBlank()) return s to f
        }
        val today = LocalDate.now()
        return today.minusDays(120).toString() to today.plusDays(14).toString()
    }

    private val LESSON_CLOCK_REGEX = Regex("(?:[01]?[0-9]|2[0-3]):[0-5][0-9]")

    private fun clockTimes(value: String?): List<String> {
        if (value.isNullOrBlank()) return emptyList()
        return LESSON_CLOCK_REGEX.findAll(value).map { m ->
            val t = m.value
            if (t.length == 4) "0$t" else t
        }.toList()
    }

    private fun parseTimetable(raw: String?): Map<Pair<DayOfWeek, Int>, Pair<String, String>> {
        if (raw.isNullOrBlank()) return emptyMap()
        val itemArrays = buildList {
            runCatching { JSONObject(raw).optJSONArray("Items") }.getOrNull()?.let { add(it) }
            runCatching { JSONArray(raw) }.getOrNull()?.let { arr ->
                for (t in 0 until arr.length()) {
                    arr.optJSONObject(t)?.optJSONArray("Items")?.let { add(it) }
                }
            }
        }
        if (itemArrays.isEmpty()) return emptyMap()

        val times = mutableMapOf<Pair<DayOfWeek, Int>, Pair<String, String>>()
        for (items in itemArrays) {
            for (i in 0 until items.length()) {
                val item = items.optJSONObject(i) ?: continue
                if (item.optString("Type", "Lesson") != "Lesson") continue
                val number = item.optInt("LessonNumber", -1)
                if (number < 0) continue
                val start = clockTimes(item.optString("Start")).firstOrNull().orEmpty()
                val end = clockTimes(item.optString("Finish")).firstOrNull().orEmpty()
                if (start.isBlank()) continue
                val days = item.optJSONArray("DaysOfWeek")
                if (days == null || days.length() == 0) {
                    for (day in DayOfWeek.entries) {
                        times.putIfAbsent(day to number, start to end)
                    }
                } else {
                    for (day in DayOfWeek.entries) {
                        if ((0 until days.length()).any { days.optString(it).equals(day.name, ignoreCase = true) }) {
                            times.putIfAbsent(day to number, start to end)
                        }
                    }
                }
            }
        }
        return times
    }

    private fun parseMarks(
        raw: String?,
        lessonSubjectById: Map<String, String> = emptyMap(),
        workInfoById: Map<String, Triple<String, String, String>> = emptyMap(),
        schoolWorkTypes: Map<String, Pair<String, Int>> = emptyMap(),
    ): List<Grade> {
        if (raw.isNullOrBlank()) return emptyList()
        val arr = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
        val result = mutableListOf<Grade>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val value = obj.optString("textValue").toIntOrNull() ?: obj.optInt("value", 0)
            if (value !in 1..5) continue
            val lid = obj.optString("lesson_str").ifBlank { obj.optString("lesson") }
            val wid = obj.optString("work_str").ifBlank { obj.optString("work") }
            val subject = lessonSubjectById[lid]
                ?: obj.optJSONObject("subject")?.optString("name")?.takeIf { it.isNotBlank() && it != "null" }
                ?: obj.optString("subjectName", "Предмет")
            val date = obj.optString("date", "").take(10)
            val workInfo = workInfoById[wid]
            val wType = workInfo?.first
            val wText = workInfo?.second.orEmpty()
            val wTypeId = workInfo?.third.orEmpty()

            val (resolvedTypeName, inferredWeight) = resolveWorkTypeAndWeight(wType, wText, wTypeId, schoolWorkTypes)
            val reason = if (wText.isNotBlank()) "$resolvedTypeName: $wText" else resolvedTypeName
            val apiWeight = obj.optInt("weight", 0)
            val weight = if (apiWeight > 0) apiWeight else inferredWeight
            val weightLabel = when (weight) {
                5 -> "Итоговая / КР"
                4 -> "Контрольная / Тема"
                3 -> "Практическая"
                2 -> "Опрос / Самост."
                else -> "Работа на уроке"
            }
            val comment = obj.optString("comment").takeIf { it.isNotBlank() && it != "null" }
            result.add(
                Grade(
                    id = obj.optString("id_str").ifBlank { obj.optString("id", "m-$i") },
                    subject = subject,
                    value = value,
                    date = date,
                    reason = reason,
                    weight = weight,
                    weightLabel = weightLabel,
                    comment = comment,
                    lessonId = lid.takeIf { it.isNotBlank() },
                ),
            )
        }
        return result
    }

    private fun resolveWorkTypeAndWeight(
        wType: String?,
        wText: String,
        wTypeId: String,
        schoolWorkTypes: Map<String, Pair<String, Int>> = emptyMap(),
    ): Pair<String, Int> {
        schoolWorkTypes[wTypeId]?.let { return it }
        when (wTypeId) {
            "1244171727227549145" -> return "Контрольная" to 4
            "1244171731522516479" -> return "Языковая тема" to 4
            "1244171727227549151" -> return "Практическая работа" to 3
            "1244171727227549168" -> return "Опрос" to 2
            "1244171727227549150" -> return "Работа на уроке" to 1
            "1244171727227549149" -> return "Ответ на уроке" to 1
            "1244171731522516502", "1244171731522516504" -> return "Работа на уроке" to 1
        }
        val lower = wText.lowercase()
        if (lower.contains("контрольн") || lower.contains("к/р") || Regex("\\bкр\\b").containsMatchIn(lower) || wType == "ControlWork" || wType == "Control") {
            return "Контрольная работа" to 4
        }
        if (lower.contains("практич") || lower.contains("п/р") || Regex("\\bпр\\b").containsMatchIn(lower) || wType == "PracticalWork") {
            return "Практическая работа" to 3
        }
        if (lower.contains("опрос") || lower.contains("тест") || lower.contains("самост") || lower.contains("провероч") || wType == "Test") {
            return "Опрос / Проверочная" to 2
        }
        return when (wType) {
            "Homework" -> "Домашнее задание" to 1
            "CommonWork" -> "Практическая / Зачёт" to 1
            else -> "Ответ на уроке" to 1
        }
    }

    private fun parseHomeworks(
        raw: String?,
        lessonTopicById: Map<String, String> = emptyMap(),
    ): List<HomeworkItem> {
        if (raw.isNullOrBlank()) return emptyList()
        val trimmed = raw.trim()
        val root = if (trimmed.startsWith("{")) runCatching { JSONObject(trimmed) }.getOrNull() else null
        val arr = if (root != null) {
            root.optJSONArray("works") ?: JSONArray()
        } else {
            runCatching { JSONArray(trimmed) }.getOrNull() ?: JSONArray()
        }

        val subjectById = mutableMapOf<String, String>()
        val subjectsArr = root?.optJSONArray("subjects") ?: JSONArray()
        for (s in 0 until subjectsArr.length()) {
            val so = subjectsArr.optJSONObject(s) ?: continue
            val sid = so.optString("id_str").ifBlank { so.optString("id") }
            val name = so.optString("name")
            if (sid.isNotBlank() && name.isNotBlank()) subjectById[sid] = name
        }

        val lessonSubjectById = mutableMapOf<String, String>()
        val lessonsArr = root?.optJSONArray("lessons") ?: JSONArray()
        for (l in 0 until lessonsArr.length()) {
            val lo = lessonsArr.optJSONObject(l) ?: continue
            val lid = lo.optString("id_str").ifBlank { lo.optString("id") }
            val sid = lo.optString("subjectId_str").ifBlank { lo.optString("subjectId") }
            val sName = subjectById[sid]
            if (lid.isNotBlank() && !sName.isNullOrBlank()) lessonSubjectById[lid] = sName
        }

        val fileById = mutableMapOf<String, Attachment>()
        val rootFiles = root?.optJSONArray("files") ?: JSONArray()
        for (j in 0 until rootFiles.length()) {
            val f = rootFiles.optJSONObject(j) ?: continue
            val fid = f.optString("id_str").ifBlank { f.optString("id", "att-$j") }
            val dlUrl = f.optString("downloadUrl").ifBlank { f.optString("url") }
            val urlExt = dlUrl.substringAfterLast('.', "").substringBefore('?').lowercase()
            val typeExt = f.optString("type").lowercase()
            val ext = urlExt.ifBlank { typeExt }
            val rawName = f.optString("name", "Файл")
            val finalName = if (ext.isNotBlank() && !rawName.lowercase().endsWith(".$ext")) {
                "$rawName.$ext"
            } else {
                rawName
            }
            val sizeBytes = f.optLong("size", 1024L)
            val sizeLabel = if (sizeBytes >= 1_048_576L) {
                String.format(Locale.US, "%.1f МБ", sizeBytes / 1_048_576.0)
            } else {
                "${(sizeBytes / 1024L).coerceAtLeast(1)} КБ"
            }
            val mime = f.optString("mimeType").ifBlank {
                when (ext) {
                    "jpg", "jpeg" -> "image/jpeg"
                    "png" -> "image/png"
                    "pdf" -> "application/pdf"
                    "txt" -> "text/plain"
                    "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
                    else -> "application/octet-stream"
                }
            }
            fileById[fid] = Attachment(
                id = fid,
                name = finalName,
                sizeLabel = sizeLabel,
                mimeType = mime,
                url = dlUrl,
            )
        }

        val result = mutableListOf<HomeworkItem>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val filesArr = obj.optJSONArray("files") ?: JSONArray()
            val attachments = mutableListOf<Attachment>()
            for (j in 0 until filesArr.length()) {
                val elemObj = filesArr.optJSONObject(j)
                if (elemObj != null) {
                    val fid = elemObj.optString("id_str").ifBlank { elemObj.optString("id", "att-$i-$j") }
                    fileById[fid]?.let { attachments.add(it) }
                } else {
                    val fid = filesArr.optString(j)
                    fileById[fid]?.let { attachments.add(it) }
                }
            }
            val lid = obj.optString("lesson_str").ifBlank { obj.optString("lesson") }
            val sid = obj.optString("subjectId_str").ifBlank { obj.optString("subjectId") }
            val subjectName = subjectById[sid]
                ?: lessonSubjectById[lid]
                ?: obj.optJSONObject("subject")?.optString("name")?.takeIf { it.isNotBlank() }
                ?: obj.optString("subjectName", "Предмет")
            result.add(
                HomeworkItem(
                    id = obj.optString("id_str").ifBlank { obj.optString("id", "hw-$i") },
                    subject = subjectName,
                    dateAssigned = obj.optString("sentDate", "").take(10),
                    dueDate = obj.optString("targetDate", "").take(10),
                    text = obj.optString("text", "Задание без описания"),
                    isCompleted = obj.optBoolean("isDone", false),
                    attachments = attachments,
                    lessonId = lid.takeIf { it.isNotBlank() },
                    topic = lessonTopicById[lid],
                ),
            )
        }
        return result
    }

    private data class WebDiaryMetadata(
        val roomByLessonId: Map<String, String> = emptyMap(),
        val attachStatusByLessonId: Map<String, String> = emptyMap(),
        val workTypesById: Map<String, Pair<String, Int>> = emptyMap(),
        val personalLessonIds: Set<String> = emptySet(),
        val timesByLessonId: Map<String, Pair<String, String>> = emptyMap(),
    )

    private fun fetchWebDiaryMetadata(
        personId: String,
        schoolId: String,
        groupId: String,
        cookies: String,
    ): WebDiaryMetadata {
        return runCatching {
            val conn = (URL("https://dnevnik.ru/userfeed").openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", USER_AGENT)
                setRequestProperty("Cookie", cookies)
                connectTimeout = 8_000
                readTimeout = 8_000
            }
            val loc = conn.getHeaderField("Location").orEmpty()
            conn.disconnect()
            val regionMatch = Regex("/r/([^/]+)").find(loc)?.groupValues?.getOrNull(1)
            val regionPrefix = if (!regionMatch.isNullOrBlank()) "/r/$regionMatch" else ""

            val nowSec = System.currentTimeMillis() / 1000L
            val startSec = nowSec - 14L * 86400L
            val endSec = nowSec + 21L * 86400L
            val roomMap = mutableMapOf<String, String>()
            val attachMap = mutableMapOf<String, String>()
            val personalIds = mutableSetOf<String>()
            val timesMap = mutableMapOf<String, Pair<String, String>>()
            runCatching {
                val raw = httpGet(
                    "https://dnevnik.ru$regionPrefix/api/v2/marks/diary?personId=$personId&schoolId=$schoolId&startDate=$startSec&finishDate=$endSec",
                    cookies,
                    null,
                )
                val root = JSONObject(raw)
                val days = root.optJSONArray("days") ?: JSONArray()
                for (i in 0 until days.length()) {
                    val d = days.optJSONObject(i) ?: continue
                    val lessons = d.optJSONArray("lessons") ?: continue
                    for (j in 0 until lessons.length()) {
                        val l = lessons.optJSONObject(j) ?: continue
                        val lid = l.optString("id")
                        if (lid.isBlank()) continue
                        personalIds.add(lid)
                        val startT = clockTimes(l.optString("startTime").ifBlank { l.optString("start") }).firstOrNull()
                        val endT = clockTimes(
                            l.optString("endTime").ifBlank { l.optString("finishTime").ifBlank { l.optString("finish") } },
                        ).firstOrNull()
                        val hrs = clockTimes(l.optString("hours").ifBlank { l.optString("time") })
                        val resolvedStart = startT ?: hrs.firstOrNull()
                        val resolvedEnd = endT ?: hrs.getOrNull(1) ?: ""
                        if (!resolvedStart.isNullOrBlank()) {
                            timesMap[lid] = resolvedStart to resolvedEnd
                        }
                        val place = l.optString("place").trim()
                        if (place.isNotBlank()) roomMap[lid] = place
                        val hw = l.optJSONObject("homework")
                        if (hw != null) {
                            attachMap[lid] = if (hw.optBoolean("workIsAttachRequired", false)) "required" else "none"
                        }
                    }
                }
            }

            val workTypesMap = mutableMapOf<String, Pair<String, Int>>()
            runCatching {
                val marksUrl = "https://dnevnik.ru$regionPrefix/api/v2/marks/school/$schoolId/person/$personId?groupId=$groupId&timestamp=${System.currentTimeMillis()}"
                val mRaw = httpGet(marksUrl, cookies, null)
                val mRoot = JSONObject(mRaw)
                val wtArr = mRoot.optJSONArray("workTypes") ?: JSONArray()
                for (i in 0 until wtArr.length()) {
                    val wt = wtArr.optJSONObject(i) ?: continue
                    val id = wt.optString("id_str").ifBlank { wt.optString("id") }
                    val name = wt.optString("name").trim()
                    val weight = wt.optInt("weight", 1).coerceAtLeast(1)
                    if (id.isNotBlank() && name.isNotBlank()) {
                        workTypesMap[id] = name to weight
                    }
                }
                val subjArr = mRoot.optJSONArray("subjects") ?: JSONArray()
                for (i in 0 until subjArr.length()) {
                    val s = subjArr.optJSONObject(i) ?: continue
                    val works = s.optJSONArray("works") ?: continue
                    for (j in 0 until works.length()) {
                        val w = works.optJSONObject(j) ?: continue
                        val wtId = w.optString("workTypeId").ifBlank { w.optString("workType") }
                        val wtName = w.optString("workTypeName").trim()
                        val wWeight = w.optInt("weight", 0)
                        if (wtId.isNotBlank() && wtName.isNotBlank() && wWeight > 0) {
                            workTypesMap[wtId] = wtName to wWeight
                        }
                    }
                }
            }

            WebDiaryMetadata(roomMap, attachMap, workTypesMap, personalIds, timesMap)
        }.getOrDefault(WebDiaryMetadata())
    }

    private fun resolveLessonBaseUrl(schoolId: String, firstLessonId: String, cookies: String): String {
        return runCatching {
            val url = "https://schools.dnevnik.ru/v2/lesson?school=$schoolId&lesson=$firstLessonId"
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", USER_AGENT)
                if (cookies.isNotBlank()) setRequestProperty("Cookie", cookies)
                connectTimeout = 10_000
                readTimeout = 10_000
            }
            val code = conn.responseCode
            val loc = conn.getHeaderField("Location").orEmpty()
            conn.disconnect()
            if (code in 300..399 && loc.contains("/lesson")) {
                val clean = loc.substringBefore('?')
                if (clean.startsWith("http")) clean else "https://schools.dnevnik.ru$clean"
            } else {
                "https://schools.dnevnik.ru/v2/lesson"
            }
        }.getOrDefault("https://schools.dnevnik.ru/v2/lesson")
    }

    private suspend fun fetchLessonAttachments(
        schoolId: String,
        lessonIds: List<String>,
        cookies: String,
    ): Map<String, List<Attachment>> = coroutineScope {
        if (lessonIds.isEmpty()) return@coroutineScope emptyMap()
        val baseUrl = resolveLessonBaseUrl(schoolId, lessonIds.first(), cookies)
        val semaphore = Semaphore(10)
        val fileRegex = Regex(
            """<a[^>]+href="(https://[^"]*csdnevnik\.ru/[^"]+)"[^>]*>([^<]+)</a>\s*</td>\s*<td[^>]*>([^<]*)</td>\s*<td[^>]*>([^<]*)</td>""",
            setOf(RegexOption.DOT_MATCHES_ALL, RegexOption.IGNORE_CASE),
        )
        lessonIds.map { lid ->
            async(Dispatchers.IO) {
                semaphore.withPermit {
                    val found = runCatching {
                        val html = httpGet(
                            "$baseUrl?school=$schoolId&lesson=$lid",
                            cookies,
                            null,
                        )
                        fileRegex.findAll(html).mapIndexed { idx, m ->
                            val url = m.groupValues[1].trim()
                            val rawName = m.groupValues[2].trim()
                            val ext = m.groupValues[3].trim().lowercase()
                                .ifBlank { url.substringAfterLast('.', "").substringBefore('?').lowercase() }
                            val sizeLabel = m.groupValues[4].trim().ifBlank { "Файл" }
                            val finalName = if (ext.isNotBlank() && !rawName.lowercase().endsWith(".$ext")) {
                                "$rawName.$ext"
                            } else {
                                rawName
                            }
                            val mime = when (ext) {
                                "pdf" -> "application/pdf"
                                "jpg", "jpeg" -> "image/jpeg"
                                "png" -> "image/png"
                                "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
                                else -> "application/octet-stream"
                            }
                            Attachment(
                                id = "lesson-$lid-$idx",
                                name = finalName,
                                sizeLabel = sizeLabel,
                                mimeType = mime,
                                url = url,
                            )
                        }.toList()
                    }.getOrDefault(emptyList())
                    lid to found
                }
            }
        }.awaitAll().filter { it.second.isNotEmpty() }.toMap()
    }

    private fun parseLessons(
        raw: String?,
        monday: LocalDate,
        grades: List<Grade>,
        bellMap: Map<Pair<DayOfWeek, Int>, Pair<String, String>> = emptyMap(),
        myGroupIds: Set<String> = emptySet(),
    ): List<DaySchedule> {
        if (raw.isNullOrBlank()) return emptyList()
        val arr = runCatching { JSONArray(raw) }.getOrNull() ?: return emptyList()
        val byDate = mutableMapOf<String, MutableList<Lesson>>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            if (obj.optBoolean("isCanceled", false) || obj.optString("status").equals("Canceled", ignoreCase = true)) {
                continue
            }
            if (myGroupIds.isNotEmpty()) {
                val sgArr = obj.optJSONArray("subgroupIds") ?: obj.optJSONArray("groupIds")
                if (sgArr != null && sgArr.length() > 0) {
                    val matchesSubgroup = (0 until sgArr.length()).any { idx ->
                        val sgId = sgArr.optString(idx)
                        sgId.isNotBlank() && sgId in myGroupIds
                    }
                    if (!matchesSubgroup) continue
                } else {
                    val lGroup = obj.optJSONObject("subgroup")?.let { it.optString("id_str").ifBlank { it.optString("id") } }
                        ?: obj.optJSONObject("group")?.let { it.optString("id_str").ifBlank { it.optString("id") } }
                        ?: obj.optJSONObject("eduGroup")?.let { it.optString("id_str").ifBlank { it.optString("id") } }
                        ?: obj.optString("subgroup_str").takeIf { it.isNotBlank() && !it.startsWith("{") }
                        ?: obj.optString("subgroup").takeIf { it.isNotBlank() && !it.startsWith("{") }
                        ?: obj.optString("subgroupId").takeIf { it.isNotBlank() }
                        ?: obj.optString("group_str").takeIf { it.isNotBlank() && !it.startsWith("{") }
                        ?: obj.optString("group").takeIf { it.isNotBlank() && !it.startsWith("{") }
                        ?: obj.optString("eduGroup_str").takeIf { it.isNotBlank() && !it.startsWith("{") }
                        ?: obj.optString("eduGroup").takeIf { it.isNotBlank() && !it.startsWith("{") }
                        ?: obj.optString("groupId").takeIf { it.isNotBlank() }
                        ?: obj.optString("eduGroupId").orEmpty()
                    if (lGroup.isNotBlank() && lGroup !in myGroupIds) continue
                }
            }
            val date = normalizeIsoDate(obj.optString("date", ""))
            if (date.isBlank()) continue
            val subject = obj.optJSONObject("subject")?.optString("name")
                ?: obj.optString("subjectName", "Урок")
            val list = byDate.getOrPut(date) { mutableListOf() }
            val rawNum = obj.optInt("number", 0)
            val weekday = runCatching { LocalDate.parse(date).dayOfWeek }.getOrNull()
            val bell = weekday?.let { bellMap[it to rawNum] }
            val lessonId = obj.optString("id_str").ifBlank { obj.optString("id", "l-$i") }
            val displayNum = if (rawNum > 0) rawNum else list.size + 1
            val hoursTimes = clockTimes(obj.optString("hours", ""))
            val startTime = bell?.first?.takeIf { it.isNotBlank() }
                ?: hoursTimes.firstOrNull()
                ?: "Урок $displayNum"
            val endTime = bell?.second?.takeIf { it.isNotBlank() }
                ?: hoursTimes.getOrNull(1).orEmpty()
            list.add(
                Lesson(
                    id = lessonId,
                    number = displayNum,
                    startTime = startTime,
                    endTime = endTime,
                    subject = subject,
                    room = obj.optString("place", "—").ifBlank { "—" },
                    teacher = obj.optString("teacherName", ""),
                    topic = obj.optString("title").takeIf { it.isNotBlank() },
                    grades = grades.filter { g ->
                        if (!g.lessonId.isNullOrBlank()) {
                            g.lessonId == lessonId
                        } else {
                            g.date == date && g.subject == subject
                        }
                    },
                ),
            )
        }

        val gradedSubjects = grades.map { it.subject.trim().lowercase() }.toSet()
        val ruLocale = Locale("ru")
        return byDate.keys.sorted().map { iso ->
            val d = LocalDate.parse(iso)
            val rawLessons = byDate[iso]?.sortedBy { it.number }.orEmpty()
            val lessons = if (gradedSubjects.isEmpty()) {
                rawLessons
            } else {
                rawLessons.groupBy { it.number }.values.flatMap { slotLessons ->
                    if (slotLessons.size > 1 && slotLessons.any { it.subject.trim().lowercase() in gradedSubjects }) {
                        slotLessons.filter { it.subject.trim().lowercase() in gradedSubjects }
                    } else {
                        slotLessons
                    }
                }.sortedBy { it.number }
            }
            val dayName = d.dayOfWeek.getDisplayName(TextStyle.FULL, ruLocale)
                .replaceFirstChar { it.uppercase() }
            val shortName = d.dayOfWeek.getDisplayName(TextStyle.SHORT, ruLocale)
                .replaceFirstChar { it.uppercase() }
            DaySchedule(date = iso, dayOfWeek = dayName, shortDay = shortName, lessons = lessons)
        }
    }

    private fun httpGetWithFinalUrl(url: String, cookies: String, bearerToken: String?): Pair<String, String> {
        var currentUrl = url
        repeat(6) {
            val conn = (URL(currentUrl).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                instanceFollowRedirects = false
                setRequestProperty("User-Agent", USER_AGENT)
                setRequestProperty("Accept", "application/json, text/html, */*")
                if (cookies.isNotBlank()) setRequestProperty("Cookie", cookies)
                if (!bearerToken.isNullOrBlank()) {
                    setRequestProperty("Access-Token", bearerToken)
                    setRequestProperty("Authorization", "Bearer $bearerToken")
                }
                connectTimeout = 15_000
                readTimeout = 20_000
            }
            val code = conn.responseCode
            if (code in 300..399) {
                val loc = conn.getHeaderField("Location").orEmpty()
                conn.disconnect()
                if (loc.isBlank()) throw IllegalStateException("HTTP $code")
                currentUrl = URL(URL(currentUrl), loc).toString()
                return@repeat
            }
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val body = stream?.bufferedReader()?.use { it.readText() }.orEmpty()
            conn.disconnect()
            if (code !in 200..299) {
                throw IllegalStateException("HTTP $code")
            }
            return currentUrl to body
        }
        throw IllegalStateException("Too many redirects")
    }

    private fun httpGet(url: String, cookies: String, bearerToken: String?): String =
        httpGetWithFinalUrl(url, cookies, bearerToken).second
}
