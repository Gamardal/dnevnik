import Foundation
import Security
import UserNotifications
import WidgetKit

@MainActor
final class DiaryStore: ObservableObject {
    @Published var session: AuthSession?
    @Published var schedule: [DaySchedule] = []
    @Published var grades: [Grade] = []
    @Published var homework: [HomeworkItem] = []
    @Published var downloadedFiles: [String: URL] = [:]
    @Published var downloadingIds: Set<String> = []
    @Published var uploadedFiles: [String: String] = [:]
    @Published var uploadingHwIds: Set<String> = []
    @Published var allSubjects: [String] = []
    @Published var isLoadingData = false
    @Published var loadError: String?
    @Published var availableUpdateVersion: String?
    @Published var availableUpdateIpaUrl: URL?
    @Published var tomorrowReminderEnabled: Bool

    private var cachedPersonId: String = ""
    private var cachedSchoolId: String = ""
    private let sessionKey = "dnevnikplus.session.v1"
    private let knownGradesKey = "dnevnikplus.knownGradeIds.v1"
    private let completedHwKey = "dnevnikplus.completedHwIds.v1"
    private let tomorrowReminderKey = "dnevnikplus.tomorrowReminderEnabled.v1"
    private let lastTomorrowNotifDateKey = "dnevnikplus.lastTomorrowNotifDate.v1"

    init() {
        self.tomorrowReminderEnabled = UserDefaults.standard.object(forKey: "dnevnikplus.tomorrowReminderEnabled.v1") as? Bool ?? true
        requestNotificationPermission()
        if let data = UserDefaults.standard.data(forKey: sessionKey),
           let saved = try? JSONDecoder().decode(AuthSession.self, from: data) {
            self.session = saved
            loadCachedSnapshot()
            loadDemoOrRegionalData()
        }
        Task { await checkForUpdates() }
    }

    private struct CachedSnapshot: Codable {
        let schedule: [DaySchedule]
        let grades: [Grade]
        let homework: [HomeworkItem]
        let allSubjects: [String]
    }

    private var cacheFileURL: URL {
        FileManager.default.urls(for: .cachesDirectory, in: .userDomainMask)[0]
            .appendingPathComponent("diary_cache_v1.json")
    }

    private func saveCachedSnapshot() {
        guard !schedule.isEmpty || !grades.isEmpty else { return }
        let snap = CachedSnapshot(schedule: schedule, grades: grades, homework: homework, allSubjects: allSubjects)
        if let data = try? JSONEncoder().encode(snap) {
            try? data.write(to: cacheFileURL, options: .atomic)
        }
    }

    private func loadCachedSnapshot() {
        guard let data = try? Data(contentsOf: cacheFileURL),
              let snap = try? JSONDecoder().decode(CachedSnapshot.self, from: data) else { return }
        if !snap.schedule.isEmpty || !snap.grades.isEmpty {
            self.schedule = snap.schedule
            self.grades = snap.grades
            self.homework = applyCompletedHomework(snap.homework)
            self.allSubjects = snap.allSubjects
            syncWidgetData()
        }
    }

    func checkForUpdates() async {
        let current = Bundle.main.infoDictionary?["CFBundleShortVersionString"] as? String ?? "1.0.0"

        if let pageUrl = URL(string: "https://github.com/Gamardal/dnevnik/releases/latest") {
            var pageReq = URLRequest(url: pageUrl)
            pageReq.httpMethod = "HEAD"
            pageReq.timeoutInterval = 10
            pageReq.setValue("DnevnikPlus-iOS", forHTTPHeaderField: "User-Agent")
            if let (_, resp) = try? await URLSession.shared.data(for: pageReq),
               let finalStr = (resp as? HTTPURLResponse)?.url?.absoluteString,
               let range = finalStr.range(of: "/releases/tag/([^/?#]+)", options: .regularExpression) {
                let tag = String(finalStr[range]).replacingOccurrences(of: "/releases/tag/", with: "")
                if !tag.isEmpty {
                    guard isNewerVersion(remote: tag, local: current) else { return }
                    if let dlUrl = URL(string: "https://github.com/Gamardal/dnevnik/releases/download/\(tag)/DnevnikPlus-iOS-unsigned.ipa") {
                        self.availableUpdateVersion = tag
                        self.availableUpdateIpaUrl = dlUrl
                    }
                    return
                }
            }
        }

        guard let url = URL(string: "https://api.github.com/repos/Gamardal/dnevnik/releases/latest") else { return }
        var req = URLRequest(url: url)
        req.timeoutInterval = 10
        req.setValue("DnevnikPlus-iOS", forHTTPHeaderField: "User-Agent")
        req.setValue("application/vnd.github+json", forHTTPHeaderField: "Accept")
        guard let (data, resp) = try? await URLSession.shared.data(for: req),
              (resp as? HTTPURLResponse)?.statusCode == 200,
              let json = try? JSONSerialization.jsonObject(with: data) as? [String: Any],
              let tag = json["tag_name"] as? String else { return }

        guard isNewerVersion(remote: tag, local: current) else { return }

        let assets = json["assets"] as? [[String: Any]] ?? []
        if let ipaAsset = assets.first(where: { ($0["name"] as? String ?? "").lowercased().hasSuffix(".ipa") }),
           let dlStr = ipaAsset["browser_download_url"] as? String,
           let dlUrl = URL(string: dlStr) {
            self.availableUpdateVersion = tag
            self.availableUpdateIpaUrl = dlUrl
        }
    }

    private func isNewerVersion(remote: String, local: String) -> Bool {
        let r = remote.trimmingCharacters(in: CharacterSet(charactersIn: "vV")).split(separator: ".").compactMap { Int($0) }
        let l = local.trimmingCharacters(in: CharacterSet(charactersIn: "vV")).split(separator: ".").compactMap { Int($0) }
        let count = max(r.count, l.count)
        for i in 0..<count {
            let rv = i < r.count ? r[i] : 0
            let lv = i < l.count ? l[i] : 0
            if rv != lv { return rv > lv }
        }
        return false
    }

    private func requestNotificationPermission() {
        UNUserNotificationCenter.current().requestAuthorization(options: [.alert, .sound, .badge]) { _, _ in }
    }

    func login(session newSession: AuthSession) {
        self.session = newSession
        if let encoded = try? JSONEncoder().encode(newSession) {
            UserDefaults.standard.set(encoded, forKey: sessionKey)
        }
        loadDemoOrRegionalData()
    }

    func loginDemo(region: RegionConfig) {
        let demo = AuthSession(
            systemId: .demo,
            regionName: "\(region.shortName) (Демо)",
            serverUrl: nil,
            accessToken: nil,
            cookies: nil,
            studentName: "Алексей Смирнов",
            schoolName: "Гимназия №1",
            className: "9 «А» класс",
            isDemo: true
        )
        login(session: demo)
    }

    func logout() {
        UserDefaults.standard.removeObject(forKey: sessionKey)
        UserDefaults.standard.removeObject(forKey: knownGradesKey)
        UserDefaults.standard.removeObject(forKey: completedHwKey)
        UserDefaults.standard.removeObject(forKey: lastTomorrowNotifDateKey)
        try? FileManager.default.removeItem(at: cacheFileURL)
        UNUserNotificationCenter.current().removeAllPendingNotificationRequests()

        let suiteName = "group.ru.dnevnikplus.app"
        if let containerURL = FileManager.default.containerURL(forSecurityApplicationGroupIdentifier: suiteName) {
            try? FileManager.default.removeItem(at: containerURL.appendingPathComponent("widget_snapshot.json"))
        }
        let defaults = UserDefaults(suiteName: suiteName)
        ["widget.payload.json", "widget.dayTitle", "widget.nextSubject", "widget.nextTime", "widget.lessonsCount", "widget.weightedAvg"].forEach {
            defaults?.removeObject(forKey: $0)
        }
        clearWidgetKeychain()
        WidgetCenter.shared.reloadAllTimelines()

        session = nil
        schedule = []
        grades = []
        homework = []
        allSubjects = []
        loadError = nil
    }

    func refresh() {
        loadDemoOrRegionalData()
    }

    func refreshForBackground() async {
        guard let activeSession = session, !activeSession.isDemo else { return }
        if let token = extractBearerToken(from: activeSession) {
            if (try? await fetchDnevnikApiV2(token: token, currentSession: activeSession)) != nil {
                return
            }
        }
        if let cookies = activeSession.cookies, !cookies.isEmpty {
            try? await fetchDnevnikViaWebCookies(cookies: cookies, currentSession: activeSession)
        }
    }

    func toggleHomeworkCompleted(id: String) {
        var newDoneState = false
        homework = homework.map { item in
            guard item.id == id else { return item }
            var copy = item
            copy.isCompleted.toggle()
            newDoneState = copy.isCompleted
            return copy
        }
        if session?.isDemo != true {
            var doneIds = Set(UserDefaults.standard.stringArray(forKey: completedHwKey) ?? [])
            if newDoneState {
                doneIds.insert(id)
            } else {
                doneIds.remove(id)
            }
            UserDefaults.standard.set(Array(doneIds), forKey: completedHwKey)
            saveCachedSnapshot()
        }
    }

    func setTomorrowReminderEnabled(_ enabled: Bool) {
        tomorrowReminderEnabled = enabled
        UserDefaults.standard.set(enabled, forKey: tomorrowReminderKey)
        if enabled {
            scheduleTomorrowReminderNotification()
        } else {
            UNUserNotificationCenter.current().removePendingNotificationRequests(withIdentifiers: ["tomorrow_schedule"])
        }
    }

    private func applyCompletedHomework(_ items: [HomeworkItem]) -> [HomeworkItem] {
        guard session?.isDemo != true else { return items }
        let doneIds = Set(UserDefaults.standard.stringArray(forKey: completedHwKey) ?? [])
        guard !doneIds.isEmpty else { return items }
        return items.map { item in
            guard doneIds.contains(item.id), !item.isCompleted else { return item }
            var copy = item
            copy.isCompleted = true
            return copy
        }
    }

    func downloadAttachment(_ attachment: Attachment) async throws -> URL {
        if let existing = downloadedFiles[attachment.id] {
            return existing
        }

        downloadingIds.insert(attachment.id)
        defer { downloadingIds.remove(attachment.id) }

        let docs = FileManager.default.urls(for: .documentDirectory, in: .userDomainMask)[0]
        let folder = docs.appendingPathComponent("DiaryDownloads", isDirectory: true)
        try FileManager.default.createDirectory(at: folder, withIntermediateDirectories: true)

        let safeName = attachment.name.replacingOccurrences(of: "/", with: "_")
        let idPrefix = attachment.id.replacingOccurrences(of: "[^a-zA-Z0-9_-]", with: "", options: .regularExpression)
        let uniqueName = idPrefix.isEmpty ? safeName : "\(String(idPrefix.prefix(24)))_\(safeName)"
        let destURL = folder.appendingPathComponent(uniqueName)

        if attachment.url.hasPrefix("demo://") {
            let content = "Файл задания: \(attachment.name)\nСкачано в приложении Дневник+ (iOS)"
            try content.write(to: destURL, atomically: true, encoding: .utf8)
        } else if let remoteURL = URL(string: attachment.url) {
            var request = URLRequest(url: remoteURL)
            if let token = session?.accessToken {
                request.setValue(token, forHTTPHeaderField: "Access-Token")
            }
            if let cookies = session?.cookies, !cookies.isEmpty {
                request.setValue(cookies, forHTTPHeaderField: "Cookie")
            }
            let (tempURL, _) = try await URLSession.shared.download(for: request)
            if FileManager.default.fileExists(atPath: destURL.path) {
                try FileManager.default.removeItem(at: destURL)
            }
            try FileManager.default.moveItem(at: tempURL, to: destURL)
        }

        downloadedFiles[attachment.id] = destURL
        return destURL
    }

    func uploadHomeworkFile(homeworkId: String, fileURL: URL) async throws {
        uploadingHwIds.insert(homeworkId)
        defer { uploadingHwIds.remove(homeworkId) }

        let didStartAccess = fileURL.startAccessingSecurityScopedResource()
        defer { if didStartAccess { fileURL.stopAccessingSecurityScopedResource() } }

        let fileData = try Data(contentsOf: fileURL)
        let fileName = fileURL.lastPathComponent

        if session?.isDemo == true || session?.systemId == .demo {
            uploadedFiles[homeworkId] = fileName
            return
        }

        guard let token = session.flatMap({ extractBearerToken(from: $0) }) else {
            throw NSError(domain: "Dnevnik", code: 401, userInfo: [NSLocalizedDescriptionKey: "Нет токена авторизации"])
        }

        let candidateUrls: [String] = if !cachedPersonId.isEmpty && !cachedSchoolId.isEmpty {
            [
                "https://api.dnevnik.ru/v2/persons/\(cachedPersonId)/school/\(cachedSchoolId)/homeworks/\(homeworkId)/files",
                "https://api.dnevnik.ru/v2/files",
            ]
        } else {
            ["https://api.dnevnik.ru/v2/files"]
        }

        var lastError: Error?
        for uploadUrlString in candidateUrls {
            let boundary = "----DnevnikPlusBoundary\(UUID().uuidString.replacingOccurrences(of: "-", with: ""))"
            var request = URLRequest(url: URL(string: uploadUrlString)!)
            request.httpMethod = "POST"
            request.timeoutInterval = 30
            request.setValue(token, forHTTPHeaderField: "Access-Token")
            request.setValue("multipart/form-data; boundary=\(boundary)", forHTTPHeaderField: "Content-Type")

            var body = Data()
            body.append("--\(boundary)\r\n".data(using: .utf8)!)
            body.append("Content-Disposition: form-data; name=\"file\"; filename=\"\(fileName)\"\r\n".data(using: .utf8)!)
            body.append("Content-Type: application/octet-stream\r\n\r\n".data(using: .utf8)!)
            body.append(fileData)
            body.append("\r\n--\(boundary)--\r\n".data(using: .utf8)!)
            request.httpBody = body

            do {
                let (data, response) = try await URLSession.shared.data(for: request)
                if let http = response as? HTTPURLResponse, (200...299).contains(http.statusCode) {
                    uploadedFiles[homeworkId] = fileName
                    return
                }
                let code = (response as? HTTPURLResponse)?.statusCode ?? 0
                let msg = String(data: data, encoding: .utf8) ?? "HTTP \(code)"
                lastError = NSError(domain: "Dnevnik", code: code, userInfo: [NSLocalizedDescriptionKey: "HTTP \(code): \(msg.prefix(120))"])
            } catch {
                lastError = error
            }
        }

        throw lastError ?? NSError(domain: "Dnevnik", code: 500, userInfo: [NSLocalizedDescriptionKey: "Не удалось отправить файл"])
    }

    private func loadDemoOrRegionalData() {
        guard let activeSession = session else { return }
        if activeSession.isDemo || activeSession.systemId == .demo {
            let data = DemoData.build()
            self.schedule = data.schedule
            self.grades = data.grades
            self.homework = data.homework
            self.allSubjects = Array(Set(data.grades.map(\.subject))).sorted()
            self.loadError = nil
            return
        }

        Task {
            isLoadingData = true
            loadError = nil
            defer { isLoadingData = false }

            let token = extractBearerToken(from: activeSession)
            let cookies = activeSession.cookies ?? ""

            if let token {
                do {
                    try await fetchDnevnikApiV2(token: token, currentSession: activeSession)
                    return
                } catch {
                    if cookies.isEmpty {
                        self.loadError = "Ошибка загрузки (\(activeSession.regionName)): \(error.localizedDescription)"
                        return
                    }
                }
            }

            if cookies.isEmpty {
                self.schedule = []
                self.grades = []
                self.homework = []
                self.loadError = "Сессия сохранена (\(activeSession.regionName)), но данные авторизации не получены. Войдите ещё раз."
                return
            }

            do {
                try await fetchDnevnikViaWebCookies(cookies: cookies, currentSession: activeSession)
            } catch {
                self.loadError = "Ошибка загрузки (\(activeSession.regionName)): \(error.localizedDescription)"
            }
        }
    }

    private func fetchDnevnikViaWebCookies(cookies: String, currentSession: AuthSession) async throws {
        let (feedFinalUrl, feedHtml) = try await webGet("https://dnevnik.ru/userfeed", cookies: cookies)
        if feedFinalUrl.localizedCaseInsensitiveContains("login.dnevnik.ru") ||
            (feedHtml.localizedCaseInsensitiveContains("login.dnevnik.ru") &&
             !feedHtml.localizedCaseInsensitiveContains("userfeed") &&
             !feedHtml.localizedCaseInsensitiveContains("contextRegionUrl")) {
            throw NSError(domain: "Dnevnik", code: 401, userInfo: [NSLocalizedDescriptionKey: "Сессия истекла — выйдите и войдите через Госуслуги заново."])
        }

        let regionPrefix = extractRegionPrefix(finalUrl: feedFinalUrl, html: feedHtml)
        let marksCandidates = Array(NSOrderedSet(array: [
            "https://dnevnik.ru\(regionPrefix)/marks",
            "https://dnevnik.ru/marks",
            "https://dnevnik.ru/v2/marks"
        ])) as? [String] ?? ["https://dnevnik.ru/marks"]

        var marksFinalUrl = ""
        var marksHtml = ""
        for candidate in marksCandidates {
            if let (finalU, html) = try? await webGet(candidate, cookies: cookies) {
                if finalU.localizedCaseInsensitiveContains("login.dnevnik.ru") {
                    throw NSError(domain: "Dnevnik", code: 401, userInfo: [NSLocalizedDescriptionKey: "Сессия истекла — выйдите и войдите через Госуслуги заново."])
                }
                if !html.isEmpty {
                    marksFinalUrl = finalU
                    marksHtml = html
                    break
                }
            }
        }

        var extraHtml = ""
        var ctx = extractWebContext(urls: [feedFinalUrl, marksFinalUrl], htmlList: [marksHtml, feedHtml])
        if ctx.personId.isEmpty || ctx.schoolId.isEmpty {
            for extraUrl in ["https://schools.dnevnik.ru/v2/schedules/", "https://schools.dnevnik.ru/v2/homework"] {
                if let (finalU, html) = try? await webGet(extraUrl, cookies: cookies),
                   !finalU.localizedCaseInsensitiveContains("login.dnevnik.ru"),
                   !html.isEmpty {
                    extraHtml += "\n" + html
                    ctx = extractWebContext(urls: [feedFinalUrl, marksFinalUrl, finalU], htmlList: [marksHtml, feedHtml, extraHtml])
                    if !ctx.personId.isEmpty && !ctx.schoolId.isEmpty { break }
                }
            }
        }

        guard !ctx.personId.isEmpty, !ctx.schoolId.isEmpty else {
            throw NSError(domain: "Dnevnik", code: 404, userInfo: [NSLocalizedDescriptionKey: "Не удалось определить профиль ученика на портале. Попробуйте войти ещё раз."])
        }

        self.cachedPersonId = ctx.personId
        self.cachedSchoolId = ctx.schoolId
        self.session = AuthSession(
            systemId: currentSession.systemId,
            regionName: currentSession.regionName,
            serverUrl: currentSession.serverUrl,
            accessToken: currentSession.accessToken,
            cookies: currentSession.cookies,
            studentName: ctx.studentName ?? currentSession.studentName,
            schoolName: ctx.schoolName ?? currentSession.schoolName,
            className: ctx.className ?? currentSession.className,
            isDemo: false
        )

        let nowSec = Int(Date().timeIntervalSince1970)
        let startSec = nowSec - 21 * 86400
        let endSec = nowSec + 21 * 86400
        let diaryUrl = "https://dnevnik.ru\(regionPrefix)/api/v2/marks/diary?personId=\(ctx.personId)&schoolId=\(ctx.schoolId)&startDate=\(startSec)&finishDate=\(endSec)"
        let (_, diaryRaw) = (try? await webGet(diaryUrl, cookies: cookies)) ?? ("", "")

        let resolvedGroupId = !ctx.groupId.isEmpty ? ctx.groupId : (firstRegexCapture(patterns: [
            #""groupId"\s*:\s*"?(\d+)"?"#,
            #""eduGroupId"\s*:\s*"?(\d+)"?"#
        ], in: diaryRaw) ?? "")

        var marksJsonUrl = "https://dnevnik.ru\(regionPrefix)/api/v2/marks/school/\(ctx.schoolId)/person/\(ctx.personId)?timestamp=\(nowSec * 1000)"
        if !resolvedGroupId.isEmpty {
            marksJsonUrl += "&groupId=\(resolvedGroupId)"
        }
        let (_, marksJsonRaw) = (try? await webGet(marksJsonUrl, cookies: cookies)) ?? ("", "")

        let schoolMarksParsed = parseWebMarksSchoolJson(marksJsonRaw)
        let diaryParsed = parseWebDiaryJson(diaryRaw, grades: schoolMarksParsed.grades, workTypesMap: schoolMarksParsed.workTypes)
        let finalGrades = schoolMarksParsed.grades.isEmpty ? diaryParsed.fallbackGrades : schoolMarksParsed.grades

        let fmt = DateFormatter()
        fmt.dateFormat = "yyyy-MM-dd"
        let cutoff = fmt.string(from: Calendar.current.date(byAdding: .day, value: -14, to: Date()) ?? Date())
        let recentLessonIds = diaryParsed.schedule
            .filter { $0.date >= cutoff }
            .flatMap { $0.lessons }
            .map(\.id)
        let targetLessonIds = Array(Set(diaryParsed.homework.compactMap(\.lessonId) + recentLessonIds))
        let lessonFilesMap = targetLessonIds.isEmpty
            ? [:]
            : await fetchLessonAttachments(schoolId: ctx.schoolId, lessonIds: targetLessonIds, cookies: cookies)

        let existingHwLessonIds = Set(diaryParsed.homework.compactMap(\.lessonId))
        var extraHomeworkFromLessons: [HomeworkItem] = []
        for day in diaryParsed.schedule {
            for l in day.lessons {
                if let files = lessonFilesMap[l.id], !files.isEmpty, !existingHwLessonIds.contains(l.id) {
                    extraHomeworkFromLessons.append(
                        HomeworkItem(
                            id: "lesson-hw-\(l.id)",
                            subject: l.subject,
                            dateAssigned: day.date,
                            dueDate: day.date,
                            text: (l.homeworkSummary?.isEmpty == false ? l.homeworkSummary : nil) ?? l.topic ?? "Материалы урока",
                            teacher: l.teacher.isEmpty ? nil : l.teacher,
                            isCompleted: false,
                            attachments: files,
                            lessonId: l.id,
                            topic: l.topic,
                            attachStatus: diaryParsed.attachStatusByLessonId[l.id] ?? "unknown"
                        )
                    )
                }
            }
        }

        let parsedHomework = (diaryParsed.homework.map { item -> HomeworkItem in
            let extra = item.lessonId.flatMap { lessonFilesMap[$0] } ?? []
            let status = item.lessonId.flatMap { diaryParsed.attachStatusByLessonId[$0] } ?? item.attachStatus
            let existingUrls = Set(item.attachments.map(\.url))
            let merged = extra.isEmpty ? item.attachments : (item.attachments + extra.filter { !existingUrls.contains($0.url) })
            return HomeworkItem(
                id: item.id,
                subject: item.subject,
                dateAssigned: item.dateAssigned,
                dueDate: item.dueDate,
                text: item.text,
                teacher: item.teacher,
                isCompleted: item.isCompleted,
                attachments: merged,
                lessonId: item.lessonId,
                topic: item.topic,
                attachStatus: status
            )
        } + extraHomeworkFromLessons).sorted { $0.dueDate > $1.dueDate }

        let hwByLessonId = Dictionary(
            parsedHomework.compactMap { hw in hw.lessonId.map { ($0, hw) } },
            uniquingKeysWith: { first, _ in first }
        )
        let parsedSchedule = diaryParsed.schedule.map { day in
            DaySchedule(
                date: day.date,
                dayOfWeek: day.dayOfWeek,
                shortDay: day.shortDay,
                lessons: day.lessons.map { l in
                    let hwMatch = hwByLessonId[l.id]
                    let extra = (lessonFilesMap[l.id] ?? []) + (hwMatch?.attachments ?? [])
                    let resolvedHw = (l.homeworkSummary?.isEmpty == false ? l.homeworkSummary : nil)
                        ?? (hwMatch?.text.isEmpty == false ? hwMatch?.text : nil)
                    let existingUrls = Set(l.attachments.map(\.url))
                    var seenUrls = existingUrls
                    var merged = l.attachments
                    for att in extra where !seenUrls.contains(att.url) {
                        seenUrls.insert(att.url)
                        merged.append(att)
                    }
                    let lessonGrades = l.grades.isEmpty
                        ? finalGrades.filter { g in
                            if let gLid = g.lessonId, !gLid.isEmpty { return gLid == l.id }
                            return g.date == day.date && g.subject == l.subject
                        }
                        : l.grades
                    return Lesson(
                        id: l.id,
                        number: l.number,
                        startTime: l.startTime,
                        endTime: l.endTime,
                        subject: l.subject,
                        room: l.room,
                        teacher: l.teacher,
                        topic: l.topic,
                        homeworkSummary: resolvedHw,
                        hasAttachments: l.hasAttachments || !merged.isEmpty,
                        attachments: merged,
                        grades: lessonGrades
                    )
                }
            )
        }

        let personalSubjects = Array(Set(
            parsedSchedule.flatMap { $0.lessons.map { $0.subject.trimmingCharacters(in: .whitespacesAndNewlines) } }
                .filter { !$0.isEmpty }
        )).sorted()
        self.allSubjects = personalSubjects.isEmpty ? schoolMarksParsed.subjects : personalSubjects
        self.grades = finalGrades
        self.homework = applyCompletedHomework(parsedHomework)
        self.schedule = parsedSchedule
        saveCachedSnapshot()
        notifyAboutNewGrades(finalGrades)
        syncWidgetData()
    }

    private func webGet(_ urlString: String, cookies: String) async throws -> (String, String) {
        guard let url = URL(string: urlString) else {
            throw NSError(domain: "Dnevnik", code: 400, userInfo: [NSLocalizedDescriptionKey: "Неверный URL"])
        }
        var req = URLRequest(url: url)
        req.timeoutInterval = 15
        req.setValue(cookies, forHTTPHeaderField: "Cookie")
        req.setValue("Mozilla/5.0 (iPhone; CPU iPhone OS 17_0 like Mac OS X) AppleWebKit/605.1.15 (KHTML, like Gecko) Mobile/15E148", forHTTPHeaderField: "User-Agent")
        req.setValue("application/json, text/html, */*", forHTTPHeaderField: "Accept")
        let (data, response) = try await URLSession.shared.data(for: req)
        if let http = response as? HTTPURLResponse, !(200...299).contains(http.statusCode) {
            throw NSError(domain: "Dnevnik", code: http.statusCode, userInfo: [NSLocalizedDescriptionKey: "HTTP \(http.statusCode)"])
        }
        let finalUrl = response.url?.absoluteString ?? urlString
        let body = String(data: data, encoding: .utf8) ?? ""
        return (finalUrl, body)
    }

    private func extractRegionPrefix(finalUrl: String, html: String) -> String {
        if let region = firstRegexCapture(patterns: [#"/r/([^/?#"'\s]+)"#], in: finalUrl) {
            return "/r/\(region)"
        }
        if let ctxUrl = firstRegexCapture(patterns: [#""contextRegionUrl"\s*:\s*"([^"]+)""#], in: html),
           let region = firstRegexCapture(patterns: [#"/r/([^/?#"'\s]+)"#], in: ctxUrl) {
            return "/r/\(region)"
        }
        if let region = firstRegexCapture(patterns: [#"/r/([^/?#"'\s]+)/marks"#], in: html) {
            return "/r/\(region)"
        }
        return ""
    }

    private func firstRegexCapture(patterns: [String], in text: String) -> String? {
        guard !text.isEmpty else { return nil }
        let nsText = text as NSString
        let fullRange = NSRange(location: 0, length: nsText.length)
        for pattern in patterns {
            guard let regex = try? NSRegularExpression(pattern: pattern, options: [.dotMatchesLineSeparators]) else { continue }
            if let match = regex.firstMatch(in: text, range: fullRange), match.numberOfRanges > 1 {
                let r = match.range(at: 1)
                if r.location != NSNotFound {
                    let val = nsText.substring(with: r).trimmingCharacters(in: .whitespacesAndNewlines)
                    if !val.isEmpty { return val }
                }
            }
        }
        return nil
    }

    private func extractWebContext(urls: [String], htmlList: [String]) -> (personId: String, schoolId: String, groupId: String, studentName: String?, schoolName: String?, className: String?) {
        let combinedUrls = urls.joined(separator: " ")
        let combinedHtml = htmlList.joined(separator: "\n")
        let combinedAll = combinedUrls + "\n" + combinedHtml

        let personId = firstRegexCapture(patterns: [
            #""personId(?:_str)?"\s*:\s*"?(\d+)"?"#,
            #"[?&]person(?:Id)?=(\d+)"#,
            #""person"\s*:\s*\{[^}]*"id(?:_str)?"\s*:\s*"?(\d+)"?"#
        ], in: combinedAll) ?? ""

        let schoolId = firstRegexCapture(patterns: [
            #""schoolId(?:_str)?"\s*:\s*"?(\d+)"?"#,
            #""contextSchoolId"\s*:\s*"?(\d+)"?"#,
            #"[?&]school(?:Id)?=(\d+)"#,
            #""school"\s*:\s*\{[^}]*"id(?:_str)?"\s*:\s*"?(\d+)"?"#
        ], in: combinedAll) ?? ""

        let groupId = firstRegexCapture(patterns: [
            #""(?:eduGroup|group)Id(?:_str)?"\s*:\s*"?(\d+)"?"#,
            #"[?&](?:eduGroup|group)(?:Id)?=(\d+)"#,
            #""(?:eduGroup|group)"\s*:\s*\{[^}]*"id(?:_str)?"\s*:\s*"?(\d+)"?"#
        ], in: combinedAll) ?? ""

        let studentName = firstRegexCapture(patterns: [
            #"class="user-name[^"]*"[^>]*>([^<]+)<"#,
            #""shortName"\s*:\s*"([^"]+)""#,
            #""fullName"\s*:\s*"([^"]+)""#
        ], in: combinedHtml)

        let schoolName = firstRegexCapture(patterns: [
            #""schoolName"\s*:\s*"([^"]+)""#,
            #""school"\s*:\s*\{[^}]*"name"\s*:\s*"([^"]+)""#
        ], in: combinedHtml)

        let className = firstRegexCapture(patterns: [
            #""groupName"\s*:\s*"([^"]+)""#,
            #""(?:eduGroup|group)"\s*:\s*\{[^}]*"name"\s*:\s*"([^"]+)""#
        ], in: combinedHtml)

        return (personId, schoolId, groupId, studentName, schoolName, className)
    }

    private func parseWebMarksSchoolJson(_ raw: String) -> (workTypes: [String: (String, Int)], grades: [Grade], subjects: [String]) {
        guard let data = raw.data(using: .utf8),
              let root = try? JSONSerialization.jsonObject(with: data) as? [String: Any] else {
            return ([:], [], [])
        }
        var workTypesMap: [String: (String, Int)] = [:]
        for wt in (root["workTypes"] as? [[String: Any]] ?? []) {
            let id = (wt["id_str"] as? String) ?? (wt["id"] as? NSNumber)?.stringValue ?? ""
            let name = (wt["name"] as? String ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
            let weight = max(1, wt["weight"] as? Int ?? 1)
            if !id.isEmpty, !name.isEmpty { workTypesMap[id] = (name, weight) }
        }

        var grades: [Grade] = []
        var subjects: [String] = []
        for (i, s) in (root["subjects"] as? [[String: Any]] ?? []).enumerated() {
            let rawSubj = (s["name"] as? String ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
            let subjName = rawSubj.isEmpty ? "Предмет" : rawSubj
            subjects.append(subjName)
            for (j, w) in (s["works"] as? [[String: Any]] ?? []).enumerated() {
                let lid = (w["lessonId_str"] as? String)
                    ?? (w["lessonId"] as? String)
                    ?? (w["lessonId"] as? NSNumber)?.stringValue
                    ?? (w["lesson_str"] as? String)
                    ?? (w["lesson"] as? String)
                    ?? (w["lesson"] as? NSNumber)?.stringValue
                    ?? ""
                let wtId = (w["workTypeId_str"] as? String)
                    ?? (w["workTypeId"] as? String)
                    ?? (w["workTypeId"] as? NSNumber)?.stringValue
                    ?? (w["workType"] as? String)
                    ?? ""
                let wtName = (w["workTypeName"] as? String ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
                let wWeight = w["weight"] as? Int ?? 0
                if !wtId.isEmpty, !wtName.isEmpty, wWeight > 0, workTypesMap[wtId] == nil {
                    workTypesMap[wtId] = (wtName, wWeight)
                }
                let wText = ((w["text"] as? String) ?? (w["title"] as? String) ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
                let wDate = String(((w["date"] as? String) ?? (w["targetDate"] as? String) ?? (w["sentDate"] as? String) ?? "").prefix(10))
                let (resolvedName, inferredWeight) = resolveWorkTypeAndWeight(wType: nil, wText: wText, wTypeId: wtId, schoolWorkTypes: workTypesMap)
                let displayType = (!wtName.isEmpty && workTypesMap[wtId] == nil) ? wtName : resolvedName
                let reason = wText.isEmpty ? displayType : "\(displayType): \(wText)"

                var marksList = w["marks"] as? [[String: Any]] ?? []
                if marksList.isEmpty, let single = w["mark"] as? [String: Any] {
                    marksList = [single]
                }
                for (k, m) in marksList.enumerated() {
                    let textVal = m["textValue"] as? String
                    let val = Int(textVal ?? "") ?? (m["value"] as? Int ?? 0)
                    guard (1...5).contains(val) else { continue }
                    let mWeight = m["weight"] as? Int ?? 0
                    let weight = mWeight > 0 ? mWeight : (wWeight > 0 ? wWeight : inferredWeight)
                    let weightLabel: String = switch weight {
                    case 5: "Итоговая / КР"
                    case 4: "Контрольная / Тема"
                    case 3: "Практическая"
                    case 2: "Опрос / Самост."
                    default: "Работа на уроке"
                    }
                    let mDate = String((m["date"] as? String ?? "").prefix(10))
                    let date = mDate.isEmpty ? wDate : mDate
                    let comment = (m["comment"] as? String).flatMap { $0.isEmpty ? nil : $0 }
                    let mid = (m["id_str"] as? String) ?? (m["id"] as? NSNumber)?.stringValue ?? "ws-\(i)-\(j)-\(k)"
                    grades.append(
                        Grade(
                            id: mid,
                            subject: subjName,
                            value: val,
                            date: date,
                            reason: reason,
                            weight: weight,
                            weightLabel: weightLabel,
                            teacher: nil,
                            comment: comment,
                            lessonId: lid.isEmpty ? nil : lid
                        )
                    )
                }
            }
        }
        return (workTypesMap, grades, Array(Set(subjects)).sorted())
    }

    private func parseWebDiaryJson(
        _ raw: String,
        grades: [Grade],
        workTypesMap: [String: (String, Int)]
    ) -> (schedule: [DaySchedule], homework: [HomeworkItem], fallbackGrades: [Grade], attachStatusByLessonId: [String: String]) {
        guard let data = raw.data(using: .utf8),
              let root = try? JSONSerialization.jsonObject(with: data) as? [String: Any],
              let daysArr = root["days"] as? [[String: Any]] else {
            return ([], [], [], [:])
        }

        let isoFmt = DateFormatter()
        isoFmt.dateFormat = "yyyy-MM-dd"
        let fullFmt = DateFormatter()
        fullFmt.locale = Locale(identifier: "ru_RU")
        fullFmt.dateFormat = "EEEE, d MMM"
        let shortFmt = DateFormatter()
        shortFmt.locale = Locale(identifier: "ru_RU")
        shortFmt.dateFormat = "EE"

        var daySchedules: [DaySchedule] = []
        var homeworkList: [HomeworkItem] = []
        var fallbackGrades: [Grade] = []
        var attachMap: [String: String] = [:]

        for (i, dayObj) in daysArr.enumerated() {
            let rawLessons = dayObj["lessons"] as? [[String: Any]] ?? []
            var dayIso = normalizeIsoDate(dayObj["date"]).nilIfEmpty ?? normalizeIsoDate(dayObj["day"])
            if dayIso.isEmpty {
                dayIso = normalizeIsoDate(rawLessons.first?["date"])
            }
            guard !dayIso.isEmpty else { continue }

            var lessons: [Lesson] = []
            for (j, l) in rawLessons.enumerated() {
                if (l["isCanceled"] as? Bool) == true || ((l["status"] as? String)?.caseInsensitiveCompare("Canceled") == .orderedSame) {
                    continue
                }
                let lid = (l["id_str"] as? String) ?? (l["id"] as? String) ?? (l["id"] as? NSNumber)?.stringValue ?? "wd-\(i)-\(j)"
                let rawNum = l["number"] as? Int ?? 0
                let displayNum = rawNum > 0 ? rawNum : lessons.count + 1
                let subj = (l["subject"] as? [String: Any])?["name"] as? String
                    ?? (l["subjectName"] as? String)
                    ?? (l["subject"] as? String)
                    ?? "Урок"
                let startT = Self.clockTimes((l["startTime"] as? String) ?? (l["start"] as? String) ?? "").first
                let endT = Self.clockTimes((l["endTime"] as? String) ?? (l["finishTime"] as? String) ?? (l["finish"] as? String) ?? "").first
                let hrs = Self.clockTimes((l["hours"] as? String) ?? (l["time"] as? String) ?? "")
                let resolvedStart = startT ?? hrs.first ?? "Урок \(displayNum)"
                let resolvedEnd = endT ?? hrs.dropFirst().first ?? ""
                let rawPlace = (l["place"] as? String ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
                let room = rawPlace.isEmpty ? "—" : rawPlace
                let topic = (l["title"] as? String).flatMap { $0.isEmpty ? nil : $0 }
                let teacher = (l["teacherName"] as? String).flatMap { $0.isEmpty ? nil : $0 }
                    ?? ((l["teacher"] as? [String: Any])?["shortName"] as? String)
                    ?? ((l["teacher"] as? [String: Any])?["name"] as? String)
                    ?? ""

                var hwText: String? = nil
                if let hwObj = l["homework"] as? [String: Any] {
                    hwText = (hwObj["text"] as? String).flatMap { $0.isEmpty ? nil : $0 }
                    let reqAttach = hwObj["workIsAttachRequired"] as? Bool ?? false
                    let attachStatus = reqAttach ? "required" : "none"
                    attachMap[lid] = attachStatus
                    if hwText != nil || reqAttach {
                        let hwId = (hwObj["id_str"] as? String) ?? (hwObj["id"] as? NSNumber)?.stringValue ?? "hw-\(lid)"
                        let sent = String((hwObj["sentDate"] as? String ?? "").prefix(10))
                        let due = String((hwObj["targetDate"] as? String ?? "").prefix(10))
                        homeworkList.append(
                            HomeworkItem(
                                id: hwId,
                                subject: subj,
                                dateAssigned: sent.isEmpty ? dayIso : sent,
                                dueDate: due.isEmpty ? dayIso : due,
                                text: hwText ?? "Прикрепить файл к заданию",
                                teacher: teacher.isEmpty ? nil : teacher,
                                isCompleted: hwObj["isDone"] as? Bool ?? false,
                                attachments: [],
                                lessonId: lid,
                                topic: topic,
                                attachStatus: attachStatus
                            )
                        )
                    }
                } else if let hwStr = l["homework"] as? String, !hwStr.isEmpty {
                    hwText = hwStr
                    homeworkList.append(
                        HomeworkItem(
                            id: "hw-\(lid)",
                            subject: subj,
                            dateAssigned: dayIso,
                            dueDate: dayIso,
                            text: hwStr,
                            teacher: teacher.isEmpty ? nil : teacher,
                            isCompleted: false,
                            attachments: [],
                            lessonId: lid,
                            topic: topic
                        )
                    )
                }

                let marksArr = (l["marks"] as? [[String: Any]]) ?? (l["workMarks"] as? [[String: Any]]) ?? []
                for (k, m) in marksArr.enumerated() {
                    let textVal = m["textValue"] as? String
                    let valNum = Int(textVal ?? "") ?? (m["value"] as? Int ?? 0)
                    guard (1...5).contains(valNum) else { continue }
                    let wtId = (m["workTypeId"] as? String) ?? (m["workType"] as? String) ?? ""
                    let (typeName, inferredWeight) = resolveWorkTypeAndWeight(wType: nil, wText: "", wTypeId: wtId, schoolWorkTypes: workTypesMap)
                    let mWeight = m["weight"] as? Int ?? 0
                    let w = mWeight > 0 ? mWeight : inferredWeight
                    let weightLabel = w >= 4 ? "Контрольная / Тема" : (w == 3 ? "Практическая" : (w == 2 ? "Опрос / Самост." : "Работа на уроке"))
                    let mDate = String((m["date"] as? String ?? "").prefix(10))
                    let mid = (m["id_str"] as? String) ?? (m["id"] as? NSNumber)?.stringValue ?? "wdm-\(lid)-\(k)"
                    fallbackGrades.append(
                        Grade(
                            id: mid,
                            subject: subj,
                            value: valNum,
                            date: mDate.isEmpty ? dayIso : mDate,
                            reason: typeName,
                            weight: w,
                            weightLabel: weightLabel,
                            teacher: nil,
                            comment: (m["comment"] as? String).flatMap { $0.isEmpty ? nil : $0 },
                            lessonId: lid
                        )
                    )
                }

                let lessonGrades = grades.filter { g in
                    if let gLid = g.lessonId, !gLid.isEmpty { return gLid == lid }
                    return g.date == dayIso && g.subject == subj
                }
                lessons.append(
                    Lesson(
                        id: lid,
                        number: displayNum,
                        startTime: resolvedStart,
                        endTime: resolvedEnd,
                        subject: subj,
                        room: room,
                        teacher: teacher,
                        topic: topic,
                        homeworkSummary: hwText,
                        hasAttachments: false,
                        grades: lessonGrades
                    )
                )
            }

            if !lessons.isEmpty {
                let d = isoFmt.date(from: dayIso) ?? Date()
                daySchedules.append(
                    DaySchedule(
                        date: dayIso,
                        dayOfWeek: fullFmt.string(from: d).capitalized,
                        shortDay: shortFmt.string(from: d).capitalized,
                        lessons: lessons.sorted { $0.number < $1.number }
                    )
                )
            }
        }

        return (
            daySchedules.sorted { $0.date < $1.date },
            homeworkList.sorted { $0.dueDate > $1.dueDate },
            fallbackGrades,
            attachMap
        )
    }

    private func normalizeIsoDate(_ raw: Any?) -> String {
        if let num = raw as? NSNumber {
            let v = num.doubleValue
            if v > 1_000_000_000 {
                let sec = v > 10_000_000_000 ? v / 1000.0 : v
                let fmt = DateFormatter()
                fmt.dateFormat = "yyyy-MM-dd"
                return fmt.string(from: Date(timeIntervalSince1970: sec))
            }
        }
        guard let str = (raw as? String)?.trimmingCharacters(in: .whitespacesAndNewlines), !str.isEmpty else { return "" }
        if str.range(of: #"^\d{4}-\d{2}-\d{2}"#, options: .regularExpression) != nil {
            return String(str.prefix(10))
        }
        if str.range(of: #"^\d{9,13}$"#, options: .regularExpression) != nil, let num = Double(str) {
            let sec = str.count >= 13 ? num / 1000.0 : num
            let fmt = DateFormatter()
            fmt.dateFormat = "yyyy-MM-dd"
            return fmt.string(from: Date(timeIntervalSince1970: sec))
        }
        return ""
    }

    private func fetchViaWebDiaryApi(cookies: String, currentSession: AuthSession) async -> Bool {
        guard let feedUrl = URL(string: "https://dnevnik.ru/userfeed") else { return false }
        var feedReq = URLRequest(url: feedUrl)
        feedReq.timeoutInterval = 10
        feedReq.setValue(cookies, forHTTPHeaderField: "Cookie")
        feedReq.setValue("Mozilla/5.0 (iPhone; CPU iPhone OS 17_0 like Mac OS X)", forHTTPHeaderField: "User-Agent")
        guard let (feedData, feedResp) = try? await URLSession.shared.data(for: feedReq) else { return false }
        let finalUrl = feedResp.url?.absoluteString ?? ""
        let feedHtml = String(data: feedData, encoding: .utf8) ?? ""
        if finalUrl.localizedCaseInsensitiveContains("login.dnevnik.ru") && !feedHtml.localizedCaseInsensitiveContains("userfeed") {
            return false
        }

        var regionPrefix = ""
        if let range = finalUrl.range(of: "/r/[^/]+", options: .regularExpression) {
            regionPrefix = String(finalUrl[range])
        }

        var contextHtml = feedHtml
        func extractMatch(_ pattern: String) -> String {
            guard let regex = try? NSRegularExpression(pattern: pattern),
                  let match = regex.firstMatch(in: contextHtml, range: NSRange(contextHtml.startIndex..., in: contextHtml)),
                  match.numberOfRanges > 1,
                  let r = Range(match.range(at: 1), in: contextHtml) else { return "" }
            let val = String(contextHtml[r])
            return val == "0" ? "" : val
        }

        var personId = extractMatch(#""personId"\s*:\s*"?(\d+)"?"#)
        if personId.isEmpty { personId = extractMatch(#"personId=(\d+)"#) }
        var schoolId = extractMatch(#""schoolId"\s*:\s*"?(\d+)"?"#)
        if schoolId.isEmpty { schoolId = extractMatch(#"schoolId=(\d+)"#) }
        var groupId = extractMatch(#""groupId"\s*:\s*"?(\d+)"?"#)
        if groupId.isEmpty { groupId = extractMatch(#"groupId=(\d+)"#) }

        if (personId.isEmpty || schoolId.isEmpty), let marksPageUrl = URL(string: "https://dnevnik.ru\(regionPrefix)/marks") {
            var mReq = URLRequest(url: marksPageUrl)
            mReq.timeoutInterval = 10
            mReq.setValue(cookies, forHTTPHeaderField: "Cookie")
            mReq.setValue("Mozilla/5.0 (iPhone; CPU iPhone OS 17_0 like Mac OS X)", forHTTPHeaderField: "User-Agent")
            if let (mData, _) = try? await URLSession.shared.data(for: mReq), let mHtml = String(data: mData, encoding: .utf8) {
                contextHtml += "\n" + mHtml
                if personId.isEmpty { personId = extractMatch(#""personId"\s*:\s*"?(\d+)"?"#) }
                if personId.isEmpty { personId = extractMatch(#"personId=(\d+)"#) }
                if schoolId.isEmpty { schoolId = extractMatch(#""schoolId"\s*:\s*"?(\d+)"?"#) }
                if schoolId.isEmpty { schoolId = extractMatch(#"schoolId=(\d+)"#) }
                if groupId.isEmpty { groupId = extractMatch(#""groupId"\s*:\s*"?(\d+)"?"#) }
                if groupId.isEmpty { groupId = extractMatch(#"groupId=(\d+)"#) }
            }
        }
        guard !personId.isEmpty, !schoolId.isEmpty else { return false }

        let nowSec = Int(Date().timeIntervalSince1970)
        let startSec = nowSec - 14 * 86400
        let endSec = nowSec + 21 * 86400
        guard let diaryUrl = URL(string: "https://dnevnik.ru\(regionPrefix)/api/v2/marks/diary?personId=\(personId)&schoolId=\(schoolId)&startDate=\(startSec)&finishDate=\(endSec)") else { return false }
        var dReq = URLRequest(url: diaryUrl)
        dReq.timeoutInterval = 10
        dReq.setValue(cookies, forHTTPHeaderField: "Cookie")
        dReq.setValue("Mozilla/5.0 (iPhone; CPU iPhone OS 17_0 like Mac OS X)", forHTTPHeaderField: "User-Agent")
        dReq.setValue("application/json", forHTTPHeaderField: "Accept")
        guard let (dData, _) = try? await URLSession.shared.data(for: dReq),
              let dRoot = try? JSONSerialization.jsonObject(with: dData) as? [String: Any],
              let daysArr = dRoot["days"] as? [[String: Any]] else { return false }

        var parsedGrades: [Grade] = []
        if !groupId.isEmpty, let marksUrl = URL(string: "https://dnevnik.ru\(regionPrefix)/api/v2/marks/school/\(schoolId)/person/\(personId)?groupId=\(groupId)&timestamp=\(nowSec * 1000)") {
            var mkReq = URLRequest(url: marksUrl)
            mkReq.timeoutInterval = 10
            mkReq.setValue(cookies, forHTTPHeaderField: "Cookie")
            mkReq.setValue("Mozilla/5.0 (iPhone; CPU iPhone OS 17_0 like Mac OS X)", forHTTPHeaderField: "User-Agent")
            mkReq.setValue("application/json", forHTTPHeaderField: "Accept")
            if let (mkData, _) = try? await URLSession.shared.data(for: mkReq),
               let mkRoot = try? JSONSerialization.jsonObject(with: mkData) as? [String: Any] {
                var workTypes: [String: (String, Int)] = [:]
                for wt in (mkRoot["workTypes"] as? [[String: Any]] ?? []) {
                    let id = (wt["id_str"] as? String) ?? (wt["id"] as? NSNumber)?.stringValue ?? ""
                    let name = (wt["name"] as? String ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
                    let weight = max(1, wt["weight"] as? Int ?? 1)
                    if !id.isEmpty, !name.isEmpty { workTypes[id] = (name, weight) }
                }
                for subj in (mkRoot["subjects"] as? [[String: Any]] ?? []) {
                    let subjName = (subj["name"] as? String).flatMap { $0.isEmpty ? nil : $0 } ?? "Предмет"
                    var workById: [String: [String: Any]] = [:]
                    for w in (subj["works"] as? [[String: Any]] ?? []) {
                        let wid = (w["id_str"] as? String) ?? (w["id"] as? NSNumber)?.stringValue ?? ""
                        if !wid.isEmpty { workById[wid] = w }
                    }
                    for (j, m) in (subj["marks"] as? [[String: Any]] ?? []).enumerated() {
                        let val = Int((m["textValue"] as? String) ?? "") ?? (m["value"] as? Int ?? 0)
                        guard (1...5).contains(val) else { continue }
                        let wid = (m["work_str"] as? String) ?? (m["work"] as? NSNumber)?.stringValue ?? ""
                        let w = workById[wid]
                        let wtId = (w?["workTypeId"] as? String) ?? (w?["workType"] as? String) ?? (w?["workTypeId"] as? NSNumber)?.stringValue ?? ""
                        let wText = (w?["text"] as? String ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
                        let wtName = (w?["workTypeName"] as? String)?.trimmingCharacters(in: .whitespacesAndNewlines).nilIfEmpty ?? workTypes[wtId]?.0 ?? "Работа на уроке"
                        let weight = (w?["weight"] as? Int).flatMap { $0 > 0 ? $0 : nil } ?? workTypes[wtId]?.1 ?? 1
                        let weightLabel: String = switch weight {
                        case 5: "Итоговая / КР"
                        case 4: "Контрольная / Тема"
                        case 3: "Практическая"
                        case 2: "Опрос / Самост."
                        default: "Работа на уроке"
                        }
                        let gid = (m["id_str"] as? String) ?? (m["id"] as? NSNumber)?.stringValue ?? "wm-\(j)"
                        let lid = (m["lesson_str"] as? String) ?? (m["lesson"] as? NSNumber)?.stringValue
                        let dateStr = normalizeIsoDate(m["date"]).nilIfEmpty ?? normalizeIsoDate(w?["date"])
                        parsedGrades.append(Grade(
                            id: gid,
                            subject: subjName,
                            value: val,
                            date: dateStr,
                            reason: wText.isEmpty ? wtName : "\(wtName): \(wText)",
                            weight: weight,
                            weightLabel: weightLabel,
                            teacher: nil,
                            comment: (m["comment"] as? String).flatMap { $0.isEmpty ? nil : $0 },
                            lessonId: lid
                        ))
                    }
                }
            }
        }

        let isoFmt = DateFormatter()
        isoFmt.dateFormat = "yyyy-MM-dd"
        let fullFmt = DateFormatter()
        fullFmt.locale = Locale(identifier: "ru_RU")
        fullFmt.dateFormat = "EEEE, d MMM"
        let shortFmt = DateFormatter()
        shortFmt.locale = Locale(identifier: "ru_RU")
        shortFmt.dateFormat = "EE"

        var parsedSchedule: [DaySchedule] = []
        var parsedHw: [HomeworkItem] = []
        for (i, d) in daysArr.enumerated() {
            let iso = normalizeIsoDate(d["date"])
            guard !iso.isEmpty, let dateObj = isoFmt.date(from: iso) else { continue }
            var dayLessons: [Lesson] = []
            for (j, l) in (d["lessons"] as? [[String: Any]] ?? []).enumerated() {
                let lid = (l["id_str"] as? String) ?? (l["id"] as? String) ?? (l["id"] as? NSNumber)?.stringValue ?? "wd-\(i)-\(j)"
                let subject = ((l["subject"] as? [String: Any])?["name"] as? String)?.nilIfEmpty
                    ?? (l["subjectName"] as? String)?.nilIfEmpty
                    ?? "Урок"
                let rawNum = l["number"] as? Int ?? 0
                let num = rawNum > 0 ? rawNum : j + 1
                let startT = Self.clockTimes((l["startTime"] as? String) ?? (l["start"] as? String) ?? "").first
                let endT = Self.clockTimes((l["endTime"] as? String) ?? (l["finishTime"] as? String) ?? (l["finish"] as? String) ?? "").first
                let hrs = Self.clockTimes((l["hours"] as? String) ?? (l["time"] as? String) ?? "")
                let startTime = startT ?? hrs.first ?? "Урок \(num)"
                let endTime = endT ?? hrs.dropFirst().first ?? ""
                let room = (l["place"] as? String)?.trimmingCharacters(in: .whitespacesAndNewlines).nilIfEmpty ?? "—"
                let topic = ((l["theme"] as? String) ?? (l["title"] as? String))?.trimmingCharacters(in: .whitespacesAndNewlines).nilIfEmpty
                let hwObj = l["homework"] as? [String: Any]
                let hwText = (hwObj?["text"] as? String)?.trimmingCharacters(in: .whitespacesAndNewlines).nilIfEmpty
                let attachStatus = hwObj != nil ? ((hwObj?["workIsAttachRequired"] as? Bool ?? false) ? "required" : "none") : "unknown"
                if let hwText {
                    parsedHw.append(HomeworkItem(
                        id: "wd-hw-\(lid)",
                        subject: subject,
                        dateAssigned: iso,
                        dueDate: iso,
                        text: hwText,
                        teacher: nil,
                        isCompleted: hwObj?["isDone"] as? Bool ?? false,
                        attachments: [],
                        lessonId: lid,
                        topic: topic,
                        attachStatus: attachStatus
                    ))
                }
                dayLessons.append(Lesson(
                    id: lid,
                    number: num,
                    startTime: startTime,
                    endTime: endTime,
                    subject: subject,
                    room: room,
                    teacher: (l["teacherName"] as? String) ?? "",
                    topic: topic,
                    homeworkSummary: hwText,
                    hasAttachments: false,
                    attachments: [],
                    grades: parsedGrades.filter { $0.lessonId == lid }
                ))
            }
            parsedSchedule.append(DaySchedule(
                date: iso,
                dayOfWeek: fullFmt.string(from: dateObj).capitalized,
                shortDay: shortFmt.string(from: dateObj).capitalized,
                lessons: dayLessons.sorted { $0.number < $1.number }
            ))
        }
        guard !parsedSchedule.isEmpty || !parsedGrades.isEmpty else { return false }

        self.cachedPersonId = personId
        self.cachedSchoolId = schoolId
        self.allSubjects = Array(Set(parsedSchedule.flatMap { $0.lessons.map { $0.subject.trimmingCharacters(in: .whitespacesAndNewlines) } }.filter { !$0.isEmpty })).sorted()
        self.grades = parsedGrades
        self.homework = applyCompletedHomework(parsedHw.sorted { $0.dueDate < $1.dueDate })
        self.schedule = parsedSchedule.sorted { $0.date < $1.date }
        saveCachedSnapshot()
        notifyAboutNewGrades(parsedGrades)
        syncWidgetData()
        return true
    }

    private func fetchDnevnikApiV2(token: String, currentSession: AuthSession) async throws {
        let meData = try await apiGet("https://api.dnevnik.ru/v2/users/me", token: token)
        guard let meJson = try JSONSerialization.jsonObject(with: meData) as? [String: Any] else {
            throw NSError(domain: "Dnevnik", code: 1, userInfo: [NSLocalizedDescriptionKey: "Неверный ответ users/me"])
        }

        let personId = (meJson["personId_str"] as? String)
            ?? (meJson["personId"] as? NSNumber)?.stringValue
            ?? ""
        guard !personId.isEmpty else {
            throw NSError(domain: "Dnevnik", code: 1, userInfo: [NSLocalizedDescriptionKey: "Не найден personId"])
        }

        let fullName = (meJson["shortName"] as? String).flatMap { $0.isEmpty ? nil : $0 }
            ?? (meJson["login"] as? String)
            ?? currentSession.studentName

        let membershipsData = try await apiGet("https://api.dnevnik.ru/v2/persons/\(personId)/school-memberships", token: token)
        let memberships = (try? JSONSerialization.jsonObject(with: membershipsData) as? [[String: Any]]) ?? []
        guard let firstMembership = memberships.first else {
            self.loadError = "Профиль найден (\(fullName)), но не найдена привязка к школе."
            return
        }

        let schoolObj = firstMembership["school"] as? [String: Any]
        let schoolId = (schoolObj?["id_str"] as? String)
            ?? (schoolObj?["id"] as? NSNumber)?.stringValue
            ?? ""
        let schoolName = schoolObj?["name"] as? String ?? currentSession.schoolName

        let eduMemberships = firstMembership["eduGroupMemberships"] as? [[String: Any]] ?? []
        var myGroupIds: Set<String> = []
        var mainEduGroup: [String: Any]?
        for m in eduMemberships {
            guard let g = m["eduGroup"] as? [String: Any] else { continue }
            let gid = (g["id_str"] as? String) ?? (g["id"] as? NSNumber)?.stringValue ?? ""
            if !gid.isEmpty { myGroupIds.insert(gid) }
            let gType = g["type"] as? String ?? ""
            if mainEduGroup == nil || gType.caseInsensitiveCompare("Group") == .orderedSame {
                mainEduGroup = g
            }
        }
        let eduGroup = mainEduGroup ?? (firstMembership["group"] as? [String: Any])
        let groupId = (eduGroup?["id_str"] as? String)
            ?? (eduGroup?["id"] as? NSNumber)?.stringValue
            ?? ""
        if !groupId.isEmpty { myGroupIds.insert(groupId) }
        let className = eduGroup?["name"] as? String ?? currentSession.className
        if let pGroupsData = try? await apiGet("https://api.dnevnik.ru/v2/persons/\(personId)/edu-groups", token: token),
           let pGroupsArr = try? JSONSerialization.jsonObject(with: pGroupsData) as? [[String: Any]] {
            for g in pGroupsArr {
                let gid = (g["id_str"] as? String) ?? (g["id"] as? NSNumber)?.stringValue ?? ""
                if !gid.isEmpty { myGroupIds.insert(gid) }
            }
        }

        self.cachedPersonId = personId
        self.cachedSchoolId = schoolId
        let subjectsArr = eduGroup?["subjects"] as? [[String: Any]] ?? []
        let fallbackCurriculumSubjects = Array(Set(subjectsArr.compactMap { $0["name"] as? String }.filter { !$0.isEmpty })).sorted()

        self.session = AuthSession(
            systemId: currentSession.systemId,
            regionName: currentSession.regionName,
            serverUrl: currentSession.serverUrl,
            accessToken: currentSession.accessToken,
            cookies: currentSession.cookies,
            studentName: fullName,
            schoolName: schoolName,
            className: className,
            isDemo: false
        )

        guard !groupId.isEmpty else {
            self.loadError = "Не найдена учебная группа для \(fullName)."
            return
        }

        // Determine current semester bounds via reporting-periods
        let (semStart, semEnd) = await resolveSemesterBounds(groupId: groupId, token: token)

        async let lessonsReq = apiGet("https://api.dnevnik.ru/v2/edu-groups/\(groupId)/lessons/\(semStart)/\(semEnd)", token: token)
        async let marksReq = apiGet("https://api.dnevnik.ru/v2/persons/\(personId)/edu-groups/\(groupId)/marks/\(semStart)/\(semEnd)", token: token)
        async let hwReq: Data? = schoolId.isEmpty
            ? nil
            : (try? await apiGet("https://api.dnevnik.ru/v2/persons/\(personId)/school/\(schoolId)/homeworks?startDate=\(semStart)&endDate=\(semEnd)", token: token))
        async let groupTtReq: Data? = try? apiGet("https://api.dnevnik.ru/v2/edu-groups/\(groupId)/timetables", token: token)
        async let schoolTtReq: Data? = schoolId.isEmpty
            ? nil
            : (try? await apiGet("https://api.dnevnik.ru/v2/schools/\(schoolId)/timetables", token: token))

        let lessonsData = try? await lessonsReq
        let marksData = try? await marksReq
        let hwData = await hwReq
        let groupTtData = await groupTtReq
        let schoolTtData = await schoolTtReq

        let lessonsArr = (lessonsData.flatMap { try? JSONSerialization.jsonObject(with: $0) as? [[String: Any]] }) ?? []
        let marksArr = (marksData.flatMap { try? JSONSerialization.jsonObject(with: $0) as? [[String: Any]] }) ?? []
        var bellMap = parseTimetable(schoolTtData)
        for (weekday, dayMap) in parseTimetable(groupTtData) {
            for (num, bell) in dayMap {
                bellMap[weekday, default: [:]][num] = bell
            }
        }

        var lessonSubjectById: [String: String] = [:]
        var lessonTopicById: [String: String] = [:]
        var workInfoById: [String: (type: String, text: String, workTypeId: String)] = [:]
        for l in lessonsArr {
            let lid = (l["id_str"] as? String) ?? (l["id"] as? NSNumber)?.stringValue ?? ""
            let subj = (l["subject"] as? [String: Any])?["name"] as? String ?? "Предмет"
            let title = (l["title"] as? String ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
            if !lid.isEmpty {
                lessonSubjectById[lid] = subj
                if !title.isEmpty { lessonTopicById[lid] = title }
            }
            let works = l["works"] as? [[String: Any]] ?? []
            for w in works {
                let wid = (w["id_str"] as? String) ?? (w["id"] as? NSNumber)?.stringValue ?? ""
                let wType = w["type"] as? String ?? "DefaultNewLessonWork"
                let wText = (w["text"] as? String ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
                let wTypeId = (w["workType"] as? NSNumber)?.stringValue ?? (w["workType"] as? String ?? "")
                if !wid.isEmpty { workInfoById[wid] = (wType, wText, wTypeId) }
            }
        }

        let rawHomework = parseHomeworks(hwData, lessonTopicById: lessonTopicById)
        let fmt = DateFormatter()
        fmt.dateFormat = "yyyy-MM-dd"
        let cutoff = fmt.string(from: Calendar.current.date(byAdding: .day, value: -14, to: Date()) ?? Date())
        let recentLessonIds: [String] = lessonsArr.compactMap { obj in
            let date = String((obj["date"] as? String ?? "").prefix(10))
            guard !date.isEmpty, date >= cutoff else { return nil }
            return (obj["id_str"] as? String) ?? (obj["id"] as? NSNumber)?.stringValue
        }
        let lessonIds = Array(Set(rawHomework.compactMap { $0.lessonId } + recentLessonIds))
        let cookies = currentSession.cookies ?? ""

        let lessonFilesMap: [String: [Attachment]]
        let webMeta: (rooms: [String: String], attach: [String: String], workTypes: [String: (String, Int)], personalLessonIds: Set<String>, times: [String: BellTime])
        if !cookies.isEmpty && !schoolId.isEmpty {
            async let filesTask = lessonIds.isEmpty ? [:] : fetchLessonAttachments(schoolId: schoolId, lessonIds: lessonIds, cookies: cookies)
            async let metaTask = fetchWebDiaryMetadata(personId: personId, schoolId: schoolId, groupId: groupId, cookies: cookies)
            lessonFilesMap = await filesTask
            webMeta = await metaTask
        } else {
            lessonFilesMap = [:]
            webMeta = ([:], [:], [:], [], [:])
        }
        let parsedGrades = parseMarks(marksArr, lessonSubjectById: lessonSubjectById, workInfoById: workInfoById, schoolWorkTypes: webMeta.workTypes)
        let rawBaseSchedule = parseLessons(lessonsArr, grades: parsedGrades, bellMap: bellMap, myGroupIds: myGroupIds)
        let diaryFilterStart = fmt.string(from: Calendar.current.date(byAdding: .day, value: -13, to: Date()) ?? Date())
        let diaryFilterEnd = fmt.string(from: Calendar.current.date(byAdding: .day, value: 20, to: Date()) ?? Date())
        let baseSchedule: [DaySchedule]
        if !webMeta.personalLessonIds.isEmpty {
            baseSchedule = rawBaseSchedule.map { day in
                if day.date >= diaryFilterStart && day.date <= diaryFilterEnd {
                    return DaySchedule(
                        date: day.date,
                        dayOfWeek: day.dayOfWeek,
                        shortDay: day.shortDay,
                        lessons: day.lessons.filter { webMeta.personalLessonIds.contains($0.id) }
                    )
                }
                return day
            }
        } else {
            baseSchedule = rawBaseSchedule
        }
        let roomByLessonId = webMeta.rooms
        let attachByLessonId = webMeta.attach

        let existingHwLessonIds = Set(rawHomework.compactMap { $0.lessonId })
        var extraHomeworkFromLessons: [HomeworkItem] = []
        for day in baseSchedule {
            for l in day.lessons {
                if let files = lessonFilesMap[l.id], !files.isEmpty, !existingHwLessonIds.contains(l.id) {
                    extraHomeworkFromLessons.append(
                        HomeworkItem(
                            id: "lesson-hw-\(l.id)",
                            subject: l.subject,
                            dateAssigned: day.date,
                            dueDate: day.date,
                            text: (l.homeworkSummary?.isEmpty == false ? l.homeworkSummary : nil) ?? l.topic ?? "Материалы урока",
                            teacher: l.teacher.isEmpty ? nil : l.teacher,
                            isCompleted: false,
                            attachments: files,
                            lessonId: l.id,
                            topic: l.topic,
                            attachStatus: attachByLessonId[l.id] ?? "unknown"
                        )
                    )
                }
            }
        }

        let parsedHomework = (rawHomework.map { item -> HomeworkItem in
            let extra = item.lessonId.flatMap { lessonFilesMap[$0] } ?? []
            let status = item.lessonId.flatMap { attachByLessonId[$0] } ?? item.attachStatus
            let existingUrls = Set(item.attachments.map(\.url))
            let merged = extra.isEmpty ? item.attachments : (item.attachments + extra.filter { !existingUrls.contains($0.url) })
            return HomeworkItem(
                id: item.id,
                subject: item.subject,
                dateAssigned: item.dateAssigned,
                dueDate: item.dueDate,
                text: item.text,
                teacher: item.teacher,
                isCompleted: item.isCompleted,
                attachments: merged,
                lessonId: item.lessonId,
                topic: item.topic,
                attachStatus: status
            )
        } + extraHomeworkFromLessons).sorted { $0.dueDate > $1.dueDate }

        let hwByLessonId = Dictionary(
            parsedHomework.compactMap { hw in hw.lessonId.map { ($0, hw) } },
            uniquingKeysWith: { first, _ in first }
        )
        let parsedSchedule = baseSchedule.map { day in
            DaySchedule(
                date: day.date,
                dayOfWeek: day.dayOfWeek,
                shortDay: day.shortDay,
                lessons: day.lessons.map { l in
                    let hwMatch = hwByLessonId[l.id]
                    let extra = (lessonFilesMap[l.id] ?? []) + (hwMatch?.attachments ?? [])
                    let resolvedRoom = roomByLessonId[l.id].flatMap { $0.isEmpty ? nil : $0 } ?? l.room
                    let resolvedHw = (l.homeworkSummary?.isEmpty == false ? l.homeworkSummary : nil)
                        ?? (hwMatch?.text.isEmpty == false ? hwMatch?.text : nil)
                    let existingUrls = Set(l.attachments.map(\.url))
                    var seenUrls = existingUrls
                    var merged = l.attachments
                    for att in extra where !seenUrls.contains(att.url) {
                        seenUrls.insert(att.url)
                        merged.append(att)
                    }
                    return Lesson(
                        id: l.id,
                        number: l.number,
                        startTime: webMeta.times[l.id]?.start ?? l.startTime,
                        endTime: webMeta.times[l.id]?.end ?? l.endTime,
                        subject: l.subject,
                        room: resolvedRoom,
                        teacher: l.teacher,
                        topic: l.topic,
                        homeworkSummary: resolvedHw,
                        hasAttachments: l.hasAttachments || !merged.isEmpty,
                        attachments: merged,
                        grades: l.grades
                    )
                }
            )
        }

        let personalSubjects = Array(Set(
            parsedSchedule.flatMap { $0.lessons.map { $0.subject.trimmingCharacters(in: .whitespacesAndNewlines) } }
                .filter { !$0.isEmpty }
        )).sorted()
        self.allSubjects = personalSubjects.isEmpty ? fallbackCurriculumSubjects : personalSubjects
        self.grades = parsedGrades
        self.homework = applyCompletedHomework(parsedHomework)
        self.schedule = parsedSchedule
        saveCachedSnapshot()
        notifyAboutNewGrades(parsedGrades)
        syncWidgetData()
    }

    private func notifyAboutNewGrades(_ latestGrades: [Grade]) {
        guard !latestGrades.isEmpty else { return }
        let savedIds = UserDefaults.standard.stringArray(forKey: knownGradesKey)
        let allIds = latestGrades.map(\.id)

        guard let existing = savedIds else {
            // First sync: seed known grades without spamming old ones
            UserDefaults.standard.set(allIds, forKey: knownGradesKey)
            return
        }

        let existingSet = Set(existing)
        let newGrades = latestGrades.filter { !existingSet.contains($0.id) }
        if !newGrades.isEmpty {
            UserDefaults.standard.set(Array(Set(existing + allIds)), forKey: knownGradesKey)
            for grade in newGrades.prefix(5) {
                let content = UNMutableNotificationContent()
                content.title = "Новая оценка: \(grade.value) по «\(grade.subject)»"
                content.body = "\(grade.reason) • Важность ×\(grade.weight)"
                content.sound = .default
                let req = UNNotificationRequest(
                    identifier: "grade-\(grade.id)",
                    content: content,
                    trigger: UNTimeIntervalNotificationTrigger(timeInterval: 1, repeats: false)
                )
                UNUserNotificationCenter.current().add(req)
            }
        }
    }

    private func syncWidgetData() {
        let now = Date()
        let dateFmt = DateFormatter()
        dateFmt.dateFormat = "yyyy-MM-dd"
        let today = dateFmt.string(from: now)

        let timeFmt = DateFormatter()
        timeFmt.dateFormat = "HH:mm"
        let nowHHMM = timeFmt.string(from: now)

        var targetDay: DaySchedule?
        var targetLesson: Lesson?

        if let todaySchedule = schedule.first(where: { $0.date == today }), !todaySchedule.lessons.isEmpty {
            let lastEnd = todaySchedule.lessons.last?.endTime.isEmpty == false
                ? todaySchedule.lessons.last!.endTime
                : (todaySchedule.lessons.last?.startTime ?? "23:59")

            if nowHHMM < lastEnd {
                // Today's classes are still ongoing or haven't started yet
                targetDay = todaySchedule
                targetLesson = todaySchedule.lessons.first(where: {
                    let end = $0.endTime.isEmpty ? $0.startTime : $0.endTime
                    return nowHHMM < end
                }) ?? todaySchedule.lessons.first
            }
        }

        // If today has no classes or all today's classes finished -> show next school day
        if targetDay == nil {
            if let nextDay = schedule.first(where: { $0.date > today && !$0.lessons.isEmpty }) {
                targetDay = nextDay
                targetLesson = nextDay.lessons.first
            } else {
                targetDay = schedule.last
                targetLesson = targetDay?.lessons.first
            }
        }

        let isNextDay = (targetDay?.date ?? today) > today
        let dayPrefix = isNextDay ? "След. • " : ""
        let dayTitle = "\(dayPrefix)\(targetDay?.dayOfWeek ?? "Дневник+")"

        let avg = GradeUtils.calculateWeightedAverage(grades)
        let avgStr = avg > 0 ? String(format: "%.2f", avg) : "—"
        let suiteName = "group.ru.dnevnikplus.app"

        // Save full multi-day payload for Lock Screen & Home Screen timeline
        struct WidgetLessonDTO: Codable {
            let subject: String
            let startTime: String
            let endTime: String
            let room: String
        }
        struct WidgetDayDTO: Codable {
            let date: String
            let dayTitle: String
            let lessons: [WidgetLessonDTO]
        }
        struct WidgetPayloadDTO: Codable {
            let weightedAvg: String
            let days: [WidgetDayDTO]
        }

        let upcomingDays = schedule
            .filter { $0.date >= today && !$0.lessons.isEmpty }
            .prefix(14)
            .map { day in
                WidgetDayDTO(
                    date: day.date,
                    dayTitle: day.dayOfWeek,
                    lessons: day.lessons.map {
                        WidgetLessonDTO(subject: $0.subject, startTime: $0.startTime, endTime: $0.endTime, room: $0.room)
                    }
                )
            }

        let payload = WidgetPayloadDTO(weightedAvg: avgStr, days: upcomingDays)
        if let encoded = try? JSONEncoder().encode(payload) {
            if let containerURL = FileManager.default.containerURL(forSecurityApplicationGroupIdentifier: suiteName) {
                let fileURL = containerURL.appendingPathComponent("widget_snapshot.json")
                try? encoded.write(to: fileURL, options: .atomic)
            }
            UserDefaults(suiteName: suiteName)?.set(encoded, forKey: "widget.payload.json")
            saveWidgetPayloadToKeychain(encoded)
        }

        let defaults = UserDefaults(suiteName: suiteName)
        defaults?.set(dayTitle, forKey: "widget.dayTitle")
        defaults?.set(targetLesson?.subject ?? "Нет уроков", forKey: "widget.nextSubject")
        let timeText = [targetLesson?.startTime, targetLesson?.endTime]
            .compactMap { $0 }
            .filter { !$0.isEmpty }
            .joined(separator: " – ")
        defaults?.set(timeText, forKey: "widget.nextTime")
        defaults?.set(targetDay?.lessons.count ?? 0, forKey: "widget.lessonsCount")
        defaults?.set(avgStr, forKey: "widget.weightedAvg")
        WidgetCenter.shared.reloadAllTimelines()
        scheduleTomorrowReminderNotification()
    }

    private func clearWidgetKeychain() {
        for group in ["TROLLTROLL.ru.dnevnikplus.shared", "TROLLTROLL.*", nil] as [String?] {
            var query: [String: Any] = [
                kSecClass as String: kSecClassGenericPassword,
                kSecAttrService as String: "ru.dnevnikplus.widget",
                kSecAttrAccount as String: "snapshot",
            ]
            if let group {
                query[kSecAttrAccessGroup as String] = group
            }
            SecItemDelete(query as CFDictionary)
        }
    }

    private func scheduleTomorrowReminderNotification() {
        let center = UNUserNotificationCenter.current()
        center.removePendingNotificationRequests(withIdentifiers: ["tomorrow_schedule"])
        guard session?.isDemo != true, tomorrowReminderEnabled else { return }

        let now = Date()
        let cal = Calendar.current
        guard let tomorrow = cal.date(byAdding: .day, value: 1, to: now) else { return }
        let fmt = DateFormatter()
        fmt.dateFormat = "yyyy-MM-dd"
        let tomorrowStr = fmt.string(from: tomorrow)

        guard let day = schedule.first(where: { $0.date == tomorrowStr }), !day.lessons.isEmpty else { return }

        let lines = day.lessons.map { l -> String in
            let start = Self.clockTimes(l.startTime).first
            let room = (l.room.isEmpty || l.room == "—") ? nil : l.room
            return [start, l.subject, room].compactMap { $0 }.joined(separator: " · ")
        }.joined(separator: "\n")

        let content = UNMutableNotificationContent()
        content.title = "Расписание на завтра"
        content.body = lines
        content.sound = .default

        let hour = cal.component(.hour, from: now)
        if hour >= 20 {
            guard UserDefaults.standard.string(forKey: lastTomorrowNotifDateKey) != tomorrowStr else { return }
            UserDefaults.standard.set(tomorrowStr, forKey: lastTomorrowNotifDateKey)
            let req = UNNotificationRequest(
                identifier: "tomorrow_schedule",
                content: content,
                trigger: UNTimeIntervalNotificationTrigger(timeInterval: 1, repeats: false)
            )
            center.add(req)
        } else {
            var comps = cal.dateComponents([.year, .month, .day], from: now)
            comps.hour = 20
            comps.minute = 0
            let req = UNNotificationRequest(
                identifier: "tomorrow_schedule",
                content: content,
                trigger: UNCalendarNotificationTrigger(dateMatching: comps, repeats: false)
            )
            center.add(req)
        }
    }

    private func saveWidgetPayloadToKeychain(_ data: Data) {
        for group in ["TROLLTROLL.ru.dnevnikplus.shared", "TROLLTROLL.*", nil] as [String?] {
            var query: [String: Any] = [
                kSecClass as String: kSecClassGenericPassword,
                kSecAttrService as String: "ru.dnevnikplus.widget",
                kSecAttrAccount as String: "snapshot",
            ]
            if let group {
                query[kSecAttrAccessGroup as String] = group
            }
            SecItemDelete(query as CFDictionary)
            var addQuery = query
            addQuery[kSecValueData as String] = data
            addQuery[kSecAttrAccessible as String] = kSecAttrAccessibleAfterFirstUnlock
            let status = SecItemAdd(addQuery as CFDictionary, nil)
            if status == errSecSuccess {
                break
            }
        }
    }

    private func resolveSemesterBounds(groupId: String, token: String) async -> (String, String) {
        let fmt = DateFormatter()
        fmt.dateFormat = "yyyy-MM-dd"
        let todayStr = fmt.string(from: Date())

        if let data = try? await apiGet("https://api.dnevnik.ru/v2/edu-groups/\(groupId)/reporting-periods", token: token),
           let periods = try? JSONSerialization.jsonObject(with: data) as? [[String: Any]] {
            if let active = periods.first(where: { p in
                let s = String((p["start"] as? String ?? "").prefix(10))
                let f = String((p["finish"] as? String ?? "").prefix(10))
                return !s.isEmpty && !f.isEmpty && s <= todayStr && todayStr <= f
            }) ?? periods.first {
                let s = String((active["start"] as? String ?? "").prefix(10))
                let f = String((active["finish"] as? String ?? "").prefix(10))
                if !s.isEmpty && !f.isEmpty { return (s, f) }
            }
        }

        let calendar = Calendar(identifier: .gregorian)
        let start = calendar.date(byAdding: .day, value: -120, to: Date()) ?? Date()
        let end = calendar.date(byAdding: .day, value: 14, to: Date()) ?? Date()
        return (fmt.string(from: start), fmt.string(from: end))
    }

    private struct BellTime: Equatable {
        let start: String
        let end: String
    }

    private func parseTimetable(_ data: Data?) -> [String: [Int: BellTime]] {
        guard let data, let parsed = try? JSONSerialization.jsonObject(with: data) else { return [:] }
        let items: [[String: Any]]
        if let table = parsed as? [String: Any], let arr = table["Items"] as? [[String: Any]] {
            items = arr
        } else if let tables = parsed as? [[String: Any]] {
            items = tables.flatMap { $0["Items"] as? [[String: Any]] ?? [] }
        } else {
            return [:]
        }
        let allWeekdays = ["monday", "tuesday", "wednesday", "thursday", "friday", "saturday", "sunday"]
        var times: [String: [Int: BellTime]] = [:]
        for item in items {
            guard (item["Type"] as? String ?? "Lesson") == "Lesson",
                  let number = item["LessonNumber"] as? Int, number >= 0,
                  let start = Self.clockTimes(item["Start"] as? String ?? "").first else { continue }
            let end = Self.clockTimes(item["Finish"] as? String ?? "").first ?? ""
            let rawDays = (item["DaysOfWeek"] as? [String] ?? []).map { $0.lowercased() }.filter { !$0.isEmpty }
            let targetWeekdays = rawDays.isEmpty ? allWeekdays : rawDays
            for weekday in targetWeekdays {
                if times[weekday]?[number] == nil {
                    times[weekday, default: [:]][number] = BellTime(start: start, end: end)
                }
            }
        }
        return times
    }

    private func apiGet(_ urlString: String, token: String) async throws -> Data {
        var request = URLRequest(url: URL(string: urlString)!)
        request.timeoutInterval = 20
        request.setValue(token, forHTTPHeaderField: "Access-Token")
        request.setValue("application/json", forHTTPHeaderField: "Accept")
        let (data, response) = try await URLSession.shared.data(for: request)
        if let http = response as? HTTPURLResponse, !(200...299).contains(http.statusCode) {
            throw NSError(domain: "Dnevnik", code: http.statusCode, userInfo: [NSLocalizedDescriptionKey: "HTTP \(http.statusCode)"])
        }
        return data
    }

    private func parseMarks(
        _ arr: [[String: Any]],
        lessonSubjectById: [String: String],
        workInfoById: [String: (type: String, text: String, workTypeId: String)],
        schoolWorkTypes: [String: (String, Int)] = [:]
    ) -> [Grade] {
        return arr.enumerated().compactMap { idx, obj in
            let textVal = obj["textValue"] as? String
            let val = Int(textVal ?? "") ?? (obj["value"] as? Int ?? 0)
            guard (1...5).contains(val) else { return nil }

            let lid = (obj["lesson_str"] as? String) ?? (obj["lesson"] as? NSNumber)?.stringValue ?? ""
            let wid = (obj["work_str"] as? String) ?? (obj["work"] as? NSNumber)?.stringValue ?? ""
            let subject = lessonSubjectById[lid]
                ?? (obj["subject"] as? [String: Any])?["name"] as? String
                ?? "Предмет"

            let workInfo = workInfoById[wid]
            let (typeName, inferredWeight) = resolveWorkTypeAndWeight(
                wType: workInfo?.type,
                wText: workInfo?.text ?? "",
                wTypeId: workInfo?.workTypeId ?? "",
                schoolWorkTypes: schoolWorkTypes
            )
            let reason = (workInfo?.text.isEmpty == false) ? "\(typeName): \(workInfo!.text)" : typeName

            let apiWeight = obj["weight"] as? Int ?? 0
            let weight = apiWeight > 0 ? apiWeight : inferredWeight
            let weightLabel: String = switch weight {
            case 5: "Итоговая / КР"
            case 4: "Контрольная / Тема"
            case 3: "Практическая"
            case 2: "Опрос / Самост."
            default: "Работа на уроке"
            }

            let date = String((obj["date"] as? String ?? "").prefix(10))
            return Grade(
                id: (obj["id_str"] as? String) ?? "m-\(idx)",
                subject: subject,
                value: val,
                date: date,
                reason: reason,
                weight: weight,
                weightLabel: weightLabel,
                teacher: nil,
                comment: (obj["comment"] as? String).flatMap { $0.isEmpty ? nil : $0 },
                lessonId: lid.isEmpty ? nil : lid
            )
        }
    }

    private func resolveWorkTypeAndWeight(
        wType: String?,
        wText: String,
        wTypeId: String,
        schoolWorkTypes: [String: (String, Int)] = [:]
    ) -> (String, Int) {
        if let hit = schoolWorkTypes[wTypeId] { return hit }
        switch wTypeId {
        case "1244171727227549145": return ("Контрольная", 4)
        case "1244171731522516479": return ("Языковая тема", 4)
        case "1244171727227549151": return ("Практическая работа", 3)
        case "1244171727227549168": return ("Опрос", 2)
        case "1244171727227549150": return ("Работа на уроке", 1)
        case "1244171727227549149": return ("Ответ на уроке", 1)
        case "1244171731522516502", "1244171731522516504": return ("Работа на уроке", 1)
        default: break
        }
        let lower = wText.lowercased()
        if lower.contains("контрольн") || lower.contains("к/р") || lower.range(of: #"\bкр\b"#, options: .regularExpression) != nil || wType == "ControlWork" || wType == "Control" {
            return ("Контрольная работа", 4)
        }
        if lower.contains("практич") || lower.contains("п/р") || lower.range(of: #"\bпр\b"#, options: .regularExpression) != nil || wType == "PracticalWork" {
            return ("Практическая работа", 3)
        }
        if lower.contains("опрос") || lower.contains("тест") || lower.contains("самост") || lower.contains("провероч") || wType == "Test" {
            return ("Опрос / Проверочная", 2)
        }
        switch wType {
        case "Homework": return ("Домашнее задание", 1)
        case "CommonWork": return ("Практическая / Зачёт", 1)
        default: return ("Ответ на уроке", 1)
        }
    }

    private func translateWorkType(_ type: String?) -> String {
        switch type {
        case "Homework": return "Домашнее задание"
        case "ControlWork", "Control": return "Контрольная работа"
        case "Test": return "Тест / Проверочная"
        case "CommonWork": return "Практическая / Зачёт"
        case "DefaultNewLessonWork", "LessonWork", "Answer": return "Работа на уроке"
        default: return "Работа на уроке"
        }
    }

    private func weightForWorkType(_ type: String?) -> Int {
        switch type {
        case "ControlWork", "Control": return 4
        case "Test": return 3
        case "CommonWork", "Independent": return 2
        default: return 1
        }
    }

    private func parseHomeworks(_ data: Data?, lessonTopicById: [String: String] = [:]) -> [HomeworkItem] {
        guard let data,
              let root = try? JSONSerialization.jsonObject(with: data) as? [String: Any] else { return [] }

        let works = root["works"] as? [[String: Any]] ?? []
        let subjectsArr = root["subjects"] as? [[String: Any]] ?? []
        let lessonsArr = root["lessons"] as? [[String: Any]] ?? []
        let filesArr = root["files"] as? [[String: Any]] ?? []

        var subjectById: [String: String] = [:]
        for s in subjectsArr {
            let sid = (s["id_str"] as? String) ?? (s["id"] as? NSNumber)?.stringValue ?? ""
            if let name = s["name"] as? String, !sid.isEmpty { subjectById[sid] = name }
        }

        var lessonSubjectById: [String: String] = [:]
        for l in lessonsArr {
            let lid = (l["id_str"] as? String) ?? (l["id"] as? NSNumber)?.stringValue ?? ""
            let sid = (l["subjectId_str"] as? String) ?? (l["subjectId"] as? NSNumber)?.stringValue ?? ""
            if !lid.isEmpty, let sName = subjectById[sid] { lessonSubjectById[lid] = sName }
        }

        var fileById: [String: Attachment] = [:]
        for (j, f) in filesArr.enumerated() {
            let fid = (f["id_str"] as? String) ?? (f["id"] as? NSNumber)?.stringValue ?? "f-\(j)"
            let sizeBytes = (f["size"] as? Int) ?? 1024
            let sizeLabel = sizeBytes >= 1_048_576
                ? String(format: "%.1f МБ", Double(sizeBytes) / 1_048_576.0)
                : "\(max(1, sizeBytes / 1024)) КБ"
            let url = (f["downloadUrl"] as? String).flatMap { $0.isEmpty ? nil : $0 }
                ?? (f["url"] as? String) ?? ""

            let urlExt = URL(string: url)?.pathExtension.lowercased() ?? ""
            let typeExt = (f["type"] as? String ?? "").lowercased()
            let ext = !urlExt.isEmpty ? urlExt : typeExt

            let rawName = (f["name"] as? String) ?? "Файл"
            let finalName: String
            if !ext.isEmpty && !rawName.lowercased().hasSuffix(".\(ext)") {
                finalName = "\(rawName).\(ext)"
            } else {
                finalName = rawName
            }

            let mime = (f["mimeType"] as? String).flatMap { $0.isEmpty ? nil : $0 }
                ?? mimeTypeForExtension(ext)

            fileById[fid] = Attachment(
                id: fid,
                name: finalName,
                sizeLabel: sizeLabel,
                mimeType: mime,
                url: url
            )
        }

        return works.enumerated().map { idx, obj in
            let lid = (obj["lesson_str"] as? String) ?? (obj["lesson"] as? NSNumber)?.stringValue ?? ""
            let sid = (obj["subjectId_str"] as? String) ?? (obj["subjectId"] as? NSNumber)?.stringValue ?? ""
            let subject = subjectById[sid] ?? lessonSubjectById[lid] ?? "Предмет"

            let fileIds = (obj["files"] as? [Any])?.compactMap { elem -> String? in
                if let s = elem as? String { return s }
                if let n = elem as? NSNumber { return n.stringValue }
                return nil
            } ?? []
            let attachments = fileIds.compactMap { fileById[$0] }

            return HomeworkItem(
                id: (obj["id_str"] as? String) ?? "hw-\(idx)",
                subject: subject,
                dateAssigned: String((obj["sentDate"] as? String ?? "").prefix(10)),
                dueDate: String((obj["targetDate"] as? String ?? "").prefix(10)),
                text: (obj["text"] as? String) ?? "Задание без описания",
                teacher: nil,
                isCompleted: obj["isDone"] as? Bool ?? false,
                attachments: attachments,
                lessonId: lid.isEmpty ? nil : lid,
                topic: lessonTopicById[lid]
            )
        }
    }

    private func fetchWebDiaryMetadata(personId: String, schoolId: String, groupId: String, cookies: String) async -> (rooms: [String: String], attach: [String: String], workTypes: [String: (String, Int)], personalLessonIds: Set<String>, times: [String: BellTime]) {
        guard let feedUrl = URL(string: "https://dnevnik.ru/userfeed") else { return ([:], [:], [:], [], [:]) }
        var feedReq = URLRequest(url: feedUrl)
        feedReq.timeoutInterval = 8
        feedReq.setValue(cookies, forHTTPHeaderField: "Cookie")
        feedReq.setValue("Mozilla/5.0 (iPhone; CPU iPhone OS 17_0 like Mac OS X)", forHTTPHeaderField: "User-Agent")
        var regionPrefix = ""
        if let (_, resp) = try? await URLSession.shared.data(for: feedReq),
           let finalUrl = resp.url?.absoluteString,
           let range = finalUrl.range(of: "/r/[^/]+", options: .regularExpression) {
            regionPrefix = String(finalUrl[range])
        }
        let nowSec = Int(Date().timeIntervalSince1970)
        let startSec = nowSec - 14 * 86400
        let endSec = nowSec + 21 * 86400

        var rooms: [String: String] = [:]
        var attach: [String: String] = [:]
        var personalIds: Set<String> = []
        var times: [String: BellTime] = [:]
        if let diaryUrl = URL(string: "https://dnevnik.ru\(regionPrefix)/api/v2/marks/diary?personId=\(personId)&schoolId=\(schoolId)&startDate=\(startSec)&finishDate=\(endSec)") {
            var req = URLRequest(url: diaryUrl)
            req.timeoutInterval = 10
            req.setValue(cookies, forHTTPHeaderField: "Cookie")
            req.setValue("Mozilla/5.0 (iPhone; CPU iPhone OS 17_0 like Mac OS X)", forHTTPHeaderField: "User-Agent")
            req.setValue("application/json", forHTTPHeaderField: "Accept")
            if let (data, _) = try? await URLSession.shared.data(for: req),
               let root = try? JSONSerialization.jsonObject(with: data) as? [String: Any],
               let days = root["days"] as? [[String: Any]] {
                for d in days {
                    for l in (d["lessons"] as? [[String: Any]] ?? []) {
                        let lid = (l["id_str"] as? String)
                            ?? (l["id"] as? String)
                            ?? (l["id"] as? NSNumber)?.stringValue
                            ?? ""
                        guard !lid.isEmpty else { continue }
                        personalIds.insert(lid)
                        let start = Self.clockTimes((l["startTime"] as? String) ?? (l["start"] as? String) ?? "").first
                        let end = Self.clockTimes((l["endTime"] as? String) ?? (l["finishTime"] as? String) ?? (l["finish"] as? String) ?? "").first
                        let hours = Self.clockTimes(l["hours"] as? String ?? l["time"] as? String ?? "")
                        if let start = start ?? hours.first, let end = end ?? hours.dropFirst().first {
                            times[lid] = BellTime(start: start, end: end)
                        }
                        if let place = (l["place"] as? String)?.trimmingCharacters(in: .whitespacesAndNewlines), !place.isEmpty {
                            rooms[lid] = place
                        }
                        if let hw = l["homework"] as? [String: Any] {
                            let reqAttach = hw["workIsAttachRequired"] as? Bool ?? false
                            attach[lid] = reqAttach ? "required" : "none"
                        }
                    }
                }
            }
        }

        var workTypes: [String: (String, Int)] = [:]
        if let marksUrl = URL(string: "https://dnevnik.ru\(regionPrefix)/api/v2/marks/school/\(schoolId)/person/\(personId)?groupId=\(groupId)&timestamp=\(nowSec * 1000)") {
            var req = URLRequest(url: marksUrl)
            req.timeoutInterval = 10
            req.setValue(cookies, forHTTPHeaderField: "Cookie")
            req.setValue("Mozilla/5.0 (iPhone; CPU iPhone OS 17_0 like Mac OS X)", forHTTPHeaderField: "User-Agent")
            req.setValue("application/json", forHTTPHeaderField: "Accept")
            if let (data, _) = try? await URLSession.shared.data(for: req),
               let root = try? JSONSerialization.jsonObject(with: data) as? [String: Any] {
                for wt in (root["workTypes"] as? [[String: Any]] ?? []) {
                    let id = (wt["id_str"] as? String) ?? (wt["id"] as? NSNumber)?.stringValue ?? ""
                    let name = (wt["name"] as? String ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
                    let weight = max(1, wt["weight"] as? Int ?? 1)
                    if !id.isEmpty, !name.isEmpty { workTypes[id] = (name, weight) }
                }
                for subj in (root["subjects"] as? [[String: Any]] ?? []) {
                    for w in (subj["works"] as? [[String: Any]] ?? []) {
                        let wtId = (w["workTypeId"] as? String) ?? (w["workType"] as? String) ?? (w["workTypeId"] as? NSNumber)?.stringValue ?? ""
                        let wtName = (w["workTypeName"] as? String ?? "").trimmingCharacters(in: .whitespacesAndNewlines)
                        let wWeight = w["weight"] as? Int ?? 0
                        if !wtId.isEmpty, !wtName.isEmpty, wWeight > 0 { workTypes[wtId] = (wtName, wWeight) }
                    }
                }
            }
        }
        return (rooms, attach, workTypes, personalIds, times)
    }

    private func resolveLessonBaseUrl(schoolId: String, firstLessonId: String, cookies: String) async -> String {
        guard let url = URL(string: "https://schools.dnevnik.ru/v2/lesson?school=\(schoolId)&lesson=\(firstLessonId)") else {
            return "https://schools.dnevnik.ru/v2/lesson"
        }
        var req = URLRequest(url: url)
        req.timeoutInterval = 8
        req.setValue(cookies, forHTTPHeaderField: "Cookie")
        req.setValue("Mozilla/5.0 (iPhone; CPU iPhone OS 17_0 like Mac OS X)", forHTTPHeaderField: "User-Agent")
        if let (_, resp) = try? await URLSession.shared.data(for: req),
           let finalUrl = resp.url?.absoluteString,
           let range = finalUrl.range(of: "/r/[^/]+/lesson", options: .regularExpression) {
            let prefix = String(finalUrl[range])
            return "https://schools.dnevnik.ru/v2\(prefix)"
        }
        return "https://schools.dnevnik.ru/v2/lesson"
    }

    private func fetchLessonAttachments(schoolId: String, lessonIds: [String], cookies: String) async -> [String: [Attachment]] {
        guard let firstId = lessonIds.first else { return [:] }
        let baseUrl = await resolveLessonBaseUrl(schoolId: schoolId, firstLessonId: firstId, cookies: cookies)
        let pattern = #"<a[^>]+href="(https://[^"]*csdnevnik\.ru/[^"]+)"[^>]*>([^<]+)</a>\s*</td>\s*<td[^>]*>([^<]*)</td>\s*<td[^>]*>([^<]*)</td>"#
        guard let regex = try? NSRegularExpression(pattern: pattern, options: [.dotMatchesLineSeparators, .caseInsensitive]) else {
            return [:]
        }

        var result: [String: [Attachment]] = [:]
        let batchSize = 10
        var idx = 0
        while idx < lessonIds.count {
            let end = min(idx + batchSize, lessonIds.count)
            let chunk = Array(lessonIds[idx..<end])
            await withTaskGroup(of: (String, [Attachment]).self) { group in
                for lid in chunk {
                    group.addTask {
                        guard let url = URL(string: "\(baseUrl)?school=\(schoolId)&lesson=\(lid)") else {
                            return (lid, [])
                        }
                        var req = URLRequest(url: url)
                        req.timeoutInterval = 8
                        req.setValue(cookies, forHTTPHeaderField: "Cookie")
                        req.setValue("Mozilla/5.0 (iPhone; CPU iPhone OS 17_0 like Mac OS X)", forHTTPHeaderField: "User-Agent")
                        guard let (data, _) = try? await URLSession.shared.data(for: req),
                              let html = String(data: data, encoding: .utf8) else {
                            return (lid, [])
                        }
                        let nsHtml = html as NSString
                        let matches = regex.matches(in: html, range: NSRange(location: 0, length: nsHtml.length))
                        let items: [Attachment] = matches.enumerated().map { mIdx, m in
                            let fileUrl = nsHtml.substring(with: m.range(at: 1)).trimmingCharacters(in: .whitespacesAndNewlines)
                            let rawName = nsHtml.substring(with: m.range(at: 2)).trimmingCharacters(in: .whitespacesAndNewlines)
                            let extRaw = nsHtml.substring(with: m.range(at: 3)).trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
                            let urlExt = URL(string: fileUrl)?.pathExtension.lowercased() ?? ""
                            let ext = extRaw.isEmpty ? urlExt : extRaw
                            let sizeLabel = nsHtml.substring(with: m.range(at: 4)).trimmingCharacters(in: .whitespacesAndNewlines)
                            let finalName = (!ext.isEmpty && !rawName.lowercased().hasSuffix(".\(ext)")) ? "\(rawName).\(ext)" : rawName
                            return Attachment(
                                id: "lesson-\(lid)-\(mIdx)",
                                name: finalName,
                                sizeLabel: sizeLabel.isEmpty ? "Файл" : sizeLabel,
                                mimeType: self.mimeTypeForExtension(ext),
                                url: fileUrl
                            )
                        }
                        return (lid, items)
                    }
                }
                for await (lid, items) in group where !items.isEmpty {
                    result[lid] = items
                }
            }
            idx = end
        }
        return result
    }

    private static let lessonClockPattern = try? NSRegularExpression(
        pattern: "(?:[01]?[0-9]|2[0-3]):[0-5][0-9]"
    )

    private static func clockTimes(_ value: String) -> [String] {
        guard let regex = lessonClockPattern else { return [] }
        return regex.matches(in: value, range: NSRange(value.startIndex..., in: value))
            .compactMap { match in
                guard let range = Range(match.range, in: value) else { return nil }
                let time = String(value[range])
                return time.count == 4 ? "0" + time : time
            }
    }

    private func parseLessons(
        _ arr: [[String: Any]],
        grades: [Grade],
        bellMap: [String: [Int: BellTime]],
        myGroupIds: Set<String> = []
    ) -> [DaySchedule] {
        let calendarDate = DateFormatter()
        calendarDate.locale = Locale(identifier: "en_US_POSIX")
        calendarDate.dateFormat = "yyyy-MM-dd"
        let weekdayName = DateFormatter()
        weekdayName.locale = Locale(identifier: "en_US_POSIX")
        weekdayName.dateFormat = "EEEE"
        var byDate: [String: [Lesson]] = [:]
        for (idx, obj) in arr.enumerated() {
            if (obj["isCanceled"] as? Bool) == true || ((obj["status"] as? String)?.caseInsensitiveCompare("Canceled") == .orderedSame) {
                continue
            }
            if !myGroupIds.isEmpty {
                let sgRaw = (obj["subgroupIds"] as? [Any]) ?? (obj["groupIds"] as? [Any])
                if let sgRaw, !sgRaw.isEmpty {
                    let sgIds = sgRaw.compactMap { ($0 as? String) ?? ($0 as? NSNumber)?.stringValue }.filter { !$0.isEmpty }
                    if !sgIds.isEmpty && Set(sgIds).isDisjoint(with: myGroupIds) {
                        continue
                    }
                } else {
                    let gObj = (obj["subgroup"] as? [String: Any])
                        ?? (obj["group"] as? [String: Any])
                        ?? (obj["eduGroup"] as? [String: Any])
                    let lGroup = (gObj?["id_str"] as? String)
                        ?? (gObj?["id"] as? NSNumber)?.stringValue
                        ?? (obj["subgroup_str"] as? String)
                        ?? (obj["subgroup"] as? String)
                        ?? (obj["subgroup"] as? NSNumber)?.stringValue
                        ?? (obj["subgroupId"] as? String)
                        ?? (obj["subgroupId"] as? NSNumber)?.stringValue
                        ?? (obj["group_str"] as? String)
                        ?? (obj["group"] as? String)
                        ?? (obj["group"] as? NSNumber)?.stringValue
                        ?? (obj["eduGroup_str"] as? String)
                        ?? (obj["eduGroup"] as? String)
                        ?? (obj["eduGroup"] as? NSNumber)?.stringValue
                        ?? (obj["groupId"] as? String)
                        ?? (obj["groupId"] as? NSNumber)?.stringValue
                        ?? (obj["eduGroupId"] as? String)
                        ?? (obj["eduGroupId"] as? NSNumber)?.stringValue
                        ?? ""
                    if !lGroup.isEmpty && !myGroupIds.contains(lGroup) {
                        continue
                    }
                }
            }
            let date = normalizeIsoDate(obj["date"])
            guard !date.isEmpty else { continue }
            let subject = (obj["subject"] as? [String: Any])?["name"] as? String ?? "Урок"
            let works = obj["works"] as? [[String: Any]] ?? []
            let hwWork = works.first { ($0["type"] as? String) == "Homework" }
            let hwText = hwWork?["text"] as? String
            let hasFiles = !((hwWork?["files"] as? [Any])?.isEmpty ?? true)

            let rawNum = obj["number"] as? Int ?? 0
            let displayNum = rawNum > 0 ? rawNum : (byDate[date]?.count ?? 0) + 1
            let hours = obj["hours"] as? String ?? ""
            let times = Self.clockTimes(hours)
            let weekday = calendarDate.date(from: date).map { weekdayName.string(from: $0).lowercased() }
            let bell = weekday.flatMap { bellMap[$0]?[rawNum] }
            let startTime = bell?.start ?? times.first ?? "Урок \(displayNum)"
            let endTime = bell?.end ?? times.dropFirst().first ?? ""

            let lessonId = (obj["id_str"] as? String) ?? (obj["id"] as? NSNumber)?.stringValue ?? "l-\(idx)"
            let lesson = Lesson(
                id: lessonId,
                number: displayNum,
                startTime: startTime,
                endTime: endTime,
                subject: subject,
                room: (obj["place"] as? String) ?? "—",
                teacher: (obj["teacherName"] as? String) ?? "",
                topic: (obj["title"] as? String).flatMap { $0.isEmpty ? nil : $0 },
                homeworkSummary: hwText,
                hasAttachments: hasFiles,
                grades: grades.filter { g in
                    if let gLid = g.lessonId, !gLid.isEmpty {
                        return gLid == lessonId
                    } else {
                        return g.date == date && g.subject == subject
                    }
                }
            )
            byDate[date] = (byDate[date] ?? []) + [lesson]
        }

        let isoFmt = DateFormatter()
        isoFmt.dateFormat = "yyyy-MM-dd"
        let fullFmt = DateFormatter()
        fullFmt.locale = Locale(identifier: "ru_RU")
        fullFmt.dateFormat = "EEEE, d MMM"
        let shortFmt = DateFormatter()
        shortFmt.locale = Locale(identifier: "ru_RU")
        shortFmt.dateFormat = "EE"

        let gradedSubjects = Set(grades.map { $0.subject.trimmingCharacters(in: .whitespacesAndNewlines).lowercased() })
        return byDate.keys.sorted().map { iso in
            let d = isoFmt.date(from: iso) ?? Date()
            let rawLessons = (byDate[iso] ?? []).sorted { $0.number < $1.number }
            let lessons: [Lesson]
            if gradedSubjects.isEmpty {
                lessons = rawLessons
            } else {
                let groupedBySlot = Dictionary(grouping: rawLessons, by: \.number)
                lessons = groupedBySlot.values.flatMap { slotLessons -> [Lesson] in
                    if slotLessons.count > 1 && slotLessons.contains(where: { gradedSubjects.contains($0.subject.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()) }) {
                        return slotLessons.filter { gradedSubjects.contains($0.subject.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()) }
                    }
                    return slotLessons
                }.sorted { $0.number < $1.number }
            }
            return DaySchedule(
                date: iso,
                dayOfWeek: fullFmt.string(from: d).capitalized,
                shortDay: shortFmt.string(from: d).capitalized,
                lessons: lessons
            )
        }
    }

    nonisolated private func mimeTypeForExtension(_ ext: String) -> String {
        switch ext.lowercased() {
        case "jpg", "jpeg": return "image/jpeg"
        case "png": return "image/png"
        case "gif": return "image/gif"
        case "webp": return "image/webp"
        case "pdf": return "application/pdf"
        case "txt": return "text/plain"
        case "doc": return "application/msword"
        case "docx": return "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
        case "xls", "xlsx": return "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
        case "ppt", "pptx": return "application/vnd.openxmlformats-officedocument.presentationml.presentation"
        case "zip": return "application/zip"
        default: return "application/octet-stream"
        }
    }

    private func extractBearerToken(from session: AuthSession) -> String? {
        if let token = session.accessToken, !token.isEmpty { return token }
        guard let cookies = session.cookies else { return nil }
        for part in cookies.split(separator: ";") {
            let kv = part.trimmingCharacters(in: .whitespaces).split(separator: "=", maxSplits: 1)
            if kv.count == 2, ["a_t", "t0", "access_token"].contains(String(kv[0])) {
                return String(kv[1])
            }
        }
        return nil
    }
}

private extension String {
    var nilIfEmpty: String? { isEmpty ? nil : self }
}
