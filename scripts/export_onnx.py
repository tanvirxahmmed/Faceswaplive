#!/usr/bin/env python3
"""
Export trained PyTorch face-swap model to ONNX for Android deployment.

Usage:
    python export_onnx.py \
        --checkpoint ./checkpoints/faceswap_model.pth \
        --output ./models/faceswap.onnx \
        --input-shape 1,3,128,128
"""

import argparse
import torch
import torch.onnx


def export_onnx(checkpoint: str, output: str, input_shape: str, device: str = "cpu"):
    # Load model architecture
    from models.faceswap import InSwapper  # your model definition

    model = InSwapper()
    state_dict = torch.load(checkpoint, map_location=device)
    model.load_state_dict(state_dict)
    model.to(device)
    model.eval()

    # Parse input shape
    dims = [int(d) for d in input_shape.split(",")]
    dummy_input = torch.randn(*dims).to(device)

    # Export
    torch.onnx.export(
        model,
        dummy_input,
        output,
        export_params=True,
        opset_version=13,
        do_constant_folding=True,
        input_names=["face_input", "embedding_input"],
        output_names=["swapped_face"],
        dynamic_axes={
            "face_input": {0: "batch"},
            "embedding_input": {0: "batch"},
            "swapped_face": {0: "batch"},
        },
    )

    print(f"Model exported to {output}")


if __name__ == "__main__":
    parser = argparse.ArgumentParser()
    parser.add_argument("--checkpoint", required=True, help="Path to .pth checkpoint")
    parser.add_argument("--output", required=True, help="Output .onnx path")
    parser.add_argument(
        "--input-shape",
        default="1,3,128,128",
        help="Input tensor shape (batch,channels,height,width)",
    )
    parser.add_argument("--device", default="cpu", help="cpu or cuda")
    args = parser.parse_args()

    export_onnx(args.checkpoint, args.output, args.input_shape, args.device)
