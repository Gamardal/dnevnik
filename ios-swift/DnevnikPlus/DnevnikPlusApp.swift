import SwiftUI

@main
struct DnevnikPlusApp: App {
    @StateObject private var store = DiaryStore()
    @Environment(\.scenePhase) private var scenePhase

    var body: some Scene {
        WindowGroup {
            RootView()
                .environmentObject(store)
                .onChange(of: scenePhase) { phase in
                    if phase == .active, store.session != nil {
                        store.refresh()
                    }
                }
        }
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
