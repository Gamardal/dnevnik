import QuickLook
import SwiftUI

struct HomeworkView: View {
    @EnvironmentObject private var store: DiaryStore
    @State private var filter: HwFilter = .all
    @State private var previewURL: URL?
    @State private var errorMessage: String?

    enum HwFilter: String, CaseIterable, Identifiable {
        case all = "Все"
        case pending = "Осталось"
        case files = "С файлами"
        case done = "Выполнено"

        var id: String { rawValue }
    }

    private var filteredItems: [HomeworkItem] {
        switch filter {
        case .all: return store.homework
        case .pending: return store.homework.filter { !$0.isCompleted }
        case .files: return store.homework.filter { !$0.attachments.isEmpty }
        case .done: return store.homework.filter { $0.isCompleted }
        }
    }

    var body: some View {
        NavigationStack {
            VStack(spacing: 10) {
                Picker("Фильтр", selection: $filter) {
                    ForEach(HwFilter.allCases) { f in
                        Text(f.rawValue).tag(f)
                    }
                }
                .pickerStyle(.segmented)
                .padding(.horizontal)

                ScrollView {
                    LazyVStack(spacing: 10) {
                        ForEach(filteredItems) { item in
                            VStack(alignment: .leading, spacing: 10) {
                                HStack {
                                    Button {
                                        store.toggleHomeworkCompleted(id: item.id)
                                    } label: {
                                        HStack(spacing: 10) {
                                            Image(systemName: item.isCompleted ? "checkmark.square.fill" : "square")
                                                .font(.title3)
                                                .foregroundStyle(item.isCompleted ? .green : .secondary)

                                            VStack(alignment: .leading, spacing: 2) {
                                                Text(item.subject)
                                                    .font(.headline)
                                                    .strikethrough(item.isCompleted)
                                                    .foregroundStyle(.primary)
                                                if let teacher = item.teacher {
                                                    Text(teacher)
                                                        .font(.caption)
                                                        .foregroundStyle(.secondary)
                                                }
                                            }
                                        }
                                    }
                                    .buttonStyle(.plain)

                                    Spacer()

                                    Label("до \(String(item.dueDate.suffix(5)))", systemImage: "clock")
                                        .font(.caption)
                                        .foregroundStyle(.secondary)
                                        .padding(.horizontal, 8)
                                        .padding(.vertical, 4)
                                        .background(Color(.tertiarySystemFill))
                                        .clipShape(RoundedRectangle(cornerRadius: 8))
                                }

                                Text(item.text)
                                    .font(.subheadline)
                                    .foregroundStyle(.secondary)

                                ForEach(item.attachments) { att in
                                    let isDownloading = store.downloadingIds.contains(att.id)
                                    let isDownloaded = store.downloadedFiles[att.id] != nil

                                    Button {
                                        Task {
                                            do {
                                                let url = try await store.downloadAttachment(att)
                                                previewURL = url
                                            } catch {
                                                errorMessage = error.localizedDescription
                                            }
                                        }
                                    } label: {
                                        HStack(spacing: 10) {
                                            Image(systemName: isDownloaded ? "doc.fill" : "doc")
                                                .foregroundStyle(isDownloaded ? .green : .blue)
                                            VStack(alignment: .leading, spacing: 2) {
                                                Text(att.name)
                                                    .font(.caption.bold())
                                                    .foregroundStyle(isDownloaded ? .green : .blue)
                                                    .lineLimit(1)
                                                Text("\(att.sizeLabel) • \(isDownloaded ? "Скачано — нажмите чтобы открыть" : "Нажмите чтобы скачать")")
                                                    .font(.caption2)
                                                    .foregroundStyle(.secondary)
                                            }
                                            Spacer()
                                            if isDownloading {
                                                ProgressView()
                                            } else {
                                                Image(systemName: isDownloaded ? "arrow.up.forward.app" : "icloud.and.arrow.down")
                                                    .foregroundStyle(isDownloaded ? .green : .blue)
                                            }
                                        }
                                        .padding(10)
                                        .background((isDownloaded ? Color.green : Color.blue).opacity(0.1))
                                        .clipShape(RoundedRectangle(cornerRadius: 12))
                                    }
                                    .buttonStyle(.plain)
                                }
                            }
                            .padding(14)
                            .background(Color(.secondarySystemGroupedBackground))
                            .clipShape(RoundedRectangle(cornerRadius: 16))
                        }
                    }
                    .padding(.horizontal)
                    .padding(.bottom, 20)
                }
            }
            .background(Color(.systemGroupedBackground))
            .navigationTitle("Задания")
            .quickLookPreview($previewURL)
            .alert("Ошибка загрузки", isPresented: .constant(errorMessage != nil)) {
                Button("ОК") { errorMessage = nil }
            } message: {
                Text(errorMessage ?? "")
            }
        }
    }
}
