// Feature gating removed in Aura — all features are unlocked locally.
import { useState } from 'react';
import type { License } from './license';

export const EARLY: Record<string, string> = {};

export const unlocked = (_feature: string, _supporter: License | null, _now = Date.now(), _early = EARLY) => true;

export function useSupporter() {
  return useState<License | null>(null);
}
