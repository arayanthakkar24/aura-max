/**
 * New versions of the phone app, straight from this project's releases on GitHub.
 * UpdatePlugin.kt downloads the file, verifies its SHA-256, and opens Android's installer.
 */
import { Channel, invoke } from '@tauri-apps/api/core';

type Asset = { name: string; size: number; digest?: string | null; browser_download_url: string };
export type Release = { tag_name: string; body?: string | null; draft?: boolean; assets: Asset[] };
export type Update = { version: string; url: string; sha256: string; mb: number; news: string[] };
type Phone = { version: string; abis: string[]; ready: string };

const RELEASES_URL = 'https://api.github.com/repos/arayanthakkar24/aura-max/releases?per_page=15';
const CHECK_KEY = 'ultron.update.checked';
const FOUND_KEY = 'ultron.update.found';
const LATER_KEY = 'ultron.update.later';
const SIX_HOURS_MS = 6 * 3600_000;
const DAY_MS = 24 * 3600_000;

const CHIP: Record<string, string> = { 'arm64-v8a': 'arm64', x86_64: 'x86_64' };

const numbers = (v: string) => v.split(/[.-]/, 3).map((n) => parseInt(n, 10) || 0);
export const isNewer = (a: string, b: string): boolean => {
  const [x, y] = [numbers(a), numbers(b)];
  const i = [0, 1, 2].find((n) => x[n] !== y[n]);
  return i !== undefined && x[i] > y[i];
};

/** Up to four short lines from the release's "New" and "Fixed" lists, as plain text. */
export function whatsNew(body: string): string[] {
  const out: string[] = [];
  let on = false;
  for (const line of body.split(/\r?\n/)) {
    if (/^#+\s/.test(line)) on = /^#+\s*(new|fixed|what.s new)\b/i.test(line);
    const item = on && /^[-*]\s+(.+)/.exec(line)?.[1];
    if (!item) continue;
    const text = (/^\*\*(.+?)\*\*/.exec(item)?.[1] ?? item.split(/(?<=[.:])\s/)[0]).replace(/\[([^\]]+)\]\([^)]*\)/g, '$1').replace(/[*`]/g, '').replace(/[.:]$/, '');
    out.push(text.length > 90 ? `${text.slice(0, 88).trimEnd()}…` : text);
  }
  return out.slice(0, 4);
}

/** The newest Android version that is newer than yours and made for your phone's chip. */
export function pick(releases: Release[], phone: Pick<Phone, 'version' | 'abis'>): Update | null {
  let best: Update | null = null;
  for (const r of releases) {
    const version = /^android-v(\d+\.\d+\.\d+)/.exec(r.tag_name)?.[1];
    if (!version || r.draft || !isNewer(version, best?.version ?? phone.version)) continue;
    const file = phone.abis.map((abi) => r.assets.find((a) => CHIP[abi] && a.name.endsWith(`-${CHIP[abi]}.apk`))).find(Boolean);
    const sha256 = file?.digest?.replace(/^sha256:/, '');
    if (file && sha256) best = { version, url: file.browser_download_url, sha256, mb: Math.round(file.size / 1e6), news: whatsNew(r.body ?? '') };
  }
  return best;
}

export const phoneApp = (): Promise<Phone> => invoke<Phone>('plugin:ultronupdate|state');

/** Looks on GitHub Releases for a newer signed Aura Android APK with a verified SHA-256 digest. */
export async function findUpdate(phone: Phone): Promise<Update | null> {
  const res = await fetch(RELEASES_URL, { headers: { Accept: 'application/vnd.github+json' } });
  if (!res.ok) throw new Error(`GitHub returned ${res.status}`);
  const releases = (await res.json()) as Release[];
  const found = pick(Array.isArray(releases) ? releases : [], phone);
  try {
    localStorage.setItem(CHECK_KEY, String(Date.now()));
    if (found) localStorage.setItem(FOUND_KEY, JSON.stringify(found));
    else localStorage.removeItem(FOUND_KEY);
  } catch { /* ignore storage errors */ }
  return found;
}

/** What the last look found, until you have it. */
export function lastFound(phone: Pick<Phone, 'version'>): Update | null {
  try {
    const raw = localStorage.getItem(FOUND_KEY);
    if (!raw) return null;
    const u = JSON.parse(raw) as Update;
    return u?.version && isNewer(u.version, phone.version) ? u : null;
  } catch {
    return null;
  }
}

export const checkIsDue = (now = Date.now()): boolean => {
  try {
    const last = Number(localStorage.getItem(CHECK_KEY) || 0);
    return !last || now < last || now - last >= SIX_HOURS_MS;
  } catch {
    return true;
  }
};

/** "Later" keeps the pop-up away for a day. A newer version asks again at once. */
export const later = (version: string, now = Date.now()) => {
  try { localStorage.setItem(LATER_KEY, JSON.stringify([version, now])); } catch { /* ignore */ }
};

export function mayAsk(version: string, now = Date.now()): boolean {
  try {
    const raw = localStorage.getItem(LATER_KEY);
    if (!raw) return true;
    const [v, at] = JSON.parse(raw) as [string, number];
    if (v !== version) return true;
    return now < at || now - at >= DAY_MS;
  } catch {
    return true;
  }
}

export function download(u: Update, onPercent: (n: number) => void): Promise<void> {
  const onData = new Channel<number | { percent: number }>();
  onData.onmessage = (msg) => onPercent(typeof msg === 'number' ? msg : msg.percent);
  return invoke('plugin:ultronupdate|get', { url: u.url, sha256: u.sha256, mb: u.mb, onData });
}

export const install = (): Promise<void> => invoke('plugin:ultronupdate|install');
