import { Ionicons } from '@expo/vector-icons';
import { router, useLocalSearchParams } from 'expo-router';
import React, { useMemo, useRef, useState } from 'react';
import {
  ActivityIndicator,
  Pressable,
  StyleSheet,
  Text,
  View,
} from 'react-native';
import { SafeAreaView } from 'react-native-safe-area-context';
import { WebView, WebViewMessageEvent, WebViewNavigation, WebViewProps } from 'react-native-webview';
import { getRegionConfig, REGION_SYSTEMS } from '@/constants/regions';
import { useAppTheme } from '@/constants/theme';
import { useDiary } from '@/context/DiaryContext';
import { RegionSystemId } from '@/types/diary';

const NativeWebView = WebView as unknown as React.ComponentType<
  WebViewProps & { ref?: React.Ref<WebView> }
>;

const EXTRACT_SESSION_JS = `
  (function() {
    try {
      var token = localStorage.getItem('access_token')
        || localStorage.getItem('token')
        || sessionStorage.getItem('access_token')
        || '';
      window.ReactNativeWebView.postMessage(JSON.stringify({
        type: 'SESSION_CAPTURE',
        url: window.location.href,
        cookies: document.cookie || '',
        token: token
      }));
    } catch (e) {}
  })();
  true;
`;

export default function GosuslugiAuthScreen() {
  const theme = useAppTheme();
  const { loginWithSession } = useDiary();
  const params = useLocalSearchParams<{ regionId?: string; serverUrl?: string }>();
  const webViewRef = useRef<WebView>(null);

  const region = useMemo(() => {
    const id = (params.regionId as RegionSystemId) ?? 'myschool';
    return getRegionConfig(id) ?? REGION_SYSTEMS[0];
  }, [params.regionId]);

  const startUrl = useMemo(() => {
    if (region.requiresServerUrl && params.serverUrl) {
      const clean = params.serverUrl.replace(/\/+$/, '');
      return `${clean}/esia/login`;
    }
    return region.gosuslugiAuthUrl;
  }, [params.serverUrl, region]);

  const [currentUrl, setCurrentUrl] = useState(startUrl);
  const [isLoading, setIsLoading] = useState(true);
  const [hasCaptured, setHasCaptured] = useState(false);

  const completeLogin = async (url: string, cookies: string, token: string) => {
    if (hasCaptured) return;
    setHasCaptured(true);

    const tokenMatch = url.match(/access_token=([^&]+)/);
    const extractedToken = token || (tokenMatch ? decodeURIComponent(tokenMatch[1]) : undefined);

    await loginWithSession({
      systemId: region.id,
      regionName: region.name,
      serverUrl: params.serverUrl ?? region.portalUrl,
      accessToken: extractedToken,
      cookies: cookies || undefined,
      studentName: 'Ученик (Госуслуги)',
      schoolName: region.name,
      className: 'Профиль ЕСИА',
      isDemo: false,
      authenticatedAt: new Date().toISOString(),
    });

    router.replace('/(tabs)');
  };

  const isAuthHost = (url: string) => {
    try {
      const host = new URL(url).hostname.toLowerCase();
      return host === 'login.dnevnik.ru' || host === 'gosuslugi.ru' || host.endsWith('.gosuslugi.ru');
    } catch {
      return false;
    }
  };

  const handleNavigationChange = (navState: WebViewNavigation) => {
    setCurrentUrl(navState.url);

    const hasToken = navState.url.toLowerCase().includes('access_token=');
    const matched =
      hasToken ||
      (!isAuthHost(navState.url) &&
        region.callbackUrlPatterns.some((pattern) =>
          navState.url.toLowerCase().includes(pattern.toLowerCase())
        ));

    if (matched && !navState.loading && !hasCaptured) {
      webViewRef.current?.injectJavaScript(EXTRACT_SESSION_JS);
    } else if (
      !navState.loading &&
      (navState.url.toLowerCase().includes('login.dnevnik.ru') ||
        navState.url.toLowerCase().includes('invalid_scope'))
    ) {
      webViewRef.current?.injectJavaScript(
        "(function(){ var t = ((document.body && document.body.innerText) || '').toLowerCase(); if(t.indexOf('неправильный набор прав') !== -1 || t.indexOf('не разрешен') !== -1 || t.indexOf('неразрешен') !== -1 || t.indexOf('не разрешён') !== -1){ window.location.href='https://login.dnevnik.ru/login'; } })(); true;"
      );
    }
  };

  const handleMessage = async (event: WebViewMessageEvent) => {
    try {
      const payload = JSON.parse(event.nativeEvent.data) as {
        type?: string;
        url?: string;
        cookies?: string;
        token?: string;
      };
      if (payload.type === 'SESSION_CAPTURE') {
        await completeLogin(payload.url ?? currentUrl, payload.cookies ?? '', payload.token ?? '');
      }
    } catch {
      // Ignore malformed webview messages
    }
  };

  const displayHost = useMemo(() => {
    try {
      return new URL(currentUrl).hostname;
    } catch {
      return 'esia.gosuslugi.ru';
    }
  }, [currentUrl]);

  return (
    <SafeAreaView style={[styles.safe, { backgroundColor: theme.surface }]}>
      {/* Browser Top Bar */}
      <View style={[styles.topBar, { borderBottomColor: theme.border }]}>
        <Pressable onPress={() => router.back()} style={styles.iconBtn} hitSlop={8}>
          <Ionicons name="close" size={24} color={theme.text} />
        </Pressable>

        <View style={[styles.urlPill, { backgroundColor: theme.surfaceMuted }]}>
          <Ionicons name="lock-closed" size={14} color={theme.success} />
          <Text numberOfLines={1} style={[styles.urlText, { color: theme.text }]}>
            {displayHost}
          </Text>
        </View>

        <Pressable
          onPress={() => webViewRef.current?.reload()}
          style={styles.iconBtn}
          hitSlop={8}
        >
          <Ionicons name="refresh" size={20} color={theme.text} />
        </Pressable>
      </View>

      {/* Info Banner */}
      <View style={[styles.banner, { backgroundColor: theme.primarySoft }]}>
        <Text style={[styles.bannerText, { color: theme.primary }]}>
          Войдите через Госуслуги — после перенаправления в дневник сессия сохранится автоматически.
        </Text>
      </View>

      <View style={styles.webContainer}>
        <NativeWebView
          ref={webViewRef}
          source={{ uri: startUrl }}
          onLoadStart={() => setIsLoading(true)}
          onLoadEnd={() => setIsLoading(false)}
          onNavigationStateChange={handleNavigationChange}
          onMessage={handleMessage}
          sharedCookiesEnabled
          thirdPartyCookiesEnabled
          javaScriptEnabled
          domStorageEnabled
          userAgent="Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36"
          startInLoadingState
        />
        {isLoading ? (
          <View style={styles.loadingOverlay} pointerEvents="none">
            <ActivityIndicator size="large" color={theme.gosuslugiBlue} />
          </View>
        ) : null}
      </View>

      {/* Manual Confirm Fallback */}
      <View style={[styles.bottomBar, { borderTopColor: theme.border, backgroundColor: theme.surface }]}>
        <Pressable
          onPress={() => webViewRef.current?.injectJavaScript(EXTRACT_SESSION_JS)}
          style={[styles.confirmBtn, { backgroundColor: theme.primary }]}
        >
          <Ionicons name="checkmark-circle-outline" size={18} color="#FFFFFF" />
          <Text style={styles.confirmBtnText}>Я уже вошёл в дневник</Text>
        </Pressable>
      </View>
    </SafeAreaView>
  );
}

const styles = StyleSheet.create({
  safe: { flex: 1 },
  topBar: {
    flexDirection: 'row',
    alignItems: 'center',
    paddingHorizontal: 12,
    paddingVertical: 10,
    borderBottomWidth: 1,
    gap: 10,
  },
  iconBtn: {
    padding: 4,
  },
  urlPill: {
    flex: 1,
    flexDirection: 'row',
    alignItems: 'center',
    gap: 6,
    paddingHorizontal: 12,
    paddingVertical: 7,
    borderRadius: 10,
  },
  urlText: {
    fontSize: 13,
    fontWeight: '600',
    flex: 1,
  },
  banner: {
    paddingHorizontal: 14,
    paddingVertical: 8,
  },
  bannerText: {
    fontSize: 12,
    fontWeight: '500',
    textAlign: 'center',
  },
  webContainer: {
    flex: 1,
    position: 'relative',
  },
  loadingOverlay: {
    position: 'absolute',
    top: 0,
    left: 0,
    right: 0,
    bottom: 0,
    alignItems: 'center',
    justifyContent: 'center',
    backgroundColor: 'rgba(255,255,255,0.45)',
  },
  bottomBar: {
    paddingHorizontal: 16,
    paddingVertical: 10,
    borderTopWidth: 1,
  },
  confirmBtn: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'center',
    gap: 8,
    paddingVertical: 12,
    borderRadius: 12,
  },
  confirmBtnText: {
    color: '#FFFFFF',
    fontSize: 14,
    fontWeight: '700',
  },
});
