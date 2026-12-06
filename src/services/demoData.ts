import { DaySchedule, Grade, HomeworkItem } from '@/types/diary';

function formatIsoDate(date: Date): string {
  const year = date.getFullYear();
  const month = String(date.getMonth() + 1).padStart(2, '0');
  const day = String(date.getDate()).padStart(2, '0');
  return `${year}-${month}-${day}`;
}

function getMondayOfCurrentWeek(): Date {
  const now = new Date();
  const day = now.getDay(); // 0 = Sun, 1 = Mon...
  const diff = day === 0 ? -6 : 1 - day;
  const monday = new Date(now);
  monday.setDate(now.getDate() + diff);
  monday.setHours(0, 0, 0, 0);
  return monday;
}

function addDays(base: Date, offset: number): string {
  const d = new Date(base);
  d.setDate(base.getDate() + offset);
  return formatIsoDate(d);
}

export function buildDemoData(): {
  schedule: DaySchedule[];
  grades: Grade[];
  homework: HomeworkItem[];
} {
  const monday = getMondayOfCurrentWeek();
  const mon = addDays(monday, 0);
  const tue = addDays(monday, 1);
  const wed = addDays(monday, 2);
  const thu = addDays(monday, 3);
  const fri = addDays(monday, 4);
  const sat = addDays(monday, 5);

  const grades: Grade[] = [
    {
      id: 'g1',
      subject: 'Алгебра',
      value: 5,
      date: mon,
      reason: 'Контрольная работа: Квадратные уравнения',
      weight: 4,
      weightLabel: 'Контрольная',
      teacher: 'Иванова Е.В.',
      comment: 'Отличное решение всех задач со звёздочкой',
    },
    {
      id: 'g2',
      subject: 'Алгебра',
      value: 4,
      date: wed,
      reason: 'Самостоятельная работа',
      weight: 2,
      weightLabel: 'Повышенная',
      teacher: 'Иванова Е.В.',
      comment: 'Небольшая вычислительная ошибка в №3',
    },
    {
      id: 'g3',
      subject: 'Физика',
      value: 5,
      date: tue,
      reason: 'Лабораторная работа №4',
      weight: 3,
      weightLabel: 'Важная работа',
      teacher: 'Петров А.С.',
    },
    {
      id: 'g4',
      subject: 'Физика',
      value: 3,
      date: mon,
      reason: 'Ответ у доски',
      weight: 1,
      weightLabel: 'Обычная',
      teacher: 'Петров А.С.',
      comment: 'Повторить формулу закона Ома для полной цепи',
    },
    {
      id: 'g5',
      subject: 'Русский язык',
      value: 5,
      date: thu,
      reason: 'Диктант с грамматическим заданием',
      weight: 4,
      weightLabel: 'Контрольная',
      teacher: 'Смирнова О.Н.',
    },
    {
      id: 'g6',
      subject: 'Русский язык',
      value: 4,
      date: tue,
      reason: 'Домашнее задание',
      weight: 1,
      weightLabel: 'Обычная',
      teacher: 'Смирнова О.Н.',
    },
    {
      id: 'g7',
      subject: 'Информатика',
      value: 5,
      date: wed,
      reason: 'Практическая работа: Алгоритмы на графах',
      weight: 3,
      weightLabel: 'Важная работа',
      teacher: 'Козлов Д.М.',
    },
    {
      id: 'g8',
      subject: 'История',
      value: 4,
      date: fri,
      reason: 'Устный ответ на уроке',
      weight: 1,
      weightLabel: 'Обычная',
      teacher: 'Волкова Н.П.',
    },
    {
      id: 'g9',
      subject: 'Английский язык',
      value: 5,
      date: thu,
      reason: 'Аудирование и тест по модулю 5',
      weight: 3,
      weightLabel: 'Важная работа',
      teacher: 'Соколова А.И.',
    },
    {
      id: 'g10',
      subject: 'Химия',
      value: 4,
      date: fri,
      reason: 'Проверочная работа: Окислительно-восстановительные реакции',
      weight: 2,
      weightLabel: 'Повышенная',
      teacher: 'Морозова Т.К.',
    },
  ];

  const homework: HomeworkItem[] = [
    {
      id: 'hw1',
      subject: 'Алгебра',
      dateAssigned: mon,
      dueDate: wed,
      text: 'Решить №412, №415 (а, б), №418. Повторить теорему Виета и подготовиться к мини-тесту.',
      teacher: 'Иванова Е.В.',
      isCompleted: true,
      attachments: [
        {
          id: 'att-alg-1',
          name: 'Варианты_подготовки_Алгебра.pdf',
          sizeLabel: '240 КБ',
          mimeType: 'application/pdf',
          url: 'https://www.w3.org/WAI/ER/tests/xhtml/testfiles/resources/pdf/dummy.pdf',
          isDemoFile: true,
        },
      ],
    },
    {
      id: 'hw2',
      subject: 'Физика',
      dateAssigned: tue,
      dueDate: thu,
      text: 'Параграф 28, ответить на вопросы в конце главы. Оформить отчёт по лабораторной работе №4 в файле.',
      teacher: 'Петров А.С.',
      isCompleted: false,
      attachments: [
        {
          id: 'att-phys-1',
          name: 'Шаблон_Лабораторная_4.txt',
          sizeLabel: '18 КБ',
          mimeType: 'text/plain',
          url: 'demo://lab4-template.txt',
          isDemoFile: true,
        },
        {
          id: 'att-phys-2',
          name: 'Методичка_Закон_Ома.pdf',
          sizeLabel: '412 КБ',
          mimeType: 'application/pdf',
          url: 'https://www.w3.org/WAI/ER/tests/xhtml/testfiles/resources/pdf/dummy.pdf',
          isDemoFile: true,
        },
      ],
    },
    {
      id: 'hw3',
      subject: 'Русский язык',
      dateAssigned: tue,
      dueDate: thu,
      text: 'Упражнение 194 письменно, выделить грамматические основы и составить схемы сложных предложений.',
      teacher: 'Смирнова О.Н.',
      isCompleted: false,
      attachments: [],
    },
    {
      id: 'hw4',
      subject: 'Информатика',
      dateAssigned: wed,
      dueDate: fri,
      text: 'Написать программу поиска кратчайшего пути (BFS) и прикрепить исходный код или разобрать задания из файла.',
      teacher: 'Козлов Д.М.',
      isCompleted: false,
      attachments: [
        {
          id: 'att-inf-1',
          name: 'Задачи_Графы_BFS.txt',
          sizeLabel: '12 КБ',
          mimeType: 'text/plain',
          url: 'demo://graphs-bfs.txt',
          isDemoFile: true,
        },
      ],
    },
    {
      id: 'hw5',
      subject: 'Английский язык',
      dateAssigned: thu,
      dueDate: sat,
      text: 'Workbook p. 54 ex. 1–4, выучить новую лексику из Module 5b.',
      teacher: 'Соколова А.И.',
      isCompleted: false,
      attachments: [],
    },
    {
      id: 'hw6',
      subject: 'История',
      dateAssigned: wed,
      dueDate: fri,
      text: 'Подготовить краткий доклад (5–7 предложений) по реформам XIX века. Ознакомиться с картой в файле.',
      teacher: 'Волкова Н.П.',
      isCompleted: true,
      attachments: [
        {
          id: 'att-hist-1',
          name: 'Конспект_Реформы_19_век.txt',
          sizeLabel: '15 КБ',
          mimeType: 'text/plain',
          url: 'demo://history-notes.txt',
          isDemoFile: true,
        },
      ],
    },
  ];

  const schedule: DaySchedule[] = [
    {
      date: mon,
      dayOfWeek: 'Понедельник',
      shortDay: 'Пн',
      lessons: [
        {
          id: 'm1',
          number: 1,
          startTime: '08:30',
          endTime: '09:15',
          subject: 'Алгебра',
          room: '304',
          teacher: 'Иванова Е.В.',
          topic: 'Квадратные уравнения и дискриминант',
          homeworkSummary: '№412, №415 (а, б), №418',
          hasAttachments: true,
          grades: grades.filter((g) => g.id === 'g1'),
        },
        {
          id: 'm2',
          number: 2,
          startTime: '09:25',
          endTime: '10:10',
          subject: 'Физика',
          room: '212',
          teacher: 'Петров А.С.',
          topic: 'Электрический ток в различных средах',
          grades: grades.filter((g) => g.id === 'g4'),
        },
        {
          id: 'm3',
          number: 3,
          startTime: '10:30',
          endTime: '11:15',
          subject: 'Русский язык',
          room: '115',
          teacher: 'Смирнова О.Н.',
          topic: 'Сложноподчинённые предложения',
        },
        {
          id: 'm4',
          number: 4,
          startTime: '11:30',
          endTime: '12:15',
          subject: 'Английский язык',
          room: '205',
          teacher: 'Соколова А.И.',
          topic: 'Technology & Future',
        },
        {
          id: 'm5',
          number: 5,
          startTime: '12:25',
          endTime: '13:10',
          subject: 'Физкультура',
          room: 'Спортзал',
          teacher: 'Кузнецов В.И.',
          topic: 'Лёгкая атлетика',
        },
      ],
    },
    {
      date: tue,
      dayOfWeek: 'Вторник',
      shortDay: 'Вт',
      lessons: [
        {
          id: 't1',
          number: 1,
          startTime: '08:30',
          endTime: '09:15',
          subject: 'Русский язык',
          room: '115',
          teacher: 'Смирнова О.Н.',
          topic: 'Знаки препинания в СПП',
          homeworkSummary: 'Упражнение 194 письменно',
          grades: grades.filter((g) => g.id === 'g6'),
        },
        {
          id: 't2',
          number: 2,
          startTime: '09:25',
          endTime: '10:10',
          subject: 'Физика',
          room: '212',
          teacher: 'Петров А.С.',
          topic: 'Лабораторная работа №4',
          homeworkSummary: 'Параграф 28 + отчёт по лабораторной',
          hasAttachments: true,
          grades: grades.filter((g) => g.id === 'g3'),
        },
        {
          id: 't3',
          number: 3,
          startTime: '10:30',
          endTime: '11:15',
          subject: 'Литература',
          room: '115',
          teacher: 'Смирнова О.Н.',
          topic: 'Лирика XIX века',
        },
        {
          id: 't4',
          number: 4,
          startTime: '11:30',
          endTime: '12:15',
          subject: 'Биология',
          room: '309',
          teacher: 'Орлова М.Д.',
          topic: 'Строение клетки и обмен веществ',
        },
      ],
    },
    {
      date: wed,
      dayOfWeek: 'Среда',
      shortDay: 'Ср',
      lessons: [
        {
          id: 'w1',
          number: 1,
          startTime: '08:30',
          endTime: '09:15',
          subject: 'Информатика',
          room: '401',
          teacher: 'Козлов Д.М.',
          topic: 'Графы и поиск в ширину (BFS)',
          homeworkSummary: 'Задачи на графы (BFS)',
          hasAttachments: true,
          grades: grades.filter((g) => g.id === 'g7'),
        },
        {
          id: 'w2',
          number: 2,
          startTime: '09:25',
          endTime: '10:10',
          subject: 'Алгебра',
          room: '304',
          teacher: 'Иванова Е.В.',
          topic: 'Теорема Виета',
          grades: grades.filter((g) => g.id === 'g2'),
        },
        {
          id: 'w3',
          number: 3,
          startTime: '10:30',
          endTime: '11:15',
          subject: 'История',
          room: '218',
          teacher: 'Волкова Н.П.',
          topic: 'Внутренняя политика России в XIX веке',
          homeworkSummary: 'Доклад по реформам XIX века',
          hasAttachments: true,
        },
        {
          id: 'w4',
          number: 4,
          startTime: '11:30',
          endTime: '12:15',
          subject: 'Геометрия',
          room: '304',
          teacher: 'Иванова Е.В.',
          topic: 'Подобие треугольников',
        },
      ],
    },
    {
      date: thu,
      dayOfWeek: 'Четверг',
      shortDay: 'Чт',
      lessons: [
        {
          id: 'th1',
          number: 1,
          startTime: '08:30',
          endTime: '09:15',
          subject: 'Русский язык',
          room: '115',
          teacher: 'Смирнова О.Н.',
          topic: 'Контрольный диктант',
          grades: grades.filter((g) => g.id === 'g5'),
        },
        {
          id: 'th2',
          number: 2,
          startTime: '09:25',
          endTime: '10:10',
          subject: 'Английский язык',
          room: '205',
          teacher: 'Соколова А.И.',
          topic: 'Module 5b — Аудирование',
          homeworkSummary: 'Workbook p. 54 ex. 1–4',
          grades: grades.filter((g) => g.id === 'g9'),
        },
        {
          id: 'th3',
          number: 3,
          startTime: '10:30',
          endTime: '11:15',
          subject: 'Физика',
          room: '212',
          teacher: 'Петров А.С.',
          topic: 'Работа и мощность тока',
        },
        {
          id: 'th4',
          number: 4,
          startTime: '11:30',
          endTime: '12:15',
          subject: 'Обществознание',
          room: '218',
          teacher: 'Волкова Н.П.',
          topic: 'Экономика и рынок',
        },
      ],
    },
    {
      date: fri,
      dayOfWeek: 'Пятница',
      shortDay: 'Пт',
      lessons: [
        {
          id: 'f1',
          number: 1,
          startTime: '08:30',
          endTime: '09:15',
          subject: 'Химия',
          room: '310',
          teacher: 'Морозова Т.К.',
          topic: 'Окислительно-восстановительные реакции',
          grades: grades.filter((g) => g.id === 'g10'),
        },
        {
          id: 'f2',
          number: 2,
          startTime: '09:25',
          endTime: '10:10',
          subject: 'История',
          room: '218',
          teacher: 'Волкова Н.П.',
          topic: 'Культура и наука в XIX веке',
          grades: grades.filter((g) => g.id === 'g8'),
        },
        {
          id: 'f3',
          number: 3,
          startTime: '10:30',
          endTime: '11:15',
          subject: 'Информатика',
          room: '401',
          teacher: 'Козлов Д.М.',
          topic: 'Разбор практических задач',
        },
        {
          id: 'f4',
          number: 4,
          startTime: '11:30',
          endTime: '12:15',
          subject: 'География',
          room: '208',
          teacher: 'Белов И.Г.',
          topic: 'Природные ресурсы регионов РФ',
        },
      ],
    },
    {
      date: sat,
      dayOfWeek: 'Суббота',
      shortDay: 'Сб',
      lessons: [
        {
          id: 's1',
          number: 1,
          startTime: '09:00',
          endTime: '09:45',
          subject: 'Английский язык',
          room: '205',
          teacher: 'Соколова А.И.',
          topic: 'Разговорный клуб',
        },
        {
          id: 's2',
          number: 2,
          startTime: '09:55',
          endTime: '10:40',
          subject: 'Алгебра',
          room: '304',
          teacher: 'Иванова Е.В.',
          topic: 'Подготовка к ОГЭ / олимпиаде',
        },
      ],
    },
  ];

  return { schedule, grades, homework };
}
