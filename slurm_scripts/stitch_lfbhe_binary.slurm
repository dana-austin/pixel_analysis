#!/bin/bash
#SBATCH --job-name=lfbhe_batch_thresholder
#SBATCH --nodes=1
#SBATCH --cpus-per-task=8
#SBATCH --mem=64G
#SBATCH --cluster=gpu
#SBATCH --partition=a100
#SBATCH --gres=gpu:1
#SBATCH --mail-user=drj21@pitt.edu
#SBATCH --mail-type=END,FAIL
#SBATCH --time=1-2:00:00
#SBATCH --error=/ix/jkofler/drj21/SLURM/receipts/pixel_thresholder/job.%A_%a.err
#SBATCH --output=/ix/jkofler/drj21/SLURM/receipts/pixel_thresholder/job.%A_%a.out
#SBATCH --array=0-50

# --- Setup environment ---
source activate /ix/jkofler/drj21/envs/cucim
echo "Using Python: $(which python)"
python -V
python -m pip show cupy || echo "cupy not found in this env"

# --- Directories ---
DATA_DIR="/ix/jkofler/drj21/WMH_Data_Folder/LFBHE_images"
OUTPUT_DIR="/ix/jkofler/drj21/WMH_Data_Folder/LFBHE_analysis/binary_masks"
mkdir -p "$OUTPUT_DIR"

# --- Collect all .svs files ---
mapfile -t all_slides < <(find "$DATA_DIR" -maxdepth 1 -type f -name "*.svs" -exec basename {} .svs \; | sort)
total_slides=${#all_slides[@]}

# --- Configuration ---
SLIDES_PER_TASK=10
start_index=$((SLURM_ARRAY_TASK_ID * SLIDES_PER_TASK))
end_index=$((start_index + SLIDES_PER_TASK - 1))
if [ $end_index -ge $total_slides ]; then
    end_index=$((total_slides - 1))
fi

echo "[$(date '+%H:%M:%S')] Task ${SLURM_ARRAY_TASK_ID}: processing slides $start_index–$end_index of $((total_slides-1))"

task_start=$(date +%s)

# --- Process each slide in this batch ---
for ((i=start_index; i<=end_index; i++)); do
    slide_id="${all_slides[$i]}"
    [ -z "$slide_id" ] && continue

    # Skip if output already exists
    if [ -e "$OUTPUT_DIR/${slide_id}.ome.tiff" ]; then
        echo "Skipping $slide_id — output already exists"
        continue
    fi

    echo "[$(date '+%H:%M:%S')] Processing $slide_id"
    start_time=$(date +%s)

    python3 stitch_binary_lfbhe.py "$slide_id"

    end_time=$(date +%s)
    elapsed=$((end_time - start_time))
    printf "Finished %s in %dm %ds\n" "$slide_id" $((elapsed/60)) $((elapsed%60))
done

task_end=$(date +%s)
task_elapsed=$((task_end - task_start))
printf "Task %s completed in %dm %ds\n" "$SLURM_ARRAY_TASK_ID" $((task_elapsed/60)) $((task_elapsed%60))

crc-job-stats
