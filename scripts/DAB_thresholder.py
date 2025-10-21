import os 
import re
import cupy as cp
from cucim import CuImage
import numpy as np
from PIL import Image
import matplotlib.pyplot as plt
from cucim.skimage.transform import resize
import imageio.v2 as imageio
from skimage import io
from tqdm import tqdm
import pyvips
import openslide
import sys
from pathlib import Path

#Need to: module load cuda/11.8

def process_tile_gpu(tile_cp, threshold=0.4):
    """Isolate target color channel via deconvolution and mask OD > threshold on GPU (returns cp.ndarray)."""
    # Define stain vectors (normalized RGB for DAB brown and Hematoxylin blue)
    dab_vector = cp.array([0.448, 0.611, 0.653], dtype=cp.float32)
    green_vector = cp.array([0.786, 0.443, 0.431], dtype=cp.float32)
    red_vector = cp.array([0.397, 0.745, 0.535], dtype=cp.float32)
    hematoxylin_vector = cp.array([0.650, 0.704, 0.286], dtype=cp.float32)

    # Normalize RGB to [0, 1] and compute optical density (OD = -log10(RGB))
    tile_float = tile_cp.astype(cp.float32) / 255.0
    od = -cp.log10(cp.clip(tile_float, 1e-6, 1.0))  # Avoid log(0) with clip

    # Project OD onto DAB vector to isolate brown channel intensity
    dab_intensity = cp.dot(od, dab_vector)  # Equivalent to sum(od * dab_vector, axis=-1)

    # Create mask where DAB OD > threshold
    mask = (dab_intensity > threshold).astype(cp.uint8) * 255
    return mask  # Keep on GPU

def make_binary_slide_gpu(input_path, output_path, tile_size=4096, threshold=0.4, ome_tiff=False):
    """Process WSI in tiles → stitch binary mask on GPU → save with pyvips."""
    # Load slide with CuCIM
    slide = CuImage(input_path)
    width, height = slide.resolutions['level_dimensions'][0]  # Level 0
    print(f"Slide dimensions: {width} x {height}")

    # Allocate a full-slide mask on GPU
    stitched_gpu = cp.zeros((height, width), dtype=cp.uint8)

    # Process tiles
    for y in range(0, height, tile_size):
        for x in range(0, width, tile_size):
            w = min(tile_size, width - x)
            h = min(tile_size, height - y)
            
            # Read tile directly to CuPy array
            tile = slide.read_region(location=(x, y), size=(w, h), level=0)
            tile_cp = cp.asarray(tile)
            
            # Handle RGBA (keep RGB)
            if tile_cp.shape[2] == 4:
                tile_rgb = tile_cp[..., :3]
            else:
                tile_rgb = tile_cp

            # Process tile on GPU
            mask_tile_gpu = process_tile_gpu(tile_rgb, threshold)
            
            # Assign to stitched mask
            stitched_gpu[y:y+h, x:x+w] = mask_tile_gpu

    # Convert to NumPy for saving
    stitched_np = cp.asnumpy(stitched_gpu)

    # Save with pyvips as BigTIFF
    stitched_vips = pyvips.Image.new_from_memory(
        stitched_np.tobytes(),
        width,
        height,
        bands=1,
        format='uchar'
    )
    stitched_vips.tiffsave(
        output_path,
        tile=True,                     # enables tiling
        tile_width=256,                # typical tile size
        tile_height=256,
        pyramid=True,                  # build image pyramid
        compression="lzw",
        bigtiff=True
    )
    
    print(f"Saved binary mask to {output_path}")

# Example usage
if __name__ == "__main__":
    # SLURM script should loop through files with argv[1]
    file = sys.argv[1]
    output_dir = sys.argv[2]
    
    make_binary_slide_gpu(input_path=file, output_path=output_dir)
