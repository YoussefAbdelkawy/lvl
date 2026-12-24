#!/usr/bin/env python3
"""
Makes every sound and music loop in the game from code, so all audio is our own and ships under the app's licence
(no packs, no credits needed). Run from the repo root:

    python3 tools/audio/make_audio.py

Needs numpy and ffmpeg (with libvorbis). Writes OGG files to game/src/main/assets/audio/. The same script always
makes the same files (fixed random seed), so the output is reproducible.
"""
import os
import subprocess
import tempfile
import wave

import numpy as np

RATE = 44100
OUT = os.path.join("game", "src", "main", "assets", "audio")
rng = np.random.default_rng(2026)


# ---------- building blocks ----------

def t(seconds):
    return np.arange(int(seconds * RATE)) / RATE


def tone(freq, seconds, shape="sine"):
    """freq may be a number or an array (a sweep). Phase is integrated so sweeps stay smooth."""
    n = int(seconds * RATE)
    f = np.broadcast_to(np.asarray(freq, dtype=float), (n,))
    phase = 2 * np.pi * np.cumsum(f) / RATE
    if shape == "sine":
        return np.sin(phase)
    if shape == "square":
        return np.sign(np.sin(phase)) * 0.6
    if shape == "saw":
        return 2 * ((phase / (2 * np.pi)) % 1.0) - 1
    if shape == "tri":
        return 2 * np.abs(2 * ((phase / (2 * np.pi)) % 1.0) - 1) - 1
    raise ValueError(shape)


def noise(seconds):
    return rng.uniform(-1, 1, int(seconds * RATE))


def env(n, attack=0.005, decay=0.1, sustain=0.0, release=0.05, hold=0.0):
    """ADSR envelope of n samples (times in seconds)."""
    a, d, h, r = (int(x * RATE) for x in (attack, decay, hold, release))
    e = np.zeros(n)
    i = 0
    seg = np.linspace(0, 1, max(a, 1), endpoint=False)[: n - i]; e[i:i + len(seg)] = seg; i += len(seg)
    seg = np.linspace(1, sustain, max(d, 1), endpoint=False)[: n - i]; e[i:i + len(seg)] = seg; i += len(seg)
    seg = np.full(max(min(h, n - i), 0), sustain); e[i:i + len(seg)] = seg; i += len(seg)
    rest = n - i
    if rest > 0:
        e[i:] = np.linspace(sustain, 0, rest) if r > 0 else 0
    return e


def decay(n, seconds):
    return np.exp(-np.arange(n) / (seconds * RATE))


def lowpass(x, cutoff):
    """One-pole low-pass. cutoff may be a number or an array (a filter sweep)."""
    c = np.broadcast_to(np.asarray(cutoff, dtype=float), x.shape)
    a = 1 - np.exp(-2 * np.pi * c / RATE)
    y = np.empty_like(x)
    acc = 0.0
    for i in range(len(x)):
        acc += a[i] * (x[i] - acc)
        y[i] = acc
    return y


def highpass(x, cutoff):
    return x - lowpass(x, cutoff)


def mix(*parts):
    n = max(len(p) for p in parts)
    out = np.zeros(n)
    for p in parts:
        out[: len(p)] += p
    return out


def pad(x, seconds):
    return np.concatenate([np.zeros(int(seconds * RATE)), x])


def norm(x, peak=0.89):
    m = np.max(np.abs(x)) or 1.0
    return x / m * peak


def save(name, x, quality=4):
    os.makedirs(OUT, exist_ok=True)
    x = np.clip(x, -1, 1)
    pcm = (x * 32767).astype(np.int16)
    with tempfile.NamedTemporaryFile(suffix=".wav", delete=False) as f:
        path = f.name
    with wave.open(path, "wb") as w:
        w.setnchannels(1)
        w.setsampwidth(2)
        w.setframerate(RATE)
        w.writeframes(pcm.tobytes())
    out = os.path.join(OUT, name + ".ogg")
    subprocess.run(["ffmpeg", "-y", "-loglevel", "error", "-i", path, "-c:a", "libvorbis", "-q:a", str(quality), out], check=True)
    os.remove(path)
    print(f"{out}: {len(x) / RATE:.2f} s")


def note(name):
    """'A3' -> Hz."""
    names = {"C": -9, "C#": -8, "D": -7, "D#": -6, "E": -5, "F": -4, "F#": -3, "G": -2, "G#": -1, "A": 0, "A#": 1, "B": 2}
    pitch, octave = name[:-1], int(name[-1])
    return 440.0 * 2 ** ((names[pitch] + (octave - 4) * 12) / 12)


# ---------- sound effects ----------

def sfx():
    # Your auto attack landing: a short filtered noise tick over a low thump.
    n = int(0.09 * RATE)
    hit = mix(lowpass(noise(0.09), 3500) * decay(n, 0.02), tone(np.linspace(180, 70, n), 0.09) * decay(n, 0.03) * 0.8)
    save("hit", norm(hit, 0.7))

    # A crit: the hit plus a bright ping.
    n = int(0.25 * RATE)
    ping = (tone(1760, 0.25) + 0.5 * tone(2640, 0.25)) * decay(n, 0.06)
    save("crit", norm(mix(hit, ping * 0.6), 0.85))

    # Dodge: a whoosh, noise swept through a rising filter.
    n = int(0.22 * RATE)
    whoosh = lowpass(noise(0.22), np.linspace(400, 4000, n)) * env(n, 0.03, 0.19)
    save("dodge", norm(whoosh, 0.6))

    # Perfect dodge: a quick glassy arpeggio.
    parts = [pad(tone(note(nm), 0.35, "tri") * decay(int(0.35 * RATE), 0.12), i * 0.05) for i, nm in enumerate(["E5", "B5", "E6"])]
    save("perfect", norm(mix(*parts), 0.7))

    # Skill: a rising zap for any skill.
    n = int(0.3 * RATE)
    zap = tone(np.geomspace(300, 1400, n), 0.3, "saw") * env(n, 0.01, 0.29)
    save("skill", norm(lowpass(zap, 3000), 0.6))

    # Heavy skill (Ground Slam, Cleave): a deep boom.
    n = int(0.6 * RATE)
    boom = mix(tone(np.geomspace(120, 35, n), 0.6) * decay(n, 0.18), lowpass(noise(0.6), 900) * decay(n, 0.08) * 0.8)
    save("boom", norm(boom, 0.9))

    # An enemy wind-up: a soft rising warning tone.
    n = int(0.35 * RATE)
    warn = tone(np.linspace(330, 520, n), 0.35, "square") * env(n, 0.02, 0.05, 0.6, 0.1, 0.18)
    save("warn", norm(lowpass(warn, 1800), 0.35))

    # Something big landing (slam, blast): thud and crunch.
    n = int(0.4 * RATE)
    impact = mix(tone(np.geomspace(90, 40, n), 0.4) * decay(n, 0.12), lowpass(noise(0.4), 1500) * decay(n, 0.05))
    save("impact", norm(impact, 0.85))

    # You take damage: a low, dull hit.
    n = int(0.25 * RATE)
    hurt = mix(tone(np.linspace(140, 60, n), 0.25, "square") * decay(n, 0.07), lowpass(noise(0.25), 600) * decay(n, 0.05))
    save("hurt", norm(lowpass(hurt, 1200), 0.8))

    # An enemy dies: a descending pop with a crackle.
    n = int(0.3 * RATE)
    die = mix(tone(np.geomspace(900, 120, n), 0.3, "tri") * decay(n, 0.08), highpass(noise(0.3), 2000) * decay(n, 0.04) * 0.4)
    save("die", norm(die, 0.6))

    # Doors lock: a heavy metallic clunk.
    n = int(0.5 * RATE)
    clang = sum(tone(f, 0.5) * decay(n, 0.12) / (k + 1) for k, f in enumerate([220, 347, 563, 822]))
    lock = mix(lowpass(noise(0.5), 400) * decay(n, 0.04) * 1.2, clang * 0.5)
    save("lock", norm(lock, 0.8))

    # Room cleared: two rising chime notes.
    chime = lambda nm, s: tone(note(nm), s, "sine") * decay(int(s * RATE), s / 3) + 0.3 * tone(note(nm) * 2, s) * decay(int(s * RATE), s / 5)
    save("clear", norm(mix(chime("A5", 0.5), pad(chime("E6", 0.6), 0.12)), 0.6))

    # Portal opens: a rising shimmer.
    n = int(1.2 * RATE)
    shimmer = sum(tone(np.geomspace(200 * k, 800 * k, n), 1.2) / k for k in (1, 1.5, 2, 3)) * env(n, 0.3, 0.9)
    save("portal", norm(shimmer, 0.6))

    # Tower buff picked.
    save("boon", norm(mix(chime("C6", 0.4), pad(chime("G6", 0.5), 0.07), pad(chime("C7", 0.6), 0.14)), 0.6))

    # Gate cleared: a short fanfare.
    fan = [pad(tone(note(nm), d, "saw") * env(int(d * RATE), 0.01, 0.1, 0.5, 0.15, d - 0.3), at)
           for nm, at, d in [("A4", 0, 0.18), ("C#5", 0.15, 0.18), ("E5", 0.3, 0.18), ("A5", 0.45, 0.9)]]
    save("victory", norm(lowpass(mix(*fan), 2500), 0.75))

    # You fall: a slow falling tone.
    n = int(1.4 * RATE)
    fall = tone(np.geomspace(330, 70, n), 1.4, "saw") * env(n, 0.02, 1.38)
    save("defeat", norm(lowpass(fall, 900), 0.7))


# ---------- music ----------

def chord_pad(freqs, seconds):
    n = int(seconds * RATE)
    x = sum(tone(f * d, seconds, "saw") for f in freqs for d in (0.997, 1.003))
    # Two passes of the one-pole filter (12 dB/octave) keep the saw's top end soft.
    return lowpass(lowpass(x, 900), 1200) * env(n, 0.4, 0.2, 0.8, 0.8, seconds - 1.4)


def loop(bpm, chords, bars_per_chord, bass_pattern, hats, name, lead=None):
    beat = 60 / bpm
    bar = beat * 4
    total = bar * bars_per_chord * len(chords)
    n = int(total * RATE)
    out = np.zeros(n + 2 * RATE)
    for ci, chord in enumerate(chords):
        start = ci * bars_per_chord * bar
        freqs = [note(c) for c in chord]
        # Each pad rings 0.6 s into the next chord so the changes overlap instead of dipping.
        p = chord_pad(freqs, bars_per_chord * bar + 0.6) * 0.18
        s = int(start * RATE)
        out[s:s + len(p)] += p
        # Bass: the chord root on the pattern's eighth notes.
        root = freqs[0] / 2
        for b in range(bars_per_chord):
            for step, on in enumerate(bass_pattern):
                if not on:
                    continue
                at = start + b * bar + step * beat / 2
                d = beat / 2 * 0.9
                m = int(d * RATE)
                x = lowpass(tone(root, d, "square"), 500) * env(m, 0.005, 0.1, 0.6, 0.05, d - 0.2) * 0.35
                k = int(at * RATE)
                out[k:k + m] += x
        # Hats on off-beats; a kick on each beat when hats are on.
        if hats:
            for b in range(bars_per_chord * 4):
                k = int((start + b * beat + beat / 2) * RATE)
                m = int(0.05 * RATE)
                out[k:k + m] += highpass(noise(0.05), 6000) * decay(m, 0.012) * 0.12
                k = int((start + b * beat) * RATE)
                m = int(0.25 * RATE)
                out[k:k + m] += tone(np.geomspace(110, 40, m), 0.25) * decay(m, 0.06) * 0.5
    if lead:
        for nm, at, d in lead:
            m = int(d * beat * RATE)
            x = lowpass(tone(note(nm), d * beat, "tri"), 2500) * env(m, 0.02, 0.1, 0.6, 0.2, d * beat - 0.35) * 0.18
            k = int(at * beat * RATE)
            out[k:k + m] += x
    # Fold the tail back onto the start so the loop is seamless.
    out[:RATE] += out[n:n + RATE]
    save(name, norm(out[:n], 0.8), quality=3)


def music():
    # Gate: dark and steady, A minor, 96 bpm.
    loop(96, [["A3", "C4", "E4"], ["F3", "A3", "C4"], ["C3", "E3", "G3"], ["G3", "B3", "D4"]], 2,
         [1, 0, 0, 1, 0, 0, 1, 0], hats=False, name="music_gate",
         lead=[("E5", 0, 3), ("D5", 3, 1), ("C5", 4, 4), ("A4", 8, 3), ("G4", 11, 1), ("A4", 12, 4),
               ("C5", 16, 3), ("B4", 19, 1), ("G4", 20, 4), ("B4", 24, 3), ("D5", 27, 1), ("E5", 28, 4)])
    # Boss: driving, D minor, 132 bpm.
    loop(132, [["D3", "F3", "A3"], ["A#2", "D3", "F3"], ["C3", "E3", "G3"], ["A2", "C#3", "E3"]], 2,
         [1, 1, 0, 1, 1, 0, 1, 1], hats=True, name="music_boss",
         lead=[("A4", 0, 2), ("F4", 2, 2), ("D5", 4, 4), ("A#4", 8, 2), ("F4", 10, 2), ("D4", 12, 4),
               ("C5", 16, 2), ("G4", 18, 2), ("E5", 20, 4), ("C#5", 24, 2), ("E5", 26, 2), ("A5", 28, 4)])


if __name__ == "__main__":
    sfx()
    music()
