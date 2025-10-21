import qupath.lib.regions.ImagePlane
import qupath.lib.classifiers.pixel.PixelClassificationImageServer
import qupath.lib.scripting.QP
import qupath.lib.images.*
import qupath.lib.objects.*
import javax.imageio.ImageIO
import java.util.regex.Matcher
import java.util.regex.Pattern

// --- Load image and classifier ---
def imageData = getCurrentImageData()
if (imageData == null) {
    println "Error: No image data found!"
    return
}

def classifier = loadPixelClassifier('/ix/jkofler/drj21/WMH Project Folders/LFBHE/classifiers/pixel_classifiers/LFBHE_Full_v1.json')
if (classifier == null) {
    println "Error: Failed to load classifier!"
    return
}

def name = GeneralTools.stripExtension(imageData.getServer().getMetadata().getName())
def outputDir = buildFilePath("/ix/jkofler/drj21/WMH_Data_Folder/LFBHE_analysis/predx_tiles", name)
mkdirs(outputDir)

// --- Create PixelClassificationImageServer ---
def predictionServer = PixelClassifierTools.createPixelClassificationServer(imageData, classifier)
if (predictionServer == null) {
    println "Error: Failed to create PixelClassificationImageServer!"
    return
}

// --- Tile parameters ---
def tileSize = 4096
def downsample = 1.0
def plane = ImagePlane.getDefaultPlane()
def width = predictionServer.getWidth()
def height = predictionServer.getHeight()
def step = (int)(tileSize * downsample)
println "Image dimensions: ${width}x${height}, Tile size: ${tileSize}, Step: ${step}"

// --- Identify already existing tiles ---
def existingTiles = new HashSet<String>()
def coordPattern = ~/.*_tile_(\d+)_(\d+)\.png/
def outputFolderFile = new File(outputDir)
if (outputFolderFile.exists()) {
    outputFolderFile.eachFile { f ->
        Matcher m = coordPattern.matcher(f.getName())
        if (m.matches()) {
            def x = m.group(1) as Integer
            def y = m.group(2) as Integer
            existingTiles.add("${x}_${y}")
        }
    }
}
println "Found ${existingTiles.size()} existing tiles — will skip these."

// --- Export missing tiles ---
int tileCount = 0
int skipped = 0
for (int y = 0; y < height; y += step) {
    for (int x = 0; x < width; x += step) {

        // Build the coordinate key based on the tile naming pattern
        def coordKey = "${x}_${y}"

        // Skip if this tile already exists
        if (existingTiles.contains(coordKey)) {
            skipped++
            continue
        }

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
        def bufferedImage = predictionServer.readRegion(region)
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
            bufferedImage.flush()
            bufferedImage = null
            if (tileCount % 100 == 0) {
                println "Exported ${tileCount} tiles so far..."
                System.gc()
            }
        } catch (Exception e) {
            println "Error writing tile at x=${x}, y=${y}: ${e.getMessage()}"
        }
    }
}

println "Tile export completed to: ${outputDir}"
println "Exported ${tileCount} tiles (skipped ${skipped} existing tiles)"
