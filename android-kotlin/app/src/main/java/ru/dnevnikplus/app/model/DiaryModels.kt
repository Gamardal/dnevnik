package ru.dnevnikplus.app.model

enum class RegionSystemId {
    MYSCHOOL,
    DNEVNIK_RU,
    NETSCHOOL,
    BARS,
    MESH,
    MOSREG,
    DEMO,
}

data class RegionConfig(
    val id: RegionSystemId,
    val name: String,
    val shortName: String,
    val description: String,
    val regionsExample: String,
    val portalUrl: String,
    val gosuslugiAuthUrl: String,
    val callbackUrlPatterns: List<String>,
    val requiresServerUrl: Boolean = false,
    val defaultServerUrl: String = "",
    val badge: String,
)

data class AuthSession(
    val systemId: RegionSystemId,
    val regionName: String,
    val serverUrl: String? = null,
    val accessToken: String? = null,
    val cookies: String? = null,
    val studentName: String,
    val schoolName: String,
    val className: String,
    val isDemo: Boolean,
)

data class Grade(
    val id: String,
    val subject: String,
    val value: Int,
    val date: String,
    val reason: String,
    val weight: Int,
    val weightLabel: String,
    val teacher: String? = null,
    val comment: String? = null,
    val lessonId: String? = null,
)

data class SubjectSummary(
    val subject: String,
    val weightedAverage: Double,
    val simpleAverage: Double,
    val gradesCount: Int,
    val grades: List<Grade>,
)

data class Attachment(
    val id: String,
    val name: String,
    val sizeLabel: String,
    val mimeType: String,
    val url: String,
)

data class HomeworkItem(
    val id: String,
    val subject: String,
    val dateAssigned: String,
    val dueDate: String,
    val text: String,
    val teacher: String? = null,
    val isCompleted: Boolean,
    val attachments: List<Attachment> = emptyList(),
    val lessonId: String? = null,
    val topic: String? = null,
    val attachStatus: String = "unknown", // "required", "none", "unknown"
)

data class Lesson(
    val id: String,
    val number: Int,
    val startTime: String,
    val endTime: String,
    val subject: String,
    val room: String,
    val teacher: String,
    val topic: String? = null,
    val homeworkSummary: String? = null,
    val hasAttachments: Boolean = false,
    val grades: List<Grade> = emptyList(),
    val attachments: List<Attachment> = emptyList(),
)

data class DaySchedule(
    val date: String,
    val dayOfWeek: String,
    val shortDay: String,
    val lessons: List<Lesson>,
)

object GradeUtils {
    fun calculateWeightedAverage(grades: List<Grade>): Double {
        if (grades.isEmpty()) return 0.0
        var weightedSum = 0.0
        var totalWeight = 0.0
        for (g in grades) {
            weightedSum += g.value * g.weight
            totalWeight += g.weight
        }
        return if (totalWeight == 0.0) 0.0 else weightedSum / totalWeight
    }

    fun calculateSimpleAverage(grades: List<Grade>): Double {
        if (grades.isEmpty()) return 0.0
        return grades.sumOf { it.value }.toDouble() / grades.size
    }

    fun groupBySubject(grades: List<Grade>, allSubjects: List<String> = emptyList()): List<SubjectSummary> {
        val grouped = grades.groupBy { it.subject.trim() }.toMutableMap()
        val seenNormalized = grouped.keys.map { it.lowercase() }.toMutableSet()
        for (rawSubj in allSubjects) {
            val subj = rawSubj.trim()
            if (subj.isNotBlank() && seenNormalized.add(subj.lowercase())) {
                grouped[subj] = emptyList()
            }
        }
        return grouped.entries
            .map { (subject, list) ->
                val sorted = list.sortedByDescending { it.date }
                SubjectSummary(
                    subject = subject,
                    weightedAverage = calculateWeightedAverage(sorted),
                    simpleAverage = calculateSimpleAverage(sorted),
                    gradesCount = sorted.size,
                    grades = sorted,
                )
            }
            .sortedBy { it.subject.lowercase() }
    }

    fun formatAvg(value: Double): String {
        if (value <= 0.0) return "0.00"
        return java.math.BigDecimal.valueOf(value)
            .setScale(2, java.math.RoundingMode.HALF_EVEN)
            .toPlainString()
    }

    fun fivesNeededForTarget(grades: List<Grade>, target: Double): Int =
        marksNeededForTarget(grades, target, markValue = 5, weight = 1)

    fun marksNeededForTarget(
        grades: List<Grade>,
        target: Double,
        markValue: Int = 5,
        weight: Int = 1,
    ): Int {
        if (calculateWeightedAverage(grades) >= target) return 0
        if (markValue.toDouble() <= target) return -1
        var weightedSum = grades.sumOf { it.value * it.weight }.toDouble()
        var totalWeight = grades.sumOf { it.weight }.toDouble()
        var count = 0
        while (count < 50) {
            count++
            weightedSum += (markValue * weight).toDouble()
            totalWeight += weight.toDouble()
            if (weightedSum / totalWeight >= target) return count
        }
        return -1
    }
}
