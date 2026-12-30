import { useCallback, useEffect, useRef, useState } from 'react';
import { Check, Info, Play, Square, Volume2 } from 'lucide-react';
import { authHeaders } from '../lib/api';

interface VoiceItem {
  id: string;
  label: string;
  locale: string;
  desc: string;
}

interface VoiceCatalog {
  male: VoiceItem[];
  female: VoiceItem[];
}

interface LangVoicePair {
  name: string;
  male: string;
  female: string;
}

export function VoicePicker() {
  const [catalog, setCatalog] = useState<VoiceCatalog>({ male: [], female: [] });
  const [langVoices, setLangVoices] = useState<Record<string, LangVoicePair>>({});
  const [selectedId, setSelectedId] = useState('en-IN-PrabhatNeural');
  const [gender, setGender] = useState<'male' | 'female'>('male');
  const [fx, setFx] = useState(0);
  const [privacyNote, setPrivacyNote] = useState('');
  const [previewing, setPreviewing] = useState<string | null>(null);
  const [error, setError] = useState('');
  const audioRef = useRef<HTMLAudioElement | null>(null);

  const load = useCallback(async () => {
    try {
      const r = await fetch('/v1/ultron/voices', { headers: authHeaders() });
      if (!r.ok) throw new Error(`HTTP ${r.status}`);
      const d = await r.json();
      setCatalog(d.catalog || { male: [], female: [] });
      setLangVoices(d.language_voices || {});
      if (d.selected?.voice_id) setSelectedId(d.selected.voice_id);
      if (d.selected?.gender === 'male' || d.selected?.gender === 'female') setGender(d.selected.gender);
      if (typeof d.selected?.fx === 'number') setFx(d.selected.fx);
      setPrivacyNote(d.privacy_note || '');
      setError('');
    } catch (e: any) {
      setError(e?.message || 'Could not load voices');
    }
  }, []);

  useEffect(() => {
    void load();
    return () => {
      audioRef.current?.pause();
      audioRef.current = null;
    };
  }, [load]);

  const save = async (nextId: string, nextGender: 'male' | 'female', nextFx = fx) => {
    setSelectedId(nextId);
    setGender(nextGender);
    setFx(nextFx);
    setError('');
    try {
      const r = await fetch('/v1/ultron/voices', {
        method: 'POST',
        headers: authHeaders({ 'Content-Type': 'application/json' }),
        body: JSON.stringify({ voice_id: nextId, gender: nextGender, fx: nextFx }),
      });
      if (!r.ok) throw new Error(`HTTP ${r.status}`);
    } catch (e: any) {
      setError(e?.message || 'Failed to save voice choice');
    }
  };

  const stopPreview = () => {
    if (audioRef.current) {
      audioRef.current.pause();
      audioRef.current.src = '';
      audioRef.current = null;
    }
    setPreviewing(null);
  };

  const preview = async (voiceId: string, voiceGender: 'male' | 'female', label: string, sampleText?: string) => {
    if (previewing === voiceId) {
      stopPreview();
      return;
    }
    stopPreview();
    setPreviewing(voiceId);
    setError('');
    try {
      const text = sampleText || `Hi, I am Aura using ${label}'s voice. How can I help you today?`;
      const r = await fetch('/v1/ultron/speak', {
        method: 'POST',
        headers: authHeaders({ 'Content-Type': 'application/json' }),
        body: JSON.stringify({ text, voice: voiceId, gender: voiceGender, fx }),
      });
      if (!r.ok) throw new Error(`Preview failed (HTTP ${r.status})`);
      const blob = await r.blob();
      const url = URL.createObjectURL(blob);
      const el = new Audio(url);
      audioRef.current = el;
      el.onended = () => {
        URL.revokeObjectURL(url);
        setPreviewing(null);
      };
      el.onerror = () => {
        URL.revokeObjectURL(url);
        setPreviewing(null);
        setError('Audio playback failed');
      };
      await el.play();
    } catch (e: any) {
      setPreviewing(null);
      setError(e?.message || 'Could not preview voice (check internet for Edge TTS)');
    }
  };

  const renderGroup = (title: string, g: 'male' | 'female', list: VoiceItem[]) => (
    <div className="space-y-1.5">
      <div className="text-[11px] font-semibold uppercase tracking-wider" style={{ color: 'var(--color-text-secondary)' }}>
        {title} ({list.length})
      </div>
      <div className="grid grid-cols-1 sm:grid-cols-2 gap-2">
        {list.map((v) => {
          const active = selectedId === v.id;
          const playing = previewing === v.id;
          return (
            <div
              key={v.id}
              onClick={() => void save(v.id, g)}
              className="flex items-center justify-between gap-2 px-3 py-2 rounded-xl cursor-pointer transition-colors"
              style={{
                background: active ? 'var(--color-accent-subtle)' : 'var(--color-input-bg)',
                border: active ? '1px solid var(--color-accent)' : '1px solid var(--color-border)',
              }}
            >
              <div className="min-w-0">
                <div className="flex items-center gap-1.5 text-sm font-medium" style={{ color: 'var(--color-text)' }}>
                  {active && <Check size={13} style={{ color: 'var(--color-accent)' }} />}
                  <span className="truncate">{v.label}</span>
                  <span className="text-[10px] px-1.5 py-0.5 rounded font-mono" style={{ background: 'var(--color-bg-tertiary)', color: 'var(--color-text-tertiary)' }}>
                    {v.locale}
                  </span>
                </div>
                <div className="text-[11px] truncate" style={{ color: 'var(--color-text-tertiary)' }}>{v.desc}</div>
              </div>
              <button
                type="button"
                onClick={(e) => {
                  e.stopPropagation();
                  void preview(v.id, g, v.label);
                }}
                className="shrink-0 inline-flex items-center gap-1 px-2.5 py-1 rounded-lg text-[11px] font-medium cursor-pointer"
                style={{
                  background: playing ? 'var(--color-accent)' : 'var(--color-bg-tertiary)',
                  color: playing ? 'var(--color-on-accent)' : 'var(--color-text)',
                  border: '1px solid var(--color-border)',
                }}
                title={playing ? 'Stop preview' : 'Preview voice'}
              >
                {playing ? <Square size={10} fill="currentColor" /> : <Play size={10} fill="currentColor" />}
                {playing ? 'Stop' : 'Preview'}
              </button>
            </div>
          );
        })}
      </div>
    </div>
  );

  return (
    <div className="space-y-4">
      {error && (
        <div
          className="px-3 py-2 rounded-lg text-xs"
          style={{ background: 'rgba(255, 107, 107, 0.12)', border: '1px solid rgba(255, 107, 107, 0.35)', color: 'var(--color-error)' }}
        >
          {error}
        </div>
      )}

      {renderGroup('Male voices', 'male', catalog.male)}
      {renderGroup('Female voices', 'female', catalog.female)}

      {/* Optional FX toggle */}
      <div
        className="flex items-center justify-between px-3 py-2 rounded-xl"
        style={{ background: 'var(--color-input-bg)', border: '1px solid var(--color-border)' }}
      >
        <div className="flex items-center gap-2">
          <Volume2 size={14} style={{ color: 'var(--color-accent)' }} />
          <div>
            <div className="text-xs font-medium" style={{ color: 'var(--color-text)' }}>Voice style</div>
            <div className="text-[11px]" style={{ color: 'var(--color-text-tertiary)' }}>
              Natural clear voice or subtle futuristic Aura resonance
            </div>
          </div>
        </div>
        <div className="flex gap-1.5">
          {[
            { label: 'Natural', val: 0 },
            { label: 'Aura FX', val: 0.7 },
          ].map((opt) => (
            <button
              key={opt.label}
              type="button"
              onClick={() => void save(selectedId, gender, opt.val)}
              className="px-2.5 py-1 rounded-lg text-[11px] font-medium cursor-pointer"
              style={{
                background: Math.abs(fx - opt.val) < 0.2 ? 'var(--color-accent)' : 'var(--color-bg-tertiary)',
                color: Math.abs(fx - opt.val) < 0.2 ? 'var(--color-on-accent)' : 'var(--color-text)',
                border: '1px solid var(--color-border)',
              }}
            >
              {opt.label}
            </button>
          ))}
        </div>
      </div>

      {/* Automatic language switching info & real voice counts */}
      {Object.keys(langVoices).length > 0 && (
        <div
          className="px-3.5 py-2.5 rounded-xl text-[11px] space-y-1.5"
          style={{ background: 'var(--color-surface)', border: '1px solid var(--color-border)', color: 'var(--color-text-secondary)' }}
        >
          <div className="font-medium flex items-center gap-1.5" style={{ color: 'var(--color-text)' }}>
            <Info size={13} style={{ color: 'var(--color-accent)' }} />
            Auto language switching keeps your chosen gender ({gender})
          </div>
          <div className="flex flex-wrap gap-2">
            {Object.entries(langVoices).map(([code, pair]) => {
              const activeVoice = pair[gender];
              const sample =
                code === 'hi' ? 'नमस्ते, मैं Aura हूँ। आज मैं आपकी क्या मदद करूँ?'
                : code === 'gu' ? 'નમસ્તે, હું Aura છું. આજે હું તમારી શું મદદ કરું?'
                : `Hello, I am Aura speaking ${pair.name}.`;
              return (
                <button
                  key={code}
                  type="button"
                  onClick={() => void preview(activeVoice, gender, pair.name, sample)}
                  className="inline-flex items-center gap-1 px-2 py-1 rounded-lg cursor-pointer"
                  style={{ background: 'var(--color-bg-tertiary)', color: 'var(--color-text-secondary)', border: '1px solid var(--color-border)' }}
                  title={`Preview ${pair.name} (${activeVoice}) — 1 male / 1 female available`}
                >
                  <Play size={9} fill="currentColor" />
                  {pair.name}: {gender === 'male' ? activeVoice.split('-')[2]?.replace('Neural', '') : activeVoice.split('-')[2]?.replace('Neural', '')}
                </button>
              );
            })}
          </div>
          <div style={{ color: 'var(--color-text-tertiary)' }}>
            Each regional language (Hindi, Gujarati, Marathi, Tamil, Telugu, Bengali) has 1 real male + 1 real female Edge TTS voice.
            {' '}{privacyNote}
          </div>
        </div>
      )}
    </div>
  );
}
