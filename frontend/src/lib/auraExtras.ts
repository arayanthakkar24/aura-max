import { invoke } from '@tauri-apps/api/core';
import { onNativePhone } from './phone';

export type AuraExtrasStatus = {
  defaultAssistant: boolean;
  overlayAllowed: boolean;
  orbRunning: boolean;
  notificationsConnected: boolean;
  notificationCount: number;
  pilotReady: boolean;
};

export async function getExtrasStatus(): Promise<AuraExtrasStatus | null> {
  if (!onNativePhone()) return null;
  return invoke<AuraExtrasStatus>('plugin:auraextras|status').catch(() => null);
}

export const requestAssistantRole = () =>
  onNativePhone() ? invoke('plugin:auraextras|requestAssistantRole').catch(() => undefined) : Promise.resolve();

export const setFloatingOrb = (on: boolean, accent = '', orbStyle: 'neural' | 'classic' = 'neural') =>
  onNativePhone()
    ? invoke<{ running: boolean; needsPermission?: boolean }>('plugin:auraextras|setOrb', { on, accent, orbStyle }).catch(() => ({ running: false }))
    : Promise.resolve({ running: false });

export const setFloatingOrbAccent = (accent: string) =>
  onNativePhone()
    ? invoke('plugin:auraextras|setAccent', { accent }).catch(() => undefined)
    : Promise.resolve();

export const toggleShowNumbers = () =>
  onNativePhone()
    ? invoke<{ on: boolean }>('plugin:auraextras|showNumbers').catch(() => null)
    : Promise.resolve(null);

export const openNotificationSettings = () =>
  onNativePhone() ? invoke('plugin:auraextras|openNotificationSettings').catch(() => undefined) : Promise.resolve();

export const getNotificationSummary = () =>
  onNativePhone()
    ? invoke<{ summary: string }>('plugin:auraextras|notificationSummary').then((r) => r.summary, () => 'Unable to read notifications.')
    : Promise.resolve('Available in the Android app.');
