import { invoke } from '@tauri-apps/api/core';
import { onNativePhone } from './phone';

export type AuraExtrasStatus = {
  defaultAssistant: boolean;
  overlayAllowed: boolean;
  orbRunning: boolean;
  pilotReady: boolean;
  mistakeRules?: number;
  autoScrollRunning?: boolean;
  autoSkipAds?: boolean;
  adsSkipped?: number;
  torchOn?: boolean;
};

export type DeviceState = {
  batteryPercent: number;
  charging: boolean;
  wifi: boolean;
  connected: boolean;
  volumePercent: number;
  torchOn: boolean;
  freeStorageGb: number;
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

export const tapNumber = (number: number) =>
  onNativePhone()
    ? invoke<{ said: string }>('plugin:auraextras|tapNumber', { number }).then((r) => r.said, () => 'Enable Aura Pilot in Accessibility first.')
    : Promise.resolve('Available in the Android app.');

export const tapByName = (name: string) =>
  onNativePhone()
    ? invoke<{ said: string }>('plugin:auraextras|tapByName', { name }).then((r) => r.said, () => 'Enable Aura Pilot in Accessibility first.')
    : Promise.resolve('Available in the Android app.');

export const saveMistakeCorrection = (utterance: string) =>
  onNativePhone()
    ? invoke<{ saved: boolean; summary: string }>('plugin:auraextras|saveMistakeCorrection', { utterance }).catch(() => ({ saved: false, summary: '' }))
    : Promise.resolve({ saved: false, summary: '' });

export const moveCursor = (x = 500, y = 500) =>
  onNativePhone() ? invoke('plugin:auraextras|moveCursor', { x, y }).catch(() => undefined) : Promise.resolve();

export const tapAtCursor = () =>
  onNativePhone()
    ? invoke<{ said: string }>('plugin:auraextras|tapAtCursor').then((r) => r.said, () => 'Enable Aura Pilot in Accessibility first.')
    : Promise.resolve('Available in the Android app.');

export const hideCursor = () =>
  onNativePhone() ? invoke('plugin:auraextras|hideCursor').catch(() => undefined) : Promise.resolve();

export const setAutoScroll = (direction: 'down' | 'up' | 'left' | 'right' = 'down', intervalMs = 2600) =>
  onNativePhone()
    ? invoke<{ running: boolean }>('plugin:auraextras|setAutoScroll', { direction, intervalMs }).catch(() => ({ running: false }))
    : Promise.resolve({ running: false });

export const stopAutoScroll = () =>
  onNativePhone() ? invoke<{ running: boolean }>('plugin:auraextras|stopAutoScroll').catch(() => ({ running: false })) : Promise.resolve({ running: false });

export const setAutoSkipAds = (on: boolean) =>
  onNativePhone()
    ? invoke<{ enabled: boolean; skipped: number }>('plugin:auraextras|setAutoSkipAds', { on }).catch(() => ({ enabled: false, skipped: 0 }))
    : Promise.resolve({ enabled: false, skipped: 0 });

export const trySkipAd = () =>
  onNativePhone()
    ? invoke<{ said: string }>('plugin:auraextras|trySkipAd').then((r) => r.said, () => 'Enable Aura Pilot in Accessibility first.')
    : Promise.resolve('Available in the Android app.');

export const mediaAction = (action: 'play' | 'pause' | 'toggle' | 'next' | 'previous' | 'stop') =>
  onNativePhone()
    ? invoke<{ ok: boolean; said: string }>('plugin:auraextras|mediaAction', { action }).then((r) => r.said, () => 'Media command failed.')
    : Promise.resolve('Available in the Android app.');

export const windowAction = (action: 'home' | 'back' | 'recents' | 'notifications' | 'quick_settings' | 'split_screen' | 'maximize' | 'lock') =>
  onNativePhone()
    ? invoke<{ ok: boolean; said: string }>('plugin:auraextras|windowAction', { action }).then((r) => r.said, () => 'Enable Aura Pilot in Accessibility first.')
    : Promise.resolve('Available in the Android app.');

export const toggleTorch = () =>
  onNativePhone()
    ? invoke<{ ok: boolean; said: string; torchOn: boolean }>('plugin:auraextras|setTorch').catch(() => ({ ok: false, said: 'Flashlight unavailable.', torchOn: false }))
    : Promise.resolve({ ok: false, said: 'Available in the Android app.', torchOn: false });

export const openSettingsPanel = (action: 'wifi' | 'bluetooth' | 'display' | 'sound' | 'battery' | 'storage' | 'settings') =>
  onNativePhone()
    ? invoke<{ ok: boolean; said: string }>('plugin:auraextras|openSettingsPanel', { action }).then((r) => r.said, () => 'Failed to open panel.')
    : Promise.resolve('Available in the Android app.');

export const getDeviceState = () =>
  onNativePhone() ? invoke<DeviceState>('plugin:auraextras|deviceState').catch(() => null) : Promise.resolve(null);
