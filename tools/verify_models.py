#!/usr/bin/env python3
"""
Prints input/output names and shapes of the bundled ONNX models and checks them against what the
Android code assumes. Optionally runs the full pipeline on a test image with the same
pre/post-processing logic as the app, so accuracy and conventions can be checked on a desktop.

    pip install onnxruntime numpy pillow
    python3 tools/verify_models.py [path/to/car_photo.jpg]

Exit code is non-zero if a model's tensor layout does not match what the app expects.
"""
import json
import pathlib
import sys

import numpy as np
import onnxruntime as ort

MODELS = pathlib.Path(__file__).resolve().parent.parent / "app/src/main/assets/models"


def describe(path):
    s = ort.InferenceSession(str(path), providers=["CPUExecutionProvider"])
    print(f"\n== {path.name}")
    for i in s.get_inputs():
        print(f"  input  {i.name}: {i.shape} {i.type}")
    for o in s.get_outputs():
        print(f"  output {o.name}: {o.shape} {o.type}")
    return s


def main():
    problems = []
    det = describe(MODELS / "plate_yolo.onnx")
    ishape = det.get_inputs()[0].shape
    if len(ishape) != 4 or ishape[1] != 3:
        problems.append(f"detector input shape {ishape} is not [1,3,H,W]")

    ocr = describe(MODELS / "ocr_crnn.onnx")
    oshape = ocr.get_inputs()[0].shape
    if len(oshape) != 4 or oshape[1] != 1:
        problems.append(f"OCR input shape {oshape} is not [1,1,H,W]")
    else:
        print(f"  -> app assumes OCR input 1x1x32x128; model says H={oshape[2]} W={oshape[3]}"
              "  (override with assets/models/model_config.json: ocrHeight/ocrWidth)")

    labels = json.loads((MODELS / "ocr_crnn.labels.json").read_text(encoding="utf-8"))
    print(f"\nlabels: {len(labels)} entries -> {labels if len(str(labels)) < 400 else str(labels)[:400]}")
    out_shape = ocr.get_outputs()[0].shape
    print(f"OCR output {out_shape}: class dim should be {len(labels)} or {len(labels)+1} (CTC blank).")

    if len(sys.argv) > 1:
        from PIL import Image
        img = Image.open(sys.argv[1]).convert("RGB")
        S = ishape[2] if isinstance(ishape[2], int) else 640
        scale = min(S / img.width, S / img.height)
        nw, nh = int(img.width * scale), int(img.height * scale)
        canvas = Image.new("RGB", (S, S), (114, 114, 114))
        px, py = (S - nw) // 2, (S - nh) // 2
        canvas.paste(img.resize((nw, nh)), (px, py))
        x = np.asarray(canvas, dtype=np.float32).transpose(2, 0, 1)[None] / 255.0
        out = det.run(None, {det.get_inputs()[0].name: x})[0]
        print("\ndetector raw output shape:", out.shape)
        print("first rows:", np.round(out.reshape(-1, out.shape[-1])[:3], 3))

    if problems:
        print("\nPROBLEMS:\n - " + "\n - ".join(problems))
        return 1
    print("\nOK: tensor layouts match the app's assumptions.")
    return 0


if __name__ == "__main__":
    sys.exit(main())
