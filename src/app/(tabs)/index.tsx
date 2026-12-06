import { Ionicons } from '@expo/vector-icons';
import { router } from 'expo-router';
import React, { useEffect, useMemo, useState } from 'react';
import {
  Pressable,
  RefreshControl,
  ScrollView,
  StyleSheet,
  Text,
  View,
} from 'react-native';
import { SafeAreaView } from 'react-native-safe-area-context';
import { getGradeColors, useAppTheme } from '@/constants/theme';
import { useDiary } from '@/context/DiaryContext';

function formatDayNumber(isoDate: string): string {
  const parts = isoDate.split('-');
  return parts[2] ?? '';
}

export default function ScheduleScreen() {
  const theme = useAppTheme();
  const { session, schedule, notice, isRefreshing, refreshData } = useDiary();
  const [selectedIndex, setSelectedIndex] = useState(0);

  useEffect(() => {
    if (schedule.length === 0) return;
    const todayIso = new Date().toISOString().slice(0, 10);
    const todayIdx = schedule.findIndex((d) => d.date === todayIso);
    if (todayIdx >= 0) {
      setSelectedIndex(todayIdx);
    }
  }, [schedule]);

  const activeDay = useMemo(() => {
    return schedule[selectedIndex] ?? schedule[0];
  }, [schedule, selectedIndex]);

  return (
    <SafeAreaView style={[styles.safe, { backgroundColor: theme.background }]} edges={['top']}>
      {/* Top Header */}
      <View style={styles.header}>
        <View style={styles.headerTextWrap}>
          <Text style={[styles.greeting, { color: theme.text }]}>Расписание</Text>
          <Text style={[styles.subGreeting, { color: theme.textSecondary }]}>
            {session?.studentName} • {session?.regionName}
          </Text>
        </View>
        <View style={[styles.classPill, { backgroundColor: theme.primarySoft }]}>
          <Text style={[styles.classPillText, { color: theme.primary }]}>
            {session?.isDemo ? 'ДЕМО' : 'ЕСИА'}
          </Text>
        </View>
      </View>

      {notice ? (
        <View style={[styles.noticeCard, { backgroundColor: theme.warningSoft }]}>
          <Ionicons name="information-circle-outline" size={18} color={theme.warning} />
          <Text style={[styles.noticeText, { color: theme.text }]}>{notice}</Text>
        </View>
      ) : null}

      {/* Day Selector Pills */}
      <View style={styles.daysRowWrap}>
        <ScrollView
          horizontal
          showsHorizontalScrollIndicator={false}
          contentContainerStyle={styles.daysRow}
        >
          {schedule.map((day, idx) => {
            const isSelected = idx === selectedIndex;
            const hasGrades = day.lessons.some((l) => (l.grades?.length ?? 0) > 0);
            return (
              <Pressable
                key={day.date}
                onPress={() => setSelectedIndex(idx)}
                style={[
                  styles.dayPill,
                  {
                    backgroundColor: isSelected ? theme.primary : theme.surface,
                    borderColor: isSelected ? theme.primary : theme.border,
                  },
                ]}
              >
                <Text
                  style={[
                    styles.dayShort,
                    { color: isSelected ? 'rgba(255,255,255,0.85)' : theme.textSecondary },
                  ]}
                >
                  {day.shortDay}
                </Text>
                <Text
                  style={[
                    styles.dayNum,
                    { color: isSelected ? '#FFFFFF' : theme.text },
                  ]}
                >
                  {formatDayNumber(day.date)}
                </Text>
                <View
                  style={[
                    styles.dayDot,
                    {
                      backgroundColor: hasGrades
                        ? isSelected
                          ? '#FFFFFF'
                          : theme.success
                        : 'transparent',
                    },
                  ]}
                />
              </Pressable>
            );
          })}
        </ScrollView>
      </View>

      {/* Lessons List */}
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
        {activeDay ? (
          <>
            <View style={styles.dayTitleRow}>
              <Text style={[styles.dayTitle, { color: theme.text }]}>
                {activeDay.dayOfWeek}
              </Text>
              <Text style={[styles.lessonsCount, { color: theme.textSecondary }]}>
                {activeDay.lessons.length} уроков
              </Text>
            </View>

            {activeDay.lessons.map((lesson) => (
              <View
                key={lesson.id}
                style={[
                  styles.lessonCard,
                  { backgroundColor: theme.surface, borderColor: theme.border },
                ]}
              >
                <View style={styles.lessonTopRow}>
                  <View style={styles.lessonLeftMeta}>
                    <View style={[styles.numBadge, { backgroundColor: theme.surfaceMuted }]}>
                      <Text style={[styles.numText, { color: theme.text }]}>
                        {lesson.number}
                      </Text>
                    </View>
                    <Text style={[styles.timeText, { color: theme.textSecondary }]}>
                      {lesson.startTime} – {lesson.endTime}
                    </Text>
                  </View>

                  <View style={styles.lessonRightMeta}>
                    <View style={[styles.roomPill, { backgroundColor: theme.surfaceMuted }]}>
                      <Ionicons name="location-outline" size={12} color={theme.textSecondary} />
                      <Text style={[styles.roomText, { color: theme.textSecondary }]}>
                        каб. {lesson.room}
                      </Text>
                    </View>
                  </View>
                </View>

                <View style={styles.subjectRow}>
                  <View style={styles.subjectInfo}>
                    <Text style={[styles.subjectName, { color: theme.text }]}>
                      {lesson.subject}
                    </Text>
                    <Text style={[styles.teacherName, { color: theme.textMuted }]}>
                      {lesson.teacher}
                    </Text>
                  </View>

                  {lesson.grades && lesson.grades.length > 0 ? (
                    <View style={styles.inlineGrades}>
                      {lesson.grades.map((g) => {
                        const colors = getGradeColors(g.value, theme);
                        return (
                          <Pressable
                            key={g.id}
                            onPress={() => router.push('/(tabs)/grades')}
                            style={[styles.inlineGradeBadge, { backgroundColor: colors.bg }]}
                          >
                            <Text style={[styles.inlineGradeVal, { color: colors.text }]}>
                              {g.value}
                            </Text>
                            <Text style={[styles.inlineGradeWeight, { color: colors.text }]}>
                              ×{g.weight}
                            </Text>
                          </Pressable>
                        );
                      })}
                    </View>
                  ) : null}
                </View>

                {lesson.topic ? (
                  <Text style={[styles.topicText, { color: theme.textSecondary }]}>
                    Тема: {lesson.topic}
                  </Text>
                ) : null}

                {lesson.homeworkSummary ? (
                  <Pressable
                    onPress={() => router.push('/(tabs)/homework')}
                    style={[styles.hwPreview, { backgroundColor: theme.primarySoft }]}
                  >
                    <Ionicons name="book-outline" size={14} color={theme.primary} />
                    <Text
                      numberOfLines={1}
                      style={[styles.hwPreviewText, { color: theme.primary }]}
                    >
                      ДЗ: {lesson.homeworkSummary}
                    </Text>
                    {lesson.hasAttachments ? (
                      <Ionicons name="attach" size={15} color={theme.primary} />
                    ) : null}
                  </Pressable>
                ) : null}
              </View>
            ))}
          </>
        ) : (
          <View style={styles.emptyBox}>
            <Text style={[styles.emptyText, { color: theme.textSecondary }]}>
              Нет данных о расписании
            </Text>
          </View>
        )}
      </ScrollView>
    </SafeAreaView>
  );
}

const styles = StyleSheet.create({
  safe: { flex: 1 },
  header: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    paddingHorizontal: 18,
    paddingTop: 8,
    paddingBottom: 10,
  },
  headerTextWrap: { flex: 1, paddingRight: 10 },
  greeting: {
    fontSize: 24,
    fontWeight: '800',
    letterSpacing: -0.4,
  },
  subGreeting: {
    fontSize: 13,
    marginTop: 2,
  },
  classPill: {
    paddingHorizontal: 10,
    paddingVertical: 5,
    borderRadius: 10,
  },
  classPillText: {
    fontSize: 11,
    fontWeight: '800',
  },
  noticeCard: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 8,
    marginHorizontal: 16,
    marginBottom: 8,
    padding: 10,
    borderRadius: 12,
  },
  noticeText: {
    fontSize: 12,
    flex: 1,
    lineHeight: 16,
  },
  daysRowWrap: {
    paddingVertical: 6,
  },
  daysRow: {
    paddingHorizontal: 16,
    gap: 8,
  },
  dayPill: {
    width: 56,
    height: 68,
    borderRadius: 16,
    borderWidth: 1,
    alignItems: 'center',
    justifyContent: 'center',
    gap: 2,
  },
  dayShort: {
    fontSize: 12,
    fontWeight: '600',
  },
  dayNum: {
    fontSize: 18,
    fontWeight: '800',
  },
  dayDot: {
    width: 5,
    height: 5,
    borderRadius: 3,
    marginTop: 2,
  },
  listContent: {
    paddingHorizontal: 16,
    paddingTop: 8,
    paddingBottom: 24,
    gap: 10,
  },
  dayTitleRow: {
    flexDirection: 'row',
    alignItems: 'baseline',
    justifyContent: 'space-between',
    marginBottom: 2,
    paddingHorizontal: 2,
  },
  dayTitle: {
    fontSize: 18,
    fontWeight: '700',
  },
  lessonsCount: {
    fontSize: 13,
    fontWeight: '500',
  },
  lessonCard: {
    borderRadius: 16,
    borderWidth: 1,
    padding: 14,
    gap: 8,
  },
  lessonTopRow: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
  },
  lessonLeftMeta: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 8,
  },
  numBadge: {
    width: 24,
    height: 24,
    borderRadius: 8,
    alignItems: 'center',
    justifyContent: 'center',
  },
  numText: {
    fontSize: 13,
    fontWeight: '700',
  },
  timeText: {
    fontSize: 13,
    fontWeight: '600',
  },
  lessonRightMeta: {
    flexDirection: 'row',
    alignItems: 'center',
  },
  roomPill: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 4,
    paddingHorizontal: 8,
    paddingVertical: 4,
    borderRadius: 8,
  },
  roomText: {
    fontSize: 12,
    fontWeight: '600',
  },
  subjectRow: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    gap: 10,
  },
  subjectInfo: {
    flex: 1,
  },
  subjectName: {
    fontSize: 17,
    fontWeight: '700',
  },
  teacherName: {
    fontSize: 12,
    marginTop: 2,
  },
  inlineGrades: {
    flexDirection: 'row',
    gap: 6,
  },
  inlineGradeBadge: {
    flexDirection: 'row',
    alignItems: 'baseline',
    gap: 2,
    paddingHorizontal: 10,
    paddingVertical: 5,
    borderRadius: 10,
  },
  inlineGradeVal: {
    fontSize: 16,
    fontWeight: '800',
  },
  inlineGradeWeight: {
    fontSize: 10,
    fontWeight: '700',
  },
  topicText: {
    fontSize: 13,
    lineHeight: 18,
  },
  hwPreview: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 6,
    paddingHorizontal: 10,
    paddingVertical: 7,
    borderRadius: 10,
  },
  hwPreviewText: {
    fontSize: 12,
    fontWeight: '600',
    flex: 1,
  },
  emptyBox: {
    paddingVertical: 48,
    alignItems: 'center',
  },
  emptyText: {
    fontSize: 15,
  },
});
