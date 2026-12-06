import Foundation

@MainActor
final class DiaryStore: ObservableObject {
    @Published var session: AuthSession?
    @Published var schedule: [DaySchedule] = []
    @Published var grades: [Grade] = []
    @Published var homework: [HomeworkItem] = []
    @Published var downloadedFiles: [String: URL] = [:]
    @Published var downloadingIds: Set<String> = []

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
        let data = DemoData.build()
        self.schedule = data.schedule
        self.grades = data.grades
        self.homework = data.homework
    }
}
