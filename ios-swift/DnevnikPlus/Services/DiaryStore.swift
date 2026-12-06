import Foundation

@MainActor
final class DiaryStore: ObservableObject {
    @Published var session: AuthSession?
    @Published var schedule: [DaySchedule] = []
    @Published var grades: [Grade] = []
    @Published var homework: [HomeworkItem] = []
    @Published var downloadedFiles: [String: URL] = [:]
    @Published var downloadingIds: Set<String> = []
    @Published var isLoadingData = false
    @Published var loadError: String?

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
                request.setValue("Bearer \(token)", forHTTPHeaderField: "Authorization")
            }
            if let cookies = session?.cookies {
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
                self.loadError = "Сессия Госуслуг сохранена (\(activeSession.regionName)), но токен API не получен. Войдите ещё раз или откройте портал."
                return
            }

            do {
                try await fetchDnevnikApiV2(token: token, cookies: activeSession.cookies, currentSession: activeSession)
            } catch {
                self.loadError = "Ошибка загрузки (\(activeSession.regionName)): \(error.localizedDescription)"
            }
        }
    }

    private func fetchDnevnikApiV2(token: String, cookies: String?, currentSession: AuthSession) async throws {
        let meData = try await apiGet("https://api.dnevnik.ru/v2/users/me", token: token, cookies: cookies)
        guard let meJson = try JSONSerialization.jsonObject(with: meData) as? [String: Any],
              let personId = (meJson["personId"] as? NSNumber)?.int64Value, personId > 0 else {
            throw NSError(domain: "Dnevnik", code: 1, userInfo: [NSLocalizedDescriptionKey: "Не найден personId"])
        }

        let firstName = meJson["firstName"] as? String ?? ""
        let lastName = meJson["lastName"] as? String ?? ""
        let fullName = "\(lastName) \(firstName)".trimmingCharacters(in: .whitespaces)

        let membershipsData = try await apiGet("https://api.dnevnik.ru/v2/persons/\(personId)/school-memberships", token: token, cookies: cookies)
        let memberships = (try? JSONSerialization.jsonObject(with: membershipsData) as? [[String: Any]]) ?? []
        guard let firstMembership = memberships.first else {
            self.loadError = "Профиль найден (\(fullName)), но не найдена привязка к школе."
            return
        }

        let schoolName = (firstMembership["school"] as? [String: Any])?["name"] as? String ?? currentSession.schoolName
        let groupObj = firstMembership["group"] as? [String: Any]
        let groupId = (groupObj?["id"] as? NSNumber)?.int64Value ?? 0
        let className = groupObj?["name"] as? String ?? currentSession.className

        self.session = AuthSession(
            systemId: currentSession.systemId,
            regionName: currentSession.regionName,
            serverUrl: currentSession.serverUrl,
            accessToken: currentSession.accessToken,
            cookies: currentSession.cookies,
            studentName: fullName.isEmpty ? currentSession.studentName : fullName,
            schoolName: schoolName,
            className: className,
            isDemo: false
        )

        let (mon, sat, mondayDate) = currentWeekBounds()
        let marksData = try? await apiGet("https://api.dnevnik.ru/v2/persons/\(personId)/edu-groups/\(groupId)/marks/\(mon)/\(sat)", token: token, cookies: cookies)
        let lessonsData = try? await apiGet("https://api.dnevnik.ru/v2/persons/\(personId)/edu-groups/\(groupId)/lessons/\(mon)/\(sat)", token: token, cookies: cookies)
        let hwData = try? await apiGet("https://api.dnevnik.ru/v2/persons/\(personId)/edu-groups/\(groupId)/homeworks?startDate=\(mon)&endDate=\(sat)", token: token, cookies: cookies)

        let parsedGrades = parseMarks(marksData)
        let parsedHomework = parseHomeworks(hwData)
        let parsedSchedule = parseLessons(lessonsData, mondayDate: mondayDate, grades: parsedGrades)

        self.grades = parsedGrades
        self.homework = parsedHomework
        self.schedule = parsedSchedule
    }

    private func apiGet(_ urlString: String, token: String, cookies: String?) async throws -> Data {
        var request = URLRequest(url: URL(string: urlString)!)
        request.setValue(token, forHTTPHeaderField: "Access-Token")
        request.setValue("Bearer \(token)", forHTTPHeaderField: "Authorization")
        request.setValue("application/json", forHTTPHeaderField: "Accept")
        if let cookies, !cookies.isEmpty {
            request.setValue(cookies, forHTTPHeaderField: "Cookie")
        }
        let (data, response) = try await URLSession.shared.data(for: request)
        if let http = response as? HTTPURLResponse, !(200...299).contains(http.statusCode) {
            throw NSError(domain: "Dnevnik", code: http.statusCode, userInfo: [NSLocalizedDescriptionKey: "HTTP \(http.statusCode)"])
        }
        return data
    }

    private func currentWeekBounds() -> (String, String, Date) {
        let calendar = Calendar(identifier: .gregorian)
        let today = Date()
        let weekday = calendar.component(.weekday, from: today)
        let daysFromMonday = weekday == 1 ? -6 : 2 - weekday
        let monday = calendar.date(byAdding: .day, value: daysFromMonday, to: today) ?? today
        let saturday = calendar.date(byAdding: .day, value: 5, to: monday) ?? monday
        let fmt = DateFormatter()
        fmt.dateFormat = "yyyy-MM-dd"
        return (fmt.string(from: monday), fmt.string(from: saturday), monday)
    }

    private func parseMarks(_ data: Data?) -> [Grade] {
        guard let data,
              let arr = try? JSONSerialization.jsonObject(with: data) as? [[String: Any]] else { return [] }
        return arr.enumerated().compactMap { idx, obj in
            let textVal = obj["textValue"] as? String
            let val = Int(textVal ?? "") ?? (obj["value"] as? Int ?? 0)
            guard (1...5).contains(val) else { return nil }
            let subject = (obj["subject"] as? [String: Any])?["name"] as? String
                ?? (obj["subjectName"] as? String) ?? "Предмет"
            let date = String((obj["date"] as? String ?? "").prefix(10))
            let reason = (obj["workTypeName"] as? String).flatMap { $0.isEmpty ? nil : $0 }
                ?? (obj["reason"] as? String) ?? "Оценка за урок"
            let weight = min(5, max(1, obj["weight"] as? Int ?? 1))
            let weightLabel: String = switch weight {
            case 5: "Итоговая / КР"
            case 4: "Контрольная"
            case 3: "Важная работа"
            case 2: "Повышенная"
            default: "Обычная"
            }
            let comment = (obj["comment"] as? String).flatMap { $0.isEmpty ? nil : $0 }
            return Grade(
                id: (obj["id"] as? String) ?? "m-\(idx)",
                subject: subject,
                value: val,
                date: date,
                reason: reason,
                weight: weight,
                weightLabel: weightLabel,
                teacher: nil,
                comment: comment
            )
        }
    }

    private func parseHomeworks(_ data: Data?) -> [HomeworkItem] {
        guard let data else { return [] }
        let raw = try? JSONSerialization.jsonObject(with: data)
        let arr: [[String: Any]] = (raw as? [[String: Any]])
            ?? ((raw as? [String: Any])?["works"] as? [[String: Any]])
            ?? []
        return arr.enumerated().map { idx, obj in
            let files = obj["files"] as? [[String: Any]] ?? []
            let attachments = files.enumerated().map { j, f in
                let sizeKb = max(1, ((f["size"] as? Int) ?? 1024) / 1024)
                let url = (f["downloadUrl"] as? String).flatMap { $0.isEmpty ? nil : $0 }
                    ?? (f["url"] as? String) ?? ""
                return Attachment(
                    id: (f["id"] as? String) ?? "att-\(idx)-\(j)",
                    name: (f["name"] as? String) ?? "Файл",
                    sizeLabel: "\(sizeKb) КБ",
                    mimeType: (f["mimeType"] as? String) ?? "application/octet-stream",
                    url: url
                )
            }
            let subject = (obj["subject"] as? [String: Any])?["name"] as? String
                ?? (obj["subjectName"] as? String) ?? "Предмет"
            return HomeworkItem(
                id: (obj["id"] as? String) ?? "hw-\(idx)",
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

    private func parseLessons(_ data: Data?, mondayDate: Date, grades: [Grade]) -> [DaySchedule] {
        guard let data,
              let arr = try? JSONSerialization.jsonObject(with: data) as? [[String: Any]] else { return [] }
        var byDate: [String: [Lesson]] = [:]
        for (idx, obj) in arr.enumerated() {
            let date = String((obj["date"] as? String ?? "").prefix(10))
            guard !date.isEmpty else { continue }
            let subject = (obj["subject"] as? [String: Any])?["name"] as? String
                ?? (obj["subjectName"] as? String) ?? "Урок"
            let current = byDate[date] ?? []
            let lesson = Lesson(
                id: (obj["id"] as? String) ?? "l-\(idx)",
                number: obj["number"] as? Int ?? (current.count + 1),
                startTime: String((obj["hours"] as? String ?? "08:30").prefix(5)),
                endTime: "09:15",
                subject: subject,
                room: (obj["place"] as? String) ?? "—",
                teacher: (obj["teacherName"] as? String) ?? "",
                topic: (obj["title"] as? String).flatMap { $0.isEmpty ? nil : $0 },
                homeworkSummary: nil,
                hasAttachments: false,
                grades: grades.filter { $0.date == date && $0.subject == subject }
            )
            byDate[date] = current + [lesson]
        }

        let calendar = Calendar(identifier: .gregorian)
        let isoFmt = DateFormatter()
        isoFmt.dateFormat = "yyyy-MM-dd"
        let fullFmt = DateFormatter()
        fullFmt.locale = Locale(identifier: "ru_RU")
        fullFmt.dateFormat = "EEEE"
        let shortFmt = DateFormatter()
        shortFmt.locale = Locale(identifier: "ru_RU")
        shortFmt.dateFormat = "EE"

        return (0..<6).compactMap { offset in
            let d = calendar.date(byAdding: .day, value: offset, to: mondayDate) ?? mondayDate
            let iso = isoFmt.string(from: d)
            guard let lessons = byDate[iso], !lessons.isEmpty else { return nil }
            return DaySchedule(
                date: iso,
                dayOfWeek: fullFmt.string(from: d).capitalized,
                shortDay: shortFmt.string(from: d).capitalized,
                lessons: lessons.sorted { $0.number < $1.number }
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
