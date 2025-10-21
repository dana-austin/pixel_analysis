#!/bin/bash
#SBATCH --job-name=stich_tiles
#SBATCH --nodes=1
#SBATCH --ntasks-per-node=1
#SBATCH --cpus-per-task=8
#SBATCH --mem=64G
#SBATCH --cluster=htc
#SBATCH --mail-user=drj21@pitt.edu
#SBATCH --mail-type=END,FAIL
#SBATCH --time=0-8:00:00
#SBATCH --error=/ix/jkofler/drj21/SLURM/receipts/job.%J.err
#SBATCH --output=/ix/jkofler/drj21/SLURM/receipts/job.%J.out

# Change directory to the desired location
cd /ix/jkofler/drj21/scripts/QuPath/

# Run the executable with arguments
module load qupath/0.5.1
QuPath script /ix/jkofler/drj21/scripts/QuPath/export_lfbhe_predx_ometif.groovy --image=/ix/jkofler/drj21/"WMH Data Folder"/LFBHE_images/slide_100249.svs 

# Wrapper Script for Job Statistics
crc-job-stats