import { invoke } from '@tauri-apps/api/core';
import { onNativePhone } from './phone';

export type AuraExtrasStatus = {
  defaultAssistant: boolean;
  overlayAllowed: boolean;
  orbRunning: boolean;
  pilotReady: boolean;
  mistakeRules?: number;
  autoScrollRunning?: boolean;
  reelsRunning?: boolean;
  autoSkipAds?: boolean;
  adsSkipped?: number;
  torchOn?: boolean;
  contactCount?: number;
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

export const setFloatingOrb = (on: boolean, accent = '', orbStyle: 'neural' | 'classic' = 'neural'): Promise<{ running: boolean; needsPermission?: boolean }> =>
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

export const openWhatsAppDraft = (target: string, text: string) =>
  onNativePhone()
    ? invoke<{ ok: boolean; said: string }>('plugin:auraextras|openWhatsAppDraft', { target, text }).then((r) => r.said, () => 'Unable to open WhatsApp draft.')
    : Promise.resolve('Available in the Android app.');

export const openSocialDraft = (target: string, text: string) =>
  onNativePhone()
    ? invoke<{ ok: boolean; said: string }>('plugin:auraextras|openSocialDraft', { target, text }).then((r) => r.said, () => 'Unable to open draft.')
    : Promise.resolve('Available in the Android app.');

export const saveContact = (alias: string, phone: string, name = alias) =>
  onNativePhone()
    ? invoke<{ ok: boolean; said: string }>('plugin:auraextras|saveContact', { alias, name, phone }).catch(() => ({ ok: false, said: 'Could not save contact.' }))
    : Promise.resolve({ ok: false, said: 'Available in the Android app.' });

export const listContacts = () =>
  onNativePhone()
    ? invoke<{ contacts: { alias: string; name: string; phone: string }[] }>('plugin:auraextras|listContacts').then((r) => r.contacts, () => [])
    : Promise.resolve([]);

export const openDialer = (target: string) =>
  onNativePhone()
    ? invoke<{ ok: boolean; said: string }>('plugin:auraextras|openDialer', { target, text: '' }).then((r) => r.said, () => 'Could not open Dialer.')
    : Promise.resolve('Available in the Android app.');

export const openSmsDraft = (target: string, text: string) =>
  onNativePhone()
    ? invoke<{ ok: boolean; said: string }>('plugin:auraextras|openSmsDraft', { target, text }).then((r) => r.said, () => 'Could not open SMS draft.')
    : Promise.resolve('Available in the Android app.');

export const setReelsPilot = (on: boolean, intervalSec = 15) =>
  onNativePhone()
    ? invoke<{ running: boolean }>('plugin:auraextras|setReelsPilot', { on, intervalSec }).catch(() => ({ running: false }))
    : Promise.resolve({ running: false });

export const listMacros = () =>
  onNativePhone()
    ? invoke<{ macros: { id: string; name: string; description: string; builtIn: boolean }[] }>('plugin:auraextras|listMacros').then((r) => r.macros, () => [])
    : Promise.resolve([]);

export const runMacro = (action: string) =>
  onNativePhone()
    ? invoke<{ ok: boolean; said: string }>('plugin:auraextras|runMacro', { action }).then((r) => r.said, () => 'Could not run macro.')
    : Promise.resolve('Available in the Android app.');

export const rememberFact = (category: string, key: string, value: string) =>
  onNativePhone()
    ? invoke<{ ok: boolean; said: string }>('plugin:auraextras|rememberFact', { category, key, value }).catch(() => ({ ok: false, said: 'Memory unavailable.' }))
    : Promise.resolve({ ok: false, said: 'Available in the Android app.' });

export const listFacts = () =>
  onNativePhone()
    ? invoke<{ facts: { category: string; key: string; value: string; updatedAt: number }[] }>('plugin:auraextras|listFacts').then((r) => r.facts, () => [])
    : Promise.resolve([]);

export const getBriefing = () =>
  onNativePhone()
    ? invoke<{ snapshot: string }>('plugin:auraextras|briefing').then((r) => r.snapshot, () => '')
    : Promise.resolve('');

export const getHeadlines = () =>
  onNativePhone()
    ? invoke<{ headlines: string[] }>('plugin:auraextras|headlines').then((r) => r.headlines, () => [])
    : Promise.resolve([]);

export const summarizeSharedText = (text: string) =>
  onNativePhone()
    ? invoke<{ summary: string }>('plugin:auraextras|summarizeText', { target: '', text }).then((r) => r.summary, () => '')
    : Promise.resolve('');

export const openDocumentPicker = () =>
  onNativePhone()
    ? invoke<{ ok: boolean; said: string }>('plugin:auraextras|openDocumentPicker').then((r) => r.said, () => 'Unable to open file picker.')
    : Promise.resolve('Available in the Android app.');

export const openPhotoPicker = () =>
  onNativePhone()
    ? invoke<{ ok: boolean; said: string }>('plugin:auraextras|openPhotoPicker').then((r) => r.said, () => 'Unable to open photo picker.')
    : Promise.resolve('Available in the Android app.');

export const getOcrStatus = () =>
  onNativePhone()
    ? invoke<{ accessibilityTextReady: boolean; mlKitBundled: boolean; supportedScripts: string; note: string }>('plugin:auraextras|ocrStatus').catch(() => null)
    : Promise.resolve(null);

export const readScreenText = () =>
  onNativePhone()
    ? invoke<{ ok: boolean; text: string }>('plugin:auraextras|readScreenText').then((r) => r.text, () => 'Enable Aura Pilot in Accessibility first.')
    : Promise.resolve('Available in the Android app.');

export const getLiveVoiceCapabilities = () =>
  onNativePhone()
    ? invoke<{ aecAvailable: boolean; nsAvailable: boolean; agcAvailable: boolean; sampleRateHz: number }>('plugin:auraextras|liveVoiceCapabilities').catch(() => null)
    : Promise.resolve(null);

export const setNeuralTtsServer = (url: string, voiceId = 'default') =>
  onNativePhone()
    ? invoke<{ ok: boolean; said: string }>('plugin:auraextras|setNeuralTtsServer', { url, voiceId }).catch(() => ({ ok: false, said: 'Failed to save server.' }))
    : Promise.resolve({ ok: false, said: 'Available in the Android app.' });

export const checkNeuralTtsServer = () =>
  onNativePhone()
    ? invoke<{ url: string; reachable: boolean }>('plugin:auraextras|checkNeuralTtsServer').catch(() => ({ url: '', reachable: false }))
    : Promise.resolve({ url: '', reachable: false });
