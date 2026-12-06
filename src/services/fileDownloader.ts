import { Directory, File, Paths } from 'expo-file-system';
import * as Sharing from 'expo-sharing';
import { Attachment, AuthSession, DownloadedFileRecord } from '@/types/diary';

const DEMO_FILE_CONTENTS: Record<string, string> = {
  'demo://lab4-template.txt': [
    'ЛАБОРАТОРНАЯ РАБОТА №4',
    'Тема: Измерение ЭДС и внутреннего сопротивления источника тока',
    '',
    '1. Цель работы: научиться определять ЭДС и внутреннее сопротивление.',
    '2. Приборы и материалы: источник тока, амперметр, вольтметр, реостат, ключ.',
    '3. Формула для расчёта: I = E / (R + r)',
    '4. Таблица измерений: [заполнить по результатам опыта]',
    '5. Вывод: ...',
  ].join('\n'),
  'demo://graphs-bfs.txt': [
    'ИНФОРМАТИКА — ЗАДАЧИ НА ГРАФЫ (BFS)',
    '',
    'Задача 1: Дан невзвешенный граф из N вершин и M рёбер.',
    'Найдите кратчайшее расстояние от вершины S до всех остальных вершин.',
    '',
    'Подсказка: используйте очередь (queue) и массив расстояний dist[].',
    'Сложность алгоритма: O(N + M).',
  ].join('\n'),
  'demo://history-notes.txt': [
    'ИСТОРИЯ РОССИИ — XIX ВЕК',
    'Основные реформы 1860–1870-х годов:',
    '- 1861 г. — Отмена крепостного права',
    '- 1864 г. — Земская и судебная реформы',
    '- 1870 г. — Городская реформа',
    '- 1874 г. — Военная реформа (всеобщая воинская повинность)',
  ].join('\n'),
};

function sanitizeFileName(name: string): string {
  return name.replace(/[^a-zA-Zа-яА-ЯёЁ0-9._-]/g, '_');
}

export async function downloadAttachment(
  attachment: Attachment,
  session?: AuthSession | null
): Promise<DownloadedFileRecord> {
  const downloadsDir = new Directory(Paths.document, 'diary_downloads');
  if (!downloadsDir.exists) {
    downloadsDir.create({ intermediates: true, idempotent: true });
  }

  const safeName = sanitizeFileName(attachment.name);
  const targetFile = new File(downloadsDir, safeName);

  if (attachment.url.startsWith('demo://')) {
    const content =
      DEMO_FILE_CONTENTS[attachment.url] ??
      `Файл задания: ${attachment.name}\nСкачано в приложении Дневник+`;
    targetFile.create({ intermediates: true, overwrite: true });
    targetFile.write(content);
  } else {
    const headers: Record<string, string> = {};
    if (session?.accessToken) {
      headers.Authorization = `Bearer ${session.accessToken}`;
    }
    if (session?.cookies) {
      headers.Cookie = session.cookies;
    }

    await File.downloadFileAsync(attachment.url, targetFile, {
      idempotent: true,
      headers: Object.keys(headers).length > 0 ? headers : undefined,
    });
  }

  return {
    attachmentId: attachment.id,
    localUri: targetFile.uri,
    name: attachment.name,
    downloadedAt: new Date().toISOString(),
  };
}

export async function openOrShareDownloadedFile(
  localUri: string,
  mimeType?: string
): Promise<void> {
  const file = new File(localUri);
  try {
    const canPreview = await File.canPreview(file);
    if (canPreview) {
      await File.preview(file, { mimeType });
      return;
    }
  } catch {
    // Fallback to system share sheet if native preview is unavailable
  }

  const isSharingAvailable = await Sharing.isAvailableAsync();
  if (isSharingAvailable) {
    await Sharing.shareAsync(localUri, { mimeType });
  } else {
    throw new Error('На этом устройстве недоступно открытие файла');
  }
}
