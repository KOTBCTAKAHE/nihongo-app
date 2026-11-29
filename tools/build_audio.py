#!/usr/bin/env python3
"""Офлайн-озвучка всего учебного контента.

Основной движок — VOICEVOX CORE, голос 春日部つむぎ (VOICEVOX_DIR: 0.vvm, open_jtalk_dic, onnxruntime).

Основной движок — нейросеть Kokoro-82M (Apache 2.0), голос jf_alpha; G2P — misaki[ja].
Запасной — Open JTalk с голосом HTS «Mei» (CC BY 3.0).

  pip install kokoro-onnx "misaki[ja]" soundfile pyopenjtalk-plus   # + ffmpeg в PATH
  # модель: github.com/thewh1teagle/kokoro-onnx/releases/tag/model-files-v1.0
  KOKORO_DIR=/путь/к/модели python3 tools/build_audio.py [--force]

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
    # Фразы из интерфейса (проверка звука, знакомство с приложением)
    texts |= {"こんにちは", "にほんご"}
    return {t for t in texts if t and t.strip()}


def synth_text(text: str) -> str:
    r = reading(text).strip().replace("\n", "。")
    plain = r.replace("ー", "")
    # Одиночный знак кана: катаканой, чтобы «は» читалось «ха», а не как частица «ва».
    if len(plain) <= 2 and all("぀" <= c <= "ヿ" for c in r):
        r = to_kata(r)
    return r


_VV = None
VV_STYLE = int(os.environ.get("VOICEVOX_STYLE", "8"))  # 8 = 春日部つむぎ (ノーマル)


def voicevox():
    """VOICEVOX CORE (если задан VOICEVOX_DIR с 0.vvm, словарём и onnxruntime)."""
    global _VV
    if _VV is None:
        d = os.environ.get("VOICEVOX_DIR", "")
        if d and os.path.exists(os.path.join(d, "0.vvm")):
            import glob
            from voicevox_core.blocking import Onnxruntime, OpenJtalk, Synthesizer, VoiceModelFile
            so = glob.glob(os.path.join(d, "voicevox_onnxruntime-linux-x64-*", "lib", "libvoicevox_onnxruntime.so*"))[0]
            syn = Synthesizer(Onnxruntime.load_once(filename=so), OpenJtalk(os.path.join(d, "open_jtalk_dic_utf_8-1.11")))
            with VoiceModelFile.open(os.path.join(d, "0.vvm")) as m:
                syn.load_voice_model(m)
            _VV = syn
        else:
            _VV = False
    return _VV


def synth_voicevox(s: str, plain_len: int, syllable: bool):
    syn = voicevox()
    if not syn:
        return None
    import io
    q = syn.create_audio_query(s, VV_STYLE)
    q.speed_scale = 0.9
    q.pre_phoneme_length = 0.15
    q.post_phoneme_length = 0.3
    if syllable:
        # Отдельный слог произносим протяжнее — так его легче расслышать.
        for ap in q.accent_phrases:
            for m in ap.moras:
                m.vowel_length *= 1.6
    wav = syn.synthesis(q, VV_STYLE)
    with wave.open(io.BytesIO(wav)) as f:
        sr = f.getframerate()
        x = np.frombuffer(f.readframes(f.getnframes()), dtype=np.int16).astype(np.float64)
    return x, sr


_KOKORO = None


def kokoro():
    global _KOKORO
    if _KOKORO is None:
        d = os.environ.get("KOKORO_DIR", "")
        model, voices = os.path.join(d, "kokoro-v1.0.onnx"), os.path.join(d, "voices-v1.0.bin")
        if d and os.path.exists(model):
            from kokoro_onnx import Kokoro
            from misaki import ja
            _KOKORO = (Kokoro(model, voices), ja.JAG2P())
        else:
            _KOKORO = False
    return _KOKORO


VOICE = os.environ.get("KOKORO_VOICE", "jf_alpha")


def synth_kokoro(s: str, plain_len: int):
    engine = kokoro()
    if not engine:
        return None
    k, g2p = engine
    r = g2p(s)
    ph = r[0] if isinstance(r, tuple) else r
    if not ph or not ph.strip():
        return None
    speed = 0.75 if plain_len <= 3 else 0.85
    audio, sr = k.create(ph, voice=VOICE, speed=speed, lang="ja", is_phonemes=True)
    return np.asarray(audio, dtype=np.float64) * 32767.0, sr


def render(text: str, force: bool = False):
    key = key_of(text)
    dst = os.path.join(OUT, key + ".ogg")
    if os.path.exists(dst) and not force:
        return key, "cached"
    s = synth_text(text)
    if not s or set(s) <= set("ッっーン。、"):
        return key, "skip"
    plain_len = len(re.sub(r"[。、！？\s]", "", s))
    # Одиночные слоги каны нейросеть произносит нечётко («に» звучит как «уни»),
    # поэтому их озвучивает Open JTalk — он точнее на изолированных слогах.
    syllable = plain_len <= 2 and all("\u3040" <= c <= "\u30ff" for c in s)
    res = None
    try:
        res = synth_voicevox(s, plain_len, syllable)
    except Exception as e:  # noqa: BLE001
        print("voicevox error:", s, e)
    if res is None:
        try:
            res = None if syllable else synth_kokoro(s, plain_len)
        except Exception:  # noqa: BLE001
            res = None
    engine = "voicevox" if voicevox() else "kokoro"
    if res is None:
        # Open JTalk: медленнее, чем по умолчанию; короткие — ещё медленнее.
        speed = 0.65 if plain_len <= 3 else 0.75 if plain_len <= 12 else 0.8
        try:
            res = pyopenjtalk.tts(s, speed=speed)
            engine = "openjtalk"
        except Exception as e:  # noqa: BLE001
            return key, f"error {e}"
    x, sr = res
    if engine == "voicevox":
        # паузы уже заданы в audio query
        x = np.clip(x, -32768, 32767).astype(np.int16)
        return write_ogg(x, sr, dst, key, engine)
    if len(x) < sr * 0.05:
        return key, "skip"
    # Паузы: 0.15 с в начале (чтобы плеер не «съедал» начало) и 0.3 с в конце.
    x = np.concatenate([np.zeros(int(sr * 0.15)), x, np.zeros(int(sr * 0.3))])
    x = np.clip(x, -32768, 32767).astype(np.int16)
    return write_ogg(x, sr, dst, key, engine)


def write_ogg(x, sr, dst, key, engine):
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
    return key, engine


def main():
    os.makedirs(OUT, exist_ok=True)
    force = "--force" in sys.argv
    texts = sorted(collect())
    unique = {}
    for t in texts:
        unique.setdefault(key_of(t), t)
    print("текстов:", len(texts), "уникальных:", len(unique), "kokoro:", bool(kokoro()))
    stats = {}
    only_short = "--short" in sys.argv
    shard = next((a.split("=", 1)[1] for a in sys.argv if a.startswith("--shard=")), None)
    if shard:
        si, sn = map(int, shard.split("/"))
        unique = {k: v for k, v in unique.items() if int(k, 16) % sn == si}
        print("шард", shard, "текстов:", len(unique))
    for i, t in enumerate(unique.values()):
        if only_short:
            r = synth_text(t)
            if not (len(r) <= 2 and all("\u3040" <= c <= "\u30ff" for c in r)):
                continue
        _, status = render(t, force)
        st = status.split()[0]
        stats[st] = stats.get(st, 0) + 1
        if i % 100 == 0:
            print(i, stats, flush=True)
    print(stats)
    if shard:
        return
    keys = {key_of(t) for t in texts}
    for f in os.listdir(OUT):
        if f.endswith(".ogg") and f[:-4] not in keys:
            os.remove(os.path.join(OUT, f))


if __name__ == "__main__":
    main()
