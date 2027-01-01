import { useEffect, useRef, useState, type CSSProperties, type ReactNode } from 'react';
import { ArrowLeft, AudioLines, ChevronRight, CircleHelp, ExternalLink, Heart, KeyRound, MessageSquareText, Monitor, Palette, type LucideIcon } from 'lucide-react';
import { cloudNames, errorText, openKeyPage } from '../lib/brain';
import { getExtrasStatus, requestAssistantRole, type AuraExtrasStatus } from '../lib/auraExtras';
import { allowPilot, openAppInfo } from '../lib/pilot';
import { listNativeVoices, onWebPhone, speakNative, stopNative, type NativeVoiceList, type PhoneLink } from '../lib/phone';
import { NOTES, type Notes } from '../lib/releaseNotes';
import type { License } from '../lib/license';
import type { Settings } from '../pages/UltronPage';
import { OtherAi, PhoneLinkSettings, WebLinkSettings } from './PhoneLink';
import { GemmaStep, KeyStep, SETUP_CSS, useGemma } from './PhoneSetup';
import { UpdateRow, type UpdateState } from './PhoneUpdate';

/**
 * Settings on the phone, laid out like Android's own: a short menu with the current value under
 * each name, every topic on its own page, and "About and help" last. The PC keeps its drawer.
 */
export type SettingsPage = 'menu' | 'ai' | 'gemma' | 'other' | 'pc' | 'voice' | 'talk' | 'look' | 'extras' | 'support' | 'about' | 'help' | 'notes' | 'stack';
const PARENT: Partial<Record<SettingsPage, SettingsPage>> = { gemma: 'ai', other: 'ai', help: 'about', notes: 'about', stack: 'about' };
/** Where "back" goes; null closes Settings. */
export const pageBefore = (page: SettingsPage): SettingsPage | null => (page === 'menu' ? null : PARENT[page] ?? 'menu');

const TITLES: Record<SettingsPage, string> = {
  menu: 'Settings',
  ai: 'AI and keys',
  gemma: 'Offline on this phone',
  other: 'Another AI',
  pc: 'Your PC',
  voice: 'Voice and language',
  talk: 'Conversation',
  look: 'Look and theme',
  extras: 'Android features',
  support: 'About Aura',
  about: 'About and help',
  help: 'What you can say',
  notes: 'What’s new',
  stack: 'Tech Stack',
};
const LANGS: Record<Settings['lang'], string> = {
  'en-IN': 'English (India)',
  'hi-IN': 'Hindi',
  'gu-IN': 'Gujarati',
  'pt-BR': 'Português (Brasil)',
  'es-ES': 'Español',
  'it-IT': 'Italiano',
};
type LookId = Settings['orb'] | 'humanoid';
const LOOKS: [LookId, string, string][] = [
  ['neural', 'Neural orb', 'The red orb that reacts to everything. Aura’s own'],
  ['classic', 'Web orb', 'A glowing web. Lighter, for older phones'],
  ['humanoid', 'Humanoid', 'The hologram, full screen'],
];
const lookOf = (s: Settings): LookId => (s.look === 'humanoid' ? 'humanoid' : s.orb);
const HELP: [title: string, text: string, say?: string][] = [
  ['Talk to it', 'Tap the orb and speak, or type below.', 'What’s the weather in Pune?'],
  ['Quick commands', 'Alarms, timers, music, volume, calls and opening apps work at once, without an AI key.', 'Set a timer for 10 minutes'],
  ['Show it something', 'Tap the camera, point it at a menu, a plant or a page, and ask.', 'Translate this'],
  ['Let it use your apps', 'Tap the crosshair and say the task. Pilot asks before it posts, sends, buys or deletes, and STOP ends it.', 'Open the calculator and work out 5 plus 4'],
  ['Memory', 'It keeps what you tell it on this phone.', 'Remember that I park on level 3'],
  ['Change the look', 'Tap the figure at the top, or say it.', 'Humanoid mode'],
  ['With your PC', 'When it’s linked, your PC gets the commands. Add “on my phone” to do them here.', 'Set an alarm for 7 on my phone'],
];

const WEB_HELP = ['Talk to it', 'Show it something']; // the rest needs the Android app

type Props = {
  page: SettingsPage;
  onPage: (p: SettingsPage | null) => void;
  settings: Settings;
  update: (patch: Partial<Settings>) => void;
  onReset: () => void;
  onLook: (look: Settings['look'], orb: Settings['orb']) => void;
  accents: Record<Settings['accent'], { label: string; c: string }>;
  pcVoices: readonly (readonly [id: string, name: string])[];
  phoneVoices: SpeechSynthesisVoice[];
  link: PhoneLink;
  linked: boolean; // the PC answers right now
  onLink: (l: PhoneLink) => void;
  onSave: (l: PhoneLink) => void;
  onScan: () => void;
  onForget: () => void;
  adhd: boolean | null; // null: kept on the PC, which isn't there
  onAdhd: (on: boolean) => void;
  supporter: License | null;
  onKey: (key: string) => Promise<boolean>;
  onSupport: () => void;
  updates: UpdateState;
};

export function PhoneSettings(p: Props) {
  const { page, onPage: go, settings: s, update, link } = p;
  const web = onWebPhone(); // the PC has the AI and its keys
  const gemma = useGemma();
  const [extras, setExtras] = useState<AuraExtrasStatus | null>(null);
  const [nativeVoices, setNativeVoices] = useState<NativeVoiceList>({ male: [], female: [] });
  useEffect(() => {
    if (!web && (page === 'menu' || page === 'extras')) void getExtrasStatus().then(setExtras);
  }, [web, page]);
  useEffect(() => {
    if (!web && page === 'voice') void listNativeVoices(s.lang).then(setNativeVoices);
  }, [web, page, s.lang]);
  const title = useRef<HTMLHeadingElement>(null);
  const body = useRef<HTMLElement>(null);
  useEffect(() => {
    if (body.current) body.current.scrollTop = 0;
    title.current?.focus({ preventScroll: true }); // a screen reader says where you are
  }, [page]);

  const clouds = cloudNames(link);
  const version = p.updates.mine.split('-')[0];
  const found = p.updates.update?.version;
  const male = s.kokoroVoice[1] === 'm';
  const voiceName = !p.linked || s.engine !== 'browser' ? (male ? 'Male' : 'Female') : 'Phone voice';

  return (
    <aside ref={body} className="jv-drawer ps" role="dialog" aria-modal="true" aria-labelledby="ps-title">
      <style>{SETUP_CSS + CSS}</style>
      <header className="ps-head">
        <button className="ph-ico" onClick={() => go(pageBefore(page))} aria-label={page === 'menu' ? 'Close settings' : 'Back'}><ArrowLeft size={24} /></button>
        <h2 id="ps-title" ref={title} tabIndex={-1}>{TITLES[page]}</h2>
      </header>
      <div className="ps-page" key={page}>
        {page === 'menu' && (
          <>
            <Card>
              {!web && <Row icon={KeyRound} name="AI and keys" now={clouds.join(', ') || (gemma?.state === 'ready' ? 'Offline model ready' : 'Add a free key')} onClick={() => go('ai')} />}
              <Row icon={Monitor} name="Your PC" now={!web && link.standalone ? 'Not used' : p.linked ? 'Linked' : (web || link.address) && link.key ? 'Not answering' : 'Not linked yet'} onClick={() => go('pc')} />
            </Card>
            <Card>
              <Row icon={AudioLines} name="Voice and language" now={`${voiceName}, ${LANGS[s.lang]}`} onClick={() => go('voice')} />
              <Row icon={MessageSquareText} name="Conversation" now={`${s.replyStyle === 'short' ? 'Short' : 'Detailed'} replies${s.callMe ? `, calls you ${s.callMe}` : ''}`} onClick={() => go('talk')} />
              <Row icon={Palette} name="Look and theme" now={`${LOOKS.find(([l]) => l === lookOf(s))?.[1]}, ${p.accents[s.accent].label}`} onClick={() => go('look')} />
              {!web && <Row name="Android features" now={extras?.orbRunning ? 'Floating orb active' : extras?.defaultAssistant ? 'Default assistant' : 'Assistant, Floating orb, Show Numbers'} onClick={() => go('extras')} />}
            </Card>
            <Card>
              <Row icon={CircleHelp} name="About and help" now={web ? 'What you can say, privacy' : found ? `Version ${found} is ready for you` : `Version ${version}`} dot={!!found} onClick={() => go('about')} />
            </Card>
          </>
        )}

        {page === 'ai' && (
          <>
            <div className="pu ps-pu"><KeyStep link={link} onSave={p.onSave} /></div>
            <Card>
              <Row name="Offline on this phone" now={gemma?.state === 'ready' ? 'Ready — tap to switch or manage models' : 'Gemma & Qwen models, works without internet'} onClick={() => go('gemma')} />
              <Row name="Another AI" now={link.cloudKey ? 'Key added' : 'Any service with an OpenAI-style address'} onClick={() => go('other')} />
            </Card>
          </>
        )}
        {page === 'gemma' && <div className="pu ps-pu"><GemmaStep link={link} gemma={gemma} onSave={p.onSave} /></div>}
        {page === 'other' && <OtherAi link={link} onChange={p.onLink} onSave={p.onSave} />}

        {page === 'extras' && !web && (
          <>
            <Card>
              <Row name="Default assistant (ROLE_ASSISTANT)" now={extras?.defaultAssistant ? 'Active' : 'Tap to set Aura as default (Android permission)'} onClick={() => void requestAssistantRole()} />
              <Row name="1. Open Accessibility (Aura Pilot)" now={extras?.pilotReady ? 'Enabled and running' : 'Off — tap to enable (auto-hides floating orb)'} onClick={() => void allowPilot()} />
              <Row name="2. Open App info (Android 13–16 unlock)" now="Tap ⋮ → Allow restricted settings if blocked" onClick={() => void openAppInfo()} />
            </Card>
            <p className="jv-hint">Control every feature below by voice — no switches needed:</p>
            <Card>
              {FEATURE_VOICE_GUIDE.map(([name, what, say]) => (
                <div key={name} className="ps-text">
                  <b>{name}</b>
                  <p>{what}</p>
                  <q>Say: {say}</q>
                </div>
              ))}
            </Card>
            <p className="jv-hint">Safety Floor active: passwords, PINs, OTPs, and card details are blocked. Send, call, pay, delete, and post always ask for your Yes first.{extras?.mistakeRules ? ` (${extras.mistakeRules} mistake rule${extras.mistakeRules === 1 ? '' : 's'} saved.)` : ''}</p>
          </>
        )}

        {page === 'pc' && (
          <>
            {web ? (
              <WebLinkSettings link={link} linked={p.linked} onChange={p.onLink} onSave={p.onSave} onForget={p.onForget} />
            ) : (
              <PhoneLinkSettings link={link} linked={p.linked} onChange={p.onLink} onSave={p.onSave} onScan={p.onScan} onForget={p.onForget} />
            )}
            {p.linked && (
              <label>
                Your PC answers with
                <select value={s.model} onChange={(e) => update({ model: e.target.value as Settings['model'] })}>
                  <option value="ultron-free">Cloud first (fast, free)</option>
                  <option value="qwen3.5:2b">Its own AI only (private, slower)</option>
                </select>
              </label>
            )}
          </>
        )}

        {page === 'voice' && (
          <>
            <label>
              Language you speak
              <select value={s.lang} onChange={(e) => update({ lang: e.target.value as Settings['lang'] })}>
                {(Object.keys(LANGS) as Settings['lang'][]).map((l) => <option key={l} value={l}>{LANGS[l]}</option>)}
              </select>
            </label>
            {p.linked && (
              <label>
                Voice engine
                <select value={s.engine} onChange={(e) => update({ engine: e.target.value as Settings['engine'] })}>
                  <option value="ultron">Aura (deep, metallic)</option>
                  <option value="browser">Phone voice (instant)</option>
                  <option value="kokoro">Kokoro (your PC, about 3 s per sentence)</option>
                </select>
              </label>
            )}
            {!p.linked && !web ? (
              <>
                <Pick name="Voice gender" now={male ? 'bm_george' : 'bf_emma'} from={[['bm_george', 'Male'], ['bf_emma', 'Female']]} onPick={(v) => update({ kokoroVoice: v, browserVoice: '' })} />
                {(() => {
                  const pool = male ? nativeVoices.male : nativeVoices.female;
                  const sample = s.lang === 'hi-IN' ? 'नमस्ते, मैं Aura हूँ।' : s.lang === 'gu-IN' ? 'નમસ્તે, હું Aura છું.' : 'Hello, I am Aura, ready to help.';
                  if (!pool.length) {
                    return <p className="jv-hint">No specific {male ? 'male' : 'female'} voices reported by your phone’s TTS engine for {LANGS[s.lang]} yet. System default will be used.</p>;
                  }
                  return (
                    <Card>
                      {pool.map((v) => (
                        <div key={v.name} className="ps-row">
                          <span style={{ cursor: 'pointer' }} onClick={() => update({ browserVoice: v.name })}>
                            <b>{v.label}{s.browserVoice === v.name ? ' ✓' : ''}</b>
                            <small>{v.lang}</small>
                          </span>
                          <button
                            className="jv-reset"
                            style={{ width: 'auto', minHeight: 36, padding: '0 14px' }}
                            onClick={() => (stopNative(), void speakNative(sample, s.lang, male, s.rate, v.name).catch(() => undefined))}
                          >
                            Preview
                          </button>
                        </div>
                      ))}
                    </Card>
                  );
                })()}
              </>
            ) : s.engine === 'browser' ? (
              <label>
                Voice
                <select value={s.browserVoice} onChange={(e) => update({ browserVoice: e.target.value })}>
                  <option value="">Auto (best British voice)</option>
                  {p.phoneVoices.filter((v) => /^en/i.test(v.lang)).map((v) => <option key={v.name} value={v.name}>{v.name} · {v.lang}</option>)}
                </select>
              </label>
            ) : (
              <label>
                Voice
                <select value={s.kokoroVoice} onChange={(e) => update({ kokoroVoice: e.target.value })}>
                  {p.pcVoices.map(([id, name]) => <option key={id} value={id}>{name}</option>)}
                </select>
              </label>
            )}
            <label>
              <span>Speaking speed <output>{s.rate.toFixed(2)}×</output></span>
              <input type="range" min="0.7" max="1.5" step="0.05" value={s.rate} onChange={(e) => update({ rate: Number(e.target.value) })} />
            </label>
            <Card>
              <Switch name="Say “Aura” to start" now="Follow-ups within 30 seconds don’t need it" on={s.wakeWord} onFlip={(on) => update({ wakeWord: on })} />
            </Card>
          </>
        )}

        {page === 'talk' && (
          <>
            <Pick name="Replies" now={s.replyStyle} from={[['short', 'Short'], ['detailed', 'Detailed']]} onPick={(v) => update({ replyStyle: v })} />
            <label>
              Aura calls you
              <input value={s.callMe} onChange={(e) => update({ callMe: e.target.value })} placeholder="sir" />
            </label>
            <label>
              Who made it, when someone asks
              <input value={s.creator} onChange={(e) => update({ creator: e.target.value })} placeholder="Your name" />
              <small>Stays on this phone.</small>
            </label>
            {p.adhd !== null && (
              <Card>
                <Switch name="ADHD mode" now="Short answers, the next step first, one step at a time. Kept on your PC" on={p.adhd} onFlip={p.onAdhd} />
              </Card>
            )}
          </>
        )}

        {page === 'look' && (
          <>
            <fieldset>
              <legend>Your default look</legend>
              <Card>
                {LOOKS.filter(([l]) => !web || l !== 'humanoid').map(([l, name, about]) => (
                  <label key={l} className="ps-row">
                    <span><b>{name}</b><small>{about}</small></span>
                    <input type="radio" name="look" checked={lookOf(s) === l} onChange={() => p.onLook(l === 'humanoid' ? 'humanoid' : 'orb', l === 'humanoid' ? s.orb : l)} />
                  </label>
                ))}
              </Card>
            </fieldset>
            {!web && <p className="jv-hint">Aura opens with this one. Say “humanoid mode” or “orb mode”, or tap the figure at the top, to change it for now.</p>}
            <fieldset>
              <legend>Colour <output>{p.accents[s.accent].label}</output></legend>
              <div className="jv-swatches">
                {(Object.keys(p.accents) as Settings['accent'][]).map((k) => (
                  <button key={k} className={s.accent === k ? 'on' : ''} style={{ '--sw': p.accents[k].c } as CSSProperties} onClick={() => update({ accent: k })} aria-label={p.accents[k].label} aria-pressed={s.accent === k} />
                ))}
              </div>
            </fieldset>
          </>
        )}

        {page === 'support' && <Support supporter={p.supporter} onKey={p.onKey} onSupport={p.onSupport} />}

        {page === 'about' && (
          <>
            {!web && <UpdateRow s={p.updates} />}
            <Card>
              <Row name="Aura is licensed under the Apache License 2.0" now="Tap to view tech stack" onClick={() => go('stack')} />
            </Card>
            <Reset onReset={p.onReset} />
          </>
        )}
        {page === 'stack' && (
          <>
            <p className="jv-hint">Aura is licensed under the Apache License 2.0.</p>
            {TECH_STACK.map(([section, items]) => (
              <section key={section}>
                <h3>{section}</h3>
                <Card>
                  {items.map(([name, detail]) => (
                    <div key={name} className="ps-text">
                      <b>{name}</b>
                      <p>{detail}</p>
                    </div>
                  ))}
                </Card>
              </section>
            ))}
          </>
        )}
        {page === 'help' && (
          <Card>
            {HELP.filter(([name]) => !web || WEB_HELP.includes(name)).map(([name, text, say]) => (
              <div key={name} className="ps-text">
                <b>{name}</b>
                <p>{text}</p>
                {say && <q>{say}</q>}
              </div>
            ))}
          </Card>
        )}
        {page === 'notes' && (
          <>
            {NOTES.map((n) => (
              <section key={n.version} aria-labelledby={`v${n.version}`}>
                <h3 id={`v${n.version}`}>Version {n.version}{n.version === version && <small>You have this one</small>}</h3>
                <Card><Changes notes={n} /></Card>
              </section>
            ))}
            <Links from={[['releases', 'All versions', 'On GitHub']]} />
          </>
        )}
      </div>
    </aside>
  );
}

/** Once after an update: what the new version brings. */
export function WhatsNew({ notes, onClose }: { notes: Notes; onClose: () => void }) {
  return (
    <div className="ph-scrim up-over" onClick={onClose}>
      <style>{CSS}</style>
      <section className="ph-sheet ps-new" role="dialog" aria-modal="true" aria-labelledby="ps-new" onClick={(e) => e.stopPropagation()}>
        <h2 id="ps-new">What’s new in {notes.version}</h2>
        <div className="ps-scroll" tabIndex={0} role="group" aria-label="Changes"><Changes notes={notes} /></div>
        <button className="ph-start" autoFocus onClick={onClose}>Got it</button>
      </section>
    </div>
  );
}

const Changes = ({ notes }: { notes: Notes }) => notes.items.map(([name, text]) => <div key={name} className="ps-text"><b>{name}</b><p>{text}</p></div>);
const Card = ({ children }: { children: ReactNode }) => <div className="ps-card">{children}</div>;

function Row({ icon: Icon, name, now, dot, out, onClick }: { icon?: LucideIcon; name: string; now: string; dot?: boolean; out?: boolean; onClick: () => void }) {
  return (
    <button className="ps-row" onClick={onClick}>
      {Icon && <Icon size={24} strokeWidth={1.75} aria-hidden />}
      <span><b>{name}</b><small className={dot ? 'on' : ''}>{now}</small></span>
      {out ? <ExternalLink size={18} aria-hidden /> : <ChevronRight size={20} aria-hidden />}
    </button>
  );
}

function Switch({ name, now, on, onFlip }: { name: string; now: string; on: boolean; onFlip: (on: boolean) => void }) {
  return (
    <label className="ps-row">
      <span><b>{name}</b><small>{now}</small></span>
      <input type="checkbox" role="switch" checked={on} onChange={(e) => onFlip(e.target.checked)} />
    </label>
  );
}

/** One of two: both are in sight, one tap. */
function Pick<T extends string>({ name, now, from, onPick }: { name: string; now: T; from: [T, string][]; onPick: (v: T) => void }) {
  return (
    <div className="ps-pick">
      <span>{name}</span>
      <div className="ph-tabs pl-mode" role="group" aria-label={name}>
        {from.map(([v, label]) => <button key={v} aria-pressed={now === v} onClick={() => onPick(v)}>{label}</button>)}
      </div>
    </div>
  );
}

function Links({ from }: { from: [page: Parameters<typeof openKeyPage>[0], name: string, now: string][] }) {
  const [note, setNote] = useState('');
  return (
    <>
      <Card>
        {from.map(([page, name, now]) => <Row key={page} out name={name} now={now} onClick={() => (setNote(''), void openKeyPage(page).catch((e) => setNote(errorText(e))))} />)}
      </Card>
      {note && <p className="jv-hint" role="alert">{note}</p>}
    </>
  );
}

function Reset({ onReset }: { onReset: () => void }) {
  const [step, setStep] = useState<'' | 'ask' | 'done'>('');
  if (step !== 'ask')
    return (
      <>
        <button className="jv-reset" onClick={() => setStep('ask')}>Reset settings</button>
        {step && <p className="jv-hint" role="status">Done. Everything is back to how it came.</p>}
      </>
    );
  return (
    <div className="ps-ask" role="alertdialog" aria-label="Reset settings?">
      <p>Voice, language, conversation, look and colour go back to how they came. Your AI keys, PC link and memory stay.</p>
      <button className="jv-reset jv-go" onClick={() => (onReset(), setStep('done'))}>Yes, reset</button>
      <button className="jv-reset" autoFocus onClick={() => setStep('')}>Cancel</button>
    </div>
  );
}

function Support(_props: { supporter: Props['supporter']; onKey: Props['onKey']; onSupport: () => void }) {
  return <p className="jv-hint">Aura is licensed under the Apache License 2.0.</p>;
}

const TECH_STACK: [section: string, items: [name: string, detail: string][]][] = [
  ['Languages', [
    ['TypeScript & JavaScript', 'Frontend UI, state, voice routing, and updater logic'],
    ['Kotlin', 'Native Android shell, plugins, Accessibility, overlays, and device APIs'],
    ['Rust', 'Tauri 2 desktop & Android core bridge and security boundary'],
    ['Python', 'Companion local backend architecture (FastAPI + SQLite/SQLCipher)'],
    ['HTML, CSS & SQL', 'Interface layout, styling, and local WAL database storage'],
  ]],
  ['Frontend & UI', [
    ['React 19 & Vite', 'Component UI and fast production bundling'],
    ['Tailwind CSS & Lucide Icons', 'Glassmorphism styling and clean iconography'],
    ['Three.js / HTML5 Canvas', 'Animated Neural orb, Web orb, floating orb, and Humanoid renderer'],
    ['Geist Variable Font & KaTeX', 'Modern typography and math rendering'],
    ['Vitest', 'Automated unit tests for frontend logic and components'],
  ]],
  ['Android & Native Shell', [
    ['Tauri 2 Mobile', 'Cross-platform Rust + WebView2/Android WebView host'],
    ['Android AccessibilityService', 'Screen reading, Show Numbers, tap-by-name, auto-scroll, and Pilot control'],
    ['Android VoiceInteractionService', 'Default assistant (ROLE_ASSISTANT) integration'],
    ['Android SpeechRecognizer & TTS', 'Voice input and multi-language speech output (EN-IN, HI, GU)'],
    ['WindowManager Overlays & Camera2', 'Floating orb, pointer cursor, and hardware flashlight control'],
    ['DownloadManager & FileProvider', 'Verified SHA-256 in-app APK updater'],
    ['ZXing Core', 'Offline QR code scanning for pairing'],
  ]],
  ['AI & Offline Models', [
    ['Google AI Edge LiteRT-LM', 'On-device offline LLM runtime for Android'],
    ['Qwen 3 · 0.6B Fast & Qwen 3 · 0.6B', 'Lightweight offline text models (LiteRT-LM)'],
    ['Qwen 2.5 · 1.5B', 'Balanced offline text model (LiteRT-LM)'],
    ['Gemma 4 · E2B', 'Offline multimodal model (text + vision, LiteRT-LM)'],
    ['Optional Cloud Providers', 'OpenRouter, NVIDIA, Google Gemini, Anthropic Claude, OpenAI, and custom OpenAI-compatible APIs (user keys only)'],
    ['Custom Neural TTS Client', 'Optional local Kokoro / Piper / Chatterbox HTTP speech server'],
  ]],
  ['Security & Storage', [
    ['SQLite (WAL mode)', 'On-device structured memory and activity journal with secret blocking'],
    ['Android Keystore / Encrypted Prefs', 'Local secret protection (no API keys committed to code)'],
    ['Safety Floor & Taint Guard', 'Single-use human confirmation tokens, password/OTP blocking, and prompt-injection filtering'],
  ]],
];

const FEATURE_VOICE_GUIDE: [name: string, what: string, say: string][] = [
  ['Floating Aura orb', 'Shows or hides the floating orb over other apps.', 'Turn on floating orb / Turn off floating orb'],
  ['Show Numbers & Tap by number', 'Places numbered badges on buttons so you can tap safely by number.', 'Show numbers / Tap number three / Hide numbers'],
  ['Tap by name', 'Matches visible controls in English, Hindi, or Gujarati.', 'Tap Settings / Click Search'],
  ['Auto-Skip Ads', 'Opt-in helper that taps only Skip / Skip Ad in video apps.', 'Turn on auto skip ads / Turn off auto skip ads / Skip ad now'],
  ['Auto-Scroll', 'Scrolls continuously in any direction; touching the screen pauses it.', 'Auto scroll down / Auto scroll up / Stop scrolling'],
  ['Reels / Shorts Pilot', 'Advances short videos automatically and stops on touch or exit.', 'Start reels pilot / Stop reels pilot'],
  ['Pointer cursor', 'Shows a floating pointer and taps directly where it points.', 'Show cursor / Tap here / Hide cursor'],
  ['Macros & routines', 'Runs safe multi-step setups for focus, movies, night, or cleanup.', 'Focus mode / Cinema mode / Night mode / Clean desk'],
  ['Flashlight, volume & brightness', 'Adjusts hardware directly without opening Settings.', 'Flashlight on / Volume 50 percent / Brightness 70 percent'],
  ['Window controls', 'Opens split screen, full screen, recents, quick settings, or locks screen.', 'Split screen / Full screen / Quick settings / Lock screen'],
  ['Device status', 'Reads battery, charging, Wi-Fi/data, volume, and free storage.', 'Device status'],
  ['Memory DB (SQLite WAL)', 'Saves non-secret facts locally; blocks passwords, OTPs, and API keys.', 'Remember parking is level 3 / Show memory'],
  ['Briefing & headlines', 'Gives current date/time context and top India headlines.', 'Top headlines / Morning briefing'],
  ['File & photo pickers', 'Opens Android system pickers with no broad storage permission.', 'Open file picker / Pick a photo'],
  ['Read screen text', 'Reads visible text from the screen via Accessibility (ML Kit OCR not bundled).', 'Read screen'],
  ['Voice hardware check', 'Checks 16 kHz echo cancellation, noise suppression, and auto gain.', 'Voice hardware check'],
  ['Custom neural TTS server', 'Checks your optional Kokoro / Piper / Chatterbox speech server.', 'Check neural TTS server'],
  ['Mistake rules', 'Remembers a wrong tap so Pilot avoids repeating it.', 'Wrong button / Galat button'],
];

const CSS = `
.jv-phone .jv-drawer.ps{position:fixed;inset:0;z-index:10;display:block;color-scheme:dark;padding-top:0;animation:ps-in .22s cubic-bezier(.2,.8,.2,1)}
.ps-head{position:sticky;top:0;z-index:2;display:flex;align-items:center;gap:8px;max-width:640px;margin:0 auto;padding:max(env(safe-area-inset-top),36px) 0 14px;background:rgba(5, 13, 28, 0.96)}
.ps-head .ph-ico{flex:none;margin-left:-10px}
.jv-phone .ps-head h2{flex:1;min-width:0;line-height:1.15;outline:none;overflow-wrap:anywhere}
.ps-page{display:flex;flex-direction:column;gap:22px;max-width:640px;margin:0 auto;padding-top:6px;animation:ps-in .22s cubic-bezier(.2,.8,.2,1)}
@keyframes ps-in{from{opacity:0;transform:translateX(24px)}}
.ps-card{overflow:hidden;border:1px solid var(--edge);border-radius:24px;background:rgba(10, 26, 52, 0.62)}
.ps-card>*+*{border-top:1px solid var(--edge)}
.jv-phone .jv-drawer .ps-row{display:flex;flex-direction:row;align-items:center;gap:18px;width:100%;min-height:72px;padding:12px 18px;border-width:0;background:none;color:var(--text);text-align:left;font:400 16px/1.35 "Geist Variable",sans-serif}
.ps-card>.ps-row+.ps-row{border-top:1px solid var(--edge)!important}
.ps-row:active{background:rgba(255,255,255,.07)}
.ps-row:focus-visible{outline-offset:-3px}
.ps-row>svg{flex:none;color:var(--muted)}.ps-row>svg:first-child{color:color-mix(in srgb,var(--acc) 62%,#fff)}
.ps-row span{flex:1;min-width:0}.ps b,.ps-new b{font-weight:500}.ps-row b{display:block;font-size:17px}
.ps small{display:block;margin-top:2px;font-size:14px;line-height:1.4;color:var(--muted);overflow-wrap:anywhere}
.ps small.on{color:var(--text)}.ps small.on::before{content:"";display:inline-block;width:8px;height:8px;margin-right:8px;border-radius:50%;background:var(--acc)}
.ps legend output{float:none;margin-left:10px;font-size:15px;font-weight:400;color:var(--muted)}
.ps-pick{display:flex;flex-direction:column;gap:8px;font-size:15px;color:var(--muted)}
.ps-pick .ph-tabs button,.ps .pl-mode button{min-width:0;padding-inline:8px;overflow-wrap:anywhere}
.ps input[type=radio]{flex:none;width:24px;height:24px;margin:0;accent-color:var(--acc)}
.ps-text{padding:16px 18px;font-size:16px;line-height:1.45}.ps-text b{font-size:17px}
.ps-text p{margin:4px 0 0;color:var(--muted);text-wrap:pretty}.ps-text q{display:block;margin-top:8px;color:var(--text)}
.ps h3{display:flex;flex-wrap:wrap;align-items:baseline;gap:2px 12px;margin:0 0 10px;font:500 18px/1.3 "Geist Variable",sans-serif;color:var(--text)}
.ps h3 small{margin:0}
.ps form,.ps-ask{display:flex;flex-direction:column;gap:14px}.ps-ask p{margin:0;font-size:16px;line-height:1.45;color:var(--text)}
.ps .jv-hint{margin:0}.ps .jv-reset{flex:none}
.jv-phone .jv-drawer .pu.ps-pu{position:static;padding:0;overflow:visible;background:none}
.jv-phone .ps-new{height:auto;max-height:86dvh;padding:28px 0 max(env(safe-area-inset-bottom),20px)}
.ps-new h2{margin:0;padding:0 24px 8px;font:400 26px/1.2 "Geist Variable",sans-serif;letter-spacing:-.02em}
.ps-scroll{flex:1;min-height:0;overflow-y:auto;padding:0 6px;margin-bottom:14px}.ps-scroll>*+*{border-top:1px solid var(--edge)}
.ps-new .ph-start{flex:none}
/* narrow phones, big text: the colours wrap */
.jv-phone .ps .jv-swatches{flex-wrap:wrap;justify-content:flex-start;gap:12px}
@media (prefers-reduced-motion:reduce){.jv-phone .jv-drawer.ps,.ps-page{animation:none}}
`;
