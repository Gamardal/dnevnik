import { Ionicons } from '@expo/vector-icons';
import { router } from 'expo-router';
import React, { useState } from 'react';
import {
  KeyboardAvoidingView,
  Platform,
  Pressable,
  ScrollView,
  StyleSheet,
  Text,
  TextInput,
  View,
} from 'react-native';
import { SafeAreaView } from 'react-native-safe-area-context';
import { REGION_SYSTEMS } from '@/constants/regions';
import { useAppTheme } from '@/constants/theme';
import { useDiary } from '@/context/DiaryContext';
import { RegionConfig } from '@/types/diary';

export default function LoginScreen() {
  const theme = useAppTheme();
  const { loginDemo } = useDiary();
  const [selectedRegion, setSelectedRegion] = useState<RegionConfig>(REGION_SYSTEMS[0]);
  const [customServerUrl, setCustomServerUrl] = useState(
    REGION_SYSTEMS[0].defaultServerUrl ?? ''
  );

  const handleSelectRegion = (region: RegionConfig) => {
    setSelectedRegion(region);
    setCustomServerUrl(region.defaultServerUrl ?? region.portalUrl);
  };

  const handleGosuslugiLogin = () => {
    router.push({
      pathname: '/(auth)/gosuslugi',
      params: {
        regionId: selectedRegion.id,
        serverUrl: selectedRegion.requiresServerUrl ? customServerUrl : selectedRegion.portalUrl,
      },
    });
  };

  const handleDemoLogin = async () => {
    await loginDemo(`${selectedRegion.shortName} (Демо)`);
    router.replace('/(tabs)');
  };

  return (
    <SafeAreaView style={[styles.safe, { backgroundColor: theme.background }]}>
      <KeyboardAvoidingView
        style={styles.flex}
        behavior={Platform.OS === 'ios' ? 'padding' : undefined}
      >
        <ScrollView
          contentContainerStyle={styles.scrollContent}
          showsVerticalScrollIndicator={false}
        >
          {/* Header */}
          <View style={styles.header}>
            <View style={[styles.logoBox, { backgroundColor: theme.primarySoft }]}>
              <Ionicons name="book" size={28} color={theme.primary} />
            </View>
            <Text style={[styles.title, { color: theme.text }]}>Дневник+</Text>
            <Text style={[styles.subtitle, { color: theme.textSecondary }]}>
              Расписание, оценки с важностью, домашние задания и файлы — в одном удобном приложении
            </Text>
          </View>

          {/* Region Selector */}
          <Text style={[styles.sectionLabel, { color: theme.textSecondary }]}>
            1. ВЫБЕРИТЕ РЕГИОН И СИСТЕМУ
          </Text>

          <View style={styles.regionsList}>
            {REGION_SYSTEMS.map((region) => {
              const isSelected = region.id === selectedRegion.id;
              return (
                <Pressable
                  key={region.id}
                  onPress={() => handleSelectRegion(region)}
                  style={({ pressed }) => [
                    styles.regionCard,
                    {
                      backgroundColor: theme.surface,
                      borderColor: isSelected ? theme.primary : theme.border,
                      borderWidth: isSelected ? 2 : 1,
                      opacity: pressed ? 0.92 : 1,
                    },
                  ]}
                >
                  <View style={styles.regionTopRow}>
                    <View style={styles.regionTitleRow}>
                      <View
                        style={[
                          styles.regionBadge,
                          { backgroundColor: `${region.accentColor}1A` },
                        ]}
                      >
                        <Text style={[styles.regionBadgeText, { color: region.accentColor }]}>
                          {region.badge}
                        </Text>
                      </View>
                      <Text style={[styles.regionName, { color: theme.text }]}>
                        {region.name}
                      </Text>
                    </View>
                    <Ionicons
                      name={isSelected ? 'checkmark-circle' : 'ellipse-outline'}
                      size={22}
                      color={isSelected ? theme.primary : theme.textMuted}
                    />
                  </View>
                  <Text style={[styles.regionDesc, { color: theme.textSecondary }]}>
                    {region.description}
                  </Text>
                  <Text style={[styles.regionExamples, { color: theme.textMuted }]}>
                    Регионы: {region.regionsExample}
                  </Text>
                </Pressable>
              );
            })}
          </View>

          {/* Optional Custom Server URL for NetSchool / BARS */}
          {selectedRegion.requiresServerUrl ? (
            <View
              style={[
                styles.serverBox,
                { backgroundColor: theme.surface, borderColor: theme.border },
              ]}
            >
              <Text style={[styles.serverLabel, { color: theme.text }]}>
                Адрес портала вашего региона
              </Text>
              <TextInput
                value={customServerUrl}
                onChangeText={setCustomServerUrl}
                placeholder="https://sgo.edu-74.ru"
                placeholderTextColor={theme.textMuted}
                autoCapitalize="none"
                autoCorrect={false}
                keyboardType="url"
                style={[
                  styles.serverInput,
                  {
                    color: theme.text,
                    backgroundColor: theme.surfaceMuted,
                    borderColor: theme.border,
                  },
                ]}
              />
            </View>
          ) : null}

          {/* Gosuslugi Sign-In */}
          <Text style={[styles.sectionLabel, { color: theme.textSecondary, marginTop: 20 }]}>
            2. АВТОРИЗАЦИЯ
          </Text>

          <Pressable
            onPress={handleGosuslugiLogin}
            style={({ pressed }) => [
              styles.gosuslugiBtn,
              {
                backgroundColor: theme.gosuslugiBlue,
                opacity: pressed ? 0.9 : 1,
              },
            ]}
          >
            <View style={styles.gosuslugiIcon}>
              <Text style={styles.gosuslugiMark}>ГУ</Text>
            </View>
            <View style={styles.gosuslugiTextWrap}>
              <Text style={styles.gosuslugiBtnTitle}>Войти через Госуслуги</Text>
              <Text style={styles.gosuslugiBtnSub}>
                Безопасный вход ЕСИА ({selectedRegion.shortName})
              </Text>
            </View>
            <Ionicons name="arrow-forward" size={20} color="#FFFFFF" />
          </Pressable>

          <Pressable
            onPress={handleDemoLogin}
            style={({ pressed }) => [
              styles.demoBtn,
              {
                backgroundColor: theme.surface,
                borderColor: theme.border,
                opacity: pressed ? 0.85 : 1,
              },
            ]}
          >
            <Ionicons name="sparkles-outline" size={18} color={theme.primary} />
            <Text style={[styles.demoBtnText, { color: theme.primary }]}>
              Открыть Демо-режим без входа
            </Text>
          </Pressable>

          <Text style={[styles.privacyNote, { color: theme.textMuted }]}>
            Данные авторизации хранятся только на вашем устройстве в защищённом хранилище
            (Keychain / Keystore) и не передаются третьим лицам.
          </Text>
        </ScrollView>
      </KeyboardAvoidingView>
    </SafeAreaView>
  );
}

const styles = StyleSheet.create({
  safe: { flex: 1 },
  flex: { flex: 1 },
  scrollContent: {
    paddingHorizontal: 20,
    paddingTop: 16,
    paddingBottom: 36,
  },
  header: {
    alignItems: 'center',
    marginBottom: 24,
  },
  logoBox: {
    width: 56,
    height: 56,
    borderRadius: 16,
    alignItems: 'center',
    justifyContent: 'center',
    marginBottom: 12,
  },
  title: {
    fontSize: 28,
    fontWeight: '800',
    letterSpacing: -0.5,
  },
  subtitle: {
    fontSize: 14,
    textAlign: 'center',
    marginTop: 6,
    lineHeight: 20,
    paddingHorizontal: 12,
  },
  sectionLabel: {
    fontSize: 12,
    fontWeight: '700',
    letterSpacing: 0.8,
    marginBottom: 10,
  },
  regionsList: {
    gap: 10,
  },
  regionCard: {
    borderRadius: 16,
    padding: 14,
  },
  regionTopRow: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    marginBottom: 6,
  },
  regionTitleRow: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 8,
    flex: 1,
    paddingRight: 8,
  },
  regionBadge: {
    paddingHorizontal: 8,
    paddingVertical: 3,
    borderRadius: 8,
  },
  regionBadgeText: {
    fontSize: 11,
    fontWeight: '700',
  },
  regionName: {
    fontSize: 16,
    fontWeight: '700',
    flexShrink: 1,
  },
  regionDesc: {
    fontSize: 13,
    lineHeight: 18,
  },
  regionExamples: {
    fontSize: 12,
    marginTop: 4,
  },
  serverBox: {
    marginTop: 12,
    borderRadius: 14,
    borderWidth: 1,
    padding: 12,
  },
  serverLabel: {
    fontSize: 13,
    fontWeight: '600',
    marginBottom: 8,
  },
  serverInput: {
    borderRadius: 10,
    borderWidth: 1,
    paddingHorizontal: 12,
    paddingVertical: 10,
    fontSize: 14,
  },
  gosuslugiBtn: {
    flexDirection: 'row',
    alignItems: 'center',
    borderRadius: 16,
    paddingVertical: 14,
    paddingHorizontal: 16,
    gap: 12,
  },
  gosuslugiIcon: {
    width: 36,
    height: 36,
    borderRadius: 10,
    backgroundColor: 'rgba(255,255,255,0.18)',
    alignItems: 'center',
    justifyContent: 'center',
  },
  gosuslugiMark: {
    color: '#FFFFFF',
    fontWeight: '800',
    fontSize: 14,
  },
  gosuslugiTextWrap: {
    flex: 1,
  },
  gosuslugiBtnTitle: {
    color: '#FFFFFF',
    fontSize: 16,
    fontWeight: '700',
  },
  gosuslugiBtnSub: {
    color: 'rgba(255,255,255,0.82)',
    fontSize: 12,
    marginTop: 2,
  },
  demoBtn: {
    marginTop: 12,
    borderRadius: 14,
    borderWidth: 1,
    paddingVertical: 13,
    paddingHorizontal: 16,
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'center',
    gap: 8,
  },
  demoBtnText: {
    fontSize: 15,
    fontWeight: '600',
  },
  privacyNote: {
    fontSize: 12,
    textAlign: 'center',
    lineHeight: 17,
    marginTop: 16,
  },
});
