import QuickLook
import SwiftUI
import UniformTypeIdentifiers

struct HomeworkView: View {
    @EnvironmentObject private var store: DiaryStore
    @State private var filter: HwFilter = .active
    @State private var selectedSubject: String? = nil
    @State private var previewURL: URL?
    @State private var errorMessage: String?
    @State private var uploadTargetHwId: String?
    @State private var showFileImporter = false

    enum HwFilter: String, CaseIterable, Identifiable {
        case active = "Актуальные"
        case files = "С файлами"
        case done = "Выполнено"
        case all = "Все"

        var id: String { rawValue }
    }

    private var todayStr: String {
        let fmt = DateFormatter()
        fmt.dateFormat = "yyyy-MM-dd"
        return fmt.string(from: Date())
    }

    private var weekEndStr: String {
        let fmt = DateFormatter()
        fmt.dateFormat = "yyyy-MM-dd"
        return fmt.string(from: Calendar.current.date(byAdding: .day, value: 7, to: Date()) ?? Date())
    }

    private var baseFilteredItems: [HomeworkItem] {
        let today = todayStr
        switch filter {
        case .all:
            return store.homework
        case .active:
            return store.homework.filter { !$0.isCompleted && ($0.dueDate >= today || $0.dueDate.isEmpty) }
        case .files:
            return store.homework.filter { !$0.attachments.isEmpty }
        case .done:
            return store.homework.filter { $0.isCompleted }
        }
    }

    private var availableSubjects: [String] {
        Array(Set(baseFilteredItems.map(\.subject).filter { !$0.isEmpty })).sorted()
    }

    private var filteredItems: [HomeworkItem] {
        guard let subj = selectedSubject, availableSubjects.contains(subj) else {
            return baseFilteredItems
        }
        return baseFilteredItems.filter { $0.subject == subj }
    }

    private var upcoming7Count: Int {
        let today = todayStr
        let weekEnd = weekEndStr
        return store.homework.filter { !$0.isCompleted && !$0.dueDate.isEmpty && $0.dueDate >= today && $0.dueDate <= weekEnd }.count
    }

    private var activeTotalCount: Int {
        let today = todayStr
        return store.homework.filter { !$0.isCompleted && ($0.dueDate >= today || $0.dueDate.isEmpty) }.count
    }

    private var groupedByDate: [(date: String, title: String, items: [HomeworkItem])] {
        let grouped = Dictionary(grouping: filteredItems) { $0.dueDate.isEmpty ? "Без срока" : $0.dueDate }
        let ascending = (filter == .active || filter == .files)
        let sortedKeys = grouped.keys.sorted { a, b in
            if a == "Без срока" { return false }
            if b == "Без срока" { return true }
            return ascending ? (a < b) : (a > b)
        }
        return sortedKeys.map { key in
            (date: key, title: formatDateHeader(key), items: grouped[key] ?? [])
        }
    }

    private func formatDateHeader(_ iso: String) -> String {
        let fmt = DateFormatter()
        fmt.dateFormat = "yyyy-MM-dd"
        let today = fmt.string(from: Date())
        let tomorrow = fmt.string(from: Calendar.current.date(byAdding: .day, value: 1, to: Date()) ?? Date())
        guard let d = fmt.date(from: iso) else { return iso }
        let outFmt = DateFormatter()
        outFmt.locale = Locale(identifier: "ru_RU")
        outFmt.dateFormat = "d MMMM, EE"
        let label = outFmt.string(from: d).capitalized
        if iso == today { return "Сегодня • \(label)" }
        if iso == tomorrow { return "Завтра • \(label)" }
        return label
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

                HStack {
                    Text("На 7 дней: \(upcoming7Count) • Всего актуальных: \(activeTotalCount)")
                        .font(.caption)
                        .foregroundStyle(.secondary)
                    Spacer()
                }
                .padding(.horizontal)

                if availableSubjects.count > 1 {
                    ScrollView(.horizontal, showsIndicators: false) {
                        HStack(spacing: 8) {
                            Button {
                                selectedSubject = nil
                            } label: {
                                Text("Все предметы")
                                    .font(.caption.bold())
                                    .padding(.horizontal, 10)
                                    .padding(.vertical, 6)
                                    .background(selectedSubject == nil ? Color.blue : Color(.secondarySystemGroupedBackground))
                                    .foregroundStyle(selectedSubject == nil ? .white : .primary)
                                    .clipShape(RoundedRectangle(cornerRadius: 10))
                            }
                            .buttonStyle(.plain)

                            ForEach(availableSubjects, id: \.self) { subj in
                                let isSel = selectedSubject == subj
                                Button {
                                    selectedSubject = isSel ? nil : subj
                                } label: {
                                    Text(subj)
                                        .font(.caption.bold())
                                        .lineLimit(1)
                                        .padding(.horizontal, 10)
                                        .padding(.vertical, 6)
                                        .background(isSel ? Color.blue : Color(.secondarySystemGroupedBackground))
                                        .foregroundStyle(isSel ? .white : .primary)
                                        .clipShape(RoundedRectangle(cornerRadius: 10))
                                }
                                .buttonStyle(.plain)
                            }
                        }
                        .padding(.horizontal)
                    }
                }

                if filteredItems.isEmpty {
                    Spacer()
                    VStack(spacing: 8) {
                        Image(systemName: "tray")
                            .font(.largeTitle)
                            .foregroundStyle(.secondary)
                        Text("Нет заданий")
                            .font(.headline)
                        Text("По выбранному фильтру заданий не найдено")
                            .font(.caption)
                            .foregroundStyle(.secondary)
                    }
                    Spacer()
                } else {
                    ScrollView {
                        LazyVStack(alignment: .leading, spacing: 14) {
                            ForEach(groupedByDate, id: \.date) { group in
                                VStack(alignment: .leading, spacing: 8) {
                                    Text(group.title)
                                        .font(.subheadline.bold())
                                        .foregroundStyle(.secondary)
                                        .padding(.horizontal, 4)

                                    ForEach(group.items) { item in
                                        homeworkCard(item)
                                    }
                                }
                            }
                        }
                        .padding(.horizontal)
                        .padding(.bottom, 20)
                    }
                }
            }
            .background(Color(.systemGroupedBackground))
            .navigationTitle("Задания")
            .quickLookPreview($previewURL)
            .fileImporter(
                isPresented: $showFileImporter,
                allowedContentTypes: [.item],
                allowsMultipleSelection: false
            ) { result in
                guard let hwId = uploadTargetHwId else { return }
                switch result {
                case .success(let urls):
                    if let url = urls.first {
                        Task {
                            do {
                                try await store.uploadHomeworkFile(homeworkId: hwId, fileURL: url)
                            } catch {
                                errorMessage = error.localizedDescription
                            }
                        }
                    }
                case .failure(let err):
                    errorMessage = err.localizedDescription
                }
            }
            .alert("Ошибка загрузки", isPresented: .constant(errorMessage != nil)) {
                Button("ОК") { errorMessage = nil }
            } message: {
                Text(errorMessage ?? "")
            }
        }
    }

    @ViewBuilder
    private func homeworkCard(_ item: HomeworkItem) -> some View {
        VStack(alignment: .leading, spacing: 10) {
            HStack(alignment: .top) {
                Button {
                    store.toggleHomeworkCompleted(id: item.id)
                } label: {
                    HStack(alignment: .top, spacing: 10) {
                        Image(systemName: item.isCompleted ? "checkmark.square.fill" : "square")
                            .font(.title3)
                            .foregroundStyle(item.isCompleted ? .green : .secondary)

                        VStack(alignment: .leading, spacing: 2) {
                            Text(item.subject)
                                .font(.headline)
                                .strikethrough(item.isCompleted)
                                .foregroundStyle(.primary)
                            if let topic = item.topic, !topic.isEmpty {
                                Text(topic)
                                    .font(.caption)
                                    .foregroundStyle(.secondary)
                                    .lineLimit(2)
                            }
                        }
                    }
                }
                .buttonStyle(.plain)

                Spacer()

                if !item.attachments.isEmpty {
                    Label("\(item.attachments.count)", systemImage: "paperclip")
                        .font(.caption.bold())
                        .foregroundStyle(.blue)
                        .padding(.horizontal, 8)
                        .padding(.vertical, 4)
                        .background(Color.blue.opacity(0.12))
                        .clipShape(RoundedRectangle(cornerRadius: 8))
                }
            }

            if !item.text.isEmpty {
                Text(item.text)
                    .font(.subheadline)
                    .foregroundStyle(.primary)
            }

            ForEach(item.attachments) { att in
                let isDownloading = store.downloadingIds.contains(att.id)
                let localUrl = store.downloadedFiles[att.id]
                let isDownloaded = localUrl != nil

                HStack(spacing: 8) {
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
                        let extBadge = URL(fileURLWithPath: att.name).pathExtension.uppercased()
                        let isImage = ["JPG", "JPEG", "PNG", "WEBP", "HEIC"].contains(extBadge)
                        HStack(spacing: 10) {
                            Image(systemName: isImage ? "photo.fill" : "doc.fill")
                                .foregroundStyle(.blue)
                            VStack(alignment: .leading, spacing: 2) {
                                Text(att.name)
                                    .font(.caption.bold())
                                    .foregroundStyle(.primary)
                                    .lineLimit(2)
                                Text("\(extBadge.isEmpty ? "ФАЙЛ" : extBadge) • \(att.sizeLabel)\(isDownloaded ? " • Скачано" : "")")
                                    .font(.caption2)
                                    .foregroundStyle(.secondary)
                            }
                            Spacer()
                            if isDownloading {
                                ProgressView()
                            } else {
                                Image(systemName: isDownloaded ? "eye.fill" : "arrow.down.circle.fill")
                                    .foregroundStyle(isDownloaded ? .green : .blue)
                            }
                        }
                        .padding(10)
                        .background((isDownloaded ? Color.green : Color.blue).opacity(0.1))
                        .clipShape(RoundedRectangle(cornerRadius: 12))
                    }
                    .buttonStyle(.plain)

                    if let localUrl {
                        ShareLink(item: localUrl) {
                            Image(systemName: "square.and.arrow.up")
                                .padding(10)
                                .background(Color.green.opacity(0.12))
                                .foregroundStyle(.green)
                                .clipShape(RoundedRectangle(cornerRadius: 12))
                        }
                    }
                }
            }

            let isUploading = store.uploadingHwIds.contains(item.id)
            let uploadedName = store.uploadedFiles[item.id]
            if item.attachStatus == "required" {
                Label("Можно / нужно прикрепить файл", systemImage: "paperclip.circle.fill")
                    .font(.caption2.bold())
                    .foregroundStyle(.indigo)
            } else if item.attachStatus == "none" {
                Label("Прикрепление файла не требуется", systemImage: "minus.circle")
                    .font(.caption2)
                    .foregroundStyle(.secondary)
            }
            if item.attachStatus != "none" || uploadedName != nil {
                Button {
                    uploadTargetHwId = item.id
                    showFileImporter = true
                } label: {
                    HStack(spacing: 8) {
                        if isUploading {
                            ProgressView()
                        } else {
                            Image(systemName: uploadedName != nil ? "checkmark.circle.fill" : "paperclip.badge.ellipsis")
                        }
                        Text(uploadedName != nil ? "Отправлено: \(uploadedName!)" : "Прикрепить и отправить файл")
                            .font(.caption.bold())
                    }
                    .foregroundStyle(uploadedName != nil ? .green : .indigo)
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 9)
                    .background((uploadedName != nil ? Color.green : Color.indigo).opacity(0.1))
                    .clipShape(RoundedRectangle(cornerRadius: 10))
                }
                .buttonStyle(.plain)
                .disabled(isUploading)
            }
        }
        .padding(14)
        .background(Color(.secondarySystemGroupedBackground))
        .clipShape(RoundedRectangle(cornerRadius: 16))
    }
}
