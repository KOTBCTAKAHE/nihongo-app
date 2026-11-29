#!/usr/bin/env python3
"""Синтез звуков интерфейса (собственные, без сторонних лицензий) → app/src/main/res/raw/*.ogg"""
import os, subprocess, tempfile, wave
import numpy as np

SR = 44100
OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "app", "src", "main", "res", "raw")


def tone(freq, dur, vol=0.5, kind="sine", attack=0.005, decay=None):
    t = np.arange(int(SR * dur)) / SR
    if kind == "sine":
        w = np.sin(2 * np.pi * freq * t)
    elif kind == "tri":
        w = 2 * np.abs(2 * (t * freq - np.floor(t * freq + 0.5))) - 1
    else:  # мягкий «колокольчик»: основной тон + обертоны
        w = np.sin(2 * np.pi * freq * t) + 0.4 * np.sin(2 * np.pi * freq * 2 * t) + 0.15 * np.sin(2 * np.pi * freq * 3 * t)
        w /= 1.55
    env = np.minimum(1, t / attack) * np.exp(-t / (decay or dur / 3))
    return w * env * vol


def seq(notes, gap=0.0):
    parts = []
    for n in notes:
        parts.append(tone(*n) if isinstance(n, tuple) else np.zeros(int(SR * n)))
        if gap:
            parts.append(np.zeros(int(SR * gap)))
    return np.concatenate(parts)


def mix(*tracks):
    n = max(len(t) for t in tracks)
    out = np.zeros(n)
    for t in tracks:
        out[: len(t)] += t
    return out


def save(name, x):
    x = x / max(1e-9, np.max(np.abs(x))) * 0.8
    pcm = (np.concatenate([x, np.zeros(int(SR * 0.05))]) * 32767).astype(np.int16)
    with tempfile.NamedTemporaryFile(suffix=".wav", delete=False) as tmp:
        with wave.open(tmp.name, "wb") as w:
            w.setnchannels(1); w.setsampwidth(2); w.setframerate(SR); w.writeframes(pcm.tobytes())
        subprocess.run(["ffmpeg", "-loglevel", "error", "-y", "-i", tmp.name, "-c:a", "libvorbis", "-q:a", "4",
                        os.path.join(OUT, f"sfx_{name}.ogg")], check=True)
        os.unlink(tmp.name)


os.makedirs(OUT, exist_ok=True)
C5, E5, G5, C6, E6, G6 = 523.25, 659.25, 783.99, 1046.5, 1318.5, 1568.0
save("correct", seq([(E5, 0.09, 0.6, "bell", 0.003, 0.08), (C6, 0.35, 0.7, "bell", 0.003, 0.15)]))
save("wrong", mix(tone(196, 0.32, 0.6, "tri", 0.01, 0.12), tone(185, 0.32, 0.4, "tri", 0.01, 0.12)))
save("complete", mix(seq([(C5, 0.12, .6, "bell"), (E5, 0.12, .6, "bell"), (G5, 0.12, .6, "bell"), (C6, 0.6, .8, "bell", 0.003, 0.3)]),
                     seq([0.36, (E6, 0.6, .35, "bell", 0.003, 0.3)])))
save("chest", seq([(G5, 0.07, .5, "bell", .002, .05), (C6, 0.07, .5, "bell", .002, .05), (E6, 0.07, .5, "bell", .002, .05),
                   (G6, 0.5, .6, "bell", .002, .25)]))
save("levelup", mix(seq([(C5, .1, .5, "tri"), (G5, .1, .5, "tri"), (C6, .1, .5, "tri"), (E6, .1, .5, "tri"), (G6, .6, .6, "bell", .003, .3)]),
                    seq([0.4, (C6, .6, .3, "bell", .003, .3)])))
save("tap", tone(1200, 0.05, 0.4, "sine", 0.001, 0.015))
save("tick", tone(900, 0.06, 0.35, "tri", 0.001, 0.02))
print(sorted(os.listdir(OUT)))
