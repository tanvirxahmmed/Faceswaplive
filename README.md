# FaceSwap Live

A live face-swap Android app built with Kotlin + CameraX + ML Kit.

## Pipeline (current build)

1. **CameraX** — live camera preview
2. **ML Kit Face Detection** — face landmarks on every frame
3. **2D affine warp** — source face texture warped onto the detected live face with feathered blending

## Build

```bash
./gradlew assembleDebug
```

Output: `app/build/outputs/apk/debug/app-debug.apk`

## Next step — neural deepfake pipeline

Replace the Canvas warp with a real face-swap model (INSwapper via ONNX Runtime) on a separate branch:
- `feature/onnx-integration` — SCRFD detect + ArcFace embed + INSwapper swap
- `feature/deepfake-model` — trained neural face-swap model

## License

MIT
