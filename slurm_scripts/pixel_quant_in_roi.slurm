#!/bin/bash
#SBATCH --job-name=lfb_pixel_quant
#SBATCH --nodes=1
#SBATCH --ntasks-per-node=1
#SBATCH --cpus-per-task=8
#SBATCH --mem=40G
#SBATCH --cluster=gpu
#SBATCH --partition=l40s
#SBATCH --gres=gpu:1
#SBATCH --mail-user=drj21@pitt.edu
#SBATCH --mail-type=END,FAIL
#SBATCH --time=0-5:00:00
#SBATCH --error=/ix/jkofler/drj21/SLURM/receipts/pixel_thresholder/job.%J.err
#SBATCH --output=/ix/jkofler/drj21/SLURM/receipts/pixel_thresholder/job.%J.out

module load singularity/4.3.2
module load squashfs/4.4

SIF="/ix/jkofler/drj21/singularity_containers/geo_cupy.sif"

singularity exec --nv --bind /ix/jkofler/drj21:/mnt "$SIF" \
    python3 /mnt/scripts/pixel_analysis/load_roi_and_count_pixels.py

# Wrapper Script for Job Statistics
crc-job-stats