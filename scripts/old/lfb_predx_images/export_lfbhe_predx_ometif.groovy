import qupath.lib.images.writers.ome.OMEPyramidWriter
import qupath.lib.images.servers.ImageServer
import qupath.lib.projects.Projects
import qupath.lib.classifiers.pixel.PixelClassificationImageServer

// Define pixel classifier
def classifier = loadPixelClassifier('/ix/jkofler/drj21/WMH Project Folders/LFBHE/classifiers/pixel_classifiers/LFBHE_Full_v1.json') // Load your classifier

// Get the current image & create the (dynamically calculated) classified image
def imageData = getCurrentImageData()
def server = new PixelClassificationImageServer(imageData, classifier)

// Define an output path & file extension (may also choose .png, .ome.tif or something else)
def name = 'test_June30'
def path = buildFilePath("/ix/jkofler/drj21/WMH Data Folder/LFBHE_analysis/predx_tiles/full_images", name + '.ome.tiff')
mkdirs(path)

def outputDownsample = 1
def pyramidscaling = 4

// Set up the OMEPyramidWriter
def writer = new OMEPyramidWriter.Builder(server)
    .tileSize(256) // Define tile size (default is 256x256)
    .scaledDownsampling(outputDownsample, pyramidscaling)
    .parallelize(false) //Specify the number of threads
    .build()
    .writePyramid(path)