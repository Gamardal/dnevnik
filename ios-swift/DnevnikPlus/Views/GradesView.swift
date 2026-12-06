import SwiftUI

struct GradesView: View {
    @EnvironmentObject private var store: DiaryStore
    @State private var selectedTab = 0
    @State private var showAllMonths = false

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

    private var visibleGrades: [Grade] {
        if showAllMonths { return store.grades }
        let prefix = currentMonthPrefix
        return store.grades.filter { $0.date.hasPrefix(prefix) }
    }

    private var overallWeighted: Double {
        GradeUtils.calculateWeightedAverage(selectedTab == 0 ? visibleGrades : store.grades)
    }

    private var sortedGrades: [Grade] {
        visibleGrades.sorted { $0.date > $1.date }
    }

    private var summaries: [SubjectSummary] {
        GradeUtils.groupBySubject(store.grades, allSubjects: store.allSubjects)
    }

    var body: some View {
        NavigationStack {
            VStack(spacing: 10) {
                HStack {
                    if selectedTab == 0 {
                        Button {
                            showAllMonths.toggle()
                        } label: {
                            Label(
                                showAllMonths ? "Весь семестр" : currentMonthName,
                                systemImage: showAllMonths ? "calendar" : "calendar.circle.fill"
                            )
                            .font(.caption.bold())
                            .padding(.horizontal, 10)
                            .padding(.vertical, 6)
                            .background(showAllMonths ? Color.secondary.opacity(0.14) : Color.blue.opacity(0.12))
                            .foregroundStyle(showAllMonths ? Color.primary : Color.blue)
                            .clipShape(RoundedRectangle(cornerRadius: 10))
                        }
                        .buttonStyle(.plain)
                    } else {
                        Label("За весь семестр", systemImage: "calendar")
                            .font(.caption.bold())
                            .padding(.horizontal, 10)
                            .padding(.vertical, 6)
                            .background(Color.secondary.opacity(0.12))
                            .foregroundStyle(.secondary)
                            .clipShape(RoundedRectangle(cornerRadius: 10))
                    }

                    Spacer()

                    Text("Ср. взвеш.: \(String(format: "%.2f", overallWeighted))")
                        .font(.subheadline.bold())
                        .foregroundStyle(.blue)
                        .padding(.horizontal, 10)
                        .padding(.vertical, 5)
                        .background(Color.blue.opacity(0.12))
                        .clipShape(RoundedRectangle(cornerRadius: 10))
                }
                .padding(.horizontal)

                Picker("Режим", selection: $selectedTab) {
                    Text("Лента (за что и вес)").tag(0)
                    Text("По предметам").tag(1)
                }
                .pickerStyle(.segmented)
                .padding(.horizontal)

                ScrollView {
                    LazyVStack(spacing: 10) {
                        if selectedTab == 0 {
                            ForEach(sortedGrades) { grade in
                                GradeFeedCard(grade: grade)
                            }
                        } else {
                            ForEach(summaries) { summary in
                                SubjectSummaryCard(summary: summary)
                            }
                        }
                    }
                    .padding(.horizontal)
                    .padding(.bottom, 20)
                }
            }
            .background(Color(.systemGroupedBackground))
            .navigationTitle("Оценки")
        }
    }
}

private struct GradeFeedCard: View {
    let grade: Grade

    var body: some View {
        let gColor = GradeUtils.gradeColor(grade.value)
        let wColor = GradeUtils.weightColor(grade.weight)

        HStack(alignment: .top, spacing: 12) {
            Text("\(grade.value)")
                .font(.title2.bold())
                .foregroundStyle(gColor)
                .frame(width: 46, height: 46)
                .background(gColor.opacity(0.14))
                .clipShape(RoundedRectangle(cornerRadius: 14))

            VStack(alignment: .leading, spacing: 6) {
                HStack {
                    Text(grade.subject)
                        .font(.headline)
                    Spacer()
                    Text(grade.date)
                        .font(.caption)
                        .foregroundStyle(.secondary)
                }

                Text(grade.reason)
                    .font(.subheadline)
                    .foregroundStyle(.secondary)

                if let comment = grade.comment {
                    Label(comment, systemImage: "text.bubble")
                        .font(.caption)
                        .foregroundStyle(.secondary)
                        .padding(8)
                        .frame(maxWidth: .infinity, alignment: .leading)
                        .background(Color(.tertiarySystemFill))
                        .clipShape(RoundedRectangle(cornerRadius: 10))
                }

                Label("Важность ×\(grade.weight) • \(grade.weightLabel)", systemImage: "scalemass")
                    .font(.caption2.bold())
                    .foregroundStyle(wColor)
                    .padding(.horizontal, 8)
                    .padding(.vertical, 4)
                    .background(wColor.opacity(0.14))
                    .clipShape(RoundedRectangle(cornerRadius: 8))
            }
        }
        .padding(14)
        .background(Color(.secondarySystemGroupedBackground))
        .clipShape(RoundedRectangle(cornerRadius: 16))
    }
}

private struct SubjectSummaryCard: View {
    let summary: SubjectSummary

    var body: some View {
        let needed = GradeUtils.fivesNeededForTarget(summary.grades, target: 4.5)
        let avgColor: Color = summary.weightedAverage >= 4.5 ? .green : (summary.weightedAverage >= 3.5 ? .blue : .orange)

        VStack(alignment: .leading, spacing: 10) {
            HStack {
                VStack(alignment: .leading, spacing: 2) {
                    Text(summary.subject)
                        .font(.headline)
                    Text(String(format: "Оценок: %d • Обычный ср.: %.2f", summary.gradesCount, summary.simpleAverage))
                        .font(.caption)
                        .foregroundStyle(.secondary)
                }
                Spacer()
                VStack(alignment: .trailing) {
                    Text(summary.gradesCount > 0 ? String(format: "%.2f", summary.weightedAverage) : "—")
                        .font(.title2.bold())
                        .foregroundStyle(summary.gradesCount > 0 ? avgColor : .secondary)
                    Text(summary.gradesCount > 0 ? "с учётом веса" : "нет оценок")
                        .font(.caption2)
                        .foregroundStyle(.secondary)
                }
            }

            if !summary.grades.isEmpty {
                ScrollView(.horizontal, showsIndicators: false) {
                    HStack(spacing: 6) {
                        ForEach(summary.grades) { g in
                            let c = GradeUtils.gradeColor(g.value)
                            HStack(alignment: .lastTextBaseline, spacing: 2) {
                                Text("\(g.value)")
                                    .font(.subheadline.bold())
                                Text("×\(g.weight)")
                                    .font(.caption2.bold())
                            }
                            .foregroundStyle(c)
                            .padding(.horizontal, 9)
                            .padding(.vertical, 5)
                            .background(c.opacity(0.14))
                            .clipShape(RoundedRectangle(cornerRadius: 9))
                        }
                    }
                }

                Text(needed > 0 ? "До «5» (4.50): нужно ещё \(needed) пятёрок с весом ×1" : "Итоговый балл соответствует оценке «5»")
                    .font(.caption)
                    .foregroundStyle(needed > 0 ? Color.secondary : Color.green)
            }
        }
        .padding(14)
        .background(Color(.secondarySystemGroupedBackground))
        .clipShape(RoundedRectangle(cornerRadius: 16))
    }
}
