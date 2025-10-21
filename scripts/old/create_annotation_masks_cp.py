import cucim
from cucim import CuImage
import json
import sys
import numpy as np
import pyvips
from shapely.geometry import shape, mapping
from shapely.ops import transform
import rasterio.features
from PIL import Image
from shapely import affinity

image_path = sys.argv[1]
geojson_path = sys.argv[2]
mask_output_path = sys.argv[3]

# --- Open image with CuCIM ---
img = CuImage(image_path)
width, height = img.resolutions['level_dimensions'][0]  # Level 0
print(f"Image dimensions: {width} x {height}")
# For microns per pixel
mpp = img.resolutions['level_downsamples'][0]  # downsample relative to level 0
print(f'Image downsamples:{mpp}')

# --- Load GeoJSON annotations ---
with open(geojson_path) as f:
    annotations = json.load(f)

# --- Convert GeoJSON polygons to shapes ---
polygons = [shape(feature['geometry']) for feature in annotations['features']]

# Scale polygons from microns to pixels
pixel_polygons = [
    affinity.scale(poly, xfact=1/mpp, yfact=1/mpp, origin=(0,0))
    for poly in polygons
]

# --- Rasterize polygons to binary mask ---
shapes_and_values = [(mapping(polygon), 1) for polygon in pixel_polygons]

mask_np = rasterio.features.rasterize(
    shapes_and_values,
    out_shape=(height, width),
    fill=0,
    dtype=np.uint8
)

mask_np = mask_np * 255

# --- Save as pyramidal BigTIFF using PyVips ---
mask_vips = pyvips.Image.new_from_memory(
    mask_np.tobytes(),
    width,
    height,
    bands=1,
    format="uchar"
)

mask_vips.tiffsave(
    mask_output_path,
    tile=True,
    tile_width=256,
    tile_height=256,
    pyramid=True,
    compression="lzw",
    bigtiff=True
)

print(f"Pyramidal BigTIFF mask saved to {mask_output_path}")
