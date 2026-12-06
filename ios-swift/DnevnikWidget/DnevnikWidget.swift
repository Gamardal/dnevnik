import Security
import SwiftUI
import WidgetKit

struct SharedWidgetLesson: Codable {
    let subject: String
    let startTime: String
    let endTime: String
}

struct SharedWidgetDay: Codable {
    let date: String
    let dayTitle: String
    let lessons: [SharedWidgetLesson]
}

struct SharedWidgetPayload: Codable {
    let weightedAvg: String
    let days: [SharedWidgetDay]
}

struct DiaryWidgetEntry: TimelineEntry {
    let date: Date
    let dayTitle: String
    let nextSubject: String
    let nextTime: String
    let lessonsCount: Int
    let weightedAverage: String
    let extraLines: [String]
}

struct DiaryWidgetProvider: TimelineProvider {
    private let suiteName = "group.ru.dnevnikplus.app"

    func placeholder(in context: Context) -> DiaryWidgetEntry {
        DiaryWidgetEntry(
            date: Date(),
            dayTitle: "Понедельник",
            nextSubject: "ОАиП",
            nextTime: "09:15 – 10:40",
            lessonsCount: 5,
            weightedAverage: "4.02",
            extraLines: ["10:50 ТВиМС", "13:05 УП ПМ.01"]
        )
    }

    func getSnapshot(in context: Context, completion: @escaping (DiaryWidgetEntry) -> Void) {
        let entries = buildTimelineEntries(from: Date())
        completion(entries.first ?? placeholder(in: context))
    }

    func getTimeline(in context: Context, completion: @escaping (Timeline<DiaryWidgetEntry>) -> Void) {
        let now = Date()
        let entries = buildTimelineEntries(from: now)
        let nextRefresh = Calendar.current.date(byAdding: .minute, value: 30, to: now) ?? now.addingTimeInterval(1800)
        completion(Timeline(entries: entries, policy: .after(nextRefresh)))
    }

    private func loadPayload() -> SharedWidgetPayload? {
        if let containerURL = FileManager.default.containerURL(forSecurityApplicationGroupIdentifier: suiteName) {
            let fileURL = containerURL.appendingPathComponent("widget_snapshot.json")
            if let data = try? Data(contentsOf: fileURL),
               let payload = try? JSONDecoder().decode(SharedWidgetPayload.self, from: data) {
                return payload
            }
        }
        if let data = UserDefaults(suiteName: suiteName)?.data(forKey: "widget.payload.json"),
           let payload = try? JSONDecoder().decode(SharedWidgetPayload.self, from: data) {
            return payload
        }
        let query: [String: Any] = [
            kSecClass as String: kSecClassGenericPassword,
            kSecAttrService as String: "ru.dnevnikplus.widget",
            kSecAttrAccount as String: "snapshot",
            kSecReturnData as String: true,
            kSecMatchLimit as String: kSecMatchLimitOne,
        ]
        var result: AnyObject?
        if SecItemCopyMatching(query as CFDictionary, &result) == errSecSuccess,
           let data = result as? Data,
           let payload = try? JSONDecoder().decode(SharedWidgetPayload.self, from: data) {
            return payload
        }
        return nil
    }

    private func buildTimelineEntries(from now: Date) -> [DiaryWidgetEntry] {
        guard let payload = loadPayload(), !payload.days.isEmpty else {
            let defaults = UserDefaults(suiteName: suiteName)
            let dayTitle = defaults?.string(forKey: "widget.dayTitle") ?? "Дневник+"
            let nextSubject = defaults?.string(forKey: "widget.nextSubject") ?? "Откройте приложение"
            let nextTime = defaults?.string(forKey: "widget.nextTime") ?? ""
            let lessonsCount = defaults?.integer(forKey: "widget.lessonsCount") ?? 0
            let avg = defaults?.string(forKey: "widget.weightedAvg") ?? "—"
            return [
                DiaryWidgetEntry(
                    date: now,
                    dayTitle: dayTitle,
                    nextSubject: nextSubject,
                    nextTime: nextTime,
                    lessonsCount: lessonsCount,
                    weightedAverage: avg,
                    extraLines: []
                )
            ]
        }

        let dateFmt = DateFormatter()
        dateFmt.dateFormat = "yyyy-MM-dd"
        let todayStr = dateFmt.string(from: now)

        let dtFmt = DateFormatter()
        dtFmt.dateFormat = "yyyy-MM-dd HH:mm"

        var entries: [DiaryWidgetEntry] = []

        if let todayDay = payload.days.first(where: { $0.date == todayStr && !$0.lessons.isEmpty }) {
            let nextDay = payload.days.first(where: { $0.date > todayStr && !$0.lessons.isEmpty })

            for (idx, lesson) in todayDay.lessons.enumerated() {
                let endStr = lesson.endTime.isEmpty ? lesson.startTime : lesson.endTime
                let endDate = dtFmt.date(from: "\(todayStr) \(endStr)")
                if let endDate, endDate <= now {
                    continue
                }
                let entryDate: Date
                if idx == 0 {
                    entryDate = now
                } else {
                    let prev = todayDay.lessons[idx - 1]
                    let prevEndStr = prev.endTime.isEmpty ? prev.startTime : prev.endTime
                    let prevEndDate = dtFmt.date(from: "\(todayStr) \(prevEndStr)") ?? now
                    entryDate = max(now, prevEndDate)
                }

                let timeRange = [lesson.startTime, lesson.endTime].filter { !$0.isEmpty }.joined(separator: " – ")
                let extras = todayDay.lessons.dropFirst(idx + 1).prefix(2).map {
                    "\($0.startTime) \($0.subject)"
                }

                entries.append(
                    DiaryWidgetEntry(
                        date: entryDate,
                        dayTitle: todayDay.dayTitle,
                        nextSubject: lesson.subject,
                        nextTime: timeRange,
                        lessonsCount: todayDay.lessons.count,
                        weightedAverage: payload.weightedAvg,
                        extraLines: extras
                    )
                )
            }

            // After the last lesson today ends, automatically flip to the next school day
            if let lastLesson = todayDay.lessons.last, let nextDay, let firstNext = nextDay.lessons.first {
                let lastEndStr = lastLesson.endTime.isEmpty ? lastLesson.startTime : lastLesson.endTime
                let flipDate = max(now, dtFmt.date(from: "\(todayStr) \(lastEndStr)") ?? now)
                let timeRange = [firstNext.startTime, firstNext.endTime].filter { !$0.isEmpty }.joined(separator: " – ")
                let extras = nextDay.lessons.dropFirst(1).prefix(2).map {
                    "\($0.startTime) \($0.subject)"
                }
                entries.append(
                    DiaryWidgetEntry(
                        date: flipDate,
                        dayTitle: "След. • \(nextDay.dayTitle)",
                        nextSubject: firstNext.subject,
                        nextTime: timeRange,
                        lessonsCount: nextDay.lessons.count,
                        weightedAverage: payload.weightedAvg,
                        extraLines: extras
                    )
                )
            }
        }

        if entries.isEmpty {
            let target = payload.days.first(where: { $0.date > todayStr && !$0.lessons.isEmpty }) ?? payload.days.last
            if let target, let firstLesson = target.lessons.first {
                let isNext = target.date > todayStr
                let timeRange = [firstLesson.startTime, firstLesson.endTime].filter { !$0.isEmpty }.joined(separator: " – ")
                let extras = target.lessons.dropFirst(1).prefix(2).map {
                    "\($0.startTime) \($0.subject)"
                }
                entries.append(
                    DiaryWidgetEntry(
                        date: now,
                        dayTitle: isNext ? "След. • \(target.dayTitle)" : target.dayTitle,
                        nextSubject: firstLesson.subject,
                        nextTime: timeRange,
                        lessonsCount: target.lessons.count,
                        weightedAverage: payload.weightedAvg,
                        extraLines: extras
                    )
                )
            }
        }

        return entries
    }
}

struct DnevnikWidgetEntryView: View {
    @Environment(\.widgetFamily) private var family
    let entry: DiaryWidgetEntry

    var body: some View {
        switch family {
        case .accessoryRectangular:
            VStack(alignment: .leading, spacing: 2) {
                HStack {
                    Text(entry.dayTitle)
                        .font(.caption2.bold())
                        .lineLimit(1)
                    Spacer()
                    Text("Ср. \(entry.weightedAverage)")
                        .font(.caption2.bold())
                }
                Text(entry.nextSubject)
                    .font(.headline)
                    .lineLimit(1)
                if !entry.nextTime.isEmpty {
                    Text("\(entry.nextTime) • \(entry.lessonsCount) ур.")
                        .font(.caption2)
                        .foregroundStyle(.secondary)
                        .lineLimit(1)
                }
            }
            .widgetBackgroundCompat(isClear: true)

        case .accessoryInline:
            Text("\(entry.nextSubject) • \(entry.weightedAverage)")
                .widgetBackgroundCompat(isClear: true)

        default:
            VStack(alignment: .leading, spacing: 5) {
                HStack {
                    Image(systemName: "book.closed.fill")
                        .foregroundStyle(.blue)
                    Text("Дневник+")
                        .font(.caption.bold())
                    Spacer()
                    Text(entry.weightedAverage)
                        .font(.caption.bold())
                        .padding(.horizontal, 6)
                        .padding(.vertical, 2)
                        .background(Color.blue.opacity(0.15))
                        .foregroundStyle(.blue)
                        .clipShape(RoundedRectangle(cornerRadius: 6))
                }
                Text(entry.dayTitle)
                    .font(.caption2)
                    .foregroundStyle(.secondary)
                    .lineLimit(1)
                Text(entry.nextSubject)
                    .font(.headline)
                    .lineLimit(1)
                if !entry.nextTime.isEmpty {
                    Text("\(entry.nextTime) • \(entry.lessonsCount) ур.")
                        .font(.caption2)
                        .foregroundStyle(.secondary)
                }
                ForEach(entry.extraLines, id: \.self) { line in
                    Text(line)
                        .font(.caption2)
                        .foregroundStyle(.secondary)
                        .lineLimit(1)
                }
                Spacer(minLength: 0)
            }
            .padding(12)
            .widgetBackgroundCompat(isClear: false)
        }
    }
}

private extension View {
    @ViewBuilder
    func widgetBackgroundCompat(isClear: Bool) -> some View {
        if #available(iOSApplicationExtension 17.0, *) {
            if isClear {
                self.containerBackground(.clear, for: .widget)
            } else {
                self.containerBackground(.fill.tertiary, for: .widget)
            }
        } else {
            self
        }
    }
}

@main
struct DnevnikWidget: Widget {
    let kind: String = "DnevnikWidget"

    var body: some WidgetConfiguration {
        StaticConfiguration(kind: kind, provider: DiaryWidgetProvider()) { entry in
            DnevnikWidgetEntryView(entry: entry)
        }
        .configurationDisplayName("Расписание и балл")
        .description("Ближайший урок и средний балл на экране блокировки")
        .supportedFamilies([
            .accessoryRectangular,
            .accessoryInline,
            .systemSmall,
            .systemMedium,
        ])
    }
}
