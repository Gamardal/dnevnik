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

    var body: some View {
        if store.session == nil {
            LoginView()
        } else {
            MainTabView()
        }
    }
}

private struct MainTabView: View {
    @EnvironmentObject private var store: DiaryStore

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
                .badge(store.homework.filter { !$0.isCompleted }.count)

            ProfileView()
                .tabItem {
                    Label("Профиль", systemImage: "person.circle")
                }
        }
    }
}
