import React, { useEffect, useRef, useState } from 'react';
import {
  SafeAreaView,
  StatusBar,
  useColorScheme,
  ActivityIndicator,
  PermissionsAndroid,
  Platform,
  BackHandler,
  Alert,
  Linking,
  Modal,
  View,
  Text,
  TouchableOpacity,
  StyleSheet,
  NativeModules,
  AppState,
  AppStateStatus
} from 'react-native';
import { WebView } from 'react-native-webview';
import { Colors } from 'react-native/Libraries/NewAppScreen';
import messaging from '@react-native-firebase/messaging';

const { AppVersionModule } = NativeModules;

function App(): React.JSX.Element {
  const isDarkMode = useColorScheme() === 'dark';
  const webViewRef = useRef<WebView>(null);
  const [fcmToken, setFcmToken] = useState<string | null>(null);
  const [canGoBack, setCanGoBack] = useState(false);

  const backgroundStyle = {
    backgroundColor: isDarkMode ? Colors.darker : Colors.lighter,
    flex: 1,
  };

  const LOCAL_WEB_URL = Platform.OS === 'android' ? 'http://10.0.2.2:5173' : 'http://localhost:5173';
  const PROD_WEB_URL = 'https://www.bandicon.kr';
  const WEB_URL = PROD_WEB_URL; // 임시: 에러 확인용

  const [currentUrl, setCurrentUrl] = useState(WEB_URL);
  const [isLoading, setIsLoading] = useState(true);
  const [isCheckingInitialNotification, setIsCheckingInitialNotification] = useState(true);
  const [webViewError, setWebViewError] = useState<string | null>(null);

  // 시스템(Android build.gradle / iOS Xcode)에서 현재 설치된 버전 코드를 동적으로 자동 감지
  const CURRENT_VERSION_CODE = AppVersionModule?.versionCode ?? (Platform.OS === 'ios' ? 4 : 26);
  const [showUpdateModal, setShowUpdateModal] = useState(false);
  const [latestVersionInfo, setLatestVersionInfo] = useState<any>(null);

  // 알림 권한 요청 (iOS 및 Android 13+)
  const requestUserPermission = async () => {
    if (Platform.OS === 'android' && Platform.Version >= 33) {
      const granted = await PermissionsAndroid.request(
        PermissionsAndroid.PERMISSIONS.POST_NOTIFICATIONS,
      );
      return granted === PermissionsAndroid.RESULTS.GRANTED;
    }

    const authStatus = await messaging().requestPermission();
    const enabled =
      authStatus === messaging.AuthorizationStatus.AUTHORIZED ||
      authStatus === messaging.AuthorizationStatus.PROVISIONAL;

    return enabled;
  };

  // 현재 알림 권한 상태 확인 (권한 요청 팝업 없이 조회만)
  const hasNotificationPermission = async (): Promise<boolean> => {
    try {
      if (Platform.OS === 'android' && Platform.Version >= 33) {
        return await PermissionsAndroid.check(PermissionsAndroid.PERMISSIONS.POST_NOTIFICATIONS);
      }
      const authStatus = await messaging().hasPermission();
      return (
        authStatus === messaging.AuthorizationStatus.AUTHORIZED ||
        authStatus === messaging.AuthorizationStatus.PROVISIONAL
      );
    } catch (error) {
      console.warn('Notification permission check error:', error);
      return false;
    }
  };

  // FCM 토큰 획득 및 설정
  const getAndSetFcmToken = async (): Promise<string | null> => {
    try {
      if (Platform.OS === 'ios') {
        await messaging().registerDeviceForRemoteMessages();
      }
      const token = await messaging().getToken();
      if (token) {
        console.log('Firebase Token:', token);
        setFcmToken(token);
        return token;
      }
    } catch (error) {
      console.warn('FCM Token error:', error);
    }
    return null;
  };

  // 웹뷰로 토큰 전달 (인위적 주입)
  const sendTokenToWebView = (token: string) => {
    if (webViewRef.current && token) {
      const deviceType = Platform.OS === 'ios' ? 'IOS' : 'ANDROID';
      const script = `
        if (window.receiveFcmToken) {
          window.receiveFcmToken("${token}", "${deviceType}");
        } else {
          console.log("window.receiveFcmToken not found yet");
          window.__pendingFcmToken = "${token}";
          window.__pendingDeviceType = "${deviceType}";
        }
        true;
      `;
      webViewRef.current.injectJavaScript(script);
    }
  };

  // 웹뷰로 푸시 알림 데이터 전달 (포그라운드용)
  const sendPushToWebView = (remoteMessage: any) => {
    if (webViewRef.current && remoteMessage) {
      const payloadString = JSON.stringify(remoteMessage);
      const script = `
        if (window.receiveNativeMessage) {
          window.receiveNativeMessage('${payloadString}');
        }
        true;
      `;
      webViewRef.current.injectJavaScript(script);
    }
  };

  // 알림 클릭 시 특정 페이지로 이동 처리 (백그라운드/종료 상태용)
  const handleDeepLink = (remoteMessage: any) => {
    if (remoteMessage?.data?.click_action) {
      const link = remoteMessage.data.click_action;
      const targetUrl = link.startsWith('http') ? link : `${WEB_URL}${link}`;
      console.log('Navigating to deep link:', targetUrl);

      if (webViewRef.current) {
        const script = `window.location.href = "${targetUrl}"; true;`;
        webViewRef.current.injectJavaScript(script);
      } else {
        // 웹뷰가 아직 준비되지 않은 경우 초기 URL 변경
        setCurrentUrl(targetUrl);
      }
    }
  };

  // 앱 버전 체크 로직
  const checkAppVersion = async () => {
    try {
      const platformParam = Platform.OS === 'ios' ? 'ios' : 'android';
      // 운영 환경과 로컬 환경에 따른 API 주소 설정
      const API_BASE_URL = __DEV__ ? (Platform.OS === 'android' ? 'http://10.0.2.2:8080' : 'http://localhost:8080') : 'https://www.bandicon.kr';
      const response = await fetch(`${API_BASE_URL}/api/common/app-version?platform=${platformParam}`);
      if (response.ok) {
        const data = await response.json();
        setLatestVersionInfo(data);
        const serverVersionCode = Platform.OS === 'ios'
          ? (data.iosVersionCode ?? data.latestVersionCode)
          : (data.androidVersionCode ?? data.latestVersionCode);

        if (serverVersionCode > CURRENT_VERSION_CODE) {
          console.log('Update available! Current:', CURRENT_VERSION_CODE, 'Latest:', serverVersionCode);
          setShowUpdateModal(true);
        }
      }
    } catch (error) {
      console.warn('App version check failed:', error);
    }
  };

  useEffect(() => {
    let unsubscribeOnNotificationOpenedApp: (() => void) | undefined;
    let unsubscribeTokenRefresh: (() => void) | undefined;
    let unsubscribeOnMessage: (() => void) | undefined;

    const setupMessaging = async () => {
      try {
        const hasPermission = await requestUserPermission();
        if (hasPermission) {
          await getAndSetFcmToken();
        }

        // 버전 체크 실행
        await checkAppVersion();

        // 1. 앱이 백그라운드 상태일 때 알림 클릭 처리
        unsubscribeOnNotificationOpenedApp = messaging().onNotificationOpenedApp(remoteMessage => {
          console.log('Notification caused app to open from background:', remoteMessage);
          handleDeepLink(remoteMessage);
        });

        // 2. 토큰 갱신 시 처리
        unsubscribeTokenRefresh = messaging().onTokenRefresh(token => {
          console.log('FCM Token Refreshed:', token);
          setFcmToken(token);
          sendTokenToWebView(token);
        });

        // 3. 포그라운드 메시지 수신 핸들러 (웹뷰 내부 토스트용)
        unsubscribeOnMessage = messaging().onMessage(async remoteMessage => {
          console.log('Foreground message received:', remoteMessage);
          sendPushToWebView(remoteMessage);
        });

        // 4. 초기 알림 확인 (앱이 완전히 종료된 상태에서 실행될 때)
        const initialMessage = await messaging().getInitialNotification();
        if (initialMessage) {
          console.log('Notification caused app to open from quit state (initial):', initialMessage);
          if (initialMessage.data?.click_action) {
            // FCM data 값 타입(string | object) 보정: 문자열로 변환
            const link = String(initialMessage.data.click_action);
            const targetUrl = link.startsWith('http') ? link : `${WEB_URL}${link}`;
            console.log('Setting initial URL from deep link:', targetUrl);
            setCurrentUrl(targetUrl);
          }
        }
      } catch (error) {
        console.error('setupMessaging error:', error);
      } finally {
        setIsCheckingInitialNotification(false);
      }
    };

    setupMessaging();

    return () => {
      if (unsubscribeOnNotificationOpenedApp) unsubscribeOnNotificationOpenedApp();
      if (unsubscribeTokenRefresh) unsubscribeTokenRefresh();
      if (unsubscribeOnMessage) unsubscribeOnMessage();
    };
  }, []);

  // 토큰을 늦게 받은 경우(권한 팝업 응답이 웹뷰 로딩보다 늦은 경우 등)에도 웹뷰로 전달
  useEffect(() => {
    if (fcmToken) {
      sendTokenToWebView(fcmToken);
    }
  }, [fcmToken]);

  // 앱이 다시 활성화될 때(설정 화면에서 알림을 켜고 돌아온 경우 등) 권한 재확인 후 토큰 발급·전달
  useEffect(() => {
    let lastState: AppStateStatus = AppState.currentState;
    const subscription = AppState.addEventListener('change', async (nextState) => {
      const becameActive = lastState.match(/inactive|background/) && nextState === 'active';
      lastState = nextState;
      if (!becameActive) return;

      if (await hasNotificationPermission()) {
        const token = await getAndSetFcmToken();
        // 동일 토큰이면 state 변경이 없어 위 effect가 동작하지 않으므로 직접 전달
        if (token) sendTokenToWebView(token);
      }
    });
    return () => subscription.remove();
  }, []);

  useEffect(() => {
    // 안드로이드 하드웨어 뒤로가기 버튼 처리
    const backAction = () => {
      if (canGoBack && webViewRef.current) {
        webViewRef.current.goBack();
        return true; // 기본 동작(앱 종료) 방지
      }
      return false; // 기본 동작(앱 종료) 수행
    };

    const backHandler = BackHandler.addEventListener(
      'hardwareBackPress',
      backAction,
    );

    return () => backHandler.remove();
  }, [canGoBack]);

  if (isCheckingInitialNotification) {
    return (
      <SafeAreaView style={{ ...backgroundStyle, justifyContent: 'center', alignItems: 'center' }}>
        <ActivityIndicator color="#00BDF8" size="large" />
      </SafeAreaView>
    );
  }

  return (
    <SafeAreaView style={backgroundStyle}>
      <StatusBar
        barStyle={isDarkMode ? 'light-content' : 'dark-content'}
        backgroundColor={backgroundStyle.backgroundColor}
      />
      {webViewError && (
        <View style={{ flex: 1, justifyContent: 'center', alignItems: 'center', padding: 20 }}>
          <Text style={{ fontSize: 16, color: '#333', textAlign: 'center', marginBottom: 8 }}>페이지를 불러올 수 없습니다.</Text>
          <Text style={{ fontSize: 12, color: '#999', textAlign: 'center', marginBottom: 20 }}>{webViewError}</Text>
          <TouchableOpacity onPress={() => { setWebViewError(null); webViewRef.current?.reload(); }} style={{ backgroundColor: '#00BDF8', padding: 12, borderRadius: 8 }}>
            <Text style={{ color: 'white', fontWeight: 'bold' }}>다시 시도</Text>
          </TouchableOpacity>
        </View>
      )}
      <WebView
        ref={webViewRef}
        source={{ uri: currentUrl }}
        style={{ flex: 1, display: webViewError ? 'none' : 'flex' }}
        injectedJavaScriptBeforeContentLoaded={`window.__appVersionCode = ${CURRENT_VERSION_CODE}; true;`}
        allowsInlineMediaPlayback={true}
        mediaPlaybackRequiresUserAction={false}
        allowsFullscreenVideo={false}
        onLoadStart={() => setIsLoading(true)}
        onLoadEnd={(e) => {
          const url = e.nativeEvent.url;
          if (url === 'about:blank' && webViewRef.current) {
            webViewRef.current.injectJavaScript(`window.location.replace('${currentUrl}'); true;`);
            return;
          }
          setIsLoading(false);
          if (fcmToken) {
            sendTokenToWebView(fcmToken);
          }
        }}
        onNavigationStateChange={(navState) => {
          setCanGoBack(navState.canGoBack);
        }}
        setSupportMultipleWindows={false}
        onShouldStartLoadWithRequest={(request) => {
          const url = request.url;
          // iOS 는 화면 안 iframe(유튜브 미리보기 등) 로드도 이 콜백을 거친다.
          // 하위 프레임 로드는 화면 이동이 아니므로 허용 (외부 앱으로 넘기면 페이지 진입 시 유튜브 앱이 열림)
          // ※ 이 수정이 포함된 iOS 빌드 번호(7)는 웹 YouTubeEmbed 의 IOS_IFRAME_FIXED_BUILD 와 맞춰야 함
          if (Platform.OS === 'ios' && request.isTopFrame === false) {
            return true;
          }
          // 내부 네비게이션 또는 초기/현재 로드 허용
          if (
            !url ||
            url === 'about:blank' ||
            url === currentUrl ||
            url.startsWith(WEB_URL) ||
            url.startsWith('http://localhost') ||
            url.startsWith('http://10.0.2.2')
          ) {
            return true;
          }

          // 외부 URL(YouTube, SNS 등) 클릭 시 밴디콘 앱 화면 변경을 막고 외부 앱/브라우저로 오픈
          Linking.openURL(url).catch((err) => {
            console.warn('Failed to open external link via Linking:', err);
          });
          return false;
        }}
        onMessage={(event) => {
          try {
            const data = JSON.parse(event.nativeEvent.data);
            if (data?.type === 'OPEN_EXTERNAL_URL' && data?.url) {
              Linking.openURL(data.url).catch((err) => {
                console.warn('Failed to open external URL from web message:', err);
              });
            }
          } catch (err) {
            // Ignore non-JSON messages
          }
        }}
        onError={(syntheticEvent) => {
          const { nativeEvent } = syntheticEvent;
          console.warn('WebView error: ', nativeEvent);
          setWebViewError(`${nativeEvent.code}: ${nativeEvent.description}`);
        }}
        onHttpError={(syntheticEvent) => {
          const { nativeEvent } = syntheticEvent;
          console.warn('WebView HTTP error: ', nativeEvent);
          setWebViewError(`HTTP ${nativeEvent.statusCode}: ${nativeEvent.url}`);
        }}
        startInLoadingState={true}
        renderLoading={() => (
          <ActivityIndicator
            color="#00BDF8"
            size="large"
            style={{ position: 'absolute', top: '50%', left: '50%', transform: [{ translateX: -25 }, { translateY: -25 }] }}
          />
        )}
      />

      {/* 업데이트 알림 모달 */}
      <Modal
        visible={showUpdateModal}
        transparent={true}
        animationType="fade"
      >
        <View style={styles.modalOverlay}>
          <View style={styles.modalContent}>
            <View style={styles.modalHeader}>
              <Text style={styles.modalTitle}>새로운 버전 출시!</Text>
            </View>
            <View style={styles.modalBody}>
              <Text style={styles.modalDescription}>
                더 나은 서비스를 위해 최신 버전({Platform.OS === 'ios' ? (latestVersionInfo?.iosVersionName || latestVersionInfo?.latestVersionName) : (latestVersionInfo?.androidVersionName || latestVersionInfo?.latestVersionName)})으로 업데이트해 주세요.
              </Text>
              <Text style={styles.modalSubDescription}>
                안정적인 앱 사용을 위해 업데이트를 권장합니다.
              </Text>
            </View>
            <View style={styles.modalFooter}>
              {!latestVersionInfo?.forceUpdate && (
                <TouchableOpacity
                  style={styles.cancelButton}
                  onPress={() => setShowUpdateModal(false)}
                >
                  <Text style={styles.cancelButtonText}>나중에</Text>
                </TouchableOpacity>
              )}
              <TouchableOpacity
                style={styles.updateButton}
                onPress={async () => {
                  const targetUrl = Platform.OS === 'ios'
                    ? (latestVersionInfo?.iosStoreUrl || 'https://apps.apple.com/app/id6779875361')
                    : (latestVersionInfo?.storeUrl || 'market://details?id=com.bandimobile');

                  try {
                    await Linking.openURL(targetUrl);
                  } catch (err) {
                    console.warn('Primary store URL failed, trying fallback:', err);
                    const fallbackUrl = Platform.OS === 'ios'
                      ? 'https://apps.apple.com/app/id6779875361'
                      : 'https://play.google.com/store/apps/details?id=com.bandimobile';
                    Linking.openURL(fallbackUrl).catch(() => {
                      Alert.alert('알림', '스토어 페이지를 열 수 없습니다.');
                    });
                  }
                }}
              >
                <Text style={styles.updateButtonText}>업데이트 하기</Text>
              </TouchableOpacity>
            </View>
          </View>
        </View>
      </Modal>
    </SafeAreaView>
  );
}

const styles = StyleSheet.create({
  modalOverlay: {
    flex: 1,
    backgroundColor: 'rgba(0, 0, 0, 0.6)',
    justifyContent: 'center',
    alignItems: 'center',
    padding: 20,
  },
  modalContent: {
    width: '100%',
    maxWidth: 320,
    backgroundColor: 'white',
    borderRadius: 20,
    overflow: 'hidden',
    elevation: 5,
    shadowColor: '#000',
    shadowOffset: { width: 0, height: 2 },
    shadowOpacity: 0.25,
    shadowRadius: 3.84,
  },
  modalHeader: {
    paddingTop: 25,
    paddingBottom: 15,
    alignItems: 'center',
  },
  modalTitle: {
    fontSize: 20,
    fontWeight: 'bold',
    color: '#003C48',
  },
  modalBody: {
    paddingHorizontal: 20,
    paddingBottom: 25,
    alignItems: 'center',
  },
  modalDescription: {
    fontSize: 16,
    color: '#333',
    textAlign: 'center',
    lineHeight: 24,
    marginBottom: 10,
  },
  modalSubDescription: {
    fontSize: 13,
    color: '#888',
    textAlign: 'center',
  },
  modalFooter: {
    flexDirection: 'row',
    borderTopWidth: 1,
    borderTopColor: '#f0f0f0',
  },
  cancelButton: {
    flex: 1,
    paddingVertical: 15,
    alignItems: 'center',
    borderRightWidth: 1,
    borderRightColor: '#f0f0f0',
  },
  cancelButtonText: {
    fontSize: 16,
    color: '#999',
    fontWeight: '500',
  },
  updateButton: {
    flex: 1,
    paddingVertical: 15,
    alignItems: 'center',
    backgroundColor: '#fff',
  },
  updateButtonText: {
    fontSize: 16,
    color: '#00BDF8',
    fontWeight: 'bold',
  },
});

export default App;

