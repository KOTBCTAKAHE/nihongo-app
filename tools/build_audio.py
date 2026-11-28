#!/usr/bin/env python3
"""Офлайн-озвучка всего учебного контента голосом HTS «Mei» (Open JTalk, CC BY 3.0).

  pip install pyopenjtalk-plus     # + ffmpeg в PATH
  python3 tools/build_audio.py

Для каждого произносимого текста создаётся app/src/main/assets/audio/<key>.ogg,
где key = первые 16 hex-символов SHA-1 от чтения каной (как в Kotlin: AudioKey.of()).
"""
import concurrent.futures as cf
import hashlib
import json
import os
import re
import subprocess
import sys
import tempfile
import wave

import numpy as np
import pyopenjtalk

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..")
CONTENT = os.path.join(ROOT, "app", "src", "main", "assets", "content")
OUT = os.path.join(ROOT, "app", "src", "main", "assets", "audio")
FURI = re.compile(r"\{([^{}|]+)\|([^{}]+)\}")


def reading(markup: str) -> str:
    return FURI.sub(lambda m: m.group(2), markup)


def key_of(text: str) -> str:
    return hashlib.sha1(reading(text).strip().encode("utf-8")).hexdigest()[:16]


def to_kata(s):
    return "".join(chr(ord(c) + 0x60) if "ぁ" <= c <= "ゖ" else c for c in s)


def speech_of(item):
    t = item["type"]
    ex = item.get("extra") or {}
    if t == "WORD":
        return item.get("reading") or item["japanese"]
    if t == "KANJI":
        words = ex.get("words") or []
        if words:
            return words[0]["reading"]
        for k in ("kun", "on"):
            if ex.get(k):
                return ex[k][0]
        return item["japanese"]
    if t == "GRAMMAR":
        s = ex.get("sentences") or []
        return reading("".join(s[0]["segments"])) if s else item["japanese"]
    return item["japanese"]


def collect():
    texts = set()
    for name in json.load(open(os.path.join(CONTENT, "index.json"), encoding="utf-8"))["stages"]:
        stage = json.load(open(os.path.join(CONTENT, name), encoding="utf-8"))
        for u in stage["units"]:
            for l in u["lessons"]:
                if l.get("reading"):
                    texts.add(l["reading"]["text"])
                for it in l.get("items", []):
                    texts.add(speech_of(it))
                    if it["type"] == "KANA":
                        texts.add(it["japanese"])
                    for s in (it.get("extra") or {}).get("sentences", []):
                        texts.add("".join(s["segments"]))
                    for w in (it.get("extra") or {}).get("words", []):
                        texts.add(w["reading"])
                    for e in it.get("examples", []):
                        texts.add(e.get("furigana") or e["ja"])
    return {t for t in texts if t and t.strip()}


def synth_text(text: str) -> str:
    r = reading(text).strip().replace("\n", "。")
    plain = r.replace("ー", "")
    # Одиночный знак кана: катаканой, чтобы «は» читалось «ха», а не как частица «ва».
    if len(plain) <= 2 and all("぀" <= c <= "ヿ" for c in r):
        r = to_kata(r)
    return r


def render(text: str):
    key = key_of(text)
    dst = os.path.join(OUT, key + ".ogg")
    if os.path.exists(dst):
        return key, "cached"
    s = synth_text(text)
    if not s or set(s) <= set("ッっーン。、"):
        return key, "skip"
    plain_len = len(re.sub(r"[。、！？\s]", "", s))
    # Медленнее, чем по умолчанию: для новичков. Короткие — ещё медленнее.
    speed = 0.65 if plain_len <= 3 else 0.75 if plain_len <= 12 else 0.8
    try:
        x, sr = pyopenjtalk.tts(s, speed=speed)
    except Exception as e:  # noqa: BLE001
        return key, f"error {e}"
    if len(x) < sr * 0.05:
        return key, "skip"
    # Паузы: 0.15 с в начале (чтобы плеер не «съедал» начало) и 0.3 с в конце.
    x = np.concatenate([np.zeros(int(sr * 0.15)), x, np.zeros(int(sr * 0.3))])
    x = np.clip(x, -32768, 32767).astype(np.int16)
    with tempfile.NamedTemporaryFile(suffix=".wav", delete=False) as tmp:
        with wave.open(tmp.name, "wb") as w:
            w.setnchannels(1)
            w.setsampwidth(2)
            w.setframerate(sr)
            w.writeframes(x.tobytes())
        subprocess.run(
            ["ffmpeg", "-loglevel", "error", "-y", "-i", tmp.name, "-ac", "1", "-ar", "22050", "-c:a", "libvorbis", "-q:a", "1", dst],
            check=True,
        )
        os.unlink(tmp.name)
    return key, "ok"


def main():
    os.makedirs(OUT, exist_ok=True)
    texts = sorted(collect())
    print("текстов:", len(texts))
    stats = {}
    with cf.ProcessPoolExecutor(max_workers=int(sys.argv[1]) if len(sys.argv) > 1 else 4) as pool:
        for key, status in pool.map(render, texts):
            st = status.split()[0]
            stats[st] = stats.get(st, 0) + 1
    print(stats)
    keys = {key_of(t) for t in texts}
    for f in os.listdir(OUT):
        if f.endswith(".ogg") and f[:-4] not in keys:
            os.remove(os.path.join(OUT, f))


if __name__ == "__main__":
    main()
