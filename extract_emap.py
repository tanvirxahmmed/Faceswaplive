# Extract EMAP matrix from INSwapper ONNX model
#
# The EMAP is stored as the last graph initializer in inswapper_128.onnx.
# Run: python extract_emap.py
# Output: emap.bin (place in app/src/main/assets/)

import onnx
import numpy as np
import sys

MODEL_PATH = sys.argv[1] if len(sys.argv) > 1 else "inswapper_128.onnx"
OUTPUT_PATH = sys.argv[2] if len(sys.argv) > 2 else "emap.bin"

def extract_emap(model_path: str, output_path: str):
    graph = onnx.load(model_path).graph
    initializers = graph.initializer

    if not initializers:
        print("No initializers found in model!")
        sys.exit(1)

    # EMAP is the last initializer (512x512 transformation matrix)
    emap_tensor = initializers[-1]
    emap = onnx.numpy_helper.to_array(emap_tensor)
    print(f"EMAP shape: {emap.shape}")
    print(f"EMAP dtype: {emap.dtype}")

    emap.astype(np.float32).tofile(output_path)
    print(f"EMAP saved to {output_path} ({emap.nbytes} bytes)")

if __name__ == "__main__":
    extract_emap(MODEL_PATH, OUTPUT_PATH)
