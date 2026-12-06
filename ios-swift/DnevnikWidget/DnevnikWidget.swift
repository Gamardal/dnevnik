import SwiftUI
import WidgetKit

struct DiaryWidgetEntry: TimelineEntry {
    let date: Date
    let dayTitle: String
    let nextSubject: String
    let nextTime: String
    let lessonsCount: Int
    let weightedAverage: String
}

struct DiaryWidgetProvider: TimelineProvider {
    private let suiteName = "group.ru.dnevnikplus.app"

    func placeholder(in context: Context) -> DiaryWidgetEntry {
        DiaryWidgetEntry(
            date: Date(),
            dayTitle: "Сегодня",
            nextSubject: "ОАиП",
            nextTime: "09:15 – 10:40",
            lessonsCount: 5,
            weightedAverage: "4.02"
        )
    }

    func getSnapshot(in context: Context, completion: @escaping (DiaryWidgetEntry) -> Void) {
        completion(loadEntry())
    }

    func getTimeline(in context: Context, completion: @escaping (Timeline<DiaryWidgetEntry>) -> Void) {
        let entry = loadEntry()
        let nextUpdate = Calendar.current.date(byAdding: .minute, value: 30, to: Date()) ?? Date()
        completion(Timeline(entries: [entry], policy: .after(nextUpdate)))
    }

    private func loadEntry() -> DiaryWidgetEntry {
        let defaults = UserDefaults(suiteName: suiteName)
        let dayTitle = defaults?.string(forKey: "widget.dayTitle") ?? "Дневник+"
        let nextSubject = defaults?.string(forKey: "widget.nextSubject") ?? "Откройте приложение"
        let nextTime = defaults?.string(forKey: "widget.nextTime") ?? ""
        let lessonsCount = defaults?.integer(forKey: "widget.lessonsCount") ?? 0
        let avg = defaults?.string(forKey: "widget.weightedAvg") ?? "—"
        return DiaryWidgetEntry(
            date: Date(),
            dayTitle: dayTitle,
            nextSubject: nextSubject,
            nextTime: nextTime,
            lessonsCount: lessonsCount,
            weightedAverage: avg
        )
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
            VStack(alignment: .leading, spacing: 6) {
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
                    .lineLimit(2)
                if !entry.nextTime.isEmpty {
                    Text("\(entry.nextTime) • \(entry.lessonsCount) ур.")
                        .font(.caption2)
                        .foregroundStyle(.secondary)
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
