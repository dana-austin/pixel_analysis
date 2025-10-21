#!/bin/bash
#SBATCH --job-name=stitch-lfbhe-tiles
#SBATCH --nodes=1
#SBATCH --ntasks-per-node=1
#SBATCH --cluster=gpu
#SBATCH --partition=l40s
#SBATCH --mail-user=drj21@pitt.edu
#SBATCH --mail-type=END,FAIL
#SBATCH --time=1-00:00:00
#SBATCH --gres=gpu:1
#SBATCH --error=/ix/jkofler/drj21/SLURM/receipts/job.%J.err
#SBATCH --output=/ix/jkofler/drj21/SLURM/receipts/job.%J.out

# Activate Environment
source activate /ix/jkofler/drj21/envs/cucim

nvidia-smi

# Change directory to the desired location
cd /ix/jkofler/drj21/scripts/QuPath

# Run the executable with arguments
python3 stitch_with_cucim.py

# Wrapper Script for Job Statistics
crc-job-stats
