import { Platform } from 'react-native';
import * as SecureStore from 'expo-secure-store';

const K_PUSH_TOKEN = 'f2c.pushToken';

/**
 * Push notification registration & cleanup helper.
 *
 * Permission is requested ONLY when the customer explicitly opts in from
 * Notification Preferences — never on first app launch. Live remote FCM
 * delivery requires Firebase credentials in EAS/backend; missing native
 * credentials fail safely without blocking app startup.
 */
export async function registerPushTokenIfPermitted(api) {
  try {
    const Notifications = await import('expo-notifications');
    if (Platform.OS === 'android') {
      await Notifications.setNotificationChannelAsync('orders', {
        name: 'Order & Delivery Updates',
        importance: Notifications.AndroidImportance.HIGH,
      }).catch(() => {});
    }
    const { status } = await Notifications.getPermissionsAsync();
    if (status !== 'granted') return null;

    const tokenResp = await Notifications.getExpoPushTokenAsync().catch(() => null);
    const token = tokenResp?.data;
    if (!token) return null;

    await api('/notifications/devices', {
      method: 'POST',
      body: { platform: Platform.OS.toUpperCase(), token },
    });
    await SecureStore.setItemAsync(K_PUSH_TOKEN, token).catch(() => {});
    return token;
  } catch {
    return null;
  }
}

export async function requestAndRegisterPushToken(api) {
  try {
    const Notifications = await import('expo-notifications');
    const existing = await Notifications.getPermissionsAsync();
    let finalStatus = existing.status;
    if (finalStatus !== 'granted') {
      const asked = await Notifications.requestPermissionsAsync();
      finalStatus = asked.status;
    }
    if (finalStatus !== 'granted') return { granted: false, token: null };
    const token = await registerPushTokenIfPermitted(api);
    return { granted: true, token };
  } catch {
    return { granted: false, token: null };
  }
}

export async function unregisterStoredPushToken(api) {
  const token = await SecureStore.getItemAsync(K_PUSH_TOKEN).catch(() => null);
  if (!token) return;
  try {
    await api(`/notifications/devices/${encodeURIComponent(token)}`, { method: 'DELETE' });
  } catch { /* best-effort cleanup */ }
  await SecureStore.deleteItemAsync(K_PUSH_TOKEN).catch(() => {});
}
