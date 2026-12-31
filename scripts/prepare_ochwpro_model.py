#!/usr/bin/env python3
"""
Fetches ximeiorg/ochwpro pretrained StrokeTransformer weights (model_fp16.safetensors),
model metadata, and char_index.json, exports a fixed-shape (1, 200, 5) ONNX graph,
optionally applies dynamic INT8 quantization if numerical parity passes, and writes
labels.txt for MarkFlow's offline OrtStrokeRecognizer.
"""

from __future__ import annotations

import argparse
import importlib.util
import json
import urllib.request
from pathlib import Path

import numpy as np
import torch

RAW_BASE = "https://raw.githubusercontent.com/ximeiorg/ochwpro/main"
MODEL_PY_URL = f"{RAW_BASE}/ochwpro/model.py"
MODEL_META_URL = f"{RAW_BASE}/ochwpro/model_meta.json"
WEIGHTS_URL = f"{RAW_BASE}/ochwpro/model_fp16.safetensors"
CHAR_INDEX_URL = f"{RAW_BASE}/ochw-wasm/char_index.json"

FIXED_SEQ_LEN = 200


def download_file(url: str, dest: Path) -> Path:
    dest.parent.mkdir(parents=True, exist_ok=True)
    req = urllib.request.Request(url, headers={"User-Agent": "MarkFlow-CI"})
    with urllib.request.urlopen(req, timeout=120) as resp:
        dest.write_bytes(resp.read())
    return dest


def load_stroke_transformer_class(model_py_path: Path):
    spec = importlib.util.spec_from_file_location("ochwpro_model", model_py_path)
    if spec is None or spec.loader is None:
        raise RuntimeError(f"Failed to load spec from {model_py_path}")
    module = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(module)
    return module.StrokeTransformer


def cosine_sim(a: np.ndarray, b: np.ndarray) -> float:
    denom = float(np.linalg.norm(a) * np.linalg.norm(b))
    if denom < 1e-8:
        return 0.0
    return float(np.dot(a, b) / denom)


def main() -> None:
    parser = argparse.ArgumentParser(description="Export ochwpro StrokeTransformer to Android ONNX.")
    parser.add_argument(
        "--out-dir",
        type=Path,
        default=Path("app/src/main/assets/models"),
        help="Output asset directory",
    )
    parser.add_argument(
        "--cache-dir",
        type=Path,
        default=Path("build/ochwpro_cache"),
        help="Temporary download cache directory",
    )
    args = parser.parse_args()

    out_dir: Path = args.out_dir
    cache_dir: Path = args.cache_dir
    out_dir.mkdir(parents=True, exist_ok=True)
    cache_dir.mkdir(parents=True, exist_ok=True)

    print("Downloading ochwpro metadata, model source, char index, and FP16 weights...")
    model_py = download_file(MODEL_PY_URL, cache_dir / "model.py")
    meta_path = download_file(MODEL_META_URL, cache_dir / "model_meta.json")
    weights_path = download_file(WEIGHTS_URL, cache_dir / "model_fp16.safetensors")
    char_index_path = download_file(CHAR_INDEX_URL, cache_dir / "char_index.json")

    meta = json.loads(meta_path.read_text(encoding="utf-8"))
    char_data = json.loads(char_index_path.read_text(encoding="utf-8"))
    chars = char_data["chars"] if isinstance(char_data, dict) else char_data
    num_classes = int(meta["num_classes"])
    if len(chars) != num_classes:
        raise RuntimeError(f"char_index count ({len(chars)}) != model num_classes ({num_classes})")

    labels_path = out_dir / "labels.txt"
    labels_path.write_text("\n".join(chars) + "\n", encoding="utf-8")
    print(f"Wrote {len(chars)} labels -> {labels_path}")

    from safetensors.torch import load_file

    StrokeTransformer = load_stroke_transformer_class(model_py)
    model = StrokeTransformer(
        num_classes=num_classes,
        d_model=int(meta.get("d_model", 192)),
        nhead=int(meta.get("nhead", 4)),
        num_layers=int(meta.get("num_layers", 3)),
        dim_feedforward=int(meta.get("dim_feedforward", 384)),
    )

    raw_sd = load_file(str(weights_path), device="cpu")
    clean_sd = {k.removeprefix("model."): v.float() for k, v in raw_sd.items()}
    model.load_state_dict(clean_sd, strict=True)
    model.eval()

    # Build a synthetic horizontal stroke matching exact preprocessing.rs normalization (y_norm=0 for flat line).
    test_x = torch.zeros(1, FIXED_SEQ_LEN, 5, dtype=torch.float32)
    test_mask = torch.zeros(1, FIXED_SEQ_LEN, dtype=torch.bool)
    n_valid = 24
    for i in range(n_valid):
        t = i / (n_valid - 1)
        test_x[0, i, 0] = t
        test_x[0, i, 1] = 0.0
        test_x[0, i, 2] = 0.0 if i == 0 else (1.0 / (n_valid - 1))
        test_x[0, i, 3] = 0.0
        test_x[0, i, 4] = 0.0 if i == n_valid - 1 else 1.0
        test_mask[0, i] = True

    with torch.no_grad():
        torch_logits = model(test_x, test_mask).numpy()[0]

    fp32_onnx = cache_dir / "ochwpro_fp32.onnx"
    export_kwargs = dict(
        input_names=["input", "mask"],
        output_names=["logits"],
        opset_version=17,
        do_constant_folding=True,
    )
    try:
        torch.onnx.export(model, (test_x, test_mask), str(fp32_onnx), dynamo=False, **export_kwargs)
    except TypeError:
        torch.onnx.export(model, (test_x, test_mask), str(fp32_onnx), **export_kwargs)

    import onnxruntime as ort

    fp32_sess = ort.InferenceSession(str(fp32_onnx), providers=["CPUExecutionProvider"])
    ort_inputs = {"input": test_x.numpy(), "mask": test_mask.numpy()}
    fp32_logits = fp32_sess.run(None, ort_inputs)[0][0]
    fp32_cos = cosine_sim(torch_logits, fp32_logits)
    print(f"FP32 ONNX size={fp32_onnx.stat().st_size / 1024 / 1024:.2f} MB, cosine={fp32_cos:.6f}, top1={chars[int(np.argmax(fp32_logits))]}")
    if fp32_cos < 0.999:
        raise RuntimeError(f"FP32 ONNX mismatch vs PyTorch: cosine={fp32_cos}")

    # Attempt dynamic INT8 quantization and ship only if parity holds tightly.
    final_onnx = out_dir / "ochwpro.onnx"
    use_int8 = False
    try:
        from onnxruntime.quantization import QuantType, quantize_dynamic

        int8_onnx = cache_dir / "ochwpro_int8.onnx"
        quantize_dynamic(str(fp32_onnx), str(int8_onnx), weight_type=QuantType.QInt8)
        int8_sess = ort.InferenceSession(str(int8_onnx), providers=["CPUExecutionProvider"])
        int8_logits = int8_sess.run(None, ort_inputs)[0][0]
        int8_cos = cosine_sim(torch_logits, int8_logits)
        top_match = int(np.argmax(torch_logits)) == int(np.argmax(int8_logits))
        print(f"INT8 ONNX size={int8_onnx.stat().st_size / 1024 / 1024:.2f} MB, cosine={int8_cos:.6f}, top1_match={top_match}")
        if int8_cos >= 0.98 and top_match:
            final_onnx.write_bytes(int8_onnx.read_bytes())
            use_int8 = True
    except Exception as exc:
        print(f"INT8 quantization skipped due to: {exc}")

    if not use_int8:
        final_onnx.write_bytes(fp32_onnx.read_bytes())

    chosen_mode = "INT8" if use_int8 else "FP32"
    print(f"Selected {chosen_mode} -> {final_onnx} ({final_onnx.stat().st_size / 1024 / 1024:.2f} MB)")


if __name__ == "__main__":
    main()
