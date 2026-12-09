import QuickLook
import SwiftUI
import WebKit

struct ScheduleView: View {
    @EnvironmentObject private var store: DiaryStore
    @State private var selectedIndex = 0
    @State private var showPortalSheet = false
    @State private var previewURL: URL?
    @State private var selectedLesson: Lesson?

    private var todayIso: String {
        let fmt = DateFormatter()
        fmt.dateFormat = "yyyy-MM-dd"
        return fmt.string(from: Date())
    }

    private func shortMonth(for iso: String) -> String {
        let isoFmt = DateFormatter()
        isoFmt.dateFormat = "yyyy-MM-dd"
        guard let d = isoFmt.date(from: iso) else { return "" }
        let mFmt = DateFormatter()
        mFmt.locale = Locale(identifier: "ru_RU")
        mFmt.dateFormat = "LLL"
        return mFmt.string(from: d).replacingOccurrences(of: ".", with: "").lowercased()
    }

    private func fullDayTitle(for day: DaySchedule) -> String {
        let isoFmt = DateFormatter()
        isoFmt.dateFormat = "yyyy-MM-dd"
        guard let d = isoFmt.date(from: day.date) else { return day.dayOfWeek }
        let outFmt = DateFormatter()
        outFmt.locale = Locale(identifier: "ru_RU")
        outFmt.dateFormat = "EEEE, d MMMM"
        return outFmt.string(from: d).capitalized
    }

    private func selectTodayOrNearest() {
        guard !store.schedule.isEmpty else { return }
        let today = todayIso
        if let exact = store.schedule.firstIndex(where: { $0.date == today }) {
            selectedIndex = exact
        } else if let upcoming = store.schedule.firstIndex(where: { $0.date >= today }) {
            selectedIndex = upcoming
        } else {
            selectedIndex = store.schedule.count - 1
        }
    }

    private var activeDay: DaySchedule? {
        guard store.schedule.indices.contains(selectedIndex) else {
            return store.schedule.first
        }
        return store.schedule[selectedIndex]
    }

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 14) {
                    if let session = store.session {
                        HStack {
                            Text("\(session.studentName) • \(session.regionName)")
                                .font(.footnote)
                                .foregroundStyle(.secondary)
                            Spacer()
                            Text(session.isDemo ? "ДЕМО" : "ЕСИА")
                                .font(.caption2.bold())
                                .padding(.horizontal, 8)
                                .padding(.vertical, 4)
                                .background(Color.blue.opacity(0.12))
                                .foregroundStyle(.blue)
                                .clipShape(RoundedRectangle(cornerRadius: 8))
                        }
                        .padding(.horizontal)
                    }

                    ScrollViewReader { proxy in
                        ScrollView(.horizontal, showsIndicators: false) {
                            HStack(spacing: 8) {
                                ForEach(Array(store.schedule.enumerated()), id: \.element.id) { index, day in
                                    let isSelected = index == selectedIndex
                                    let hasGrades = day.lessons.contains { !$0.grades.isEmpty }
                                    Button {
                                        selectedIndex = index
                                    } label: {
                                        let monthLabel = shortMonth(for: day.date)
                                        VStack(spacing: 1) {
                                            Text(day.shortDay)
                                                .font(.caption2.bold())
                                                .foregroundStyle(isSelected ? .white.opacity(0.85) : .secondary)
                                            Text(String(day.date.suffix(2)))
                                                .font(.title3.bold())
                                                .foregroundStyle(isSelected ? .white : .primary)
                                            if !monthLabel.isEmpty {
                                                Text(monthLabel)
                                                    .font(.system(size: 10, weight: .semibold))
                                                    .foregroundStyle(isSelected ? .white.opacity(0.85) : .secondary)
                                            }
                                            Circle()
                                                .fill(hasGrades ? (isSelected ? Color.white : Color.green) : Color.clear)
                                                .frame(width: 5, height: 5)
                                                .padding(.top, 1)
                                        }
                                        .frame(width: 58, height: 74)
                                        .background(isSelected ? Color.blue : Color(.secondarySystemGroupedBackground))
                                        .clipShape(RoundedRectangle(cornerRadius: 16))
                                    }
                                    .buttonStyle(.plain)
                                    .id(index)
                                }
                            }
                            .padding(.horizontal)
                        }
                        .onChange(of: selectedIndex) { newIdx in
                            withAnimation { proxy.scrollTo(newIdx, anchor: .center) }
                        }
                        .onAppear {
                            proxy.scrollTo(selectedIndex, anchor: .center)
                        }
                    }

                    if store.isLoadingData {
                        ProgressView("Загрузка расписания...")
                            .frame(maxWidth: .infinity)
                            .padding()
                    }

                    if let error = store.loadError {
                        VStack(alignment: .leading, spacing: 8) {
                            Text(error)
                                .font(.footnote)
                                .foregroundStyle(.red)
                            HStack {
                                Button("Обновить") { store.refresh() }
                                    .buttonStyle(.bordered)
                                Button("Открыть портал") { showPortalSheet = true }
                                    .buttonStyle(.borderedProminent)
                            }
                        }
                        .padding()
                        .background(Color.red.opacity(0.08))
                        .clipShape(RoundedRectangle(cornerRadius: 14))
                        .padding(.horizontal)
                    }

                    if let day = activeDay {
                        HStack {
                            Text(fullDayTitle(for: day))
                                .font(.headline)
                            Spacer()
                            Text("\(day.lessons.count) уроков")
                                .font(.footnote)
                                .foregroundStyle(.secondary)
                        }
                        .padding(.horizontal)

                        VStack(spacing: 10) {
                            ForEach(day.lessons) { lesson in
                                VStack(alignment: .leading, spacing: 8) {
                                    HStack {
                                        Text("\(lesson.number)")
                                            .font(.caption.bold())
                                            .frame(width: 24, height: 24)
                                            .background(Color(.tertiarySystemFill))
                                            .clipShape(RoundedRectangle(cornerRadius: 7))

                                        Text("\(lesson.startTime) – \(lesson.endTime)")
                                            .font(.footnote.bold())
                                            .foregroundStyle(.secondary)

                                        Spacer()

                                        Label("каб. \(lesson.room)", systemImage: "mappin.and.ellipse")
                                            .font(.caption)
                                            .foregroundStyle(.secondary)
                                            .padding(.horizontal, 8)
                                            .padding(.vertical, 4)
                                            .background(Color(.tertiarySystemFill))
                                            .clipShape(RoundedRectangle(cornerRadius: 8))
                                    }

                                    HStack(alignment: .center) {
                                        VStack(alignment: .leading, spacing: 2) {
                                            Text(lesson.subject)
                                                .font(.headline)
                                            Text(lesson.teacher)
                                                .font(.caption)
                                                .foregroundStyle(.secondary)
                                        }
                                        Spacer()
                                        HStack(spacing: 6) {
                                            ForEach(lesson.grades) { g in
                                                let color = GradeUtils.gradeColor(g.value)
                                                HStack(alignment: .lastTextBaseline, spacing: 2) {
                                                    Text("\(g.value)")
                                                        .font(.headline.bold())
                                                    Text("×\(g.weight)")
                                                        .font(.caption2.bold())
                                                }
                                                .foregroundStyle(color)
                                                .padding(.horizontal, 9)
                                                .padding(.vertical, 5)
                                                .background(color.opacity(0.14))
                                                .clipShape(RoundedRectangle(cornerRadius: 9))
                                            }
                                        }
                                    }

                                    if let topic = lesson.topic {
                                        Text("Тема: \(topic)")
                                            .font(.footnote)
                                            .foregroundStyle(.secondary)
                                    }

                                    if let hw = lesson.homeworkSummary, !hw.isEmpty {
                                        HStack(alignment: .top, spacing: 6) {
                                            Image(systemName: "book")
                                                .font(.caption)
                                                .padding(.top, 2)
                                            Text("ДЗ: \(hw)")
                                                .font(.caption.bold())
                                                .lineLimit(3)
                                                .fixedSize(horizontal: false, vertical: true)
                                            Spacer()
                                            if lesson.hasAttachments {
                                                Image(systemName: "paperclip")
                                                    .font(.caption)
                                            }
                                        }
                                        .foregroundStyle(.blue)
                                        .padding(.horizontal, 10)
                                        .padding(.vertical, 8)
                                        .background(Color.blue.opacity(0.1))
                                        .clipShape(RoundedRectangle(cornerRadius: 10))
                                    }

                                    ForEach(lesson.attachments) { att in
                                        let isDownloading = store.downloadingIds.contains(att.id)
                                        let isDownloaded = store.downloadedFiles[att.id] != nil
                                        Button {
                                            Task {
                                                if let url = try? await store.downloadAttachment(att) {
                                                    previewURL = url
                                                }
                                            }
                                        } label: {
                                            HStack(spacing: 8) {
                                                Image(systemName: "doc.fill")
                                                    .font(.caption)
                                                    .foregroundStyle(isDownloaded ? .green : .blue)
                                                VStack(alignment: .leading, spacing: 1) {
                                                    Text(att.name)
                                                        .font(.caption.bold())
                                                        .foregroundStyle(.primary)
                                                        .lineLimit(1)
                                                    Text(att.sizeLabel)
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
                                            .padding(.horizontal, 10)
                                            .padding(.vertical, 7)
                                            .background((isDownloaded ? Color.green : Color.blue).opacity(0.08))
                                            .clipShape(RoundedRectangle(cornerRadius: 10))
                                        }
                                        .buttonStyle(.plain)
                                    }
                                }
                                .padding(14)
                                .background(Color(.secondarySystemGroupedBackground))
                                .clipShape(RoundedRectangle(cornerRadius: 16))
                                .contentShape(Rectangle())
                                .onTapGesture {
                                    selectedLesson = lesson
                                }
                            }
                        }
                        .padding(.horizontal)
                    } else if !store.isLoadingData && store.loadError == nil {
                        VStack(spacing: 12) {
                            Text("Расписание пока пустое")
                                .font(.headline)
                            Text("Нажмите «Обновить» или откройте портал с вашей сессией Госуслуг.")
                                .font(.footnote)
                                .foregroundStyle(.secondary)
                                .multilineTextAlignment(.center)
                            HStack {
                                Button("Обновить") { store.refresh() }
                                    .buttonStyle(.bordered)
                                if store.session?.isDemo == false {
                                    Button("Открыть портал") { showPortalSheet = true }
                                        .buttonStyle(.borderedProminent)
                                }
                            }
                        }
                        .frame(maxWidth: .infinity)
                        .padding(24)
                    }
                }
                .padding(.vertical, 10)
            }
            .background(Color(.systemGroupedBackground))
            .navigationTitle("Расписание")
            .toolbar {
                if !store.schedule.isEmpty {
                    ToolbarItem(placement: .topBarTrailing) {
                        Button("Сегодня") {
                            selectTodayOrNearest()
                        }
                        .font(.subheadline.bold())
                    }
                }
            }
            .onAppear { selectTodayOrNearest() }
            .onChange(of: store.schedule.count) { _ in selectTodayOrNearest() }
            .quickLookPreview($previewURL)
            .sheet(item: $selectedLesson) { lesson in
                LessonDetailSheet(lesson: lesson, previewURL: $previewURL)
            }
            .sheet(isPresented: $showPortalSheet) {
                LivePortalSheet()
            }
        }
    }
}

private struct LessonDetailSheet: View {
    let lesson: Lesson
    @Binding var previewURL: URL?
    @Environment(\.dismiss) private var dismiss
    @EnvironmentObject private var store: DiaryStore

    var body: some View {
        NavigationStack {
            ScrollView {
                VStack(alignment: .leading, spacing: 14) {
                    VStack(alignment: .leading, spacing: 4) {
                        Text(lesson.subject)
                            .font(.title2.bold())
                        Text("\(lesson.number) урок • \(lesson.startTime) – \(lesson.endTime) • каб. \(lesson.room)")
                            .font(.caption)
                            .foregroundStyle(.secondary)
                        if !lesson.teacher.isEmpty {
                            Text("Преподаватель: \(lesson.teacher)")
                                .font(.caption)
                                .foregroundStyle(.secondary)
                        }
                    }

                    if let topic = lesson.topic, !topic.isEmpty {
                        VStack(alignment: .leading, spacing: 4) {
                            Text("Тема урока")
                                .font(.caption.bold())
                                .foregroundStyle(.secondary)
                            Text(topic)
                                .font(.subheadline)
                        }
                        .padding(12)
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .background(Color(.secondarySystemGroupedBackground))
                        .clipShape(RoundedRectangle(cornerRadius: 14))
                    }

                    VStack(alignment: .leading, spacing: 6) {
                        Text("Домашнее задание")
                            .font(.caption.bold())
                            .foregroundStyle(.blue)
                        Text((lesson.homeworkSummary?.isEmpty == false ? lesson.homeworkSummary : nil) ?? "Нет домашнего задания")
                            .font(.subheadline)
                    }
                    .padding(12)
                    .frame(maxWidth: .infinity, alignment: .leading)
                    .background(Color.blue.opacity(0.1))
                    .clipShape(RoundedRectangle(cornerRadius: 14))

                    if !lesson.attachments.isEmpty {
                        VStack(alignment: .leading, spacing: 8) {
                            Text("Прикреплённые файлы (\(lesson.attachments.count))")
                                .font(.headline)
                            ForEach(lesson.attachments) { att in
                                let isDownloading = store.downloadingIds.contains(att.id)
                                let isDownloaded = store.downloadedFiles[att.id] != nil
                                Button {
                                    Task {
                                        if let url = try? await store.downloadAttachment(att) {
                                            dismiss()
                                            DispatchQueue.main.asyncAfter(deadline: .now() + 0.3) {
                                                previewURL = url
                                            }
                                        }
                                    }
                                } label: {
                                    HStack(spacing: 10) {
                                        Image(systemName: "doc.fill")
                                            .foregroundStyle(isDownloaded ? .green : .blue)
                                        VStack(alignment: .leading, spacing: 2) {
                                            Text(att.name)
                                                .font(.caption.bold())
                                                .foregroundStyle(.primary)
                                                .lineLimit(2)
                                            Text(att.sizeLabel)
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
                                    .background(Color(.secondarySystemGroupedBackground))
                                    .clipShape(RoundedRectangle(cornerRadius: 12))
                                }
                                .buttonStyle(.plain)
                            }
                        }
                    }
                }
                .padding()
            }
            .background(Color(.systemGroupedBackground))
            .navigationTitle("Урок")
            .navigationBarTitleDisplayMode(.inline)
            .toolbar {
                ToolbarItem(placement: .cancellationAction) {
                    Button("Закрыть") { dismiss() }
                }
            }
        }
    }
}

private struct LivePortalSheet: View {
    @Environment(\.dismiss) private var dismiss
    @EnvironmentObject private var store: DiaryStore

    var body: some View {
        NavigationStack {
            PortalWebView(url: URL(string: store.session?.serverUrl ?? "https://dnevnik.ru/userfeed") ?? URL(string: "https://dnevnik.ru/userfeed")!)
                .navigationTitle("Портал")
                .navigationBarTitleDisplayMode(.inline)
                .toolbar {
                    ToolbarItem(placement: .cancellationAction) {
                        Button("Готово") {
                            WKWebsiteDataStore.default().httpCookieStore.getAllCookies { cookies in
                                let header = cookies.map { "\($0.name)=\($0.value)" }.joined(separator: "; ")
                                DispatchQueue.main.async {
                                    if !header.isEmpty, let cur = store.session {
                                        let updated = AuthSession(
                                            systemId: cur.systemId,
                                            regionName: cur.regionName,
                                            serverUrl: cur.serverUrl,
                                            accessToken: cur.accessToken,
                                            cookies: header,
                                            studentName: cur.studentName,
                                            schoolName: cur.schoolName,
                                            className: cur.className,
                                            isDemo: cur.isDemo
                                        )
                                        store.login(session: updated)
                                    }
                                    dismiss()
                                }
                            }
                        }
                    }
                }
        }
    }
}

private struct PortalWebView: UIViewRepresentable {
    let url: URL
    func makeUIView(context: Context) -> WKWebView {
        let webView = WKWebView()
        webView.load(URLRequest(url: url))
        return webView
    }
    func updateUIView(_ uiView: WKWebView, context: Context) {}
}
