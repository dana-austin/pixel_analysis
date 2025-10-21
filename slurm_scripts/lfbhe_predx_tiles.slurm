#!/bin/bash
#SBATCH --job-name=lfbhe_predx_tiles_array
#SBATCH --nodes=1
#SBATCH --ntasks-per-node=1
#SBATCH --cpus-per-task=8
#SBATCH --mem=32G
#SBATCH --cluster=smp
#SBATCH --partition=smp
#SBATCH --mail-user=drj21@pitt.edu
#SBATCH --mail-type=END,FAIL
#SBATCH --time=2-00:00:00
#SBATCH --error=/ix/jkofler/drj21/SLURM/receipts/pixel_thresholder/job.%A_%a.err
#SBATCH --output=/ix/jkofler/drj21/SLURM/receipts/pixel_thresholder/job.%A_%a.out
#SBATCH --array=0-29   # 30 jobs, each handles 10 slides

# Change to scripts directory
cd /ix/jkofler/drj21/scripts/QuPath/

# Paths
DATA_DIR="/ix/jkofler/drj21/WMH_Data_Folder/LFBHE_images"
OUTPUT_DIR="/ix/jkofler/drj21/WMH_Data_Folder/LFBHE_analysis/predx_tiles"
INCOMPLETE_CSV="/ix/jkofler/drj21/file_registries/incomplete_slides_20251013_141249.csv"

# Number of slides per array task
SLIDES_PER_TASK=10

# --- Read slide IDs from CSV, skipping header ---
mapfile -t all_slides < <(tail -n +2 "$INCOMPLETE_CSV" | cut -d',' -f1)
total_slides=${#all_slides[@]}

# Compute start/end indices for this array task
start=$(( SLURM_ARRAY_TASK_ID * SLIDES_PER_TASK ))
end=$(( start + SLIDES_PER_TASK - 1 ))
if [ $end -ge $total_slides ]; then
    end=$(( total_slides - 1 ))
fi

echo "Array task $SLURM_ARRAY_TASK_ID processing slides $start to $end (total ${total_slides})"

# --- Loop over assigned slides ---
for i in $(seq $start $end); do
    slide_id="${all_slides[$i]}"
    [ -z "$slide_id" ] && continue

    slide_path="$DATA_DIR/$slide_id.svs"

    if [ ! -f "$slide_path" ]; then
        echo "WARNING: Slide file not found: $slide_id"
        continue
    fi

    echo "Processing $slide_id"
    # Load QuPath inside loop to ensure environment works for SLURM non-interactive job
    module load qupath/0.6.0
    QuPath script /ix/jkofler/drj21/scripts/QuPath/lfbhe_predx_remaining_tiles.groovy --image="$slide_path"
done

crc-job-stats
