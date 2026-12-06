import { Ionicons } from '@expo/vector-icons';
import React, { useMemo, useState } from 'react';
import {
  ActivityIndicator,
  Alert,
  Pressable,
  RefreshControl,
  ScrollView,
  StyleSheet,
  Text,
  View,
} from 'react-native';
import { SafeAreaView } from 'react-native-safe-area-context';
import { useAppTheme } from '@/constants/theme';
import { useDiary } from '@/context/DiaryContext';
import { Attachment } from '@/types/diary';

type HomeworkFilter = 'all' | 'pending' | 'files' | 'done';

function formatRuDate(isoDate: string): string {
  const [y, m, d] = isoDate.split('-');
  if (!y || !m || !d) return isoDate;
  return `${d}.${m}`;
}

export default function HomeworkScreen() {
  const theme = useAppTheme();
  const {
    homework,
    downloadedFiles,
    downloadingIds,
    isRefreshing,
    refreshData,
    toggleHomeworkCompleted,
    downloadAndOpenAttachment,
  } = useDiary();

  const [filter, setFilter] = useState<HomeworkFilter>('all');

  const filtered = useMemo(() => {
    switch (filter) {
      case 'pending':
        return homework.filter((h) => !h.isCompleted);
      case 'files':
        return homework.filter((h) => h.attachments.length > 0);
      case 'done':
        return homework.filter((h) => h.isCompleted);
      default:
        return homework;
    }
  }, [filter, homework]);

  const handleOpenAttachment = async (attachment: Attachment) => {
    try {
      await downloadAndOpenAttachment(attachment);
    } catch (error) {
      const msg = error instanceof Error ? error.message : 'Не удалось скачать файл';
      Alert.alert('Ошибка загрузки', msg);
    }
  };

  const filters: { key: HomeworkFilter; label: string }[] = [
    { key: 'all', label: 'Все' },
    { key: 'pending', label: 'Осталось' },
    { key: 'files', label: 'С файлами' },
    { key: 'done', label: 'Выполнено' },
  ];

  return (
    <SafeAreaView style={[styles.safe, { backgroundColor: theme.background }]} edges={['top']}>
      <View style={styles.header}>
        <Text style={[styles.title, { color: theme.text }]}>Домашние задания</Text>
        <Text style={[styles.subtitle, { color: theme.textSecondary }]}>
          Отмечайте выполненное и скачивайте прикреплённые файлы
        </Text>
      </View>

      <ScrollView
        horizontal
        showsHorizontalScrollIndicator={false}
        style={styles.filterBar}
        contentContainerStyle={styles.filterContent}
      >
        {filters.map((f) => {
          const isActive = f.key === filter;
          return (
            <Pressable
              key={f.key}
              onPress={() => setFilter(f.key)}
              style={[
                styles.filterChip,
                {
                  backgroundColor: isActive ? theme.primary : theme.surface,
                  borderColor: isActive ? theme.primary : theme.border,
                },
              ]}
            >
              <Text
                style={[
                  styles.filterText,
                  { color: isActive ? '#FFFFFF' : theme.textSecondary },
                ]}
              >
                {f.label}
              </Text>
            </Pressable>
          );
        })}
      </ScrollView>

      <ScrollView
        contentContainerStyle={styles.listContent}
        showsVerticalScrollIndicator={false}
        refreshControl={
          <RefreshControl
            refreshing={isRefreshing}
            onRefresh={refreshData}
            tintColor={theme.primary}
          />
        }
      >
        {filtered.map((item) => (
          <View
            key={item.id}
            style={[
              styles.hwCard,
              {
                backgroundColor: theme.surface,
                borderColor: theme.border,
                opacity: item.isCompleted ? 0.8 : 1,
              },
            ]}
          >
            <View style={styles.hwTopRow}>
              <Pressable
                onPress={() => toggleHomeworkCompleted(item.id)}
                style={styles.checkRow}
              >
                <Ionicons
                  name={item.isCompleted ? 'checkbox' : 'square-outline'}
                  size={24}
                  color={item.isCompleted ? theme.success : theme.textMuted}
                />
                <View>
                  <Text
                    style={[
                      styles.hwSubject,
                      {
                        color: theme.text,
                        textDecorationLine: item.isCompleted ? 'line-through' : 'none',
                      },
                    ]}
                  >
                    {item.subject}
                  </Text>
                  {item.teacher ? (
                    <Text style={[styles.hwTeacher, { color: theme.textMuted }]}>
                      {item.teacher}
                    </Text>
                  ) : null}
                </View>
              </Pressable>

              <View style={[styles.duePill, { backgroundColor: theme.surfaceMuted }]}>
                <Ionicons name="time-outline" size={12} color={theme.textSecondary} />
                <Text style={[styles.dueText, { color: theme.textSecondary }]}>
                  до {formatRuDate(item.dueDate)}
                </Text>
              </View>
            </View>

            <Text style={[styles.hwText, { color: theme.textSecondary }]}>{item.text}</Text>

            {item.attachments.length > 0 ? (
              <View style={styles.attachmentsWrap}>
                {item.attachments.map((att) => {
                  const isDownloading = Boolean(downloadingIds[att.id]);
                  const isDownloaded = Boolean(downloadedFiles[att.id]);

                  return (
                    <Pressable
                      key={att.id}
                      onPress={() => handleOpenAttachment(att)}
                      disabled={isDownloading}
                      style={({ pressed }) => [
                        styles.attCard,
                        {
                          backgroundColor: isDownloaded ? theme.successSoft : theme.primarySoft,
                          opacity: pressed ? 0.85 : 1,
                        },
                      ]}
                    >
                      <Ionicons
                        name={isDownloaded ? 'document-attach' : 'document-outline'}
                        size={18}
                        color={isDownloaded ? theme.success : theme.primary}
                      />
                      <View style={styles.attInfo}>
                        <Text
                          numberOfLines={1}
                          style={[
                            styles.attName,
                            { color: isDownloaded ? theme.success : theme.primary },
                          ]}
                        >
                          {att.name}
                        </Text>
                        <Text style={[styles.attSize, { color: theme.textMuted }]}>
                          {att.sizeLabel} • {isDownloaded ? 'Скачано — нажмите чтобы открыть' : 'Нажмите чтобы скачать'}
                        </Text>
                      </View>
                      {isDownloading ? (
                        <ActivityIndicator size="small" color={theme.primary} />
                      ) : (
                        <Ionicons
                          name={isDownloaded ? 'open-outline' : 'cloud-download-outline'}
                          size={20}
                          color={isDownloaded ? theme.success : theme.primary}
                        />
                      )}
                    </Pressable>
                  );
                })}
              </View>
            ) : null}
          </View>
        ))}

        {filtered.length === 0 ? (
          <View style={styles.emptyBox}>
            <Ionicons name="checkmark-done-circle-outline" size={40} color={theme.textMuted} />
            <Text style={[styles.emptyText, { color: theme.textSecondary }]}>
              В этом разделе пока нет заданий
            </Text>
          </View>
        ) : null}
      </ScrollView>
    </SafeAreaView>
  );
}

const styles = StyleSheet.create({
  safe: { flex: 1 },
  header: {
    paddingHorizontal: 18,
    paddingTop: 8,
    paddingBottom: 6,
  },
  title: {
    fontSize: 24,
    fontWeight: '800',
    letterSpacing: -0.4,
  },
  subtitle: {
    fontSize: 13,
    marginTop: 2,
  },
  filterBar: {
    maxHeight: 48,
    marginBottom: 8,
  },
  filterContent: {
    paddingHorizontal: 16,
    gap: 8,
    alignItems: 'center',
  },
  filterChip: {
    paddingHorizontal: 14,
    paddingVertical: 7,
    borderRadius: 12,
    borderWidth: 1,
  },
  filterText: {
    fontSize: 13,
    fontWeight: '700',
  },
  listContent: {
    paddingHorizontal: 16,
    paddingBottom: 24,
    gap: 10,
  },
  hwCard: {
    borderRadius: 16,
    borderWidth: 1,
    padding: 14,
    gap: 10,
  },
  hwTopRow: {
    flexDirection: 'row',
    alignItems: 'flex-start',
    justifyContent: 'space-between',
    gap: 10,
  },
  checkRow: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 10,
    flex: 1,
  },
  hwSubject: {
    fontSize: 16,
    fontWeight: '700',
  },
  hwTeacher: {
    fontSize: 12,
    marginTop: 1,
  },
  duePill: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 4,
    paddingHorizontal: 8,
    paddingVertical: 4,
    borderRadius: 8,
  },
  dueText: {
    fontSize: 12,
    fontWeight: '600',
  },
  hwText: {
    fontSize: 14,
    lineHeight: 20,
  },
  attachmentsWrap: {
    gap: 8,
    marginTop: 2,
  },
  attCard: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 10,
    paddingHorizontal: 12,
    paddingVertical: 10,
    borderRadius: 12,
  },
  attInfo: {
    flex: 1,
  },
  attName: {
    fontSize: 13,
    fontWeight: '700',
  },
  attSize: {
    fontSize: 11,
    marginTop: 2,
  },
  emptyBox: {
    alignItems: 'center',
    paddingVertical: 48,
    gap: 10,
  },
  emptyText: {
    fontSize: 14,
  },
});
