# Third-Party Licenses & Notices

MarkFlow builds and packages the following open-source assets during CI builds (not committed directly into this public repository):

## 1. Make Me a Hanzi (`graphics.txt` median stroke paths)
- Source: https://github.com/skishore/makemeahanzi
- Derived from Arphic Technology's *Arphic PL KaitiM GB* and *Arphic PL UKai* fonts.
- License: **Arphic Public License (APL)** — redistribution and modification permitted while retaining the original copyright notice and license terms.
- Note: `dictionary.txt` (GNU LGPL v3) is **not** used or bundled by MarkFlow.

## 2. ochwpro (`StrokeTransformer` model & `char_index.json`)
- Source: https://github.com/ximeiorg/ochwpro
- Source code license: **MIT License** (Copyright (c) 2026 ochwpro).
- **Pretrained weights notice**: The upstream `model_fp16.safetensors` checkpoint was trained on **CASIA-OLHWDB**, which is provided for **non-commercial academic and research use only**. If distributing commercially, retrain weights on commercially cleared datasets.

## 3. ONNX Runtime Android
- Package: `com.microsoft.onnxruntime:onnxruntime-android:1.32.0`
- License: **MIT License** (Copyright Microsoft Corporation).
