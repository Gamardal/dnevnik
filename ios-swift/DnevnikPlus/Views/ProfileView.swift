import SwiftUI

struct ProfileView: View {
    @EnvironmentObject private var store: DiaryStore

    private let legend: [(Int, String, String, Color)] = [
        (1, "×1 Обычная", "Домашнее задание, ответ на уроке", .secondary),
        (2, "×2 Повышенная", "Самостоятельная или проверочная работа", .blue),
        (3, "×3 Важная работа", "Лабораторная, аудирование, проект", .orange),
        (4, "×4 Контрольная", "Контрольная работа, диктант, сочинение", .red),
        (5, "×5 Итоговая / КР", "Итоговая контрольная или четвертной зачёт", .red),
    ]

    var body: some View {
        NavigationStack {
            List {
                if let session = store.session {
                    Section("Ученик") {
                        HStack(spacing: 12) {
                            Image(systemName: "person.fill")
                                .font(.title2)
                                .foregroundStyle(.blue)
                                .frame(width: 48, height: 48)
                                .background(Color.blue.opacity(0.12))
                                .clipShape(RoundedRectangle(cornerRadius: 14))

                            VStack(alignment: .leading, spacing: 2) {
                                Text(session.studentName)
                                    .font(.headline)
                                Text("\(session.schoolName) • \(session.className)")
                                    .font(.caption)
                                    .foregroundStyle(.secondary)
                            }
                        }
                        LabeledContent("Регион / система", value: session.regionName)
                        LabeledContent("Авторизация", value: session.isDemo ? "Демо-режим" : "Госуслуги (ЕСИА)")
                        LabeledContent("Скачано файлов", value: "\(store.downloadedFiles.count)")
                    }
                }

                Section("Как работает важность оценок") {
                    ForEach(legend, id: \.0) { item in
                        VStack(alignment: .leading, spacing: 4) {
                            Text(item.1)
                                .font(.caption.bold())
                                .foregroundStyle(item.3)
                                .padding(.horizontal, 8)
                                .padding(.vertical, 3)
                                .background(item.3.opacity(0.14))
                                .clipShape(RoundedRectangle(cornerRadius: 6))
                            Text(item.2)
                                .font(.caption)
                                .foregroundStyle(.secondary)
                        }
                        .padding(.vertical, 2)
                    }
                }

                if store.session?.isDemo != true {
                    Section("Уведомления") {
                        Toggle(
                            "Расписание на завтра (в 20:00)",
                            isOn: Binding(
                                get: { store.tomorrowReminderEnabled },
                                set: { store.setTomorrowReminderEnabled($0) }
                            )
                        )
                    }
                }

                Section("Обновления (TrollStore / AltStore / SideStore)") {
                    let version = Bundle.main.infoDictionary?["CFBundleShortVersionString"] as? String ?? "1.0.9"
                    LabeledContent("Версия", value: "v\(version)")
                    Button {
                        Task { await store.checkForUpdates() }
                    } label: {
                        Label("Проверить обновления сейчас", systemImage: "arrow.clockwise.circle")
                    }
                    let latestIpa = "https://github.com/Gamardal/dnevnik/releases/latest/download/DnevnikPlus-iOS-unsigned.ipa"
                    let srcUrl = "https://raw.githubusercontent.com/Gamardal/dnevnik/main/altstore-source.json"
                    if let trollUrl = URL(string: "apple-magnifier://install?url=\(latestIpa)") {
                        Link(destination: trollUrl) {
                            Label("Установить / обновить через TrollStore", systemImage: "bolt.shield")
                        }
                    }
                    if let sideUrl = URL(string: "sidestore://source?url=\(srcUrl)") {
                        Link(destination: sideUrl) {
                            Label("Добавить источник в SideStore", systemImage: "plus.app")
                        }
                    }
                    if let altUrl = URL(string: "altstore://source?url=\(srcUrl)") {
                        Link(destination: altUrl) {
                            Label("Добавить источник в AltStore", systemImage: "square.stack.3d.up")
                        }
                    }
                    Link(destination: URL(string: "https://github.com/Gamardal/dnevnik/releases/latest")!) {
                        Label("Открыть GitHub Releases", systemImage: "arrow.down.circle")
                    }
                }

                Section {
                    Button(role: .destructive) {
                        store.logout()
                    } label: {
                        Label("Сменить регион или выйти", systemImage: "rectangle.portrait.and.arrow.right")
                    }
                }
            }
            .navigationTitle("Профиль")
        }
    }
}
