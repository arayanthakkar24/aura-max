import { invoke } from '@tauri-apps/api/core';
import { onNativePhone } from './phone';

export type AuraExtrasStatus = {
  defaultAssistant: boolean;
  overlayAllowed: boolean;
  orbRunning: boolean;
  pilotReady: boolean;
  mistakeRules?: number;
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
