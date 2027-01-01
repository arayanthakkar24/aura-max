import { renderToStaticMarkup } from 'react-dom/server';
import { beforeEach, expect, it, vi } from 'vitest';

vi.mock('@tauri-apps/api/core', () => ({ Channel: class {}, invoke: async () => ({ state: 'none', done: 0 }) }));
vi.mock('./PhoneVision', () => ({ CAM_CSS: '', openCam: vi.fn() }));
import { loadLink } from '../lib/phone';
import { pageBefore, PhoneSettings, WhatsNew, type SettingsPage } from './PhoneSettings';
import { NOTES } from '../lib/releaseNotes';

type Props = Parameters<typeof PhoneSettings>[0];
const settings: Props['settings'] = {
  accent: 'ultron', ears: 'browser', lang: 'en-IN', engine: 'ultron', browserVoice: '', kokoroVoice: 'bf_emma', rate: 1, model: 'ultron-free',
  replyStyle: 'short', callMe: 'sir', creator: '', autoListen: false, wakeWord: true, sensitivity: 3, pauseMs: 1600, bargeIn: true, look: 'orb', orb: 'neural',
};
const quiet: Props['updates'] = { mine: '1.0.6', update: null, step: 'none', percent: 0, error: '', open: false, close: vi.fn(), go: vi.fn(), show: vi.fn(), check: vi.fn() };
const color = (label: string) => ({ label, c: '#f00' });
const html = (page: SettingsPage, more: Partial<Props> = {}) =>
  renderToStaticMarkup(
    <PhoneSettings page={page} onPage={vi.fn()} settings={settings} update={vi.fn()} onReset={vi.fn()} onLook={vi.fn()}
      accents={{ aura: color('Aura blue'), ultron: color('Ultron red'), neon: color('Neon'), arc: color('Arc'), gold: color('Gold'), emerald: color('Emerald'), violet: color('Violet') }}
      pcVoices={[['bm_george', 'George'], ['bf_emma', 'Emma']]} phoneVoices={[]} link={loadLink()} linked={false} onLink={vi.fn()} onSave={vi.fn()}
      onScan={vi.fn()} onForget={vi.fn()} adhd={null} onAdhd={vi.fn()} supporter={null} onKey={vi.fn()} onSupport={vi.fn()}
      updates={quiet} {...more} />,
  ).replace(/<style>.*?<\/style>/gs, '');

beforeEach(() => {
  const kept = new Map<string, string>();
  vi.stubGlobal('localStorage', { getItem: (k: string) => kept.get(k) ?? null, setItem: (k: string, v: string) => kept.set(k, v), removeItem: (k: string) => kept.delete(k) });
});

it('lists every topic with its value now, About and help last', () => {
  const menu = html('menu');
  const names = [...menu.matchAll(/<b>(.*?)<\/b>/g)].map((m) => m[1]);
  expect(names).toEqual(['AI and keys', 'Your PC', 'Voice and language', 'Conversation', 'Look and theme', 'Android features', 'About and help']);
  for (const now of ['Add a free key', 'Female, English (India)', 'Short replies, calls you sir', 'Neural orb, Ultron red', 'Version 1.0.6']) expect(menu).toContain(now);
});

it('marks About and help when a new version is out', () => {
  const update = { version: '1.0.6', url: '', sha256: '', mb: 38, news: [] } as unknown as Props['updates']['update'];
  expect(html('menu', { updates: { ...quiet, update } })).toContain('Version 1.0.6 is ready for you');
});

it('keeps every setting reachable', () => {
  const linked = { linked: true, adhd: false };
  const on: [SettingsPage, string[], Partial<Props>?][] = [
    ['ai', ['OpenRouter', 'NVIDIA', 'Google', 'Claude', 'OpenAI', 'Offline on this phone', 'Another AI']],
    ['gemma', ['Qwen 3 · 0.6B Fast', 'Qwen 3 · 0.6B', 'Qwen 2.5 · 1.5B', 'Gemma 4 · E2B', 'Download (328 MB)', 'Download (2.48 GB)']],
    ['other', ['API key', 'Model', 'API address']],
    ['pc', ['Standalone', 'Linked to my PC']],
    ['pc', ['Your PC answers with'], linked],
    ['voice', ['Language you speak', 'Male', 'Female', 'Speaking speed', 'Say “Aura” to start']],
    ['voice', ['Voice engine', 'Emma'], linked],
    ['talk', ['Replies', 'Aura calls you', 'Who made it']],
    ['talk', ['ADHD mode'], linked],
    ['look', ['Neural orb', 'Web orb', 'Humanoid', 'aria-label="Violet"']],
    ['extras', ['Default assistant', 'Open Accessibility', 'Open App info', 'Floating Aura orb', 'Show Numbers', 'Auto-Skip Ads', 'Auto-Scroll', 'Reels / Shorts Pilot', 'Pointer cursor', 'Macros', 'Memory DB', 'Briefing', 'File &amp; photo pickers', 'Read screen text', 'Voice hardware check', 'Custom neural TTS server', 'Say']],
    ['about', ['Check for updates', 'Aura is licensed under the Apache License 2.0', 'Reset settings']],
    ['stack', ['TypeScript', 'Kotlin', 'Rust', 'Python', 'React', 'Tauri 2', 'LiteRT-LM', 'Qwen 3', 'Gemma 4', 'SQLite']],
  ];
  for (const [page, texts, more] of on) for (const t of texts) expect(html(page, more), page).toContain(t);
  expect(html('talk')).not.toContain('ADHD');
  expect(html('about')).not.toMatch(/ultron|deepx|jarvis/i);
  expect(html('stack')).not.toMatch(/ultron|deepx|jarvis/i);
  expect(html('extras')).not.toContain('role="switch"');
});

it('goes back one page at a time', () => {
  expect(pageBefore('notes')).toBe('about');
  expect(pageBefore('gemma')).toBe('ai');
  expect(pageBefore('look')).toBe('menu');
  expect(pageBefore('menu')).toBeNull();
});

it('tells what is new after an update', () => {
  const card = renderToStaticMarkup(<WhatsNew notes={NOTES[0]} onClose={vi.fn()} />);
  expect(card).toContain(`What’s new in ${NOTES[0].version}`);
  for (const [name] of NOTES[0].items) expect(card).toContain(name);
});
