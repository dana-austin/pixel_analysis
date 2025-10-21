import os
import json
import cupy as cp
import numpy as np
import pandas as pd
from cucim import CuImage
from shapely.geometry import shape, mapping
from shapely import affinity
import rasterio.features

def rasterize_roi(geojson_path, image_width, image_height, mpp):
    """
    Rasterize the polygons from a GeoJSON file into a binary mask.
    """
    with open(geojson_path) as f:
        annotations = json.load(f)
    
    # Convert GeoJSON polygons to Shapely objects
    polygons = [shape(feature['geometry']) for feature in annotations['features']]
    
    # Scale polygons from microns to pixels
    pixel_polygons = [
        affinity.scale(poly, xfact=1/mpp, yfact=1/mpp, origin=(0,0))
        for poly in polygons
    ]
    
    # Rasterize to a numpy array (uint8)
    shapes_and_values = [(mapping(polygon), 1) for polygon in pixel_polygons]
    mask_np = rasterio.features.rasterize(
        shapes_and_values,
        out_shape=(image_height, image_width),
        fill=0,
        dtype=np.uint8
    )
    
    return cp.asarray(mask_np)  # Move to GPU

def count_overlap_with_rasterized(positive_mask_path, roi_mask_cp, tile_size=1024):
    """
    Count overlapping pixels between positive pixel mask and a pre-rasterized ROI mask.
    """
    # Load positive pixel mask
    img = CuImage(positive_mask_path)
    width, height = img.resolutions['level_dimensions'][0]
    
    total_overlap = 0
    tiles_processed = 0
    
    for y in range(0, height, tile_size):
        for x in range(0, width, tile_size):
            w = min(tile_size, width - x)
            h = min(tile_size, height - y)
            
            # Read positive pixel mask tile
            tile = cp.asarray(img.read_region((x, y), (w, h), level=0))
            if tile.ndim == 3:
                tile = tile[..., 0]  # take first channel
            tile = tile > 0
            
            # Extract corresponding tile from pre-rasterized ROI
            roi_tile = roi_mask_cp[y:y+h, x:x+w] > 0
            
            # Compute overlap
            overlap = cp.logical_and(tile, roi_tile)
            total_overlap += int(cp.sum(overlap).item())
            tiles_processed += 1

            del tile, roi_tile, overlap
    
    print(f"Processed {tiles_processed} tiles, total overlap: {total_overlap}")
    
    cp._default_memory_pool.free_all_blocks()

    return total_overlap

# --- Parameters ---
label = 'wm'
pos_pixel_directory = "/mnt/WMH_Data_Folder/LFBHE_analysis/binary_masks/"
roi_directory = f"/mnt/WMH_Data_Folder/LFBHE_analysis/annotations/{label}/"
results_dir = "/mnt/WMH_Data_Folder/LFBHE_analysis/wm_pixel_quant.csv"

results = []

for file in os.listdir(pos_pixel_directory):
    stem = file.split(".ome.tif")[0]
    pixel_path = os.path.join(pos_pixel_directory, f"{stem}.ome.tif")
    roi_geojson_path = os.path.join(roi_directory, f"{stem}_{label}.geojson")
    
    if not os.path.exists(roi_geojson_path):
        print(f"Skipping {stem}: ROI geojson not found")
        continue
    
    # Open image to get dimensions and microns per pixel
    img = CuImage(pixel_path)
    width, height = img.resolutions['level_dimensions'][0]
    mpp = img.resolutions['level_downsamples'][0]
    
    # Rasterize ROI once
    roi_mask_cp = rasterize_roi(roi_geojson_path, width, height, mpp)
    
    # Count overlap
    overlap_pixels = count_overlap_with_rasterized(pixel_path, roi_mask_cp)
    
    results.append({
        "slide_id": stem,
        "region": label,
        "pixel_quantity": overlap_pixels
    })
    print(f"Processed {stem}")

# Save results
results_df = pd.DataFrame(results)
results_df.to_csv(results_dir, index=False)
print(f"Saved results for {len(results_df)} slides to {results_dir}")
