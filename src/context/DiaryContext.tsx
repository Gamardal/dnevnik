import * as SecureStore from 'expo-secure-store';
import React, { createContext, useCallback, useContext, useEffect, useState } from 'react';
import { getDiaryProvider } from '@/services/diaryProvider';
import { downloadAttachment, openOrShareDownloadedFile } from '@/services/fileDownloader';
import {
  Attachment,
  AuthSession,
  DaySchedule,
  DownloadedFileRecord,
  Grade,
  HomeworkItem,
} from '@/types/diary';

const SESSION_STORAGE_KEY = 'dnevnik_auth_session_v1';
const COMPLETED_HW_STORAGE_KEY = 'dnevnik_completed_hw_v1';

interface DiaryContextValue {
  session: AuthSession | null;
  isLoadingSession: boolean;
  isRefreshing: boolean;
  notice: string | null;
  schedule: DaySchedule[];
  grades: Grade[];
  homework: HomeworkItem[];
  downloadedFiles: Record<string, DownloadedFileRecord>;
  downloadingIds: Record<string, boolean>;
  loginWithSession: (newSession: AuthSession) => Promise<void>;
  loginDemo: (regionName?: string) => Promise<void>;
  logout: () => Promise<void>;
  refreshData: () => Promise<void>;
  toggleHomeworkCompleted: (homeworkId: string) => Promise<void>;
  downloadAndOpenAttachment: (attachment: Attachment) => Promise<void>;
}

const DiaryContext = createContext<DiaryContextValue | undefined>(undefined);

export function DiaryProvider({ children }: { children: React.ReactNode }) {
  const [session, setSession] = useState<AuthSession | null>(null);
  const [isLoadingSession, setIsLoadingSession] = useState(true);
  const [isRefreshing, setIsRefreshing] = useState(false);
  const [notice, setNotice] = useState<string | null>(null);
  const [schedule, setSchedule] = useState<DaySchedule[]>([]);
  const [grades, setGrades] = useState<Grade[]>([]);
  const [homework, setHomework] = useState<HomeworkItem[]>([]);
  const [downloadedFiles, setDownloadedFiles] = useState<Record<string, DownloadedFileRecord>>({});
  const [downloadingIds, setDownloadingIds] = useState<Record<string, boolean>>({});

  const loadSnapshot = useCallback(async (activeSession: AuthSession) => {
    setIsRefreshing(true);
    try {
      const provider = getDiaryProvider(activeSession);
      const snapshot = await provider.fetchSnapshot(activeSession);

      let completedSet = new Set<string>();
      try {
        const savedCompleted = await SecureStore.getItemAsync(COMPLETED_HW_STORAGE_KEY);
        if (savedCompleted) {
          const ids = JSON.parse(savedCompleted) as string[];
          completedSet = new Set(ids);
        }
      } catch {
        // Ignore local completed cache errors
      }

      setSchedule(snapshot.schedule);
      setGrades(snapshot.grades);
      setHomework(
        snapshot.homework.map((item) => ({
          ...item,
          isCompleted: completedSet.size > 0 ? completedSet.has(item.id) : item.isCompleted,
        }))
      );
      setNotice(snapshot.notice ?? null);
    } finally {
      setIsRefreshing(false);
    }
  }, []);

  useEffect(() => {
    let mounted = true;
    (async () => {
      try {
        const raw = await SecureStore.getItemAsync(SESSION_STORAGE_KEY);
        if (raw && mounted) {
          const parsed = JSON.parse(raw) as AuthSession;
          setSession(parsed);
          await loadSnapshot(parsed);
        }
      } catch {
        // Ignore corrupted session
      } finally {
        if (mounted) {
          setIsLoadingSession(false);
        }
      }
    })();

    return () => {
      mounted = false;
    };
  }, [loadSnapshot]);

  const loginWithSession = useCallback(
    async (newSession: AuthSession) => {
      await SecureStore.setItemAsync(SESSION_STORAGE_KEY, JSON.stringify(newSession));
      setSession(newSession);
      await loadSnapshot(newSession);
    },
    [loadSnapshot]
  );

  const loginDemo = useCallback(
    async (regionName = 'Демо-регион (Все функции)') => {
      const demoSession: AuthSession = {
        systemId: 'demo',
        regionName,
        studentName: 'Алексей Смирнов',
        schoolName: 'Гимназия №1',
        className: '9 «А» класс',
        isDemo: true,
        authenticatedAt: new Date().toISOString(),
      };
      await loginWithSession(demoSession);
    },
    [loginWithSession]
  );

  const logout = useCallback(async () => {
    await SecureStore.deleteItemAsync(SESSION_STORAGE_KEY);
    setSession(null);
    setSchedule([]);
    setGrades([]);
    setHomework([]);
    setNotice(null);
  }, []);

  const refreshData = useCallback(async () => {
    if (!session) return;
    await loadSnapshot(session);
  }, [session, loadSnapshot]);

  const toggleHomeworkCompleted = useCallback(async (homeworkId: string) => {
    setHomework((prev) => {
      const updated = prev.map((item) =>
        item.id === homeworkId ? { ...item, isCompleted: !item.isCompleted } : item
      );
      const completedIds = updated.filter((i) => i.isCompleted).map((i) => i.id);
      SecureStore.setItemAsync(COMPLETED_HW_STORAGE_KEY, JSON.stringify(completedIds)).catch(
        () => {}
      );
      return updated;
    });
  }, []);

  const downloadAndOpenAttachment = useCallback(
    async (attachment: Attachment) => {
      const existing = downloadedFiles[attachment.id];
      if (existing) {
        await openOrShareDownloadedFile(existing.localUri, attachment.mimeType);
        return;
      }

      setDownloadingIds((prev) => ({ ...prev, [attachment.id]: true }));
      try {
        const record = await downloadAttachment(attachment, session);
        setDownloadedFiles((prev) => ({ ...prev, [attachment.id]: record }));
        await openOrShareDownloadedFile(record.localUri, attachment.mimeType);
      } finally {
        setDownloadingIds((prev) => ({ ...prev, [attachment.id]: false }));
      }
    },
    [downloadedFiles, session]
  );

  return (
    <DiaryContext.Provider
      value={{
        session,
        isLoadingSession,
        isRefreshing,
        notice,
        schedule,
        grades,
        homework,
        downloadedFiles,
        downloadingIds,
        loginWithSession,
        loginDemo,
        logout,
        refreshData,
        toggleHomeworkCompleted,
        downloadAndOpenAttachment,
      }}
    >
      {children}
    </DiaryContext.Provider>
  );
}

export function useDiary(): DiaryContextValue {
  const ctx = useContext(DiaryContext);
  if (!ctx) {
    throw new Error('useDiary must be used within DiaryProvider');
  }
  return ctx;
}
