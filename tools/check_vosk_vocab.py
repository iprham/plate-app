#!/usr/bin/env python3
"""Reports which spoken words of app/src/main/assets/voice/words.json are missing from the bundled
Vosk model's vocabulary, and whether the model supports a runtime grammar. Never fails the build:
it only prints a report (uploaded as vosk-vocab-report.txt)."""
import json, os, re, sys

root = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
words_json = os.path.join(root, "app/src/main/assets/voice/words.json")
model = os.path.join(root, "app/src/main/assets/vosk-model")

def norm(s):
    s = s.strip().replace("ك", "ک").replace("ي", "ی").replace("ى", "ی").replace("‌", "")
    return re.sub("[ً-ٰٟ]", "", s)

d = json.load(open(words_json, encoding="utf-8"))
wanted = {}
for cat in ("ones", "teens", "tens", "hundreds"):
    for w in d[cat]:
        wanted[norm(w)] = cat
for letter, spoken in d["letters"].items():
    for w in spoken:
        wanted[norm(w)] = "letter " + letter
for w in d["and"] + d["iran"]:
    wanted[norm(w)] = "connector"

print("Vosk model folder:", model, "exists" if os.path.isdir(model) else "MISSING")
if not os.path.isdir(model):
    sys.exit(0)

for rel in ("graph/HCLr.fst", "graph/Gr.fst", "graph/HCLG.fst"):
    print("  %-16s %s" % (rel, "present" if os.path.exists(os.path.join(model, rel)) else "absent"))
print("  (HCLr.fst + Gr.fst present = runtime grammar supported; otherwise the app falls back to free recognition)")

vocab = set()
for rel in ("graph/words.txt", "words.txt", "data/words.txt"):
    f = os.path.join(model, rel)
    if os.path.exists(f):
        print("Vocabulary file:", rel)
        for line in open(f, encoding="utf-8", errors="ignore"):
            parts = line.split()
            if parts:
                vocab.add(norm(parts[0]))
        break
else:
    print("No words.txt found in the model: cannot check the vocabulary.")
    sys.exit(0)

print("Model vocabulary size:", len(vocab))
missing = sorted(w for w in wanted if w not in vocab)
print("Words the app expects: %d, missing from the model: %d" % (len(wanted), len(missing)))
for w in missing:
    print("  MISSING  %-10s (%s)" % (w, wanted[w]))
if missing:
    print("Missing words are simply never recognised; speech using them will be understood partially.")
