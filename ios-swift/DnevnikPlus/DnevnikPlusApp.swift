import BackgroundTasks
import SwiftUI

@main
struct DnevnikPlusApp: App {
    @StateObject private var store = DiaryStore()
    @Environment(\.scenePhase) private var scenePhase

    private let refreshTaskId = "ru.dnevnikplus.app.refresh"

    var body: some Scene {
        WindowGroup {
            RootView()
                .environmentObject(store)
                .onChange(of: scenePhase) { phase in
                    if phase == .active, store.session != nil {
                        store.refresh()
                    } else if phase == .background, store.session != nil {
                        scheduleBackgroundRefresh()
                    }
                }
                .onAppear {
                    registerBackgroundTask()
                }
        }
    }

    private func registerBackgroundTask() {
        BGTaskScheduler.shared.register(forTaskWithIdentifier: refreshTaskId, using: nil) { task in
            guard let refreshTask = task as? BGAppRefreshTask else {
                task.setTaskCompleted(success: false)
                return
            }
            scheduleBackgroundRefresh()
            let work = Task {
                await store.refreshForBackground()
                refreshTask.setTaskCompleted(success: true)
            }
            refreshTask.expirationHandler = {
                work.cancel()
                refreshTask.setTaskCompleted(success: false)
            }
        }
    }

    private func scheduleBackgroundRefresh() {
        let request = BGAppRefreshTaskRequest(identifier: refreshTaskId)
        request.earliestBeginDate = Date(timeIntervalSinceNow: 15 * 60)
        try? BGTaskScheduler.shared.submit(request)
    }
}

private struct RootView: View {
    @EnvironmentObject private var store: DiaryStore
    @Environment(\.openURL) private var openURL

    private let sourceUrl = "https://raw.githubusercontent.com/Gamardal/dnevnik/main/altstore-source.json"

    var body: some View {
        Group {
            if store.session == nil {
                LoginView()
            } else {
                MainTabView()
            }
        }
        .alert(
            "Доступно обновление \(store.availableUpdateVersion ?? "")",
            isPresented: Binding(
                get: { store.availableUpdateVersion != nil && store.availableUpdateIpaUrl != nil },
                set: { if !$0 { store.availableUpdateVersion = nil } }
            )
        ) {
            if let ipa = store.availableUpdateIpaUrl {
                let encodedIpa = ipa.absoluteString.addingPercentEncoding(withAllowedCharacters: .urlQueryAllowed) ?? ipa.absoluteString
                let encodedSrc = sourceUrl.addingPercentEncoding(withAllowedCharacters: .urlQueryAllowed) ?? sourceUrl
                if let trollUrl = URL(string: "apple-magnifier://install?url=\(encodedIpa)"),
                   UIApplication.shared.canOpenURL(trollUrl) {
                    Button("Обновить через TrollStore") { openURL(trollUrl) }
                }
                if let sideUrl = URL(string: "sidestore://source?url=\(encodedSrc)"),
                   UIApplication.shared.canOpenURL(sideUrl) {
                    Button("Открыть в SideStore") { openURL(sideUrl) }
                }
                if let altUrl = URL(string: "altstore://source?url=\(encodedSrc)"),
                   UIApplication.shared.canOpenURL(altUrl) {
                    Button("Открыть в AltStore") { openURL(altUrl) }
                }
                Button("Скачать .IPA") { openURL(ipa) }
            }
            Button("Позже", role: .cancel) {
                store.availableUpdateVersion = nil
            }
        } message: {
            Text("Выберите способ установки новой версии без удаления приложения.")
        }
    }
}

private struct MainTabView: View {
    @EnvironmentObject private var store: DiaryStore

    private var upcomingWeekHomeworkCount: Int {
        let fmt = DateFormatter()
        fmt.dateFormat = "yyyy-MM-dd"
        let today = fmt.string(from: Date())
        let weekEnd = fmt.string(from: Calendar.current.date(byAdding: .day, value: 7, to: Date()) ?? Date())
        return store.homework.filter {
            !$0.isCompleted && !$0.dueDate.isEmpty && $0.dueDate >= today && $0.dueDate <= weekEnd
        }.count
    }

    var body: some View {
        TabView {
            ScheduleView()
                .tabItem {
                    Label("Расписание", systemImage: "calendar")
                }

            GradesView()
                .tabItem {
                    Label("Оценки", systemImage: "rosette")
                }

            HomeworkView()
                .tabItem {
                    Label("Задания", systemImage: "doc.text")
                }
                .badge(upcomingWeekHomeworkCount)

            ProfileView()
                .tabItem {
                    Label("Профиль", systemImage: "person.circle")
                }
        }
    }
}
