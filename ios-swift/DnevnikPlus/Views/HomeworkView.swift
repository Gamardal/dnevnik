import QuickLook
import SwiftUI
import UniformTypeIdentifiers

struct HomeworkView: View {
    @EnvironmentObject private var store: DiaryStore
    @State private var filter: HwFilter = .all
    @State private var showAllMonths = false
    @State private var previewURL: URL?

    private var currentMonthPrefix: String {
        let fmt = DateFormatter()
        fmt.dateFormat = "yyyy-MM"
        return fmt.string(from: Date())
    }

    private var currentMonthName: String {
        let fmt = DateFormatter()
        fmt.locale = Locale(identifier: "ru_RU")
        fmt.dateFormat = "LLLL"
        return fmt.string(from: Date()).capitalized
    }
    @State private var errorMessage: String?
    @State private var uploadTargetHwId: String?
    @State private var showFileImporter = false

    enum HwFilter: String, CaseIterable, Identifiable {
        case all = "Все"
        case pending = "Осталось"
        case files = "С файлами"
        case done = "Выполнено"

        var id: String { rawValue }
    }

    private var filteredItems: [HomeworkItem] {
        // When user selects "С файлами", always show across the whole semester so no files are hidden
        let base = (showAllMonths || filter == .files)
            ? store.homework
            : store.homework.filter { $0.dueDate.hasPrefix(currentMonthPrefix) || $0.dateAssigned.hasPrefix(currentMonthPrefix) }
        switch filter {
        case .all: return base
        case .pending: return base.filter { !$0.isCompleted }
        case .files: return base.filter { !$0.attachments.isEmpty }
        case .done: return base.filter { $0.isCompleted }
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
                                                Image(systemName: isDownloaded ? (isImage ? "photo.fill" : "doc.fill") : (isImage ? "photo" : "doc"))
                                                    .foregroundStyle(isDownloaded ? .green : .blue)
                                                VStack(alignment: .leading, spacing: 2) {
                                                    HStack(spacing: 6) {
                                                        if !extBadge.isEmpty {
                                                            Text(extBadge)
                                                                .font(.system(size: 10, weight: .heavy))
                                                                .padding(.horizontal, 5)
                                                                .padding(.vertical, 2)
                                                                .background((isDownloaded ? Color.green : Color.blue).opacity(0.18))
                                                                .foregroundStyle(isDownloaded ? .green : .blue)
                                                                .clipShape(RoundedRectangle(cornerRadius: 4))
                                                        }
                                                        Text(att.name)
                                                            .font(.caption.bold())
                                                            .foregroundStyle(isDownloaded ? .green : .blue)
                                                            .lineLimit(1)
                                                    }
                                                    Text("\(att.sizeLabel) • \(isDownloaded ? "Скачано — открыть" : "Нажмите чтобы скачать")")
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

                                // Upload / Send file to teacher
                                let isUploading = store.uploadingHwIds.contains(item.id)
                                let uploadedName = store.uploadedFiles[item.id]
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
            .toolbar {
                ToolbarItem(placement: .topBarTrailing) {
                    Button(showAllMonths ? "Весь семестр" : currentMonthName) {
                        showAllMonths.toggle()
                    }
                    .font(.subheadline.bold())
                }
            }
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
}
