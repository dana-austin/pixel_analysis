import qupath.lib.regions.ImagePlane
import qupath.lib.classifiers.pixel.PixelClassificationImageServer
import qupath.lib.scripting.QP
import qupath.lib.gui.scripting.QPEx
import javax.imageio.ImageIO

// Define the project and image
def imageData = getCurrentImageData()
if (imageData == null) {
    println "Error: No image data found! Please specify an image in QuPath."
    return
}

def classifier = loadPixelClassifier('/ix/jkofler/drj21/WMH Project Folders/LFBHE/classifiers/pixel_classifiers/LFBHE_Full_v1.json') // Load your classifier
if (classifier == null) {
    println "Error: Failed to load classifier!"
    return
}
def name = GeneralTools.getNameWithoutExtension(imageData.getServer().getMetadata().getName())

// Create output directory
def outputDir = buildFilePath("/ix/jkofler/drj21/WMH_Data_Folder/LFBHE_analysis/predx_tiles", name)
mkdirs(outputDir)

// Create PixelClassificationImageServer
def predictionServer = PixelClassifierTools.createPixelClassificationServer(imageData, classifier)
if (predictionServer == null) {
    println "Error: Failed to create PixelClassificationImageServer!"
    return
}

// Define tile size and downsample
def tileSize = 4096 // Tile size in pixels (e.g., 4096x4096)
def downsample = 1.0 // Full resolution (adjust as needed, e.g., 2.0 for half resolution)
def plane = ImagePlane.getDefaultPlane()

// Get image dimensions
def width = predictionServer.getWidth()
def height = predictionServer.getHeight()
def step = (int)(tileSize * downsample)
println "Image dimensions: ${width}x${height}, Tile size: ${tileSize}, Downsample: ${downsample}, Step: ${step}"

// Iterate over the image to export tiles
int tileCount = 0
for (int y = 0; y < height; y += step) {
    for (int x = 0; x < width; x += step) {
        // Adjust tile size for edge cases
        int currentTileWidth = Math.min(tileSize, (int)((width - x) / downsample))
        int currentTileHeight = Math.min(tileSize, (int)((height - y) / downsample))
        if (currentTileWidth <= 0 || currentTileHeight <= 0) {
            println "Skipping invalid tile at x=${x}, y=${y} (width=${currentTileWidth}, height=${currentTileHeight})"
            continue
        }

        // Define the region for the tile
        def region = RegionRequest.createInstance(predictionServer.getPath(), downsample, x, y, currentTileWidth, currentTileHeight, plane)
        
        // Read the tile as a BufferedImage
        def bufferedImage = predictionServer.readBufferedImage(region)
        if (bufferedImage == null) {
            println "Warning: Null image at x=${x}, y=${y} (region: ${region})"
            continue
        }
        
        // Define output file
        def outputFile = new File(outputDir, "${name}_tile_${x}_${y}.png")
        
        // Save the tile
        try {
            ImageIO.write(bufferedImage, "PNG", outputFile)
            tileCount++
            if (tileCount % 100 == 0) {
                println "Exported ${tileCount} tiles so far..."
            }
        } catch (Exception e) {
            println "Error writing tile at x=${x}, y=${y}: ${e.getMessage()}"
        }
    }
}

println "Tile export completed to: ${outputDir}, ${tileCount} tiles exported"
