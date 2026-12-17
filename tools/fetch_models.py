#!/usr/bin/env python3
"""
Download the Iranian plate detector + OCR model files into app/src/main/assets/models
BEFORE building the APK (build-time only; the app itself never downloads anything).

Source: https://huggingface.co/Dibachain/Platrix  (model card states: MIT license)

The script refuses to continue unless the model card still declares the MIT license, and it
writes SHA256SUMS.txt so the exact weights that were bundled are recorded.

Usage:  python3 tools/fetch_models.py
"""
import hashlib
import pathlib
import re
import sys
import urllib.request

REPO = "Dibachain/Platrix"
BASE = f"https://huggingface.co/{REPO}/resolve/main"
OUT = pathlib.Path(__file__).resolve().parent.parent / "app/src/main/assets/models"

REQUIRED = ["plate_yolo.onnx", "ocr_crnn.onnx", "ocr_crnn.labels.json"]
OPTIONAL = ["plate_yolo_fallback.onnx"]


def get(url: str) -> bytes:
    req = urllib.request.Request(url, headers={"User-Agent": "plate-registry-build"})
    with urllib.request.urlopen(req, timeout=300) as r:
        return r.read()


def main() -> int:
    OUT.mkdir(parents=True, exist_ok=True)

    card = get(f"https://huggingface.co/{REPO}/raw/main/README.md").decode("utf-8", "replace")
    m = re.search(r"^license:\s*([\w.\-]+)", card, re.M | re.I)
    lic = (m.group(1).lower() if m else "")
    print(f"Model card license field: {lic or '(not found)'}")
    if lic != "mit":
        print("ERROR: model license is not MIT (or not declared). Review before bundling/distributing.")
        return 2
    (OUT / "MODEL_CARD.md").write_text(card, encoding="utf-8")

    sums = []
    for name in REQUIRED + OPTIONAL:
        try:
            data = get(f"{BASE}/{name}")
        except Exception as e:  # noqa: BLE001
            if name in REQUIRED:
                print(f"ERROR: cannot download required file {name}: {e}")
                return 1
            print(f"note: optional file {name} not available ({e})")
            continue
        (OUT / name).write_bytes(data)
        digest = hashlib.sha256(data).hexdigest()
        sums.append(f"{digest}  {name}")
        print(f"downloaded {name}  {len(data)/1e6:.2f} MB  sha256={digest[:16]}...")

    (OUT / "SHA256SUMS.txt").write_text("\n".join(sums) + "\n", encoding="utf-8")
    print("Done. Now run: python3 tools/verify_models.py")
    return 0


if __name__ == "__main__":
    sys.exit(main())
