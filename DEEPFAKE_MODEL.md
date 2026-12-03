# FaceSwap Live — DeepFake Model Branch

This branch represents the trained neural face-swap model integration.
It builds on `feature/onnx-integration` and adds:

1. **Training pipeline** — PyTorch face-swap autoencoder (INSwapper-style)
2. **Model conversion** — PyTorch → ONNX → TensorFlow Lite for Android
3. **TFLite integration** — on-device inference via TFLite Interpreter

## Training the model

Training a face-swap autoencoder requires:

```
Requirements:
- 100k+ aligned face pairs (VoxCeleb2, FFHQ, or custom dataset)
- 4+ NVIDIA GPUs (24GB VRAM each recommended)
- 3-7 days of training time
- PyTorch 2.0+, torchvision, opencv-python, tqdm
```

### Step 1: Prepare dataset

```bash
# Download and align faces
python scripts/prepare_dataset.py \
  --input ./raw_faces \
  --output ./aligned_faces \
  --size 128 \
  --detector scrfd
```

### Step 2: Train the autoencoder

```bash
python scripts/train_faceswap.py \
  --dataset ./aligned_faces \
  --batch-size 32 \
  --epochs 1000000 \
  --lr 0.0001 \
  --model inswapper \
  --output ./checkpoints/faceswap_model.pth
```

### Step 3: Export to ONNX

```bash
python scripts/export_onnx.py \
  --checkpoint ./checkpoints/faceswap_model.pth \
  --output ./models/faceswap.onnx \
  --input-shape 1,3,128,128
```

### Step 4: Convert to TensorFlow Lite

```bash
python scripts/convert_tflite.py \
  --onnx ./models/faceswap.onnx \
  --output ./models/faceswap.tflite \
  --quantize int8
```

### Step 5: Deploy to Android

Place `faceswap.tflite` in `app/src/main/assets/` and integrate via
`TfliteFaceSwapper` (see `app/src/main/java/com/example/faceswaplive/`).

## Model architecture

```
INSwapper-style autoencoder:
- Encoder: ResNet-50 backbone → 512-dim latent (ArcFace embedding space)
- Decoder: U-Net with adaptive instance normalization (AdaIN)
- Input:  128x128 aligned face + 512-dim source embedding
- Output: 128x128 swapped face
- EMAP:   512x512 embedding transformation matrix (extracted from decoder)
```

## Expected performance on Android

| Device | Model | Inference | Notes |
|--------|-------|-----------|-------|
| Snapdragon 8 Elite | TFLite INT8 + NPU | ~40 ms/frame | Best quality/speed |
| Snapdragon 8 Gen 2 | TFLite INT8 + GPU | ~80 ms/frame | Good quality |
| Mid-range (SD 7xx) | TFLITE INT8 + CPU | ~300 ms/frame | Usable but slow |
| Any | ONNX Runtime CPU | ~1-3 s/frame | Fallback path |

## License

App code: MIT. Trained model: your own training data license applies.
InsightFace models (SCRFD, ArcFace, INSwapper): non-commercial research license.

## Next steps

1. Train the model (scripts/ directory)
2. Export and convert to TFLite
3. Add TfliteFaceSwapper class to Android app
4. Replace demo warp with neural inference
5. Test on physical device
