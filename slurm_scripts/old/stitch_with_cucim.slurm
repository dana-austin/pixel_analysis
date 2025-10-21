#!/bin/bash
#SBATCH --job-name=eval
#SBATCH --nodes=1
#SBATCH --ntasks-per-node=1
#SBATCH --cpus-per-task=8
#SBATCH --mem=32G
#SBATCH --cluster=htc
#SBATCH --mail-user=drj21@pitt.edu
#SBATCH --mail-type=END,FAIL
#SBATCH --time=0-14:00:00
#SBATCH --error=/ix/jkofler/drj21/SLURM/receipts/job.%J.err
#SBATCH --output=/ix/jkofler/drj21/SLURM/receipts/job.%J.out

# Change directory to the desired location
cd /ix/jkofler/drj21/scripts/

# Run the executable with arguments
module load python/ondemand-jupyter-python3.10
conda activate /ix/jkofler/drj21/envs/cucim
python3 stitch_tiles_gpu.py

# Wrapper Script for Job Statistics
crc-job-stats