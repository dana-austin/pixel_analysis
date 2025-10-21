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
#SBATCH --time=3-10:00:00
#SBATCH --error=/ix/jkofler/drj21/SLURM/receipts/pixel_thresholder/job.%A_%a.err
#SBATCH --output=/ix/jkofler/drj21/SLURM/receipts/pixel_thresholder/job.%A_%a.out
#SBATCH --array=0-33   # 34 jobs, each handles 10 slides

cd /ix/jkofler/drj21/scripts/QuPath/
module load qupath/0.6.0

DATA_DIR="/ix/jkofler/drj21/WMH_Data_Folder/LFBHE_images"
OUTPUT_DIR="/ix/jkofler/drj21/WMH_Data_Folder/LFBHE_analysis/predx_tiles"
LIST_FILE="/ix/jkofler/drj21/scripts/missing_slides.txt"

# Create list of missing slides (only once before submitting array!)
if [ ! -f "$LIST_FILE" ]; then
    echo "Generating missing slides list..."
    > "$LIST_FILE"
    for file in "$DATA_DIR"/*.svs; do
        filename=$(basename "$file")
        slide_id="${filename%.*}"
        if [ ! -d "$OUTPUT_DIR/$slide_id" ]; then
            echo "$slide_id" >> "$LIST_FILE"
        fi
    done
fi

# Get 10-slide chunk for this array task
start=$(( SLURM_ARRAY_TASK_ID * 10 ))
end=$(( start + 9 ))

mapfile -t all_slides < "$LIST_FILE"
total_slides=${#all_slides[@]}

# Adjust end index if we’re at the end of the list
if [ $end -ge $total_slides ]; then
    end=$(( total_slides - 1 ))
fi

echo "Job $SLURM_ARRAY_TASK_ID processing slides $start to $end (total ${total_slides})"

for i in $(seq $start $end); do
    slide_id="${all_slides[$i]}"
    if [ -z "$slide_id" ]; then
        continue
    fi

    if [ -d "$OUTPUT_DIR/$slide_id" ]; then
        echo "Skipping $slide_id — already exists in predx_tiles"
        continue
    fi

    echo "Processing $slide_id"
    QuPath script /ix/jkofler/drj21/scripts/QuPath/crc_lfbhe_predx.groovy \
        --image="$DATA_DIR/$slide_id.svs"
done

crc-job-stats
