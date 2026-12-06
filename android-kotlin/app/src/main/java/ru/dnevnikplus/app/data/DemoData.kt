package ru.dnevnikplus.app.data

import ru.dnevnikplus.app.model.Attachment
import ru.dnevnikplus.app.model.DaySchedule
import ru.dnevnikplus.app.model.Grade
import ru.dnevnikplus.app.model.HomeworkItem
import ru.dnevnikplus.app.model.Lesson
import java.time.DayOfWeek
import java.time.LocalDate

data class DiarySnapshot(
    val schedule: List<DaySchedule>,
    val grades: List<Grade>,
    val homework: List<HomeworkItem>,
    val allSubjects: List<String> = emptyList(),
)

object DemoData {
    fun build(): DiarySnapshot {
        val monday = LocalDate.now().with(DayOfWeek.MONDAY)
        val mon = monday.toString()
        val tue = monday.plusDays(1).toString()
        val wed = monday.plusDays(2).toString()
        val thu = monday.plusDays(3).toString()
        val fri = monday.plusDays(4).toString()
        val sat = monday.plusDays(5).toString()

        val grades = listOf(
            Grade("g1", "Алгебра", 5, mon, "Контрольная работа: Квадратные уравнения", 4, "Контрольная", "Иванова Е.В.", "Отличное решение всех задач со звёздочкой"),
            Grade("g2", "Алгебра", 4, wed, "Самостоятельная работа", 2, "Повышенная", "Иванова Е.В.", "Небольшая вычислительная ошибка в №3"),
            Grade("g3", "Физика", 5, tue, "Лабораторная работа №4", 3, "Важная работа", "Петров А.С."),
            Grade("g4", "Физика", 3, mon, "Ответ у доски", 1, "Обычная", "Петров А.С.", "Повторить формулу закона Ома"),
            Grade("g5", "Русский язык", 5, thu, "Диктант с грамматическим заданием", 4, "Контрольная", "Смирнова О.Н."),
            Grade("g6", "Русский язык", 4, tue, "Домашнее задание", 1, "Обычная", "Смирнова О.Н."),
            Grade("g7", "Информатика", 5, wed, "Практическая работа: Алгоритмы на графах", 3, "Важная работа", "Козлов Д.М."),
            Grade("g8", "История", 4, fri, "Устный ответ на уроке", 1, "Обычная", "Волкова Н.П."),
            Grade("g9", "Английский язык", 5, thu, "Аудирование и тест по модулю 5", 3, "Важная работа", "Соколова А.И."),
            Grade("g10", "Химия", 4, fri, "Проверочная работа: ОВР", 2, "Повышенная", "Морозова Т.К."),
        )

        val homework = listOf(
            HomeworkItem(
                id = "hw1",
                subject = "Алгебра",
                dateAssigned = mon,
                dueDate = wed,
                text = "Решить №412, №415 (а, б), №418. Повторить теорему Виета и подготовиться к мини-тесту.",
                teacher = "Иванова Е.В.",
                isCompleted = true,
                attachments = listOf(
                    Attachment("att-alg-1", "Варианты_подготовки_Алгебра.pdf", "240 КБ", "application/pdf", "https://www.w3.org/WAI/ER/tests/xhtml/testfiles/resources/pdf/dummy.pdf"),
                ),
            ),
            HomeworkItem(
                id = "hw2",
                subject = "Физика",
                dateAssigned = tue,
                dueDate = thu,
                text = "Параграф 28, ответить на вопросы в конце главы. Оформить отчёт по лабораторной работе №4 в файле.",
                teacher = "Петров А.С.",
                isCompleted = false,
                attachments = listOf(
                    Attachment("att-phys-1", "Шаблон_Лабораторная_4.txt", "18 КБ", "text/plain", "demo://lab4-template.txt"),
                    Attachment("att-phys-2", "Методичка_Закон_Ома.pdf", "412 КБ", "application/pdf", "https://www.w3.org/WAI/ER/tests/xhtml/testfiles/resources/pdf/dummy.pdf"),
                ),
            ),
            HomeworkItem(
                id = "hw3",
                subject = "Русский язык",
                dateAssigned = tue,
                dueDate = thu,
                text = "Упражнение 194 письменно, выделить грамматические основы и составить схемы сложных предложений.",
                teacher = "Смирнова О.Н.",
                isCompleted = false,
            ),
            HomeworkItem(
                id = "hw4",
                subject = "Информатика",
                dateAssigned = wed,
                dueDate = fri,
                text = "Написать программу поиска кратчайшего пути (BFS) и разобрать задания из прикреплённого файла.",
                teacher = "Козлов Д.М.",
                isCompleted = false,
                attachments = listOf(
                    Attachment("att-inf-1", "Задачи_Графы_BFS.txt", "12 КБ", "text/plain", "demo://graphs-bfs.txt"),
                ),
            ),
            HomeworkItem(
                id = "hw5",
                subject = "Английский язык",
                dateAssigned = thu,
                dueDate = sat,
                text = "Workbook p. 54 ex. 1–4, выучить новую лексику из Module 5b.",
                teacher = "Соколова А.И.",
                isCompleted = false,
            ),
        )

        val schedule = listOf(
            DaySchedule(
                date = mon,
                dayOfWeek = "Понедельник",
                shortDay = "Пн",
                lessons = listOf(
                    Lesson("m1", 1, "08:30", "09:15", "Алгебра", "304", "Иванова Е.В.", "Квадратные уравнения", "№412, №415, №418", true, grades.filter { it.id == "g1" }),
                    Lesson("m2", 2, "09:25", "10:10", "Физика", "212", "Петров А.С.", "Электрический ток", grades = grades.filter { it.id == "g4" }),
                    Lesson("m3", 3, "10:30", "11:15", "Русский язык", "115", "Смирнова О.Н.", "Сложноподчинённые предложения"),
                    Lesson("m4", 4, "11:30", "12:15", "Английский язык", "205", "Соколова А.И.", "Technology & Future"),
                ),
            ),
            DaySchedule(
                date = tue,
                dayOfWeek = "Вторник",
                shortDay = "Вт",
                lessons = listOf(
                    Lesson("t1", 1, "08:30", "09:15", "Русский язык", "115", "Смирнова О.Н.", "Знаки препинания в СПП", "Упр. 194 письменно", false, grades.filter { it.id == "g6" }),
                    Lesson("t2", 2, "09:25", "10:10", "Физика", "212", "Петров А.С.", "Лабораторная работа №4", "Параграф 28 + отчёт", true, grades.filter { it.id == "g3" }),
                    Lesson("t3", 3, "10:30", "11:15", "Литература", "115", "Смирнова О.Н.", "Лирика XIX века"),
                    Lesson("t4", 4, "11:30", "12:15", "Биология", "309", "Орлова М.Д.", "Строение клетки"),
                ),
            ),
            DaySchedule(
                date = wed,
                dayOfWeek = "Среда",
                shortDay = "Ср",
                lessons = listOf(
                    Lesson("w1", 1, "08:30", "09:15", "Информатика", "401", "Козлов Д.М.", "Графы и BFS", "Задачи на графы (BFS)", true, grades.filter { it.id == "g7" }),
                    Lesson("w2", 2, "09:25", "10:10", "Алгебра", "304", "Иванова Е.В.", "Теорема Виета", grades = grades.filter { it.id == "g2" }),
                    Lesson("w3", 3, "10:30", "11:15", "История", "218", "Волкова Н.П.", "Политика России в XIX веке"),
                ),
            ),
            DaySchedule(
                date = thu,
                dayOfWeek = "Четверг",
                shortDay = "Чт",
                lessons = listOf(
                    Lesson("th1", 1, "08:30", "09:15", "Русский язык", "115", "Смирнова О.Н.", "Контрольный диктант", grades = grades.filter { it.id == "g5" }),
                    Lesson("th2", 2, "09:25", "10:10", "Английский язык", "205", "Соколова А.И.", "Module 5b — Аудирование", "Workbook p. 54 ex. 1–4", false, grades.filter { it.id == "g9" }),
                    Lesson("th3", 3, "10:30", "11:15", "Физика", "212", "Петров А.С.", "Работа и мощность тока"),
                ),
            ),
            DaySchedule(
                date = fri,
                dayOfWeek = "Пятница",
                shortDay = "Пт",
                lessons = listOf(
                    Lesson("f1", 1, "08:30", "09:15", "Химия", "310", "Морозова Т.К.", "ОВР", grades = grades.filter { it.id == "g10" }),
                    Lesson("f2", 2, "09:25", "10:10", "История", "218", "Волкова Н.П.", "Культура XIX века", grades = grades.filter { it.id == "g8" }),
                    Lesson("f3", 3, "10:30", "11:15", "Информатика", "401", "Козлов Д.М.", "Практикум"),
                ),
            ),
            DaySchedule(
                date = sat,
                dayOfWeek = "Суббота",
                shortDay = "Сб",
                lessons = listOf(
                    Lesson("s1", 1, "09:00", "09:45", "Английский язык", "205", "Соколова А.И.", "Разговорный клуб"),
                    Lesson("s2", 2, "09:55", "10:40", "Алгебра", "304", "Иванова Е.В.", "Подготовка к ОГЭ"),
                ),
            ),
        )

        return DiarySnapshot(schedule = schedule, grades = grades, homework = homework)
    }
}
