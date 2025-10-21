import os 
import re
import cupy as cp
from cucim.skimage import io
import numpy as np
import tifffile

def stitch_tiles(slide_id, tile_dir, output_path, tile_size=256, ome_tiff=False):
    """
    Stitch image tiles into a single TIFF or OME-TIFF image using CuCIM on GPU.
    
    Args:
        slide_id (str): Slide identifier (e.g., '100249').
        tile_dir (str): Directory containing tile images.
        output_path (str): Path to save the stitched image (e.g., 'output.tif').
        tile_size (int): Size of each tile (assuming square tiles).
        ome_tiff (bool): If True, save as OME-TIFF with basic metadata; else, standard TIFF.
    """
    # Find all tile files matching the naming convention
    tile_files = [f for f in os.listdir(tile_dir) if f.startswith(f"slide_{slide_id}_tile_") and f.endswith('.png')]
    
    # Extract coordinates from filenames
    coords = []
    for f in tile_files:
        match = re.match(rf"slide_{slide_id}_tile_(\d+)_(\d+)\.png", f)
        if match:
            x, y = int(match.group(1)), int(match.group(2))
            coords.append((x, y, f))
    
    if not coords:
        raise ValueError(f"No tiles found for slide_id {slide_id} in {tile_dir}")
    
    # Determine the dimensions of the final image
    max_x = max(x for x, _, _ in coords)
    max_y = max(y for _, y, _ in coords)
    # Calculate output size based on tile positions and tile size
    output_shape = ((max_y // tile_size + 1) * tile_size, (max_x // tile_size + 1) * tile_size, 3)  # Assuming RGB images
    
    # Initialize the output image on GPU
    stitched_image = cp.zeros(output_shape, dtype=cp.uint8)
    
    # Read and place each tile
    for x, y, filename in coords:
        tile_path = os.path.join(tile_dir, filename)
        # Read tile to GPU
        tile = io.imread(tile_path)
        tile_gpu = cp.asarray(tile)
        
        # Calculate position in the output image
        start_y, start_x = y, x  # Direct mapping of coordinates
        end_y, end_x = start_y + tile_size, start_x + tile_size
        
        # Place tile in the correct position
        stitched_image[start_y:end_y, start_x:end_x] = tile_gpu
    
    # Convert back to CPU for saving
    stitched_image_cpu = cp.asnumpy(stitched_image)
    
    if ome_tiff:
        # Save as OME-TIFF with basic metadata
        ome_metadata = {
            'Image': {
                'Name': f'Slide {slide_id}',
                'Pixels': {
                    'PhysicalSizeX': 1.0,  # Adjust as needed (e.g., microns per pixel)
                    'PhysicalSizeY': 1.0,
                    'PhysicalSizeXUnitwiget_column('PhysicalSizeX', 1.0),
                    'PhysicalSizeYUnit': 'micrometer',
                    'PhysicalSizeXUnit': 'micrometer',
                    'Type': 'uint8'
                }
            }
        }
        tifffile.imwrite(
            output_path,
            stitched_image_cpu,
            description=tifffile.ome_xml(**ome_metadata),
            metadata={'Software': 'CuCIM Stitching'}
        )
    else:
        # Save as standard TIFF
        io.imsave(output_path, stitched_image_cpu)
    
    print(f"Stitched image saved to {output_path}")

# Example usage
if __name__ == "__main__":
    slide_id = "100249"  # Example slide ID
    tile_dir = "/ix/jkofler/drj21/WMH Data Folder/LFBHE_analysis/predx_tiles/slide_100249"  # Directory with tiles
    output_path = "stitched_image.ome.tif"  # Output path
    tile_size = 4096  # Adjust based on your tile size
    ome_tiff = True  # Set to False for standard TIFF
    
    stitch_tiles(slide_id, tile_dir, output_path, tile_size, ome_tiff)