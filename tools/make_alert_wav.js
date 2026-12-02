// Synthesises Veyl's five warning tones (mono 16-bit 44.1 kHz, ~1.5 s each, -3 dBFS peak).
// Usage: node tools/make_alert_wav.js <res/raw directory>
const fs = require('fs');
const path = require('path');

const RATE = 44100;
const PEAK = Math.pow(10, -3 / 20);

// A voice: frequency (Hz, or [from,to] for a sweep), seconds, decay style.
function voice(freq, secs, { attack = 0.008, release = 0.04, decay = 0, h2 = 0.2, h3 = 0 } = {}) {
  const n = Math.round(secs * RATE);
  const out = new Float32Array(n);
  if (freq === 0) return out;
  const [f0, f1] = Array.isArray(freq) ? freq : [freq, freq];
  let phase = 0;
  for (let i = 0; i < n; i++) {
    const t = i / RATE;
    const f = f0 + (f1 - f0) * (t / secs);
    phase += 2 * Math.PI * f / RATE;
    let env = Math.min(1, t / attack, (secs - t) / release);
    if (decay) env *= Math.exp(-t * decay);
    const s = Math.sin(phase) * (1 - h2 - h3) + Math.sin(2 * phase) * h2 + Math.sin(3 * phase) * h3;
    out[i] = s * Math.max(0, env);
  }
  return out;
}
const rest = (s) => voice(0, s);

const sounds = {
  // Two rising tone pairs — the original Veyl tone.
  pulse: [voice(880, .18), voice(1320, .26), rest(.12), voice(880, .18), voice(1320, .26), rest(.5)],
  // Three bell strikes falling, long shimmering decay.
  chime: [voice(1568, .42, { decay: 6, h2: .25, h3: .1, release: .1 }), voice(1319, .42, { decay: 6, h2: .25, h3: .1, release: .1 }),
          voice(1047, .66, { decay: 4, h2: .25, h3: .1, release: .2 })],
  // Sonar-style pings with a soft tail.
  radar: [voice(1200, .32, { decay: 9, h2: .05 }), rest(.18), voice(1200, .32, { decay: 9, h2: .05 }), rest(.18),
          voice(1200, .5, { decay: 7, h2: .05 })],
  // Fast up-down sweeps, urgent.
  siren: [voice([700, 1500], .25, { h2: .15 }), voice([1500, 700], .25, { h2: .15 }), voice([700, 1500], .25, { h2: .15 }),
          voice([1500, 700], .25, { h2: .15 }), voice([700, 1500], .25, { h2: .15 }), voice([1500, 700], .25, { h2: .15 })],
  // Three short high beeps, then one long.
  beacon: [voice(2093, .09), rest(.09), voice(2093, .09), rest(.09), voice(2093, .09), rest(.25), voice(1760, .45, { release: .15 }), rest(.35)],
};

function wav(parts) {
  const total = parts.reduce((a, p) => a + p.length, 0);
  let max = 0; for (const p of parts) for (const v of p) max = Math.max(max, Math.abs(v));
  const gain = PEAK / (max || 1);
  const pcm = Buffer.alloc(total * 2); let off = 0;
  for (const p of parts) for (const v of p) { pcm.writeInt16LE(Math.round(v * gain * 32767), off); off += 2; }
  const h = Buffer.alloc(44);
  h.write('RIFF', 0); h.writeUInt32LE(36 + pcm.length, 4); h.write('WAVE', 8); h.write('fmt ', 12);
  h.writeUInt32LE(16, 16); h.writeUInt16LE(1, 20); h.writeUInt16LE(1, 22); h.writeUInt32LE(RATE, 24);
  h.writeUInt32LE(RATE * 2, 28); h.writeUInt16LE(2, 32); h.writeUInt16LE(16, 34); h.write('data', 36); h.writeUInt32LE(pcm.length, 40);
  return { buf: Buffer.concat([h, pcm]), secs: total / RATE };
}

const dir = process.argv[2];
for (const [name, parts] of Object.entries(sounds)) {
  const { buf, secs } = wav(parts);
  const file = path.join(dir, `veyl_${name}.wav`);
  fs.writeFileSync(file, buf);
  console.log(`${file}: ${secs.toFixed(2)} s, ${buf.length} bytes`);
}
