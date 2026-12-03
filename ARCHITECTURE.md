# FaceSwap Live — ONNX Integration Branch

## Neural face-swap pipeline

This branch replaces the Canvas 2D warp (main) with a real neural face-swap model:

```
Pipeline:
1. SCRFD (det_10g.onnx)        — face detection + 5 landmarks
2. ArcFace (w600k_r50.onnx)    — 512-dim source face embedding
3. INSwapper (inswapper_128.onnx) — neural face swap (source embedding → swapped face)
4. Blend — inverse-warp + mask erosion + Gaussian blur
```

## Models (~739 MB total)

Downloaded on first launch from HuggingFace (`leonelhs/insightface`):

| Model | Purpose | Size |
|-------|---------|------|
| `det_10g.onnx` | SCRFD face detection | ~16 MB |
| `w600k_r50.onnx` | ArcFace embedding | ~166 MB |
| `inswapper_128.onnx` | INSwapper swap | ~553 MB |

EMAP matrix: extract with `python extract_emap.py` → place in `app/src/main/assets/`.

## Build

```bash
./gradlew assembleDebug
```

## License

App code: MIT. Models: InsightFace non-commercial research license.
