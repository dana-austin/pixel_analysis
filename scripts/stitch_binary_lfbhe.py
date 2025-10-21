import os
import re
import sys
import cupy as cp
import json
from skimage import io
from cucim import CuImage
import cucim.skimage as cucim_skimage
import numpy as np
import tifffile
from PIL import Image
import pyvips

def stitch_tiles(slide_id, tile_dir, output_path, tile_size=256, ome_tiff=False):

    slide = CuImage(f'/ix/jkofler/drj21/WMH_Data_Folder/LFBHE_images/{slide_id}.svs')
    width, height = slide.resolutions['level_dimensions'][0]  # Level 0

    # Ensure output directory exists
    os.makedirs(os.path.dirname(output_path), exist_ok=True)

    # Find all tile files matching the naming convention
    tile_files = [f for f in os.listdir(tile_dir) if f.startswith(f"{slide_id}_tile_") and f.endswith('.png')]
    
    # Extract coordinates from filenames
    coords = []
    for f in tile_files:
        match = re.match(rf"{slide_id}_tile_(\d+)_(\d+)\.png", f)
        if match:
            x, y = int(match.group(1)), int(match.group(2))
            coords.append((x, y, f))
    
    if not coords:
        raise ValueError(f"No tiles found for slide_id {slide_id} in {tile_dir}")
    
    # Determine the dimensions of the final image
    output_shape = (height, width)
    
    # Initialize the output image on GPU
    stitched_gpu = cp.zeros(output_shape, dtype=cp.uint8)
    
    # Read and place each tile
    lfbhe_vector = cp.array([186, 213, 169], dtype=cp.uint8)
    for x, y, filename in coords:
        tile_path = os.path.join(tile_dir, filename)
        # Read tile and convert to RGB to handle palette images
        try:
            tile = Image.open(tile_path).convert('RGB')
            tile = np.array(tile)  # Convert to NumPy array
        except Exception as e:
            print(f"Error reading tile {filename}: {str(e)}")
            continue
        
        # Move to GPU
        tile_gpu = cp.asarray(tile)
        
        # Check tile dimensions
        tile_height, tile_width, _ = tile_gpu.shape
        if tile_height > tile_size or tile_width > tile_size:
            print(f"Warning: Tile {filename} has dimensions {tile_height}x{tile_width}, larger than expected {tile_size}x{tile_size}. Skipping.")
            continue
        
        # Create binary mask
        match = cp.all(tile_gpu == lfbhe_vector, axis=-1)
        match_mask = match.astype(cp.uint8) * 255
        
        # Calculate position in the output image
        start_y, start_x = y, x  # Direct mapping of coordinates
        end_y, end_x = start_y + tile_height, start_x + tile_width
        
        # Ensure slice does not exceed output image bounds
        if end_y > output_shape[0] or end_x > output_shape[1]:
            print(f"Warning: Tile {filename} at ({x}, {y}) exceeds output bounds {output_shape}. Skipping.")
            continue
        
        # Place tile in the correct position
        try:
            stitched_gpu[start_y:end_y, start_x:end_x] = match_mask
        except Exception as e:
            print(f"Error placing tile {filename}: {str(e)}")
            continue
    
    # Convert to NumPy for saving
    stitched_np = cp.asnumpy(stitched_gpu)

    # Use stitched dimensions
    height, width = stitched_np.shape

    # Save with pyvips as pyramidal BigTIFF
    stitched_vips = pyvips.Image.new_from_memory(
        stitched_np.tobytes(),
        width,
        height,
        bands=1,
        format="uchar"
    )
    stitched_vips.tiffsave(
        output_path,
        tile=True,
        tile_width=256,
        tile_height=256,
        pyramid=True,
        compression="lzw",
        bigtiff=True
    )

    print(f"Saved binary mask to {output_path}")

if __name__ == "__main__":
    slide_id = sys.argv[1]
    tile_dir = f"/ix/jkofler/drj21/WMH_Data_Folder/LFBHE_analysis/predx_tiles/{slide_id}"  # Directory with tiles
    output_path = f"/ix/jkofler/drj21/WMH_Data_Folder/LFBHE_analysis/binary_masks/{slide_id}.ome.tif"  # Output path
    tile_size = 4096  # Adjust based on your tile size
    ome_tiff = True  # Set to False for standard TIFF
    
    stitch_tiles(slide_id, tile_dir, output_path, tile_size, ome_tiff)