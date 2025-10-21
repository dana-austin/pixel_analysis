import re
import csv
from pathlib import Path
from datetime import datetime
import os
import sys
import io
import random
import numpy as np
import cv2
from PIL import Image
import large_image
import openslide

def process_tile_gpu(tile, chromogen, threshold=0.4):
    """
    Isolate target color channel via deconvolution and mask OD > threshold on GPU.
    Returns a binary CuPy mask (1 for positive pixels).
    """
    # Define stain vectors
    stain_vectors = {
        "dab": np.array([0.448, 0.611, 0.653], dtype=np.float32),
        "green": np.array([0.786, 0.443, 0.431], dtype=np.float32),
        "red": np.array([0.397, 0.745, 0.535], dtype=np.float32),
        "hematoxylin": np.array([0.650, 0.704, 0.286], dtype=np.float32),
    }
    target_rgb = stain_vectors[chromogen]

    # Drop alpha channel if present
    if tile.shape[2] == 4:
        tile = tile[:, :, :3]

    # Convert to CuPy and normalize
    tile_gpu = np.asarray(tile, dtype=np.float32) / 255.0
    od = -np.log10(np.clip(tile_gpu, 1e-6, 1.0))  # Optical density

    # Project onto chromogen vector
    pixel_intensity = np.tensordot(od, target_rgb, axes=([2], [0]))

    # Threshold to binary mask
    mask = (pixel_intensity > threshold).astype(np.uint8) * 255
    return mask

def get_random_tile(image_path, tile_width, tile_height):
    """Extract a random tile from a large image."""
    source = large_image.open(image_path)
    metadata = source.getMetadata()
    img_width = metadata['sizeX']
    img_height = metadata['sizeY']

    x_start = random.randint(0, img_width - tile_width)
    y_start = random.randint(0, img_height - tile_height)

    tile, _ = source.getRegion(
        region=dict(left=x_start, top=y_start, width=tile_width, height=tile_height),
        format=large_image.tilesource.TILE_FORMAT_NUMPY,
        encoding=None,  # keep raw values
        output=dict(maxWidth=None, maxHeight=None)
    )

    # Convert to RGB if necessary
    if tile.ndim == 2:  # grayscale → RGB
        tile = np.stack([tile]*3, axis=-1)
    elif tile.shape[2] == 4:  # RGBA → RGB
        tile = tile[:, :, :3]

    return tile

def get_random_tile_openslide(slide_path, tile_w, tile_h):
    slide = openslide.OpenSlide(slide_path)
    W, H = slide.level_dimensions[0]

    x = np.random.randint(0, W - tile_w)
    y = np.random.randint(0, H - tile_h)

    # Read region at level 0
    region = slide.read_region((x, y), 0, (tile_w, tile_h))  # PIL RGBA
    region = np.array(region)  # shape (H, W, 4), uint8

    # Drop alpha channel manually
    tile = region[:, :, :3]  # still uint8

    # Optionally convert to float32 and normalize to [0,1] for processing
    tile_float = tile.astype(np.float32) / 255.0

    slide.close()
    return tile  # still uint8, shape (H,W,3)

def make_binary_tile(tile, output_path, chromogen, threshold=0.4):
    """Process tile, save binary mask."""
    mask = process_tile_gpu(tile, chromogen, threshold)

    os.makedirs(output_path, exist_ok=True)
    out_file = os.path.join(output_path, f"binary_tile_{chromogen}.png")
    cv2.imwrite(out_file, mask)
    print(f"Saved binary mask: {out_file}")


# Example usage
if __name__ == "__main__":
    file = sys.argv[1]   # large image file path
    output_dir = sys.argv[2]  # output directory
    chromogen = sys.argv[3]   # e.g. "dab"

    tile_width = 512
    tile_height = 512

    tile = get_random_tile_openslide(file, tile_width, tile_height)
    print(tile.shape, tile.dtype, tile.min(), tile.max())
    make_binary_tile(tile, output_dir, chromogen)
    tile_file = os.path.join(output_dir, f"binary_tile.png")
    cv2.imwrite(tile_file, tile)

    tile_vis = tile.copy()
    # Scale each channel independently to full 0–255
    for c in range(3):
        ch = tile[:,:,c]
        tile_vis[:,:,c] = ((ch - ch.min()) / (ch.max() - ch.min()) * 255).astype(np.uint8)

    cv2.imwrite("tile_rgb_scaled.png", cv2.cvtColor(tile_vis, cv2.COLOR_RGB2BGR))

def extract_incomplete_slides(log_file):
    """
    Parse a tile completeness log file and return slide IDs that are incomplete.
    """
    log_file = Path(log_file)
    if not log_file.exists():
        raise FileNotFoundError(f"Cannot find log file: {log_file}")

    incomplete_slides = []

    with open(log_file, 'r') as f:
        content = f.read()

    # Split log into sections for each slide
    slide_sections = re.split(r"--- Tile Completeness Check for slide (\d+) ---", content)

    # slide_sections looks like ['', '99364', '... text ...', '99365', '... text ...', ...]
    for i in range(1, len(slide_sections), 2):
        slide_id = slide_sections[i]
        slide_text = slide_sections[i + 1]

        # Extract completeness percentage
        match = re.search(r"Completeness:\s*([\d.]+)%", slide_text)
        if match:
            completeness = float(match.group(1))
            if completeness < 100:
                incomplete_slides.append((slide_id, completeness))
        else:
            # If no completeness line found, mark as incomplete
            incomplete_slides.append((slide_id, None))

    return incomplete_slides


def save_incomplete_slides_to_csv(incomplete_slides, output_path):
    """
    Save incomplete slide list to a CSV file.
    """
    output_path = Path(output_path)
    with open(output_path, 'w', newline='') as csvfile:
        writer = csv.writer(csvfile)
        writer.writerow(["slide_id", "completeness"])
        for slide_id, completeness in incomplete_slides:
            writer.writerow([f"slide_{slide_id}", f"{completeness:.2f}" if completeness is not None else "N/A"])
    print(f"✅ Saved incomplete slides to {output_path}")


if __name__ == "__main__":
    # Input log file
    log_path = "tile_completeness_report_2.txt"  # <-- change this to your actual file path

    # Output CSV file
    timestamp = datetime.now().strftime("%Y%m%d_%H%M%S")
    output_csv = f"incomplete_slides_{timestamp}.csv"

    # Run extraction
    incomplete = extract_incomplete_slides(log_path)

    if incomplete:
        print("\nIncomplete slides found:")
        for slide_id, comp in incomplete:
            if comp is not None:
                print(f"  slide_{slide_id} — {comp:.2f}% complete")
            else:
                print(f"  slide_{slide_id} — completeness not found")
        print(f"\nTotal incomplete slides: {len(incomplete)}")

        # Save to CSV
        save_incomplete_slides_to_csv(incomplete, output_csv)
    else:
        print("✅ All slides are complete!")

import os
import re
import math
from cucim import CuImage
from pathlib import Path

def check_tile_completeness(tile_folder, image_width, image_height, tile_size):
    """
    Check if all tiles exist for an image given its size and expected tile size.
    """
    tile_folder = Path(tile_folder)
    if not tile_folder.exists():
        raise FileNotFoundError(f"Tile folder not found: {tile_folder}")

    # Updated regex to match slide_<id>_tile_<x>_<y>
    coord_pattern = re.compile(r"slide_(\d+)_tile_(\d+)_(\d+)", re.IGNORECASE)

    found_coords = set()
    slide_id = None

    for file in tile_folder.iterdir():
        if not file.is_file():
            continue
        match = coord_pattern.search(file.stem)
        if match:
            slide_id, x, y = match.groups()
            x, y = int(x), int(y)
            found_coords.add((x, y))

    if slide_id is None:
        print(f" No valid tiles found in {tile_folder}")
        return

    # Calculate expected coordinates
    num_tiles_x = math.ceil(image_width / tile_size)
    num_tiles_y = math.ceil(image_height / tile_size)
    expected_coords = {(i * tile_size, j * tile_size)
                       for i in range(num_tiles_x)
                       for j in range(num_tiles_y)}

    # Compare
    missing = expected_coords - found_coords
    extra = found_coords - expected_coords
    completeness = 100 * (1 - len(missing) / len(expected_coords))

    print(f"\n--- Tile Completeness Check for slide {slide_id} ---")
    print(f"Tile folder: {tile_folder.name}")
    print(f"Image size: {image_width} x {image_height}")
    print(f"Tile size: {tile_size}")
    print(f"Expected tiles: {len(expected_coords)}")
    print(f"Found tiles: {len(found_coords)}")
    print(f"Missing tiles: {len(missing)}")
    print(f"Extra tiles: {len(extra)}")
    print(f"Completeness: {completeness:.2f}%")

    if missing:
        print("\nMissing tile coordinates (up to 10 shown):")
        for coord in sorted(list(missing))[:10]:
            print(f"  x{coord[0]}_y{coord[1]}")

    if extra:
        print("\nExtra/unexpected tiles (up to 10 shown):")
        for coord in sorted(list(extra))[:10]:
            print(f"  x{coord[0]}_y{coord[1]}")


# --- Main Loop ---
tile_size = 4096
image_directory = Path('/ix/jkofler/drj21/WMH_Data_Folder/LFBHE_images')
tile_root = Path('/ix/jkofler/drj21/WMH_Data_Folder/LFBHE_analysis/predx_tiles')

for folder in sorted(tile_root.iterdir()):
    if not folder.is_dir():
        print(f"Folder is empty: {folder}")
        continue

    slide_name = folder.name
    svs_path = image_directory / f"{slide_name}.svs"

    if not svs_path.exists():
        print(f"Missing .svs file for {slide_name}, skipping.")
        continue

    try:
        og_image = CuImage(str(svs_path))
        width, height = og_image.resolutions['level_dimensions'][0]
        check_tile_completeness(folder, width, height, tile_size)
    except Exception as e:
        print(f" Error processing {slide_name}: {e}")

