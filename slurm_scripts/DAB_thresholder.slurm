#!/bin/bash
#SBATCH --job-name=mag_batch_thresholder
#SBATCH --nodes=1
#SBATCH --cpus-per-task=8
#SBATCH --mem=64G
#SBATCH --cluster=gpu
#SBATCH --partition=l40s
#SBATCH --gres=gpu:1
#SBATCH --mail-user=drj21@pitt.edu
#SBATCH --mail-type=END,FAIL
#SBATCH --time=0-20:00:00
#SBATCH --error=/ix/jkofler/drj21/SLURM/receipts/pixel_thresholder/job.%J.err
#SBATCH --output=/ix/jkofler/drj21/SLURM/receipts/pixel_thresholder/job.%J.out

module load cuda/11.8
source activate /ix/jkofler/drj21/envs/cucim

# Set library path so pyvips can find libvips
export LD_LIBRARY_PATH=/ix/jkofler/drj21/envs/align/lib:$LD_LIBRARY_PATH

DATA_DIR="/ix/jkofler/drj21/WMH_Data_Folder/PLP_images"
OUTPUT_DIR="/ix/jkofler/drj21/WMH_Data_Folder/PLP_analysis/binary_masks"

mkdir -p "$OUTPUT_DIR"

# Start total timer
total_start=$(date +%s)

for file in "$DATA_DIR"/*.svs; do

    filename=$(basename "$file")                  # e.g., slide123.svs
    slide_id="${filename%.*}"                    # Remove .svs to get slide ID

    # Skip if output for this slide already exists
    if [ -e "$OUTPUT_DIR/$slide_id.ome.tiff" ]; then
        echo "Skipping $slide_id — already exists in binary_masks"
        continue
    fi

    echo "Processing $slide_id"

    # Start timer
    start_time=$(date +%s)
    
    python3 DAB_thresholder.py "$DATA_DIR/$slide_id.svs" "$OUTPUT_DIR/$slide_id.ome.tiff"

    # End timer
    end_time=$(date +%s)
    elapsed=$((end_time - start_time))

    # Convert to minutes and seconds
    minutes=$((elapsed / 60))
    seconds=$((elapsed % 60))
    echo "Finished $slide_id in ${minutes}m ${seconds}s"

done

# End total timer
total_end=$(date +%s)
total_elapsed=$((total_end - total_start))
total_minutes=$((total_elapsed / 60))
total_seconds=$((total_elapsed % 60))
echo "Total elapsed time for all slides: ${total_minutes}m ${total_seconds}s"

crc-job-stats