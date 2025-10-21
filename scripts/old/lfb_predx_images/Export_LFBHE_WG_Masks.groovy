downsample = 4

def imageName = GeneralTools.stripExtension(getCurrentImageData().getServer().getMetadata().getName())
def imageData = getCurrentImageData()

// Define output path (relative to project)
def outputDir = buildFilePath('/ix/jkofler/drj21/WMH Project Folder/LFBHE Pos Pixels/Pos Pixels', 'WG Masks')
mkdirs(outputDir)
def name = GeneralTools.getNameWithoutExtension(imageData.getServer().getMetadata().getName())
def path = buildFilePath(outputDir, name + "_WG.png")



def annotationLabelServer = new LabeledImageServer.Builder(imageData)
    .backgroundLabel(0, ColorTools.WHITE) // Specify background label (usually 0 or 255)
    .addLabel('White Matter',1) //Each class requires a name and a number
    .addLabel('Gray Matter', 2)
    .downsample(downsample)    // Choose server resolution; this should match the resolution at which tiles are exported    
    .multichannelOutput(false) // If true, each label refers to the channel of a multichannel binary image (required for multiclass probability)
    .build()

// Write the image
writeImage(annotationLabelServer, path)
print("Done")