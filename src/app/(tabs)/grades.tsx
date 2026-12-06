import { Ionicons } from '@expo/vector-icons';
import React, { useMemo, useState } from 'react';
import {
  Pressable,
  RefreshControl,
  ScrollView,
  StyleSheet,
  Text,
  View,
} from 'react-native';
import { SafeAreaView } from 'react-native-safe-area-context';
import {
  getGradeColors,
  getWeightBadgeColor,
  useAppTheme,
} from '@/constants/theme';
import { useDiary } from '@/context/DiaryContext';
import {
  calculateWeightedAverage,
  fivesNeededForTarget,
  groupGradesBySubject,
} from '@/services/gradeUtils';

type GradesTab = 'feed' | 'subjects';

function formatRuDate(isoDate: string): string {
  const [y, m, d] = isoDate.split('-');
  if (!y || !m || !d) return isoDate;
  return `${d}.${m}.${y}`;
}

export default function GradesScreen() {
  const theme = useAppTheme();
  const { grades, isRefreshing, refreshData } = useDiary();
  const [activeTab, setActiveTab] = useState<GradesTab>('feed');

  const overallWeighted = useMemo(() => calculateWeightedAverage(grades), [grades]);
  const sortedGrades = useMemo(
    () => [...grades].sort((a, b) => b.date.localeCompare(a.date)),
    [grades]
  );
  const subjectSummaries = useMemo(() => groupGradesBySubject(grades), [grades]);

  return (
    <SafeAreaView style={[styles.safe, { backgroundColor: theme.background }]} edges={['top']}>
      <View style={styles.header}>
        <Text style={[styles.title, { color: theme.text }]}>Оценки</Text>
        <View style={[styles.avgPill, { backgroundColor: theme.primarySoft }]}>
          <Text style={[styles.avgPillLabel, { color: theme.primary }]}>
            Средневзвешенный:
          </Text>
          <Text style={[styles.avgPillValue, { color: theme.primary }]}>
            {overallWeighted.toFixed(2)}
          </Text>
        </View>
      </View>

      {/* Segmented Control */}
      <View style={[styles.segmentWrap, { backgroundColor: theme.surfaceMuted }]}>
        <Pressable
          onPress={() => setActiveTab('feed')}
          style={[
            styles.segmentBtn,
            activeTab === 'feed' && { backgroundColor: theme.surface },
          ]}
        >
          <Text
            style={[
              styles.segmentText,
              { color: activeTab === 'feed' ? theme.text : theme.textSecondary },
            ]}
          >
            Лента (за что и вес)
          </Text>
        </Pressable>
        <Pressable
          onPress={() => setActiveTab('subjects')}
          style={[
            styles.segmentBtn,
            activeTab === 'subjects' && { backgroundColor: theme.surface },
          ]}
        >
          <Text
            style={[
              styles.segmentText,
              { color: activeTab === 'subjects' ? theme.text : theme.textSecondary },
            ]}
          >
            По предметам
          </Text>
        </Pressable>
      </View>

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
        {activeTab === 'feed'
          ? sortedGrades.map((grade) => {
              const gradeColors = getGradeColors(grade.value, theme);
              const weightColors = getWeightBadgeColor(grade.weight, theme);

              return (
                <View
                  key={grade.id}
                  style={[
                    styles.gradeCard,
                    { backgroundColor: theme.surface, borderColor: theme.border },
                  ]}
                >
                  <View style={[styles.gradeCircle, { backgroundColor: gradeColors.bg }]}>
                    <Text style={[styles.gradeValue, { color: gradeColors.text }]}>
                      {grade.value}
                    </Text>
                  </View>

                  <View style={styles.gradeBody}>
                    <View style={styles.gradeTopRow}>
                      <Text style={[styles.gradeSubject, { color: theme.text }]}>
                        {grade.subject}
                      </Text>
                      <Text style={[styles.gradeDate, { color: theme.textMuted }]}>
                        {formatRuDate(grade.date)}
                      </Text>
                    </View>

                    <Text style={[styles.gradeReason, { color: theme.textSecondary }]}>
                      {grade.reason}
                    </Text>

                    {grade.comment ? (
                      <View style={[styles.commentBox, { backgroundColor: theme.surfaceMuted }]}>
                        <Ionicons name="chatbubble-ellipses-outline" size={13} color={theme.textSecondary} />
                        <Text style={[styles.commentText, { color: theme.textSecondary }]}>
                          {grade.comment}
                        </Text>
                      </View>
                    ) : null}

                    <View style={styles.weightRow}>
                      <View style={[styles.weightBadge, { backgroundColor: weightColors.bg }]}>
                        <Ionicons name="scale-outline" size={12} color={weightColors.text} />
                        <Text style={[styles.weightText, { color: weightColors.text }]}>
                          Важность ×{grade.weight} • {grade.weightLabel}
                        </Text>
                      </View>
                      {grade.teacher ? (
                        <Text style={[styles.teacherMini, { color: theme.textMuted }]}>
                          {grade.teacher}
                        </Text>
                      ) : null}
                    </View>
                  </View>
                </View>
              );
            })
          : subjectSummaries.map((item) => {
              const avgColor =
                item.weightedAverage >= 4.5
                  ? theme.success
                  : item.weightedAverage >= 3.5
                    ? theme.info
                    : theme.warning;
              const neededForFive = fivesNeededForTarget(item.grades, 4.5);

              return (
                <View
                  key={item.subject}
                  style={[
                    styles.subjectCard,
                    { backgroundColor: theme.surface, borderColor: theme.border },
                  ]}
                >
                  <View style={styles.subjectHeader}>
                    <View style={styles.subjectTitleWrap}>
                      <Text style={[styles.subjectTitle, { color: theme.text }]}>
                        {item.subject}
                      </Text>
                      <Text style={[styles.subjectSub, { color: theme.textMuted }]}>
                        Оценок: {item.gradesCount} • Обычный ср.: {item.simpleAverage.toFixed(2)}
                      </Text>
                    </View>
                    <View style={styles.avgBox}>
                      <Text style={[styles.weightedBig, { color: avgColor }]}>
                        {item.weightedAverage.toFixed(2)}
                      </Text>
                      <Text style={[styles.weightedHint, { color: theme.textMuted }]}>
                        с учётом веса
                      </Text>
                    </View>
                  </View>

                  <View style={styles.chipsWrap}>
                    {item.grades.map((g) => {
                      const colors = getGradeColors(g.value, theme);
                      return (
                        <View
                          key={g.id}
                          style={[styles.gradeChip, { backgroundColor: colors.bg }]}
                        >
                          <Text style={[styles.chipVal, { color: colors.text }]}>
                            {g.value}
                          </Text>
                          <Text style={[styles.chipWeight, { color: colors.text }]}>
                            ×{g.weight}
                          </Text>
                        </View>
                      );
                    })}
                  </View>

                  {neededForFive > 0 ? (
                    <Text style={[styles.targetHint, { color: theme.textSecondary }]}>
                      До «5» (4.50): нужно ещё {neededForFive} пятёрки с весом ×1
                    </Text>
                  ) : (
                    <Text style={[styles.targetHint, { color: theme.success }]}>
                      Итоговый балл соответствует оценке «5»
                    </Text>
                  )}
                </View>
              );
            })}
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
    paddingBottom: 12,
  },
  title: {
    fontSize: 24,
    fontWeight: '800',
    letterSpacing: -0.4,
  },
  avgPill: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 5,
    paddingHorizontal: 10,
    paddingVertical: 6,
    borderRadius: 12,
  },
  avgPillLabel: {
    fontSize: 12,
    fontWeight: '600',
  },
  avgPillValue: {
    fontSize: 14,
    fontWeight: '800',
  },
  segmentWrap: {
    flexDirection: 'row',
    marginHorizontal: 16,
    padding: 4,
    borderRadius: 14,
    marginBottom: 10,
  },
  segmentBtn: {
    flex: 1,
    paddingVertical: 8,
    borderRadius: 10,
    alignItems: 'center',
  },
  segmentText: {
    fontSize: 13,
    fontWeight: '700',
  },
  listContent: {
    paddingHorizontal: 16,
    paddingBottom: 24,
    gap: 10,
  },
  gradeCard: {
    flexDirection: 'row',
    borderRadius: 16,
    borderWidth: 1,
    padding: 14,
    gap: 12,
    alignItems: 'flex-start',
  },
  gradeCircle: {
    width: 46,
    height: 46,
    borderRadius: 14,
    alignItems: 'center',
    justifyContent: 'center',
  },
  gradeValue: {
    fontSize: 22,
    fontWeight: '800',
  },
  gradeBody: {
    flex: 1,
    gap: 6,
  },
  gradeTopRow: {
    flexDirection: 'row',
    justifyContent: 'space-between',
    alignItems: 'center',
  },
  gradeSubject: {
    fontSize: 16,
    fontWeight: '700',
    flex: 1,
  },
  gradeDate: {
    fontSize: 12,
    fontWeight: '500',
  },
  gradeReason: {
    fontSize: 14,
    lineHeight: 19,
  },
  commentBox: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 6,
    paddingHorizontal: 10,
    paddingVertical: 6,
    borderRadius: 10,
  },
  commentText: {
    fontSize: 12,
    flex: 1,
  },
  weightRow: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    flexWrap: 'wrap',
    gap: 6,
    marginTop: 2,
  },
  weightBadge: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 5,
    paddingHorizontal: 8,
    paddingVertical: 4,
    borderRadius: 8,
  },
  weightText: {
    fontSize: 11,
    fontWeight: '700',
  },
  teacherMini: {
    fontSize: 11,
  },
  subjectCard: {
    borderRadius: 16,
    borderWidth: 1,
    padding: 14,
    gap: 10,
  },
  subjectHeader: {
    flexDirection: 'row',
    justifyContent: 'space-between',
    alignItems: 'center',
  },
  subjectTitleWrap: {
    flex: 1,
    paddingRight: 10,
  },
  subjectTitle: {
    fontSize: 17,
    fontWeight: '700',
  },
  subjectSub: {
    fontSize: 12,
    marginTop: 2,
  },
  avgBox: {
    alignItems: 'flex-end',
  },
  weightedBig: {
    fontSize: 22,
    fontWeight: '800',
  },
  weightedHint: {
    fontSize: 10,
    fontWeight: '600',
  },
  chipsWrap: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    gap: 6,
  },
  gradeChip: {
    flexDirection: 'row',
    alignItems: 'baseline',
    gap: 2,
    paddingHorizontal: 10,
    paddingVertical: 5,
    borderRadius: 10,
  },
  chipVal: {
    fontSize: 15,
    fontWeight: '800',
  },
  chipWeight: {
    fontSize: 10,
    fontWeight: '700',
  },
  targetHint: {
    fontSize: 12,
    fontWeight: '500',
  },
});
