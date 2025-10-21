def imageData = getCurrentImageData()

// Define output path (relative to project)
def outputDir = buildFilePath('/ix/jkofler/drj21/WMH Master Folder/LFBHE Pos Pixels/Pos Pixels')
mkdirs(outputDir)
def name = GeneralTools.stripExtension(imageData.getServer().getMetadata().getName())
def path = buildFilePath(outputDir, name + "-LFBHE.png")

writePredictionImage('LFBHE_MultiClass_v4_High', path)
