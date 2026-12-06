import Foundation

enum DemoData {
    static func build() -> (schedule: [DaySchedule], grades: [Grade], homework: [HomeworkItem]) {
        let calendar = Calendar(identifier: .gregorian)
        let today = Date()
        let weekday = calendar.component(.weekday, from: today) // 1 = Sun, 2 = Mon...
        let daysFromMonday = weekday == 1 ? -6 : 2 - weekday
        let monday = calendar.date(byAdding: .day, value: daysFromMonday, to: today) ?? today

        let formatter = DateFormatter()
        formatter.dateFormat = "yyyy-MM-dd"

        func dayOffset(_ offset: Int) -> String {
            let date = calendar.date(byAdding: .day, value: offset, to: monday) ?? monday
            return formatter.string(from: date)
        }

        let mon = dayOffset(0)
        let tue = dayOffset(1)
        let wed = dayOffset(2)
        let thu = dayOffset(3)
        let fri = dayOffset(4)
        let sat = dayOffset(5)

        let grades: [Grade] = [
            Grade(id: "g1", subject: "Алгебра", value: 5, date: mon, reason: "Контрольная работа: Квадратные уравнения", weight: 4, weightLabel: "Контрольная", teacher: "Иванова Е.В.", comment: "Отличное решение всех задач со звёздочкой"),
            Grade(id: "g2", subject: "Алгебра", value: 4, date: wed, reason: "Самостоятельная работа", weight: 2, weightLabel: "Повышенная", teacher: "Иванова Е.В.", comment: "Небольшая вычислительная ошибка в №3"),
            Grade(id: "g3", subject: "Физика", value: 5, date: tue, reason: "Лабораторная работа №4", weight: 3, weightLabel: "Важная работа", teacher: "Петров А.С.", comment: nil),
            Grade(id: "g4", subject: "Физика", value: 3, date: mon, reason: "Ответ у доски", weight: 1, weightLabel: "Обычная", teacher: "Петров А.С.", comment: "Повторить формулу закона Ома"),
            Grade(id: "g5", subject: "Русский язык", value: 5, date: thu, reason: "Диктант с грамматическим заданием", weight: 4, weightLabel: "Контрольная", teacher: "Смирнова О.Н.", comment: nil),
            Grade(id: "g6", subject: "Русский язык", value: 4, date: tue, reason: "Домашнее задание", weight: 1, weightLabel: "Обычная", teacher: "Смирнова О.Н.", comment: nil),
            Grade(id: "g7", subject: "Информатика", value: 5, date: wed, reason: "Практическая работа: Алгоритмы на графах", weight: 3, weightLabel: "Важная работа", teacher: "Козлов Д.М.", comment: nil),
            Grade(id: "g8", subject: "История", value: 4, date: fri, reason: "Устный ответ на уроке", weight: 1, weightLabel: "Обычная", teacher: "Волкова Н.П.", comment: nil),
            Grade(id: "g9", subject: "Английский язык", value: 5, date: thu, reason: "Аудирование и тест по модулю 5", weight: 3, weightLabel: "Важная работа", teacher: "Соколова А.И.", comment: nil),
            Grade(id: "g10", subject: "Химия", value: 4, date: fri, reason: "Проверочная работа: ОВР", weight: 2, weightLabel: "Повышенная", teacher: "Морозова Т.К.", comment: nil),
        ]

        let homework: [HomeworkItem] = [
            HomeworkItem(
                id: "hw1",
                subject: "Алгебра",
                dateAssigned: mon,
                dueDate: wed,
                text: "Решить №412, №415 (а, б), №418. Повторить теорему Виета и подготовиться к мини-тесту.",
                teacher: "Иванова Е.В.",
                isCompleted: true,
                attachments: [
                    Attachment(id: "att-alg-1", name: "Варианты_подготовки_Алгебра.pdf", sizeLabel: "240 КБ", mimeType: "application/pdf", url: "https://www.w3.org/WAI/ER/tests/xhtml/testfiles/resources/pdf/dummy.pdf")
                ]
            ),
            HomeworkItem(
                id: "hw2",
                subject: "Физика",
                dateAssigned: tue,
                dueDate: thu,
                text: "Параграф 28, ответить на вопросы в конце главы. Оформить отчёт по лабораторной работе №4 в файле.",
                teacher: "Петров А.С.",
                isCompleted: false,
                attachments: [
                    Attachment(id: "att-phys-1", name: "Шаблон_Лабораторная_4.txt", sizeLabel: "18 КБ", mimeType: "text/plain", url: "demo://lab4-template.txt"),
                    Attachment(id: "att-phys-2", name: "Методичка_Закон_Ома.pdf", sizeLabel: "412 КБ", mimeType: "application/pdf", url: "https://www.w3.org/WAI/ER/tests/xhtml/testfiles/resources/pdf/dummy.pdf"),
                ]
            ),
            HomeworkItem(
                id: "hw3",
                subject: "Русский язык",
                dateAssigned: tue,
                dueDate: thu,
                text: "Упражнение 194 письменно, выделить грамматические основы и составить схемы сложных предложений.",
                teacher: "Смирнова О.Н.",
                isCompleted: false,
                attachments: []
            ),
            HomeworkItem(
                id: "hw4",
                subject: "Информатика",
                dateAssigned: wed,
                dueDate: fri,
                text: "Написать программу поиска кратчайшего пути (BFS) и разобрать задания из прикреплённого файла.",
                teacher: "Козлов Д.М.",
                isCompleted: false,
                attachments: [
                    Attachment(id: "att-inf-1", name: "Задачи_Графы_BFS.txt", sizeLabel: "12 КБ", mimeType: "text/plain", url: "demo://graphs-bfs.txt")
                ]
            ),
            HomeworkItem(
                id: "hw5",
                subject: "Английский язык",
                dateAssigned: thu,
                dueDate: sat,
                text: "Workbook p. 54 ex. 1–4, выучить новую лексику из Module 5b.",
                teacher: "Соколова А.И.",
                isCompleted: false,
                attachments: []
            ),
        ]

        let schedule: [DaySchedule] = [
            DaySchedule(
                date: mon,
                dayOfWeek: "Понедельник",
                shortDay: "Пн",
                lessons: [
                    Lesson(id: "m1", number: 1, startTime: "08:30", endTime: "09:15", subject: "Алгебра", room: "304", teacher: "Иванова Е.В.", topic: "Квадратные уравнения", homeworkSummary: "№412, №415, №418", hasAttachments: true, grades: grades.filter { $0.id == "g1" }),
                    Lesson(id: "m2", number: 2, startTime: "09:25", endTime: "10:10", subject: "Физика", room: "212", teacher: "Петров А.С.", topic: "Электрический ток", homeworkSummary: nil, hasAttachments: false, grades: grades.filter { $0.id == "g4" }),
                    Lesson(id: "m3", number: 3, startTime: "10:30", endTime: "11:15", subject: "Русский язык", room: "115", teacher: "Смирнова О.Н.", topic: "Сложноподчинённые предложения", homeworkSummary: nil, hasAttachments: false, grades: []),
                ]
            ),
            DaySchedule(
                date: tue,
                dayOfWeek: "Вторник",
                shortDay: "Вт",
                lessons: [
                    Lesson(id: "t1", number: 1, startTime: "08:30", endTime: "09:15", subject: "Русский язык", room: "115", teacher: "Смирнова О.Н.", topic: "Знаки препинания в СПП", homeworkSummary: "Упр. 194 письменно", hasAttachments: false, grades: grades.filter { $0.id == "g6" }),
                    Lesson(id: "t2", number: 2, startTime: "09:25", endTime: "10:10", subject: "Физика", room: "212", teacher: "Петров А.С.", topic: "Лабораторная работа №4", homeworkSummary: "Параграф 28 + отчёт", hasAttachments: true, grades: grades.filter { $0.id == "g3" }),
                    Lesson(id: "t3", number: 3, startTime: "10:30", endTime: "11:15", subject: "Литература", room: "115", teacher: "Смирнова О.Н.", topic: "Лирика XIX века", homeworkSummary: nil, hasAttachments: false, grades: []),
                ]
            ),
            DaySchedule(
                date: wed,
                dayOfWeek: "Среда",
                shortDay: "Ср",
                lessons: [
                    Lesson(id: "w1", number: 1, startTime: "08:30", endTime: "09:15", subject: "Информатика", room: "401", teacher: "Козлов Д.М.", topic: "Графы и BFS", homeworkSummary: "Задачи на графы (BFS)", hasAttachments: true, grades: grades.filter { $0.id == "g7" }),
                    Lesson(id: "w2", number: 2, startTime: "09:25", endTime: "10:10", subject: "Алгебра", room: "304", teacher: "Иванова Е.В.", topic: "Теорема Виета", homeworkSummary: nil, hasAttachments: false, grades: grades.filter { $0.id == "g2" }),
                ]
            ),
            DaySchedule(
                date: thu,
                dayOfWeek: "Четверг",
                shortDay: "Чт",
                lessons: [
                    Lesson(id: "th1", number: 1, startTime: "08:30", endTime: "09:15", subject: "Русский язык", room: "115", teacher: "Смирнова О.Н.", topic: "Контрольный диктант", homeworkSummary: nil, hasAttachments: false, grades: grades.filter { $0.id == "g5" }),
                    Lesson(id: "th2", number: 2, startTime: "09:25", endTime: "10:10", subject: "Английский язык", room: "205", teacher: "Соколова А.И.", topic: "Module 5b", homeworkSummary: "Workbook p. 54", hasAttachments: false, grades: grades.filter { $0.id == "g9" }),
                ]
            ),
            DaySchedule(
                date: fri,
                dayOfWeek: "Пятница",
                shortDay: "Пт",
                lessons: [
                    Lesson(id: "f1", number: 1, startTime: "08:30", endTime: "09:15", subject: "Химия", room: "310", teacher: "Морозова Т.К.", topic: "ОВР", homeworkSummary: nil, hasAttachments: false, grades: grades.filter { $0.id == "g10" }),
                    Lesson(id: "f2", number: 2, startTime: "09:25", endTime: "10:10", subject: "История", room: "218", teacher: "Волкова Н.П.", topic: "Культура XIX века", homeworkSummary: nil, hasAttachments: false, grades: grades.filter { $0.id == "g8" }),
                ]
            ),
            DaySchedule(
                date: sat,
                dayOfWeek: "Суббота",
                shortDay: "Сб",
                lessons: [
                    Lesson(id: "s1", number: 1, startTime: "09:00", endTime: "09:45", subject: "Английский язык", room: "205", teacher: "Соколова А.И.", topic: "Разговорный клуб", homeworkSummary: nil, hasAttachments: false, grades: []),
                    Lesson(id: "s2", number: 2, startTime: "09:55", endTime: "10:40", subject: "Алгебра", room: "304", teacher: "Иванова Е.В.", topic: "Подготовка к ОГЭ", homeworkSummary: nil, hasAttachments: false, grades: []),
                ]
            ),
        ]

        return (schedule, grades, homework)
    }
}
