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

                    Text("Ср. взвеш.: \(GradeUtils.formatAvg(overallWeighted))")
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
                                NavigationLink {
                                    SubjectDetailCalculatorView(summary: summary)
                                } label: {
                                    SubjectSummaryCard(summary: summary)
                                }
                                .buttonStyle(.plain)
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
                        .foregroundStyle(.primary)
                    Text("Оценок: \(summary.gradesCount) • Обычный ср.: \(GradeUtils.formatAvg(summary.simpleAverage))")
                        .font(.caption)
                        .foregroundStyle(.secondary)
                }
                Spacer()
                VStack(alignment: .trailing) {
                    Text(summary.gradesCount > 0 ? GradeUtils.formatAvg(summary.weightedAverage) : "—")
                        .font(.title2.bold())
                        .foregroundStyle(summary.gradesCount > 0 ? avgColor : .secondary)
                    Text(summary.gradesCount > 0 ? "калькулятор ›" : "нет оценок")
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

private struct GradeOverride {
    var value: Int
    var weight: Int
    var excluded: Bool = false
}

private struct SubjectDetailCalculatorView: View {
    let summary: SubjectSummary
    @State private var targetAvg: Double = 4.50
    @State private var calcWeight: Int = 1
    @State private var simulatedGrades: [(value: Int, weight: Int)] = []
    @State private var overrides: [String: GradeOverride] = [:]
    @State private var editingGrade: Grade?

    private let targets: [(label: String, value: Double)] = [
        ("До 3 (2.50)", 2.50),
        ("До 4 (3.50)", 3.50),
        ("До 5 (4.50)", 4.50),
        ("4.60", 4.60),
        ("4.75", 4.75),
    ]

    private var effectiveExistingGrades: [Grade] {
        summary.grades.compactMap { g in
            if let ov = overrides[g.id] {
                if ov.excluded { return nil }
                return Grade(
                    id: g.id,
                    subject: g.subject,
                    value: ov.value,
                    date: g.date,
                    reason: g.reason,
                    weight: ov.weight,
                    weightLabel: "×\(ov.weight)",
                    teacher: g.teacher,
                    comment: g.comment
                )
            }
            return g
        }
    }

    private var combinedGrades: [Grade] {
        let extra = simulatedGrades.enumerated().map { idx, sim in
            Grade(
                id: "sim-\(idx)",
                subject: summary.subject,
                value: sim.value,
                date: "План",
                reason: "Симуляция",
                weight: sim.weight,
                weightLabel: "×\(sim.weight)",
                teacher: nil,
                comment: nil
            )
        }
        return effectiveExistingGrades + extra
    }

    private var simulatedAverage: Double {
        GradeUtils.calculateWeightedAverage(combinedGrades)
    }

    var body: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 14) {
                HStack {
                    VStack(alignment: .leading, spacing: 4) {
                        Text("Текущий балл")
                            .font(.caption)
                            .foregroundStyle(.secondary)
                        Text(summary.gradesCount > 0 ? GradeUtils.formatAvg(summary.weightedAverage) : "—")
                            .font(.largeTitle.bold())
                            .foregroundStyle(summary.weightedAverage >= 4.5 ? .green : (summary.weightedAverage >= 3.5 ? .blue : .orange))
                    }
                    Spacer()
                    VStack(alignment: .trailing, spacing: 4) {
                        Text("Симуляция")
                            .font(.caption)
                            .foregroundStyle(.secondary)
                        Text(combinedGrades.isEmpty ? "—" : GradeUtils.formatAvg(simulatedAverage))
                            .font(.largeTitle.bold())
                            .foregroundStyle(simulatedAverage >= targetAvg ? .green : .blue)
                    }
                }
                .padding(14)
                .background(Color(.secondarySystemGroupedBackground))
                .clipShape(RoundedRectangle(cornerRadius: 16))

                VStack(alignment: .leading, spacing: 10) {
                    Text("Сколько нужно до цели")
                        .font(.headline)

                    ScrollView(.horizontal, showsIndicators: false) {
                        HStack(spacing: 8) {
                            ForEach(targets, id: \.value) { t in
                                Button {
                                    targetAvg = t.value
                                } label: {
                                    Text(t.label)
                                        .font(.caption.bold())
                                        .padding(.horizontal, 10)
                                        .padding(.vertical, 6)
                                        .background(targetAvg == t.value ? Color.blue : Color(.tertiarySystemFill))
                                        .foregroundStyle(targetAvg == t.value ? .white : .primary)
                                        .clipShape(RoundedRectangle(cornerRadius: 10))
                                }
                                .buttonStyle(.plain)
                            }
                        }
                    }

                    HStack(spacing: 8) {
                        Text("Вес оценок:")
                            .font(.caption)
                            .foregroundStyle(.secondary)
                        ForEach([1, 2, 3], id: \.self) { w in
                            Button {
                                calcWeight = w
                            } label: {
                                Text("×\(w)")
                                    .font(.caption.bold())
                                    .padding(.horizontal, 10)
                                    .padding(.vertical, 5)
                                    .background(calcWeight == w ? Color.indigo : Color(.tertiarySystemFill))
                                    .foregroundStyle(calcWeight == w ? .white : .primary)
                                    .clipShape(RoundedRectangle(cornerRadius: 8))
                            }
                            .buttonStyle(.plain)
                        }
                    }

                    let need5 = GradeUtils.marksNeededForTarget(combinedGrades, target: targetAvg, markValue: 5, weight: calcWeight)
                    let need4 = targetAvg < 4.0
                        ? GradeUtils.marksNeededForTarget(combinedGrades, target: targetAvg, markValue: 4, weight: calcWeight)
                        : -1

                    if need5 == 0 {
                        Text("Цель \(String(format: "%.2f", targetAvg)) уже достигнута!")
                            .font(.subheadline.bold())
                            .foregroundStyle(.green)
                    } else {
                        if need5 > 0 {
                            Text("Нужно ещё \(need5) шт. «5» с весом ×\(calcWeight)")
                                .font(.subheadline.bold())
                                .foregroundStyle(.blue)
                        }
                        if need4 > 0 {
                            Text("Или \(need4) шт. «4» с весом ×\(calcWeight)")
                                .font(.caption.bold())
                                .foregroundStyle(.secondary)
                        }
                    }
                }
                .padding(14)
                .background(Color(.secondarySystemGroupedBackground))
                .clipShape(RoundedRectangle(cornerRadius: 16))

                VStack(alignment: .leading, spacing: 10) {
                    HStack {
                        Text("Симулятор (Что если...)")
                            .font(.headline)
                        Spacer()
                        if !simulatedGrades.isEmpty || !overrides.isEmpty {
                            Button("Сбросить") {
                                simulatedGrades.removeAll()
                                overrides.removeAll()
                            }
                            .font(.caption.bold())
                            .foregroundStyle(.red)
                        }
                    }

                    HStack(spacing: 8) {
                        ForEach([5, 4, 3, 2], id: \.self) { val in
                            let c = GradeUtils.gradeColor(val)
                            Button {
                                simulatedGrades.append((val, calcWeight))
                            } label: {
                                Text("+\(val)")
                                    .font(.headline.bold())
                                    .frame(maxWidth: .infinity)
                                    .padding(.vertical, 10)
                                    .background(c.opacity(0.16))
                                    .foregroundStyle(c)
                                    .clipShape(RoundedRectangle(cornerRadius: 12))
                            }
                            .buttonStyle(.plain)
                        }
                    }

                    if !simulatedGrades.isEmpty {
                        ScrollView(.horizontal, showsIndicators: false) {
                            HStack(spacing: 6) {
                                ForEach(Array(simulatedGrades.enumerated()), id: \.offset) { idx, item in
                                    let c = GradeUtils.gradeColor(item.value)
                                    Button {
                                        simulatedGrades.remove(at: idx)
                                    } label: {
                                        Text("\(item.value)×\(item.weight) ✕")
                                            .font(.caption.bold())
                                            .padding(.horizontal, 8)
                                            .padding(.vertical, 4)
                                            .background(c.opacity(0.15))
                                            .foregroundStyle(c)
                                            .clipShape(RoundedRectangle(cornerRadius: 8))
                                    }
                                    .buttonStyle(.plain)
                                }
                            }
                        }
                    }
                }
                .padding(14)
                .background(Color(.secondarySystemGroupedBackground))
                .clipShape(RoundedRectangle(cornerRadius: 16))

                if !summary.grades.isEmpty {
                    VStack(alignment: .leading, spacing: 8) {
                        HStack {
                            Text("Все оценки (\(summary.grades.count))")
                                .font(.headline)
                            Spacer()
                            Text("Нажмите, чтобы изменить")
                                .font(.caption2)
                                .foregroundStyle(.secondary)
                        }
                        ForEach(summary.grades) { g in
                            let ov = overrides[g.id]
                            let displayVal = ov?.value ?? g.value
                            let displayWeight = ov?.weight ?? g.weight
                            let isExcluded = ov?.excluded ?? false
                            let isEdited = ov != nil
                            let c = GradeUtils.gradeColor(displayVal)

                            Button {
                                editingGrade = g
                            } label: {
                                HStack(spacing: 12) {
                                    Text("\(displayVal)")
                                        .font(.title3.bold())
                                        .strikethrough(isExcluded)
                                        .foregroundStyle(isExcluded ? .secondary : c)
                                        .frame(width: 42, height: 42)
                                        .background((isExcluded ? Color.secondary : c).opacity(0.14))
                                        .clipShape(RoundedRectangle(cornerRadius: 12))

                                    VStack(alignment: .leading, spacing: 3) {
                                        Text(g.reason)
                                            .font(.subheadline.bold())
                                            .strikethrough(isExcluded)
                                            .foregroundStyle(isExcluded ? .secondary : .primary)
                                            .lineLimit(1)
                                        HStack(spacing: 6) {
                                            Text("\(g.date) • ×\(displayWeight)")
                                                .font(.caption)
                                                .foregroundStyle(.secondary)
                                            if isEdited {
                                                Text(isExcluded ? "Исключена" : "Изм. (было \(g.value)×\(g.weight))")
                                                    .font(.caption2.bold())
                                                    .foregroundStyle(.orange)
                                            }
                                        }
                                    }
                                    Spacer()
                                    Image(systemName: "slider.horizontal.3")
                                        .font(.caption)
                                        .foregroundStyle(.secondary)
                                }
                                .padding(12)
                                .background(Color(.secondarySystemGroupedBackground))
                                .clipShape(RoundedRectangle(cornerRadius: 14))
                            }
                            .buttonStyle(.plain)
                        }
                    }
                }
            }
            .padding()
        }
        .background(Color(.systemGroupedBackground))
        .navigationTitle(summary.subject)
        .navigationBarTitleDisplayMode(.inline)
        .sheet(item: $editingGrade) { g in
            GradeOverrideSheet(
                grade: g,
                initial: overrides[g.id] ?? GradeOverride(value: g.value, weight: g.weight, excluded: false),
                onSave: { updated in
                    if updated.value == g.value && updated.weight == g.weight && !updated.excluded {
                        overrides.removeValue(forKey: g.id)
                    } else {
                        overrides[g.id] = updated
                    }
                    editingGrade = nil
                },
                onReset: {
                    overrides.removeValue(forKey: g.id)
                    editingGrade = nil
                }
            )
            .presentationDetents([.medium])
        }
    }
}

private struct GradeOverrideSheet: View {
    let grade: Grade
    @State var draft: GradeOverride
    let onSave: (GradeOverride) -> Void
    let onReset: () -> Void

    init(grade: Grade, initial: GradeOverride, onSave: @escaping (GradeOverride) -> Void, onReset: @escaping () -> Void) {
        self.grade = grade
        self._draft = State(initialValue: initial)
        self.onSave = onSave
        self.onReset = onReset
    }

    var body: some View {
        NavigationStack {
            Form {
                Section("Оценка (\(grade.date))") {
                    Picker("Значение", selection: $draft.value) {
                        ForEach([5, 4, 3, 2], id: \.self) { v in
                            Text("\(v)").tag(v)
                        }
                    }
                    .pickerStyle(.segmented)

                    Picker("Важность", selection: $draft.weight) {
                        ForEach([1, 2, 3, 4, 5], id: \.self) { w in
                            Text("×\(w)").tag(w)
                        }
                    }
                    .pickerStyle(.segmented)

                    Toggle("Исключить из расчёта", isOn: $draft.excluded)
                }
                Section {
                    Button("Применить для расчёта") {
                        onSave(draft)
                    }
                    .font(.headline)
                    Button("Сбросить к исходной (\(grade.value)×\(grade.weight))", role: .destructive) {
                        onReset()
                    }
                }
            }
            .navigationTitle("Изменить оценку")
            .navigationBarTitleDisplayMode(.inline)
        }
    }
}
