import { useColorScheme } from 'react-native';

export interface AppTheme {
  isDark: boolean;
  background: string;
  surface: string;
  surfaceElevated: string;
  surfaceMuted: string;
  text: string;
  textSecondary: string;
  textMuted: string;
  border: string;
  primary: string;
  primarySoft: string;
  gosuslugiBlue: string;
  gosuslugiRed: string;
  success: string;
  successSoft: string;
  warning: string;
  warningSoft: string;
  danger: string;
  dangerSoft: string;
  info: string;
  infoSoft: string;
}

export const LightTheme: AppTheme = {
  isDark: false,
  background: '#F4F6FA',
  surface: '#FFFFFF',
  surfaceElevated: '#FFFFFF',
  surfaceMuted: '#EEF2F8',
  text: '#0F172A',
  textSecondary: '#475569',
  textMuted: '#94A3B8',
  border: '#E2E8F0',
  primary: '#2563EB',
  primarySoft: '#EFF6FF',
  gosuslugiBlue: '#0D4CD3',
  gosuslugiRed: '#EE3F58',
  success: '#10B981',
  successSoft: '#ECFDF5',
  warning: '#F59E0B',
  warningSoft: '#FFFBEB',
  danger: '#EF4444',
  dangerSoft: '#FEF2F2',
  info: '#3B82F6',
  infoSoft: '#EFF6FF',
};

export const DarkTheme: AppTheme = {
  isDark: true,
  background: '#0B1120',
  surface: '#131C31',
  surfaceElevated: '#1A2540',
  surfaceMuted: '#1E293B',
  text: '#F8FAFC',
  textSecondary: '#CBD5E1',
  textMuted: '#64748B',
  border: '#1E293B',
  primary: '#3B82F6',
  primarySoft: '#172554',
  gosuslugiBlue: '#2563EB',
  gosuslugiRed: '#F43F5E',
  success: '#34D399',
  successSoft: '#064E3B',
  warning: '#FBBF24',
  warningSoft: '#451A03',
  danger: '#F87171',
  dangerSoft: '#450A0A',
  info: '#60A5FA',
  infoSoft: '#1E3A8A',
};

export function useAppTheme(): AppTheme {
  const scheme = useColorScheme();
  return scheme === 'dark' ? DarkTheme : LightTheme;
}

export function getGradeColors(value: number, theme: AppTheme) {
  if (value === 5) {
    return { text: theme.success, bg: theme.successSoft };
  }
  if (value === 4) {
    return { text: theme.info, bg: theme.infoSoft };
  }
  if (value === 3) {
    return { text: theme.warning, bg: theme.warningSoft };
  }
  return { text: theme.danger, bg: theme.dangerSoft };
}

export function getWeightBadgeColor(weight: number, theme: AppTheme) {
  if (weight >= 4) {
    return { text: theme.danger, bg: theme.dangerSoft };
  }
  if (weight === 3) {
    return { text: theme.warning, bg: theme.warningSoft };
  }
  if (weight === 2) {
    return { text: theme.info, bg: theme.infoSoft };
  }
  return { text: theme.textSecondary, bg: theme.surfaceMuted };
}
