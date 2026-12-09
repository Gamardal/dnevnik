package ru.dnevnikplus.app.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import ru.dnevnikplus.app.model.Attachment
import ru.dnevnikplus.app.model.DaySchedule
import ru.dnevnikplus.app.model.Grade
import ru.dnevnikplus.app.model.HomeworkItem
import ru.dnevnikplus.app.model.Lesson

object DiaryCache {
    private const val PREFS = "dnevnik_cache_prefs"
    private const val KEY = "snapshot_json"
    private const val HW_PREFS = "dnevnik_homework_prefs"
    private const val HW_DONE_KEY = "completed_ids"

    fun getCompletedHomeworkIds(context: Context): Set<String> =
        context.getSharedPreferences(HW_PREFS, Context.MODE_PRIVATE)
            .getStringSet(HW_DONE_KEY, emptySet())
            ?.toSet()
            ?: emptySet()

    fun setHomeworkCompleted(context: Context, hwId: String, completed: Boolean) {
        val prefs = context.getSharedPreferences(HW_PREFS, Context.MODE_PRIVATE)
        val updated = (prefs.getStringSet(HW_DONE_KEY, emptySet()) ?: emptySet()).toMutableSet()
        if (completed) updated.add(hwId) else updated.remove(hwId)
        prefs.edit().putStringSet(HW_DONE_KEY, updated).apply()
    }

    fun applyCompletedHomework(context: Context, items: List<HomeworkItem>): List<HomeworkItem> {
        val doneIds = getCompletedHomeworkIds(context)
        if (doneIds.isEmpty()) return items
        return items.map { item ->
            if (item.id in doneIds && !item.isCompleted) item.copy(isCompleted = true) else item
        }
    }

    fun clearAll(context: Context) {
        listOf(PREFS, HW_PREFS, "dnevnik_grades_prefs", "dnevnik_schedule_notifications").forEach { name ->
            context.getSharedPreferences(name, Context.MODE_PRIVATE).edit().clear().apply()
        }
    }

    fun save(context: Context, snapshot: DiarySnapshot) {
        runCatching {
            val root = JSONObject().apply {
                put("allSubjects", JSONArray(snapshot.allSubjects))
                put("grades", JSONArray().apply {
                    snapshot.grades.forEach { put(gradeToJson(it)) }
                })
                put("homework", JSONArray().apply {
                    snapshot.homework.forEach { put(hwToJson(it)) }
                })
                put("schedule", JSONArray().apply {
                    snapshot.schedule.forEach { day ->
                        put(JSONObject().apply {
                            put("date", day.date)
                            put("dayOfWeek", day.dayOfWeek)
                            put("shortDay", day.shortDay)
                            put("lessons", JSONArray().apply {
                                day.lessons.forEach { put(lessonToJson(it)) }
                            })
                        })
                    }
                })
            }
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit()
                .putString(KEY, root.toString())
                .apply()
        }
    }

    fun load(context: Context): DiarySnapshot? {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY, null) ?: return null
        return runCatching {
            val root = JSONObject(raw)
            val allSubjects = mutableListOf<String>()
            root.optJSONArray("allSubjects")?.let { arr ->
                for (i in 0 until arr.length()) allSubjects.add(arr.optString(i))
            }
            val grades = mutableListOf<Grade>()
            root.optJSONArray("grades")?.let { arr ->
                for (i in 0 until arr.length()) {
                    arr.optJSONObject(i)?.let { grades.add(gradeFromJson(it)) }
                }
            }
            val homework = mutableListOf<HomeworkItem>()
            root.optJSONArray("homework")?.let { arr ->
                for (i in 0 until arr.length()) {
                    arr.optJSONObject(i)?.let { homework.add(hwFromJson(it)) }
                }
            }
            val schedule = mutableListOf<DaySchedule>()
            root.optJSONArray("schedule")?.let { arr ->
                for (i in 0 until arr.length()) {
                    val d = arr.optJSONObject(i) ?: continue
                    val lessons = mutableListOf<Lesson>()
                    d.optJSONArray("lessons")?.let { lArr ->
                        for (j in 0 until lArr.length()) {
                            lArr.optJSONObject(j)?.let { lessons.add(lessonFromJson(it)) }
                        }
                    }
                    schedule.add(
                        DaySchedule(
                            date = d.optString("date"),
                            dayOfWeek = d.optString("dayOfWeek"),
                            shortDay = d.optString("shortDay"),
                            lessons = lessons,
                        ),
                    )
                }
            }
            DiarySnapshot(schedule = schedule, grades = grades, homework = homework, allSubjects = allSubjects)
        }.getOrNull()
    }

    private fun gradeToJson(g: Grade) = JSONObject().apply {
        put("id", g.id)
        put("subject", g.subject)
        put("value", g.value)
        put("date", g.date)
        put("reason", g.reason)
        put("weight", g.weight)
        put("weightLabel", g.weightLabel)
        put("teacher", g.teacher ?: "")
        put("comment", g.comment ?: "")
        put("lessonId", g.lessonId ?: "")
    }

    private fun gradeFromJson(o: JSONObject) = Grade(
        id = o.optString("id"),
        subject = o.optString("subject"),
        value = o.optInt("value"),
        date = o.optString("date"),
        reason = o.optString("reason"),
        weight = o.optInt("weight", 1),
        weightLabel = o.optString("weightLabel", "Обычная"),
        teacher = o.optString("teacher").takeIf { it.isNotBlank() },
        comment = o.optString("comment").takeIf { it.isNotBlank() },
        lessonId = o.optString("lessonId").takeIf { it.isNotBlank() },
    )

    private fun attToJson(a: Attachment) = JSONObject().apply {
        put("id", a.id)
        put("name", a.name)
        put("sizeLabel", a.sizeLabel)
        put("mimeType", a.mimeType)
        put("url", a.url)
    }

    private fun attFromJson(o: JSONObject) = Attachment(
        id = o.optString("id"),
        name = o.optString("name"),
        sizeLabel = o.optString("sizeLabel"),
        mimeType = o.optString("mimeType"),
        url = o.optString("url"),
    )

    private fun hwToJson(h: HomeworkItem) = JSONObject().apply {
        put("id", h.id)
        put("subject", h.subject)
        put("dateAssigned", h.dateAssigned)
        put("dueDate", h.dueDate)
        put("text", h.text)
        put("teacher", h.teacher ?: "")
        put("isCompleted", h.isCompleted)
        put("lessonId", h.lessonId ?: "")
        put("topic", h.topic ?: "")
        put("attachStatus", h.attachStatus)
        put("attachments", JSONArray().apply { h.attachments.forEach { put(attToJson(it)) } })
    }

    private fun hwFromJson(o: JSONObject): HomeworkItem {
        val atts = mutableListOf<Attachment>()
        o.optJSONArray("attachments")?.let { arr ->
            for (i in 0 until arr.length()) arr.optJSONObject(i)?.let { atts.add(attFromJson(it)) }
        }
        return HomeworkItem(
            id = o.optString("id"),
            subject = o.optString("subject"),
            dateAssigned = o.optString("dateAssigned"),
            dueDate = o.optString("dueDate"),
            text = o.optString("text"),
            teacher = o.optString("teacher").takeIf { it.isNotBlank() },
            isCompleted = o.optBoolean("isCompleted", false),
            attachments = atts,
            lessonId = o.optString("lessonId").takeIf { it.isNotBlank() },
            topic = o.optString("topic").takeIf { it.isNotBlank() },
            attachStatus = o.optString("attachStatus", "unknown").ifBlank { "unknown" },
        )
    }

    private fun lessonToJson(l: Lesson) = JSONObject().apply {
        put("id", l.id)
        put("number", l.number)
        put("startTime", l.startTime)
        put("endTime", l.endTime)
        put("subject", l.subject)
        put("room", l.room)
        put("teacher", l.teacher)
        put("topic", l.topic ?: "")
        put("homeworkSummary", l.homeworkSummary ?: "")
        put("hasAttachments", l.hasAttachments)
        put("grades", JSONArray().apply { l.grades.forEach { put(gradeToJson(it)) } })
        put("attachments", JSONArray().apply { l.attachments.forEach { put(attToJson(it)) } })
    }

    private fun lessonFromJson(o: JSONObject): Lesson {
        val grades = mutableListOf<Grade>()
        o.optJSONArray("grades")?.let { arr ->
            for (i in 0 until arr.length()) arr.optJSONObject(i)?.let { grades.add(gradeFromJson(it)) }
        }
        val atts = mutableListOf<Attachment>()
        o.optJSONArray("attachments")?.let { arr ->
            for (i in 0 until arr.length()) arr.optJSONObject(i)?.let { atts.add(attFromJson(it)) }
        }
        return Lesson(
            id = o.optString("id"),
            number = o.optInt("number"),
            startTime = o.optString("startTime"),
            endTime = o.optString("endTime"),
            subject = o.optString("subject"),
            room = o.optString("room"),
            teacher = o.optString("teacher"),
            topic = o.optString("topic").takeIf { it.isNotBlank() },
            homeworkSummary = o.optString("homeworkSummary").takeIf { it.isNotBlank() },
            hasAttachments = o.optBoolean("hasAttachments", false),
            grades = grades,
            attachments = atts,
        )
    }
}
