import qupath.lib.images.writers.ome.OMEPyramidWriter
import qupath.lib.images.servers.ImageServer
import qupath.lib.projects.Projects
import qupath.lib.classifiers.pixel.PixelClassificationImageServer

// Load the classifier
def project = getProject()
def classifier = project.getPixelClassifiers().get('LFBHE_vHigh_v1')

// Get the current image & create the (dynamically calculated) classified image
def imageData = getCurrentImageData()
def server = new PixelClassificationImageServer(imageData, classifier)

// Define an output path & file extension (may also choose .png, .ome.tif or something else)
def path = buildFilePath(PROJECT_BASE_DIR, 'classification')
mkdirs(path)
def name = 'testVHigh2'
path = buildFilePath(path, name + '.ome.tiff')
def numThreads = 26

def outputDownsample = 2
def pyramidscaling = 4

// Set up the OMEPyramidWriter
def writer = new OMEPyramidWriter.Builder(server)
    .tileSize(256) // Define tile size (default is 256x256)
    //.scaledDownsampling(outputDownsample, pyramidscaling)
    .parallelize(numThreads) //Specify the number of threads
    .build()
    .writePyramid(path)