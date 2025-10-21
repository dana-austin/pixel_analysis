import os 
import re
import cupy as cp
from cucim import CuImage
import numpy as np
import tifffile
from PIL import Image
from skimage.io import imsave
import pyvips
from tifffile import imwrite
from tqdm import tqdm
import time

tile_dir = str("/ix/jkofler/drj21/WMH_Data_Folder/LFBHE_analysis/predx_tiles/")  # Directory with tiles
output_dir = str("/ix/jkofler/drj21/WMH_Data_Folder/LFBHE_analysis/predx_tiles/full_images/")  # Output path
tile_size = 4096  # Adjust based on your tile size
ome_tiff = True  # Set to False for standard TIFF

def stitch_tiles(slide_id, tile_folder, output_path, tile_size=4096, ome_tiff=False):

    # Find all tile files matching the naming convention
    tile_files = [f for f in os.listdir(tile_folder) if f.startswith(f"{slide_id}_tile_") and f.endswith('.png')]
    print(tile_dir)
    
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
    max_x = max(x for x, _, _ in coords)
    max_y = max(y for _, y, _ in coords)
    
    # Estimate output size, accounting for partial tiles
    output_height = ((max_y // tile_size) + 1) * tile_size
    output_width = ((max_x // tile_size) + 1) * tile_size
    output_shape = (output_height, output_width, 3)  # Assuming RGB images
    
    # Initialize the output image on GPU
    stitched_image = cp.zeros(output_shape, dtype=cp.uint8)
    
    # Read and place each tile
    for x, y, filename in coords:
        tile_path = os.path.join(tile_folder, filename)
        # Load PNG with PIL and convert to NumPy array
        img = Image.open(tile_path).convert("RGB")  # or "L" for grayscale
        np_img = np.array(img)
        
        # Convert to CuPy array
        tile_gpu = cp.asarray(np_img)
        
        # Get actual tile dimensions
        tile_height, tile_width = tile_gpu.shape[:2]
        
        # Calculate position in the output image
        start_y, start_x = y, x
        end_y = start_y + tile_height
        end_x = start_x + tile_width
        
        # Ensure the tile fits within the output image bounds
        if end_y > output_shape[0] or end_x > output_shape[1]:
            print(f"Warning: Tile {filename} exceeds output bounds at ({x}, {y}). Skipping.")
            continue
        
        # Assign tile to the exact region matching its size
        stitched_image[start_y:end_y, start_x:end_x] = tile_gpu[:tile_height, :tile_width]
    
    # Convert back to CPU for saving
    stitched_image_cpu = cp.asnumpy(stitched_image)

    #imwrite('output_2.tiff', stitched_image_cpu)

    return stitched_image_cpu

list_dir = os.listdir(tile_dir)

for slide_id in tqdm(list_dir, desc="Processing slides"):
    start_time = time.time()  # Record start time
    output_path = str(output_dir + slide_id + ".ome.tif")
    tile_folder = str(tile_dir + slide_id)
    if os.path.isfile(file_path):
        print(f"The file '{output_path}' exists.")
        continue
    else:
        print(f"Processing slide id: {slide_id}")
        img = stitch_tiles(slide_id, tile_folder, output_path, tile_size, ome_tiff)
        image = pyvips.Image.new_from_array(img)
        image.tiffsave(output_path, tile=True, pyramid=True, compression='deflate', bigtiff=True)
        end_time = time.time()  # Record end time
        elapsed_time = end_time - start_time  # Calculate elapsed time
        print(f"Completed slide id: {slide_id} in {elapsed_time:.2f} seconds")