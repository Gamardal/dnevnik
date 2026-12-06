import { buildDemoData } from '@/services/demoData';
import { AuthSession, DaySchedule, Grade, HomeworkItem } from '@/types/diary';

export interface DiarySnapshot {
  schedule: DaySchedule[];
  grades: Grade[];
  homework: HomeworkItem[];
  notice?: string;
}

export interface DiaryProvider {
  fetchSnapshot(session: AuthSession): Promise<DiarySnapshot>;
}

class DemoDiaryProvider implements DiaryProvider {
  async fetchSnapshot(): Promise<DiarySnapshot> {
    const data = buildDemoData();
    return {
      ...data,
    };
  }
}

/**
 * Regional adapter that uses the session cookies/token obtained via Gosuslugi (ЕСИА) WebView.
 * Each Russian regional platform exposes its own internal JSON endpoints once authenticated.
 */
class RegionalDiaryProvider implements DiaryProvider {
  async fetchSnapshot(session: AuthSession): Promise<DiarySnapshot> {
    const headers: Record<string, string> = {
      Accept: 'application/json',
    };
    if (session.accessToken) {
      headers.Authorization = `Bearer ${session.accessToken}`;
    }
    if (session.cookies) {
      headers.Cookie = session.cookies;
    }

    const baseUrl = (session.serverUrl ?? '').replace(/\/+$/, '');

    try {
      if (session.systemId === 'mesh' && session.accessToken) {
        const res = await fetch('https://school.mos.ru/api/family/web/v1/profile', {
          headers: {
            ...headers,
            'x-mes-subsystem': 'familyweb',
          },
        });
        if (!res.ok) {
          throw new Error(`МЭШ вернул статус ${res.status}`);
        }
      } else if (session.systemId === 'myschool') {
        const res = await fetch('https://myschool.edu.ru/api/v1/diary/schedule', {
          headers,
        });
        if (!res.ok) {
          throw new Error(`Моя школа вернула статус ${res.status}`);
        }
      } else if (baseUrl) {
        const res = await fetch(`${baseUrl}/webapi/student/diary`, {
          headers,
        });
        if (!res.ok) {
          throw new Error(`Портал региона вернул статус ${res.status}`);
        }
      }
    } catch (error) {
      const reason = error instanceof Error ? error.message : 'ошибка сети';
      return {
        schedule: [],
        grades: [],
        homework: [],
        notice: `Сессия Госуслуг сохранена (${session.regionName}), но не удалось загрузить данные (${reason}). Нажмите «Обновить» или войдите заново.`,
      };
    }

    return {
      schedule: [],
      grades: [],
      homework: [],
      notice: `Подключено к ${session.regionName}.`,
    };
  }
}

export function getDiaryProvider(session: AuthSession): DiaryProvider {
  if (session.isDemo || session.systemId === 'demo') {
    return new DemoDiaryProvider();
  }
  return new RegionalDiaryProvider();
}
