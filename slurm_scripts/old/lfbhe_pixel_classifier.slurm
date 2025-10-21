#!/bin/bash
#SBATCH --job-name=write_lfbhe_predx_images_batch2_0_10
#SBATCH --nodes=1
#SBATCH --ntasks-per-node=1
#SBATCH --cpus-per-task=8
#SBATCH --mem=32G
#SBATCH --cluster=smp
#SBATCH --partition=smp
#SBATCH --mail-user=drj21@pitt.edu
#SBATCH --mail-type=END,FAIL
#SBATCH --time=3-10:00:00
#SBATCH --error=/ix/jkofler/drj21/SLURM/receipts/job.%J.err
#SBATCH --output=/ix/jkofler/drj21/SLURM/receipts/job.%J.out

# Change directory to the desired location
cd /ix/jkofler/drj21/scripts/QuPath/

# Run the executable with arguments
module load qupath/0.6.0

DATA_DIR="/ix/jkofler/drj21/WMH_Data_Folder/LFBHE_images"
OUTPUT_DIR="/ix/jkofler/drj21/WMH_Data_Folder/LFBHE_analysis/predx_tiles"

missing_slides=()
for file in "$DATA_DIR"/*.svs; do
    filename=$(basename "$file")
    slide_id="${filename%.*}"

    if [ ! -d "$OUTPUT_DIR/$slide_id" ]; then
        missing_slides+=("$slide_id")
    fi
done

echo "Found ${#missing_slides[@]} missing slides:"
printf '%s\n' "${missing_slides[@]}"

start_index=0
end_index=10
max_files=10
count=0

for file in "${missing_slides[@]}"; do
    ((count++))

    # Skip until start_index
    if [ "$count" -lt "$start_index" ]; then
        continue
    fi

    # Stop after end_index
    if [ "$count" -gt "$end_index" ]; then
        break
    fi
    
    filename=$(basename "$file")                  # e.g., slide123.svs
    slide_id="${filename%.*}"                    # Remove .svs to get slide ID

    # Skip if output for this slide already exists
    if [ -e "$OUTPUT_DIR/$slide_id" ]; then
        echo "Skipping $slide_id — already exists in predx_tiles"
        continue
    fi

    echo "Processing $slide_id"
    QuPath script /ix/jkofler/drj21/scripts/QuPath/crc_lfbhe_predx.groovy --image="$file"

    ((count++))
    if [ "$count" -ge "$max_files" ]; then
        break
    fi
done

crc-job-stats