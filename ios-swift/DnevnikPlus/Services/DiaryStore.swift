import Foundation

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

    private var cachedPersonId: String = ""
    private var cachedSchoolId: String = ""

    private let sessionKey = "dnevnikplus.session.v1"

    init() {
        if let data = UserDefaults.standard.data(forKey: sessionKey),
           let saved = try? JSONDecoder().decode(AuthSession.self, from: data) {
            self.session = saved
            loadDemoOrRegionalData()
        }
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
        session = nil
        schedule = []
        grades = []
        homework = []
        loadError = nil
    }

    func refresh() {
        loadDemoOrRegionalData()
    }

    func toggleHomeworkCompleted(id: String) {
        homework = homework.map { item in
            guard item.id == id else { return item }
            var copy = item
            copy.isCompleted.toggle()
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
        let destURL = folder.appendingPathComponent(safeName)

        if attachment.url.hasPrefix("demo://") {
            let content = "Файл задания: \(attachment.name)\nСкачано в приложении Дневник+ (iOS)"
            try content.write(to: destURL, atomically: true, encoding: .utf8)
        } else if let remoteURL = URL(string: attachment.url) {
            var request = URLRequest(url: remoteURL)
            if let token = session?.accessToken {
                request.setValue(token, forHTTPHeaderField: "Access-Token")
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

        let uploadUrlString: String
        if !cachedPersonId.isEmpty && !cachedSchoolId.isEmpty {
            uploadUrlString = "https://api.dnevnik.ru/v2/persons/\(cachedPersonId)/school/\(cachedSchoolId)/homeworks/\(homeworkId)/files"
        } else {
            uploadUrlString = "https://api.dnevnik.ru/v2/files"
        }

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

        let (data, response) = try await URLSession.shared.data(for: request)
        if let http = response as? HTTPURLResponse, !(200...299).contains(http.statusCode) {
            let msg = String(data: data, encoding: .utf8) ?? "HTTP \(http.statusCode)"
            throw NSError(domain: "Dnevnik", code: http.statusCode, userInfo: [NSLocalizedDescriptionKey: "Ошибка отправки (\(http.statusCode)): \(msg.prefix(120))"])
        }

        uploadedFiles[homeworkId] = fileName
    }

    private func loadDemoOrRegionalData() {
        guard let activeSession = session else { return }
        if activeSession.isDemo || activeSession.systemId == .demo {
            let data = DemoData.build()
            self.schedule = data.schedule
            self.grades = data.grades
            self.homework = data.homework
            self.loadError = nil
            return
        }

        Task {
            isLoadingData = true
            loadError = nil
            defer { isLoadingData = false }

            let token = extractBearerToken(from: activeSession)
            guard let token else {
                self.schedule = []
                self.grades = []
                self.homework = []
                self.loadError = "Сессия сохранена (\(activeSession.regionName)), но токен API не получен. Войдите ещё раз."
                return
            }

            do {
                try await fetchDnevnikApiV2(token: token, currentSession: activeSession)
            } catch {
                self.loadError = "Ошибка загрузки (\(activeSession.regionName)): \(error.localizedDescription)"
            }
        }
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
        let eduGroup = (eduMemberships.first?["eduGroup"] as? [String: Any])
            ?? (firstMembership["group"] as? [String: Any])
        let groupId = (eduGroup?["id_str"] as? String)
            ?? (eduGroup?["id"] as? NSNumber)?.stringValue
            ?? ""
        let className = eduGroup?["name"] as? String ?? currentSession.className

        self.cachedPersonId = personId
        self.cachedSchoolId = schoolId
        let subjectsArr = eduGroup?["subjects"] as? [[String: Any]] ?? []
        let extractedSubjects = subjectsArr.compactMap { $0["name"] as? String }.filter { !$0.isEmpty }
        self.allSubjects = Array(Set(extractedSubjects)).sorted()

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

        let (startStr, endStr) = fetchWindowBounds()
        let (marksStartStr, _) = fetchMarksWindowBounds()
        async let lessonsReq = apiGet("https://api.dnevnik.ru/v2/edu-groups/\(groupId)/lessons/\(startStr)/\(endStr)", token: token)
        async let marksReq = apiGet("https://api.dnevnik.ru/v2/persons/\(personId)/edu-groups/\(groupId)/marks/\(marksStartStr)/\(endStr)", token: token)
        async let hwReq: Data? = schoolId.isEmpty
            ? nil
            : (try? await apiGet("https://api.dnevnik.ru/v2/persons/\(personId)/school/\(schoolId)/homeworks?startDate=\(startStr)&endDate=\(endStr)", token: token))

        let lessonsData = try? await lessonsReq
        let marksData = try? await marksReq
        let hwData = await hwReq

        let lessonsArr = (lessonsData.flatMap { try? JSONSerialization.jsonObject(with: $0) as? [[String: Any]] }) ?? []
        let marksArr = (marksData.flatMap { try? JSONSerialization.jsonObject(with: $0) as? [[String: Any]] }) ?? []

        // Index lessons and works for grade subject/reason lookup
        var lessonSubjectById: [String: String] = [:]
        var workInfoById: [String: (type: String, text: String)] = [:]
        for l in lessonsArr {
            let lid = (l["id_str"] as? String) ?? (l["id"] as? NSNumber)?.stringValue ?? ""
            let subj = (l["subject"] as? [String: Any])?["name"] as? String ?? "Предмет"
            if !lid.isEmpty { lessonSubjectById[lid] = subj }
            let works = l["works"] as? [[String: Any]] ?? []
            for w in works {
                let wid = (w["id_str"] as? String) ?? (w["id"] as? NSNumber)?.stringValue ?? ""
                let wType = w["type"] as? String ?? "Работа"
                let wText = w["text"] as? String ?? ""
                if !wid.isEmpty { workInfoById[wid] = (wType, wText) }
            }
        }

        let parsedGrades = parseMarks(marksArr, lessonSubjectById: lessonSubjectById, workInfoById: workInfoById)
        let parsedHomework = parseHomeworks(hwData)
        let parsedSchedule = parseLessons(lessonsArr, grades: parsedGrades)

        self.grades = parsedGrades
        self.homework = parsedHomework
        self.schedule = parsedSchedule
    }

    private func apiGet(_ urlString: String, token: String) async throws -> Data {
        var request = URLRequest(url: URL(string: urlString)!)
        request.timeoutInterval = 15
        request.setValue(token, forHTTPHeaderField: "Access-Token")
        request.setValue("application/json", forHTTPHeaderField: "Accept")
        let (data, response) = try await URLSession.shared.data(for: request)
        if let http = response as? HTTPURLResponse, !(200...299).contains(http.statusCode) {
            throw NSError(domain: "Dnevnik", code: http.statusCode, userInfo: [NSLocalizedDescriptionKey: "HTTP \(http.statusCode)"])
        }
        return data
    }

    private func fetchWindowBounds() -> (String, String) {
        let calendar = Calendar(identifier: .gregorian)
        let today = Date()
        let start = calendar.date(byAdding: .day, value: -14, to: today) ?? today
        let end = calendar.date(byAdding: .day, value: 7, to: today) ?? today
        let fmt = DateFormatter()
        fmt.dateFormat = "yyyy-MM-dd"
        return (fmt.string(from: start), fmt.string(from: end))
    }

    private func fetchMarksWindowBounds() -> (String, String) {
        let calendar = Calendar(identifier: .gregorian)
        let today = Date()
        let start = calendar.date(byAdding: .day, value: -90, to: today) ?? today
        let end = calendar.date(byAdding: .day, value: 7, to: today) ?? today
        let fmt = DateFormatter()
        fmt.dateFormat = "yyyy-MM-dd"
        return (fmt.string(from: start), fmt.string(from: end))
    }

    private func parseMarks(
        _ arr: [[String: Any]],
        lessonSubjectById: [String: String],
        workInfoById: [String: (type: String, text: String)]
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
            let reason = workInfo.map { info in
                info.text.isEmpty ? translateWorkType(info.type) : "\(translateWorkType(info.type)): \(info.text)"
            } ?? "Оценка за урок"

            let weight = weightForWorkType(workInfo?.type)
            let weightLabel: String = switch weight {
            case 5: "Итоговая / КР"
            case 4: "Контрольная"
            case 3: "Важная работа"
            case 2: "Повышенная"
            default: "Обычная"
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
                comment: (obj["comment"] as? String).flatMap { $0.isEmpty ? nil : $0 }
            )
        }
    }

    private func translateWorkType(_ type: String?) -> String {
        switch type {
        case "Homework": return "Домашнее задание"
        case "Control": return "Контрольная работа"
        case "Test": return "Тест / Проверочная"
        case "LessonWork", "Answer": return "Работа на уроке"
        default: return type ?? "Работа на уроке"
        }
    }

    private func weightForWorkType(_ type: String?) -> Int {
        switch type {
        case "Control": return 4
        case "Test": return 3
        case "Independent": return 2
        default: return 1
        }
    }

    private func parseHomeworks(_ data: Data?) -> [HomeworkItem] {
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
            let sizeKb = max(1, ((f["size"] as? Int) ?? 1024) / 1024)
            let url = (f["downloadUrl"] as? String).flatMap { $0.isEmpty ? nil : $0 }
                ?? (f["url"] as? String) ?? ""
            fileById[fid] = Attachment(
                id: fid,
                name: (f["name"] as? String) ?? "Файл",
                sizeLabel: "\(sizeKb) КБ",
                mimeType: (f["mimeType"] as? String) ?? "application/octet-stream",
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
                attachments: attachments
            )
        }
    }

    private func parseLessons(_ arr: [[String: Any]], grades: [Grade]) -> [DaySchedule] {
        var byDate: [String: [Lesson]] = [:]
        for (idx, obj) in arr.enumerated() {
            let date = String((obj["date"] as? String ?? "").prefix(10))
            guard !date.isEmpty else { continue }
            let subject = (obj["subject"] as? [String: Any])?["name"] as? String ?? "Урок"
            let works = obj["works"] as? [[String: Any]] ?? []
            let hwWork = works.first { ($0["type"] as? String) == "Homework" }
            let hwText = hwWork?["text"] as? String
            let hasFiles = !((hwWork?["files"] as? [Any])?.isEmpty ?? true)

            let num = obj["number"] as? Int ?? 0
            let displayNum = num > 0 ? num : (byDate[date]?.count ?? 0) + 1
            let lesson = Lesson(
                id: (obj["id_str"] as? String) ?? "l-\(idx)",
                number: displayNum,
                startTime: String((obj["hours"] as? String ?? "").prefix(5)).isEmpty ? "Урок \(displayNum)" : String((obj["hours"] as? String ?? "").prefix(5)),
                endTime: "",
                subject: subject,
                room: (obj["place"] as? String) ?? "—",
                teacher: (obj["teacherName"] as? String) ?? "",
                topic: (obj["title"] as? String).flatMap { $0.isEmpty ? nil : $0 },
                homeworkSummary: hwText,
                hasAttachments: hasFiles,
                grades: grades.filter { $0.date == date && $0.subject == subject }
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

        return byDate.keys.sorted().map { iso in
            let d = isoFmt.date(from: iso) ?? Date()
            let lessons = (byDate[iso] ?? []).sorted { $0.number < $1.number }
            return DaySchedule(
                date: iso,
                dayOfWeek: fullFmt.string(from: d).capitalized,
                shortDay: shortFmt.string(from: d).capitalized,
                lessons: lessons
            )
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
