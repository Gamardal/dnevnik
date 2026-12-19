import Foundation
import SwiftUI

enum RegionSystemId: String, Codable, CaseIterable, Identifiable {
    case myschool
    case dnevnikRu = "dnevnik_ru"
    case netschool
    case bars
    case mesh
    case mosreg
    case demo

    var id: String { rawValue }
}

struct RegionConfig: Identifiable, Hashable {
    let id: RegionSystemId
    let name: String
    let shortName: String
    let description: String
    let regionsExample: String
    let portalUrl: String
    let gosuslugiAuthUrl: String
    let callbackUrlPatterns: [String]
    let requiresServerUrl: Bool
    let defaultServerUrl: String
    let badge: String
}

struct AuthSession: Codable {
    let systemId: RegionSystemId
    let regionName: String
    let serverUrl: String?
    let accessToken: String?
    let cookies: String?
    let studentName: String
    let schoolName: String
    let className: String
    let isDemo: Bool
}

struct Grade: Identifiable, Codable {
    let id: String
    let subject: String
    let value: Int
    let date: String
    let reason: String
    let weight: Int
    let weightLabel: String
    let teacher: String?
    let comment: String?
    var lessonId: String? = nil
}

struct SubjectSummary: Identifiable {
    var id: String { subject }
    let subject: String
    let weightedAverage: Double
    let simpleAverage: Double
    let gradesCount: Int
    let grades: [Grade]
}

struct Attachment: Identifiable, Codable {
    let id: String
    let name: String
    let sizeLabel: String
    let mimeType: String
    let url: String
}

struct HomeworkItem: Identifiable, Codable {
    let id: String
    let subject: String
    let dateAssigned: String
    let dueDate: String
    let text: String
    let teacher: String?
    var isCompleted: Bool
    let attachments: [Attachment]
    var lessonId: String? = nil
    var topic: String? = nil
    var attachStatus: String = "unknown"
}

struct Lesson: Identifiable, Codable {
    let id: String
    let number: Int
    let startTime: String
    let endTime: String
    let subject: String
    let room: String
    let teacher: String
    let topic: String?
    let homeworkSummary: String?
    let hasAttachments: Bool
    var attachments: [Attachment] = []
    let grades: [Grade]
}

struct DaySchedule: Identifiable, Codable {
    var id: String { date }
    let date: String
    let dayOfWeek: String
    let shortDay: String
    let lessons: [Lesson]
}

enum GradeUtils {
    static func calculateWeightedAverage(_ grades: [Grade]) -> Double {
        guard !grades.isEmpty else { return 0 }
        let weightedSum = grades.reduce(0.0) { $0 + Double($1.value * $1.weight) }
        let totalWeight = grades.reduce(0.0) { $0 + Double($1.weight) }
        return totalWeight == 0 ? 0 : weightedSum / totalWeight
    }

    static func calculateSimpleAverage(_ grades: [Grade]) -> Double {
        guard !grades.isEmpty else { return 0 }
        let sum = grades.reduce(0) { $0 + $1.value }
        return Double(sum) / Double(grades.count)
    }

    static func groupBySubject(_ grades: [Grade], allSubjects: [String] = []) -> [SubjectSummary] {
        var grouped = Dictionary(grouping: grades, by: { $0.subject.trimmingCharacters(in: .whitespacesAndNewlines) })
        var seenNormalized = Set(grouped.keys.map { $0.lowercased() })
        for rawSubj in allSubjects {
            let subj = rawSubj.trimmingCharacters(in: .whitespacesAndNewlines)
            if !subj.isEmpty && seenNormalized.insert(subj.lowercased()).inserted {
                grouped[subj] = []
            }
        }
        return grouped
            .map { subject, list in
                let sorted = list.sorted { $0.date > $1.date }
                return SubjectSummary(
                    subject: subject,
                    weightedAverage: calculateWeightedAverage(sorted),
                    simpleAverage: calculateSimpleAverage(sorted),
                    gradesCount: sorted.count,
                    grades: sorted
                )
            }
            .sorted { $0.subject.lowercased() < $1.subject.lowercased() }
    }

    static func formatAvg(_ value: Double) -> String {
        guard value > 0 else { return "0.00" }
        let rounded = (value * 100).rounded(.toNearestOrEven) / 100.0
        return String(format: "%.2f", rounded)
    }

    static func fivesNeededForTarget(_ grades: [Grade], target: Double) -> Int {
        marksNeededForTarget(grades, target: target, markValue: 5, weight: 1)
    }

    static func marksNeededForTarget(_ grades: [Grade], target: Double, markValue: Int = 5, weight: Int = 1) -> Int {
        if calculateWeightedAverage(grades) >= target { return 0 }
        if Double(markValue) <= target { return -1 }
        var weightedSum = grades.reduce(0.0) { $0 + Double($1.value * $1.weight) }
        var totalWeight = grades.reduce(0.0) { $0 + Double($1.weight) }
        var count = 0
        while count < 50 {
            count += 1
            weightedSum += Double(markValue * weight)
            totalWeight += Double(weight)
            if weightedSum / totalWeight >= target {
                return count
            }
        }
        return -1
    }

    static func gradeColor(_ value: Int) -> Color {
        switch value {
        case 5: return .green
        case 4: return .blue
        case 3: return .orange
        default: return .red
        }
    }

    static func weightColor(_ weight: Int) -> Color {
        switch weight {
        case 4, 5: return .red
        case 3: return .orange
        case 2: return .blue
        default: return .secondary
        }
    }
}
