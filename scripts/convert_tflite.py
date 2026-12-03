#!/usr/bin/env python3
"""
Convert ONNX face-swap model to TensorFlow Lite for Android.

Usage:
    python convert_tflite.py \
        --onnx ./models/faceswap.onnx \
        --output ./models/faceswap.tflite \
        --quantize int8
"""

import argparse
import onnx
from onnx2tf import convert


def convert_to_tflite(onnx_path: str, output_path: str, quantize: bool = False):
    # Load ONNX model
    onnx_model = onnx.load(onnx_path)

    # Convert to TFLite via onnx2tf
    convert(
        input_onnx_file_path=onnx_path,
        output_folder_path=output_path.rsplit("/", 1)[0] or ".",
        output_tflite_name=output_path.rsplit("/", 1)[-1] if "/" in output_path else output_path,
        copy_onnx_input_output_names_to_tflite=True,
        quantization_type="int8" if quantize else "float32",
        target_tflite_version="2.16.0",
    )

    print(f"TFLite model saved to {output_path}")


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("--onnx", required=True, help="Path to .onnx model")
    parser.add_argument("--output", required=True, help="Output .tflite path")
    parser.add_argument("--quantize", action="store_true", help="Apply INT8 quantization")
    args = parser.parse_args()

    convert_to_tflite(args.onnx, args.output, args.quantize)
