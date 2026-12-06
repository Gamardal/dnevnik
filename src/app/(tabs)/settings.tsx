import { Ionicons } from '@expo/vector-icons';
import { router } from 'expo-router';
import React from 'react';
import { Alert, Pressable, ScrollView, StyleSheet, Text, View } from 'react-native';
import { SafeAreaView } from 'react-native-safe-area-context';
import { getWeightBadgeColor, useAppTheme } from '@/constants/theme';
import { useDiary } from '@/context/DiaryContext';

const WEIGHT_LEGEND = [
  { weight: 1, title: '×1 Обычная', desc: 'Домашнее задание, ответ на уроке' },
  { weight: 2, title: '×2 Повышенная', desc: 'Самостоятельная или проверочная работа' },
  { weight: 3, title: '×3 Важная работа', desc: 'Лабораторная, аудирование, проект' },
  { weight: 4, title: '×4 Контрольная', desc: 'Контрольная работа, диктант, сочинение' },
  { weight: 5, title: '×5 Итоговая / КР', desc: 'Итоговая контрольная или четвертной зачёт' },
];

export default function SettingsScreen() {
  const theme = useAppTheme();
  const { session, downloadedFiles, logout } = useDiary();

  const handleLogout = () => {
    Alert.alert(
      'Выйти из аккаунта?',
      'Вы сможете выбрать другой регион или снова войти через Госуслуги.',
      [
        { text: 'Отмена', style: 'cancel' },
        {
          text: 'Выйти',
          style: 'destructive',
          onPress: async () => {
            await logout();
            router.replace('/(auth)/login');
          },
        },
      ]
    );
  };

  const downloadedCount = Object.keys(downloadedFiles).length;

  return (
    <SafeAreaView style={[styles.safe, { backgroundColor: theme.background }]} edges={['top']}>
      <ScrollView contentContainerStyle={styles.content} showsVerticalScrollIndicator={false}>
        <Text style={[styles.title, { color: theme.text }]}>Профиль и регион</Text>

        {/* User Card */}
        <View
          style={[
            styles.card,
            { backgroundColor: theme.surface, borderColor: theme.border },
          ]}
        >
          <View style={styles.profileRow}>
            <View style={[styles.avatar, { backgroundColor: theme.primarySoft }]}>
              <Ionicons name="person" size={26} color={theme.primary} />
            </View>
            <View style={styles.profileInfo}>
              <Text style={[styles.name, { color: theme.text }]}>
                {session?.studentName ?? 'Ученик'}
              </Text>
              <Text style={[styles.meta, { color: theme.textSecondary }]}>
                {session?.schoolName} • {session?.className}
              </Text>
            </View>
          </View>

          <View style={[styles.divider, { backgroundColor: theme.border }]} />

          <View style={styles.infoRow}>
            <Text style={[styles.infoLabel, { color: theme.textSecondary }]}>Регион / система</Text>
            <Text style={[styles.infoValue, { color: theme.text }]}>
              {session?.regionName ?? 'Не выбран'}
            </Text>
          </View>

          <View style={styles.infoRow}>
            <Text style={[styles.infoLabel, { color: theme.textSecondary }]}>Авторизация</Text>
            <Text
              style={[
                styles.infoValue,
                { color: session?.isDemo ? theme.warning : theme.success },
              ]}
            >
              {session?.isDemo ? 'Демо-режим' : 'Госуслуги (ЕСИА)'}
            </Text>
          </View>

          <View style={styles.infoRow}>
            <Text style={[styles.infoLabel, { color: theme.textSecondary }]}>Скачано файлов</Text>
            <Text style={[styles.infoValue, { color: theme.text }]}>{downloadedCount}</Text>
          </View>
        </View>

        {/* Grade Weights Legend */}
        <Text style={[styles.sectionTitle, { color: theme.textSecondary }]}>
          КАК РАБОТАЕТ ВАЖНОСТЬ ОЦЕНОК
        </Text>
        <View
          style={[
            styles.card,
            { backgroundColor: theme.surface, borderColor: theme.border },
          ]}
        >
          {WEIGHT_LEGEND.map((item) => {
            const colors = getWeightBadgeColor(item.weight, theme);
            return (
              <View key={item.weight} style={styles.legendRow}>
                <View style={[styles.legendBadge, { backgroundColor: colors.bg }]}>
                  <Text style={[styles.legendBadgeText, { color: colors.text }]}>
                    {item.title}
                  </Text>
                </View>
                <Text style={[styles.legendDesc, { color: theme.textSecondary }]}>
                  {item.desc}
                </Text>
              </View>
            );
          })}
        </View>

        {/* Actions */}
        <Pressable
          onPress={handleLogout}
          style={({ pressed }) => [
            styles.logoutBtn,
            {
              backgroundColor: theme.dangerSoft,
              opacity: pressed ? 0.85 : 1,
            },
          ]}
        >
          <Ionicons name="log-out-outline" size={20} color={theme.danger} />
          <Text style={[styles.logoutText, { color: theme.danger }]}>
            Сменить регион или выйти
          </Text>
        </Pressable>
      </ScrollView>
    </SafeAreaView>
  );
}

const styles = StyleSheet.create({
  safe: { flex: 1 },
  content: {
    paddingHorizontal: 18,
    paddingTop: 8,
    paddingBottom: 32,
    gap: 14,
  },
  title: {
    fontSize: 24,
    fontWeight: '800',
    letterSpacing: -0.4,
  },
  card: {
    borderRadius: 16,
    borderWidth: 1,
    padding: 16,
    gap: 12,
  },
  profileRow: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 12,
  },
  avatar: {
    width: 52,
    height: 52,
    borderRadius: 16,
    alignItems: 'center',
    justifyContent: 'center',
  },
  profileInfo: {
    flex: 1,
  },
  name: {
    fontSize: 18,
    fontWeight: '700',
  },
  meta: {
    fontSize: 13,
    marginTop: 2,
  },
  divider: {
    height: 1,
  },
  infoRow: {
    flexDirection: 'row',
    justifyContent: 'space-between',
    alignItems: 'center',
  },
  infoLabel: {
    fontSize: 13,
  },
  infoValue: {
    fontSize: 13,
    fontWeight: '700',
    maxWidth: '60%',
    textAlign: 'right',
  },
  sectionTitle: {
    fontSize: 12,
    fontWeight: '700',
    letterSpacing: 0.8,
    marginTop: 4,
  },
  legendRow: {
    gap: 4,
  },
  legendBadge: {
    alignSelf: 'flex-start',
    paddingHorizontal: 8,
    paddingVertical: 3,
    borderRadius: 8,
  },
  legendBadgeText: {
    fontSize: 12,
    fontWeight: '700',
  },
  legendDesc: {
    fontSize: 12,
  },
  logoutBtn: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'center',
    gap: 8,
    paddingVertical: 14,
    borderRadius: 14,
    marginTop: 6,
  },
  logoutText: {
    fontSize: 15,
    fontWeight: '700',
  },
});
