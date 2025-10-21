Steps for pixel quantification and analysis for WMH project

1. Create binary images the positive pixels of interest

    A. For LFB H&E images, the first step is to create mutli-class prediction images using QuPath
        a. This will help classifier LFB signal from hematoxylin signal, which a simple pixel thresholder could not accomplish
            1. Run crc_lfbhe_predx.groovy using the lfbhe_pixel_classifier.slurm (leave enough time for 1 image per 9 hours, range is typically 7-8.5 hours/images)
        b. QuPath can't write full-resolution prediction images well, so it's best to export 4096x4096 tiles from the prediction image and then stitch them back together using GPU-accelerated packages such as CuCIM and then write the image as a pyramidal ome.tiff using pyvips
            1. Run stitch_tiles_gpu.py using stitch_with_cucim.slurm (processes ~1 image/10 minutes)
    B. For all DAB images, use GPU-accelerated packages such as CUDA and CuCIM to create binary tiles for DAB-positive pixels
        a. It's too memory intensive to write full resolution images off the bat, so it's easier to write binary tiles as pngs and then stitch them back together, similarly to Part B for LFB H&E images
            1. Run binary_mask_DAB.py (processes ~X images/X minutes)
            2. Run stitch_tiles_gpu.py using stitch_with_cucim.slurm (processes ~1 image/10 minutes)
    C. For all dual-IHC images, use GPU-accelerated packages such as CUDA and CuCIM to create binary tiles for each chromogen, then stick tiles back together
            1. For red chromogen, run binary_mask_red.py (processes ~X images/X minutes)
            2. For green chromogen, run binary_mask_green.py (processes ~X images/X minutes)
            3. Run stitch_tiles_gpu.py using stitch_with_cucim.slurm (processes ~1 image/10 minutes)

2. Quantify positive pixels in regions of interest

    1. Outline white and gray matter for each image in QuPath, if not done already
    2. Create white matter depth ROIs
        1. Run XXXX.py using the XXX.slurm script
    3. Create periventricular depths ROIs
        1. Roughly draw periventricular line in QuPath for all images if not done already
        2. Run XXXX.py using the XXX.slurm script
    4. Create WMH ROIs
        1. Create WMH annotation using DSA tool onto LFB H&E image, if not done already
        2. Position WMH annotation tool onto digital image
            A. If LFB H&E image, you can directly place the annotation on the image
                1. Trim the WMH to the bounds of the white matter using XXXX.py with XXXX.slurm
            B. If image is not LFB H&E, transpose the WMH annotation
                1. Find the alignment parameters between the current section and it's serial LFB H&E section using XXX.py using XXX. slurm
                2. Transform the WMH annotation for your current section using XXX.py using XXX.slurm
                3. Trim the WMH to the bound of the white matter using XXXX.py using XXXX.slurm
        3. Create WMH ROIs using XXX.py script using XXX.slurm
    5. Run single-channel pixel analyses
        1. For density metrics, run XXXX.py using XXXX.slurm
        2. For homoskedasticty metrics, run XXX.py using XXX.slurm
    6. Run comparative pixel analyses between 2 stains from 2 serial sections
        1. For average correlation per tile per ROI, run XXXX.py using XXXX.slurm
