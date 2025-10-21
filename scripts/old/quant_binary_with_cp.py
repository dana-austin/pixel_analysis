import cucim.clara # or cucim.io depending on version
from cucim import CuImage
import cupy as cp
import numpy as np
import pandas as pd
import os

def count_overlap(img_path1, img_path2):
    """
    Count overlapping white pixels between two binary images.
    """
    try:
        img1 = CuImage(img_path1)
        img2 = CuImage(img_path2)
    except Exception as e:
        print(f"Can't process: ({img_path1}, {img_path2}) because: {e}")
        return None

    width1, height1 = img1.resolutions['level_dimensions'][0]
    width2, height2 = img2.resolutions['level_dimensions'][0]
    if (width1 != width2) or (height1 != height2):
        print(f"Skipping {os.path.basename(img_path1)} / {os.path.basename(img_path2)} — dimensions do not match ({width1}x{height1} vs {width2}x{height2})")
        return None

    tile_size = 2048
    total_overlap = 0
    tiles_processed = 0

    for y in range(0, height1, tile_size):
        for x in range(0, width1, tile_size):
            w = min(tile_size, width1 - x)
            h = min(tile_size, height1 - y)

            tile1 = cp.asarray(img1.read_region((x, y), (w, h), level=0)[:, :, 0]) > 0
            tile2 = cp.asarray(img2.read_region((x, y), (w, h), level=0)[:, :, 0]) > 0
            
            tiles_processed += 1
            total_overlap += int(cp.sum(cp.logical_and(tile1, tile2)).item())
            print(f"Processed {tiles_processed} tiles, total overlap: {total_overlap}")
    
    return total_overlap

label = 'wm'
pos_pixel_directory = "/ix/jkofler/drj21/WMH_Data_Folder/LFBHE_analysis/binary_masks/"
mask_directory = f"/ix/jkofler/drj21/WMH_Data_Folder/LFBHE_analysis/roi_masks/{label}/"
results_dir = "/ix/jkofler/drj21/WMH_Data_Folder/LFBHE_analysis/wm_pixel_quant.csv"

results = []

for file in os.listdir(pos_pixel_directory):
    
    stem = file.split(".ome.tif")[0]

    pixel_path = f"{pos_pixel_directory}{stem}.ome.tif"
    roi_mask = f"{mask_directory}{stem}_{label}.ome.tiff"
    
    overlap_pixels = count_overlap(pixel_path, roi_mask)
    
    results.append({
        "slide_id": stem,
        "region": label,
        "pixel_quantity": overlap_pixels
    })

results_df = pd.DataFrame(results)
results_df.to_csv(results_dir, index=False)
print(f"Saved results for {len(results_df)} slides to {results_dir}")