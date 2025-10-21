#!/bin/bash
#SBATCH --job-name=write_lfbhe_predx_images_batch3
#SBATCH --nodes=1
#SBATCH --ntasks-per-node=1
#SBATCH --cpus-per-task=8
#SBATCH --mem=32G
#SBATCH --cluster=smp
#SBATCH --partition=smp
#SBATCH --mail-user=drj21@pitt.edu
#SBATCH --mail-type=END,FAIL
#SBATCH --time=1-00:00:00
#SBATCH --error=/ix/jkofler/drj21/SLURM/receipts/pixel_analysis/job.%J.err
#SBATCH --output=/ix/jkofler/drj21/SLURM/receipts/pixel_analysis/job.%J.out

# Change directory to the desired location
cd /ix/jkofler/drj21/scripts/QuPath/

# Run the executable with arguments
module load qupath/0.6.0

DATA_DIR="/ix/jkofler/drj21/WMH_Data_Folder/LFBHE_images"
OUTPUT_DIR="/ix/jkofler/drj21/WMH_Data_Folder/LFBHE_analysis/predx_tiles"

INCOMPLETE_CSV="/ix/jkofler/drj21/file_registries/incomplete_slides_20251005_084430.csv"

start_index=$1
end_index=$2
max_files=10
count=0

# Read slide IDs from CSV (skipping header)
slide_ids=($(tail -n +2 "$INCOMPLETE_CSV" | cut -d',' -f1))

total_slides=${#slide_ids[@]}
echo "Found $total_slides incomplete slides."
echo "Processing indices $start_index to $end_index."

for ((i=start_index; i<=end_index && i<total_slides; i++)); do
    slide_id="${slide_ids[$i]}"
    slide_path="$DATA_DIR/$slide_id.svs"

    if [ ! -f "$slide_path" ]; then
        echo "WARNING: Slide file not found for $slide_id"
        continue
    fi

    echo "Processing $slide_id ($((i+1))/$total_slides)..."
    QuPath script /ix/jkofler/drj21/scripts/QuPath/lfbhe_predx_remaining_tiles.groovy --image="$slide_path"

    ((count++))
    if [ "$count" -ge "$max_files" ]; then
        echo "Reached max_files limit ($max_files)."
        break
    fi
done

crc-job-stats