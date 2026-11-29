#!/usr/bin/env python3
"""Собирает учебный контент N5/N4 и данные порядка черт.

  python3 tools/build_content.py [путь_к_папке_KanjiVG_svg]

Входные данные (tools/data):
  jlpt_n5.csv, jlpt_n4.csv   — списки слов JLPT (выражение, чтение; open-anki-jlpt-decks, на основе JMdict)
  n5_vocab.txt, n4_vocab.txt — русские переводы и темы (авторские)
  kanji_ru.txt               — кандзи по уровням и русские значения (авторские)
  kanji_readings.json        — онъёми/кунъёми/черты (KANJIDIC2 через kanji-data)
  n5_grammar.txt, n4_grammar.txt, reading.txt — грамматика и тексты (авторские)
Выход: app/src/main/assets/content/{n5,n4,strokes}.json и обновлённый index.json
"""
import csv
import json
import math
import os
import re
import sys

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..")
DATA = os.path.join(ROOT, "tools", "data")
OUT = os.path.join(ROOT, "app", "src", "main", "assets", "content")
CONTENT_VERSION = 3

TOPICS = {
    "ex": "выражения", "ppl": "люди и семья", "q": "указательные и вопросы", "num": "числа и счёт",
    "time": "время и календарь", "food": "еда и напитки", "v": "глаголы", "adj": "прилагательные",
    "place": "места и город", "house": "дом и вещи", "school": "учёба и работа", "trans": "направления и транспорт",
    "body": "тело и здоровье", "cloth": "одежда", "nat": "природа и цвета", "adv": "наречия и союзы",
    "soc": "общество", "feel": "чувства",
}
TOPIC_ORDER = ["ex", "ppl", "q", "num", "time", "food", "v", "adj", "place", "house", "school",
               "trans", "body", "cloth", "nat", "soc", "feel", "v", "adj", "adv"]

# ---------------- кана → ромадзи ----------------
_BASE = {}
for row, kana in {
    "": "あいうえお", "k": "かきくけこ", "s": "さしすせそ", "t": "たちつてと", "n": "なにぬねの", "h": "はひふへほ",
    "m": "まみむめも", "r": "らりるれろ", "g": "がぎぐげご", "z": "ざじずぜぞ", "d": "だぢづでど", "b": "ばびぶべぼ",
    "p": "ぱぴぷぺぽ",
}.items():
    for k, v in zip(kana, "aiueo"):
        _BASE[k] = row + v
_BASE.update({"し": "shi", "ち": "chi", "つ": "tsu", "ふ": "fu", "じ": "ji", "ぢ": "ji", "づ": "zu",
              "や": "ya", "ゆ": "yu", "よ": "yo", "わ": "wa", "を": "o", "ん": "n", "ゔ": "vu",
              "ぁ": "a", "ぃ": "i", "ぅ": "u", "ぇ": "e", "ぉ": "o"})
_YOON = {"ゃ": "a", "ゅ": "u", "ょ": "o"}


def kata_to_hira(s):
    return "".join(chr(ord(c) - 0x60) if "ァ" <= c <= "ヶ" else c for c in s)


def to_romaji(kana):
    s = kata_to_hira(kana)
    out = []
    i = 0
    while i < len(s):
        c = s[i]
        nxt = s[i + 1] if i + 1 < len(s) else ""
        if c == "っ":
            r = to_romaji(s[i + 1:i + 3]) if nxt else ""
            out.append(("t" if r.startswith("ch") else r[:1]) if r else "")
            i += 1
            continue
        if c == "ー":
            prev = "".join(out)
            out.append(prev[-1] if prev and prev[-1] in "aiueo" else "")
            i += 1
            continue
        if nxt in _YOON and c in _BASE:
            b = _BASE[c]
            if b in ("shi", "chi", "ji"):
                out.append(b[:-1] + _YOON[nxt])
            else:
                out.append(b[:-1] + "y" + _YOON[nxt])
            i += 2
            continue
        if nxt in "ぁぃぅぇぉ" and nxt and c in _BASE:
            b = _BASE[c]
            out.append((b[:-1] if b not in ("fu", "vu") else b[:-1]) + _BASE[nxt])
            i += 2
            continue
        if c == "ん" and nxt and (nxt in "あいうえおやゆよ"):
            out.append("n'")
            i += 1
            continue
        out.append(_BASE.get(c, c))
        i += 1
    return "".join(out)


# ---------------- фуригана ----------------
FURI = re.compile(r"\{([^{}:|]+)[:|]([^{}]+)\}")


def markup(s):
    """{漢字:かな} → {漢字|かな} (формат приложения)."""
    return FURI.sub(lambda m: "{%s|%s}" % (m.group(1), m.group(2)), s)


def plain(s):
    return FURI.sub(lambda m: m.group(1), s).replace("[", "").replace("]", "")


def reading_of(s):
    return FURI.sub(lambda m: m.group(2), s).replace("[", "").replace("]", "")


# ---------------- словарь ----------------
def clean_reading(r):
    r = re.sub(r"\(.*?\)", "", r)
    r = r.replace("する", "") if r.endswith("する") and len(r) > 3 else r
    return [x.strip().replace("～", "") for x in re.split(r"[;、]", r) if x.strip()]


def clean_expr(e):
    return re.split(r"[;、]", re.sub(r"\s*\(.*?\)", "", e))[0].strip()


def load_vocab(level):
    rows = list(csv.DictReader(open(os.path.join(DATA, f"jlpt_{level}.csv"), encoding="utf-8")))
    by_expr = {}
    for r in rows:
        by_expr.setdefault(r["expression"], []).append(r)
    words = []
    seen = set()
    for line in open(os.path.join(DATA, f"{level}_vocab.txt"), encoding="utf-8"):
        line = line.rstrip("\n")
        if not line or line.startswith("#"):
            continue
        key, ru, topic = line.split("|")
        expr, _, want = key.partition("@")
        cands = by_expr.get(expr)
        if not cands:
            raise SystemExit(f"{level}: нет в списке JLPT: {expr}")
        row = None
        for c in cands:
            rd = c["reading"].strip() or expr
            if not want or want in clean_reading(rd) or want in rd:
                row = c
                break
        if row is None:
            raise SystemExit(f"{level}: нет чтения {want} для {expr}")
        raw_reading = row["reading"].strip() or expr
        if any("一" <= ch <= "鿿" for ch in raw_reading):  # перепутаны колонки
            raw_reading = expr
        readings = clean_reading(raw_reading)
        if want:
            readings = [want] + [r for r in readings if r != want]
        display = clean_expr(expr)
        if display[:1] in ("お", "ご") and not want:
            readings.sort(key=lambda r: 0 if r.startswith(display[0]) else 1)
        reading = readings[0]
        if topic not in TOPICS:
            raise SystemExit(f"неизвестная тема {topic} у {expr}")
        wid = f"w{level[1]}_{display}_{reading}"
        if wid in seen:
            continue
        seen.add(wid)
        alts = []
        for r in readings[1:]:
            alts.append(r)
        # Альтернативные написания из «A; B»
        forms = [f.strip() for f in re.split(r"[;、]", re.sub(r"\s*\(.*?\)", "", expr)) if f.strip()]
        alts += [f for f in forms[1:] if f != display]
        is_kana_only = all(not ("一" <= ch <= "鿿") for ch in display)
        extra = {"topic": topic}
        if alts:
            extra["alt"] = alts
        words.append({
            "id": wid, "type": "WORD", "japanese": display,
            "reading": reading.replace("～", ""),
            "romaji": to_romaji(reading.replace("～", "")),
            "meaning": ru, "extra": extra, "_topic": topic, "_kana": is_kana_only,
        })
    return words


# ---------------- кандзи ----------------
def load_kanji():
    readings = json.load(open(os.path.join(DATA, "kanji_readings.json"), encoding="utf-8"))
    levels = {}
    cur = None
    seen = set()
    for line in open(os.path.join(DATA, "kanji_ru.txt"), encoding="utf-8"):
        line = line.strip()
        if not line or line.startswith("#"):
            continue
        if line.startswith("["):
            cur = line.strip("[]")
            levels[cur] = []
            continue
        k, ru = line.split("|")
        if k in seen:
            continue
        seen.add(k)
        info = readings[k]
        levels[cur].append({"kanji": k, "ru": ru, "on": info.get("readings_on", []),
                            "kun": info.get("readings_kun", []), "strokes": info.get("strokes", 0)})
    return levels


def kanji_items(level_tag, kanji_list, words_all):
    items = []
    for k in kanji_list:
        examples = [w for w in words_all if k["kanji"] in w["japanese"] and len(w["japanese"]) > 1][:4]
        on = ", ".join(k["on"][:3])
        kun = ", ".join(x.replace(".", "") for x in k["kun"][:3])
        rd = " · ".join(x for x in [on, kun] if x)
        items.append({
            "id": f"k{level_tag}_{k['kanji']}", "type": "KANJI", "japanese": k["kanji"],
            "reading": rd, "romaji": "", "meaning": k["ru"],
            "extra": {"on": k["on"][:4], "kun": [x.replace(".", "") for x in k["kun"][:4]], "strokes": k["strokes"],
                      "words": [{"ja": w["japanese"], "reading": w["reading"], "ru": w["meaning"]} for w in examples]},
            "examples": [{"ja": w["japanese"], "furigana": "{%s|%s}" % (w["japanese"], w["reading"]), "ru": w["meaning"]}
                         for w in examples[:2]],
        })
    return items


# ---------------- грамматика и чтение ----------------
SENT = re.compile(r"^>\s*(.+?)\s*=\s*(.+?)\s*;\s*(.*)$")


def parse_sentence(line):
    m = SENT.match(line)
    if not m:
        raise SystemExit("плохая строка примера: " + line)
    ja, ru, wrong = m.groups()
    segs = []
    b = None
    for tok in ja.split():
        m2 = re.match(r"^(.*?)\[(.+)\](.*)$", tok)
        if m2:
            if b is not None:
                raise SystemExit("нужен ровно один [пропуск]: " + line)
            pre, ans, suf = m2.groups()
            if pre:
                segs.append(pre)
            b = len(segs)
            segs.append(ans)
            if suf:
                segs.append(suf)
        else:
            segs.append(tok)
    if b is None:
        raise SystemExit("нужен ровно один [пропуск]: " + line)
    answer = plain(segs[b])
    distractors = [w for w in wrong.split() if w and w != answer][:3]
    if len(distractors) < 2:
        raise SystemExit("мало вариантов-ловушек: " + line)
    # Блоки для сборки предложения: пунктуация прилипает к предыдущему блоку
    chunks = []
    for sg in segs:
        if chunks and re.fullmatch(r"[。、！？!?]+", plain(sg)):
            chunks[-1] += sg
        else:
            chunks.append(sg)
    return {"segments": [markup(x) for x in segs], "blank": b, "answer": answer,
            "options": distractors, "ru": ru, "chunks": [markup(x) for x in chunks]}


def load_grammar(level):
    units = []
    cur_unit = None
    cur = None
    for raw in open(os.path.join(DATA, f"{level}_grammar.txt"), encoding="utf-8"):
        line = raw.strip()
        if not line or (line.startswith("#") and not line.startswith("# UNIT") and not line.startswith("##")):
            continue
        if line.startswith("# UNIT"):
            t, _, d = line[6:].strip().partition("|")
            cur_unit = {"title": t.strip(), "description": d.strip(), "grammar": [], "reads": []}
            units.append(cur_unit)
            cur = None
        elif line.startswith("## "):
            gid, title, pattern, meaning = [x.strip() for x in line[3:].split("|")]
            cur = {"id": gid, "title": title, "pattern": pattern, "meaning": meaning, "explanation": "", "sentences": []}
            cur_unit["grammar"].append(cur)
        elif line.startswith(">"):
            cur["sentences"].append(parse_sentence(line))
        elif line.startswith("READ "):
            cur_unit["reads"].append(line[5:].strip())
        else:
            cur["explanation"] = (cur["explanation"] + " " + line).strip()
    return units


def load_reading():
    texts = {}
    cur = None
    for raw in open(os.path.join(DATA, "reading.txt"), encoding="utf-8"):
        line = raw.rstrip("\n")
        if not line.strip() or (line.startswith("#") and not line.startswith("##")):
            continue
        if line.startswith("## "):
            rid, lvl, title = [x.strip() for x in line[3:].split("|")]
            cur = {"id": rid, "level": lvl, "title": title, "lines": [], "questions": []}
            texts[rid] = cur
        elif line.startswith("? "):
            parts = [x.strip() for x in line[2:].split("|")]
            cur["questions"].append({"q": parts[0], "options": parts[1:], "answer": 0})
        else:
            cur["lines"].append(markup(line.strip()))
    return texts


# ---------------- сборка уроков ----------------
def chunk(lst, size):
    if not lst:
        return []
    n = math.ceil(len(lst) / size)
    per = math.ceil(len(lst) / n)
    return [lst[i:i + per] for i in range(0, len(lst), per)]


def vocab_lessons(level_tag, words):
    by_topic = {}
    for w in words:
        by_topic.setdefault(w["_topic"], []).append(w)
    chunks = {t: chunk(ws, 8) for t, ws in by_topic.items()}
    counters = {t: 0 for t in chunks}
    ordered = []
    while any(chunks.values()):
        for t in TOPIC_ORDER + sorted(chunks):
            if chunks.get(t):
                ordered.append((t, chunks[t].pop(0)))
    lessons = []
    totals = {t: len(chunk(ws, 8)) for t, ws in by_topic.items()}
    for t, ws in ordered:
        counters[t] += 1
        suffix = f" ({counters[t]})" if totals[t] > 1 else ""
        lessons.append({
            "id": f"n{level_tag}_w_{t}_{counters[t]:02d}",
            "title": f"Слова: {TOPICS[t]}{suffix}",
            "explanation": f"Новые слова по теме «{TOPICS[t]}». Нажмите на карточку, чтобы услышать произношение. "
                           f"Обращайте внимание на долгие гласные и удвоенные согласные — от них зависит смысл.",
            "items": [{k: v for k, v in w.items() if not k.startswith("_")} for w in ws],
        })
    return lessons


KANJI_EXPL = ("У большинства кандзи два типа чтений: онъёми (китайское, пишем катаканой) — обычно в составных словах, "
              "и кунъёми (японское, хираганой) — когда кандзи стоит один или с окончанием. "
              "Пишите черты строго по порядку: сверху вниз, слева направо, горизонтальная обычно раньше вертикальной.")


def grammar_lesson(g, level_tag):
    item = {
        "id": g["id"], "type": "GRAMMAR", "japanese": g["pattern"], "reading": "", "romaji": "",
        "meaning": g["meaning"],
        "extra": {"title": g["title"], "sentences": g["sentences"]},
        "examples": [{"ja": plain("".join(s["segments"])), "furigana": "".join(s["segments"]), "ru": s["ru"]}
                     for s in g["sentences"]],
    }
    return {"id": f"n{level_tag}_g_{g['id']}", "title": f"Грамматика: {g['title']}",
            "explanation": g["explanation"], "items": [item]}


def reading_lesson(r, level_tag):
    return {"id": f"n{level_tag}_r_{r['id']}", "title": f"Чтение: {r['title']}", "kind": "READING",
            "explanation": "Прочитайте текст и ответьте на вопросы. Нажмите на текст, чтобы его прослушать.",
            "reading": {"title": r["title"], "text": "\n".join(r["lines"]), "questions": r["questions"]}}


def build_level(level, kanji_list, prev_words):
    tag = level[1]
    words = load_vocab(level)
    grammar_units = load_grammar(level)
    texts = load_reading()
    vlessons = vocab_lessons(tag, words)
    kitems = kanji_items(tag, kanji_list, prev_words + words)
    klessons = []
    for i, part in enumerate(chunk(kitems, 6), start=1):
        klessons.append({"id": f"n{tag}_k_{i:02d}", "title": "Кандзи: " + " ".join(k["japanese"] for k in part),
                         "explanation": KANJI_EXPL, "items": part})

    U = len(grammar_units)
    units = []
    for ui, gu in enumerate(grammar_units):
        mine_v = [l for i, l in enumerate(vlessons) if i * U // len(vlessons) == ui]
        mine_k = [l for i, l in enumerate(klessons) if i * U // len(klessons) == ui]
        g = [grammar_lesson(x, tag) for x in gu["grammar"]]
        seq = []
        while g or mine_v or mine_k:
            if g:
                seq.append(g.pop(0))
            for _ in range(2 + (len(mine_v) > 2 * (len(g) + 1))):
                if mine_v:
                    seq.append(mine_v.pop(0))
            if mine_k:
                seq.append(mine_k.pop(0))
        for rid in gu["reads"]:
            seq.append(reading_lesson(texts[rid], tag))
        units.append({"id": f"n{tag}_u{ui + 1:02d}", "title": gu["title"], "description": gu["description"], "lessons": seq})

    units.append({
        "id": f"n{tag}_exam", "title": f"Пробный тест JLPT {level.upper()}",
        "description": "Лексика, грамматика, чтение, аудирование",
        "lessons": [{"id": f"n{tag}_exam_1", "title": f"Пробный тест JLPT {level.upper()}", "kind": "EXAM",
                     "exam": level.upper(),
                     "explanation": "Четыре раздела: лексика, грамматика, чтение и аудирование. "
                                    "Результат покажет, сдали бы вы настоящий экзамен этого уровня."}],
    })
    stats = {"words": len(words), "kanji": len(kitems), "grammar": sum(len(u["grammar"]) for u in grammar_units),
             "lessons": sum(len(u["lessons"]) for u in units)}
    return {"stage": level.upper(), "units": units}, words, stats


# ---------------- порядок черт ----------------
def build_strokes(kvg_dir, chars):
    out = {}
    pat = re.compile(r'<path[^>]*id="kvg:[0-9a-f]+-s(\d+)"[^>]*\sd="([^"]+)"')
    for ch in sorted(chars):
        path = os.path.join(kvg_dir, f"{ord(ch):05x}.svg")
        if not os.path.exists(path):
            continue
        svg = open(path, encoding="utf-8").read()
        strokes = sorted(((int(n), d) for n, d in pat.findall(svg)), key=lambda x: x[0])
        if strokes:
            out[ch] = [d for _, d in strokes]
    return out


def build_travel():
    """Блок «В поездку»: практические фразы и надписи, диалоги для чтения."""
    text = open(os.path.join(DATA, "travel.txt"), encoding="utf-8").read()
    body, _, reads = text.partition("\n===\n")
    units, cur = [], None
    for line in body.splitlines():
        line = line.strip()
        if not line or (line.startswith("#") and not line.startswith("# UNIT")):
            continue
        if line.startswith("# UNIT"):
            t, _, d = line[6:].strip().partition("|")
            cur = {"title": t.strip(), "description": d.strip(), "items": [], "reads": []}
            units.append(cur)
        elif line.startswith("READ "):
            cur["reads"].append(line[5:].strip())
        else:
            ja, rd, ru = [x.strip() for x in line.split("|")]
            cur["items"].append((ja, rd, ru))
    texts = {}
    tcur = None
    for line in reads.splitlines():
        if not line.strip():
            continue
        if line.startswith("## "):
            rid, _lvl, title = [x.strip() for x in line[3:].split("|")]
            tcur = {"id": rid, "title": title, "lines": [], "questions": []}
            texts[rid] = tcur
        elif line.startswith("? "):
            parts = [x.strip() for x in line[2:].split("|")]
            tcur["questions"].append({"q": parts[0], "options": parts[1:], "answer": 0})
        else:
            tcur["lines"].append(markup(line.strip()))
    out_units = []
    n = 0
    for ui, u in enumerate(units, start=1):
        lessons = []
        sign_unit = "Надписи" in u["title"]
        for li, part in enumerate(chunk(u["items"], 7), start=1):
            items = []
            for ja, rd, ru in part:
                n += 1
                items.append({
                    "id": f"tr_{n:03d}", "type": "WORD", "japanese": ja.replace("～", "…"),
                    "reading": rd, "romaji": to_romaji(rd.replace(" ", "")), "meaning": ru,
                    "extra": {"topic": "travel", "note": "Надпись" if sign_unit else "Фраза для поездки"},
                })
            lessons.append({
                "id": f"tr_u{ui:02d}_{li}",
                "title": u["title"] + (f" ({li})" if len(u["items"]) > 7 else ""),
                "explanation": (
                    "Эти надписи вы увидите на вокзалах, в магазинах и кафе. Запомните их по форме — читать каждый кандзи не обязательно."
                    if sign_unit else
                    f"{u['description']}. Слушайте фразы целиком и повторяйте вслух — в поездке важно узнавать их на слух."
                ),
                "items": items,
            })
        for rid in u["reads"]:
            r = texts[rid]
            lessons.append({"id": f"tr_r_{rid}", "title": f"Диалог: {r['title']}", "kind": "READING",
                            "explanation": "Прочитайте диалог и ответьте на вопросы. Нажмите 🔊, чтобы послушать.",
                            "reading": {"title": r["title"], "text": "\n".join(r["lines"]), "questions": r["questions"]}})
        out_units.append({"id": f"tr_u{ui:02d}", "title": u["title"], "description": u["description"], "lessons": lessons})
    return {"stage": "TRAVEL", "units": out_units}, n


def main():
    kvg_dir = sys.argv[1] if len(sys.argv) > 1 else None
    travel, tn = build_travel()
    with open(os.path.join(OUT, "travel.json"), "w", encoding="utf-8") as f:
        json.dump(travel, f, ensure_ascii=False, separators=(",", ":"))
    print("TRAVEL:", tn, "фраз,", sum(len(u["lessons"]) for u in travel["units"]), "уроков")
    kanji = load_kanji()
    n5, w5, s5 = build_level("n5", kanji["N5"], [])
    n4, w4, s4 = build_level("n4", kanji["N4"], w5)
    for name, data in (("n5.json", n5), ("n4.json", n4)):
        with open(os.path.join(OUT, name), "w", encoding="utf-8") as f:
            json.dump(data, f, ensure_ascii=False, separators=(",", ":"))
    idx_path = os.path.join(OUT, "index.json")
    idx = json.load(open(idx_path, encoding="utf-8"))
    idx["version"] = CONTENT_VERSION
    idx["stages"] = ["hiragana.json", "katakana.json", "travel.json", "n5.json", "n4.json"]
    json.dump(idx, open(idx_path, "w", encoding="utf-8"), ensure_ascii=False, indent=1)
    print("N5:", s5)
    print("N4:", s4)
    if kvg_dir:
        chars = {chr(cp) for cp in list(range(0x3041, 0x3095)) + list(range(0x30a1, 0x30fb)) + [0x30fc]}
        chars |= {k["kanji"] for lv in kanji.values() for k in lv}
        strokes = build_strokes(kvg_dir, chars)
        with open(os.path.join(OUT, "strokes.json"), "w", encoding="utf-8") as f:
            json.dump(strokes, f, ensure_ascii=False, separators=(",", ":"))
        print("strokes:", len(strokes))


if __name__ == "__main__":
    main()
