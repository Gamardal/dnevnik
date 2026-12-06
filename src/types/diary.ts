export type RegionSystemId =
  | 'myschool'
  | 'dnevnik_ru'
  | 'netschool'
  | 'bars'
  | 'mesh'
  | 'mosreg'
  | 'demo';

export interface RegionConfig {
  id: RegionSystemId;
  name: string;
  shortName: string;
  description: string;
  regionsExample: string;
  portalUrl: string;
  gosuslugiAuthUrl: string;
  callbackUrlPatterns: string[];
  requiresServerUrl?: boolean;
  defaultServerUrl?: string;
  accentColor: string;
  badge: string;
}

export interface AuthSession {
  systemId: RegionSystemId;
  regionName: string;
  serverUrl?: string;
  accessToken?: string;
  cookies?: string;
  studentName: string;
  schoolName: string;
  className: string;
  isDemo: boolean;
  authenticatedAt: string;
}

export type GradeWeight = 1 | 2 | 3 | 4 | 5;

export interface Grade {
  id: string;
  subject: string;
  value: 1 | 2 | 3 | 4 | 5;
  date: string; // YYYY-MM-DD
  reason: string; // За что поставлена: Контрольная работа, Ответ у доски и т.д.
  weight: GradeWeight; // Важность / коэффициент
  weightLabel: string;
  teacher?: string;
  comment?: string;
}

export interface SubjectSummary {
  subject: string;
  weightedAverage: number;
  simpleAverage: number;
  gradesCount: number;
  grades: Grade[];
}

export interface Attachment {
  id: string;
  name: string;
  sizeLabel: string;
  mimeType: string;
  url: string;
  isDemoFile?: boolean;
}

export interface HomeworkItem {
  id: string;
  subject: string;
  dateAssigned: string; // YYYY-MM-DD
  dueDate: string; // YYYY-MM-DD
  text: string;
  teacher?: string;
  isCompleted: boolean;
  attachments: Attachment[];
}

export interface Lesson {
  id: string;
  number: number;
  startTime: string;
  endTime: string;
  subject: string;
  room: string;
  teacher: string;
  topic?: string;
  homeworkSummary?: string;
  hasAttachments?: boolean;
  grades?: Grade[];
}

export interface DaySchedule {
  date: string; // YYYY-MM-DD
  dayOfWeek: string;
  shortDay: string;
  isHoliday?: boolean;
  holidayName?: string;
  lessons: Lesson[];
}

export interface DownloadedFileRecord {
  attachmentId: string;
  localUri: string;
  name: string;
  downloadedAt: string;
}
