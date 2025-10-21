import qupath.fx.dialogs.FileChoosers
import qupath.lib.common.GeneralTools
import qupath.lib.images.servers.ImageServerProvider
import qupath.lib.images.servers.ImageServers
import qupath.lib.images.servers.SparseImageServer
import qupath.lib.images.writers.ome.OMEPyramidWriter
import qupath.lib.regions.ImageRegion
import qupath.lib.regions.RegionRequest
import qupath.lib.images.writers.ome.OMEPyramidWriter.CompressionType

import java.awt.image.BufferedImage
import javax.imageio.ImageIO
import java.util.regex.Pattern

import static qupath.lib.gui.scripting.QPEx.*

// Set to false to use directory-based file selection
boolean promptForFiles = false

// Slide ID for your tiles
String slideId = "100249"

// Base name for output file
String baseName = "Merged_image_${slideId}"

// Set to true if coordinates in filenames are tile indices (e.g., 0, 1, 2) rather than pixel coordinates
boolean useTileIndices = false // Matches your export script's pixel coordinates (e.g., 0, 4096, 8192)

File dir
List<File> files
if (promptForFiles) {
    files = FileChoosers.promptForMultipleFiles("Choose input files",
            FileChoosers.createExtensionFilter("PNG files", ".png"))
} else {
    // Specify the directory containing your tiles
    dir = new File("/ix/jkofler/drj21/WMH Data Folder/LFBHE_analysis/predx_tiles/slide_100249")
    // Verify directory exists
    if (!dir.exists() || !dir.isDirectory()) {
        print "ERROR: Directory does not exist or is not a directory: ${dir}"
        return
    }
    // Regex pattern to match your tile naming convention
    def pattern = Pattern.compile("slide_${slideId}_tile_(\\d+)_(\\d+)\\.png")
    files = dir.listFiles().findAll { it.isFile() && pattern.matcher(it.name).matches() }
}

if (!files) {
    print "No PNG files found for slide_${slideId}"
    return
}

// Verify file readability
def readableFiles = []
files.each { f ->
    if (!f.exists()) {
        print "ERROR: File does not exist: ${f}"
    } else if (!f.canRead()) {
        print "ERROR: Cannot read file: ${f}"
    } else {
        print "File ${f.name} is readable"
        readableFiles.add(f)
    }
}
if (readableFiles.isEmpty()) {
    print "ERROR: No readable files found"
    return
}
files = readableFiles

File fileOutput
if (promptForFiles) {
    fileOutput = FileChoosers.promptToSaveFile("Output file", null,
            FileChoosers.createExtensionFilter("OME-TIFF", ".ome.tif"))
} else {
    fileOutput = new File(dir, "${baseName}.ome.tif")
    int count = 1
    while (fileOutput.exists()) {
        fileOutput = new File(dir, "${baseName}-${count}.ome.tif")
        count++
    }
}
if (fileOutput == null) {
    print "No output file selected"
    return
}

// Parse image regions from filenames & create a sparse server
print "Parsing regions from ${files.size()} files..."
def builder = new SparseImageServer.Builder()
def minX = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE
def minY = Integer.MAX_VALUE, maxY = Integer.MIN_VALUE
def validTiles = 0
files.each { f ->
    def region = parseRegionFromFilename(f, slideId, useTileIndices)
    if (region == null) {
        print "WARN: Could not parse region for ${f}"
        return
    }
    // Track min/max coordinates
    minX = Math.min(minX, region.x)
    maxX = Math.max(maxX, region.x + region.width)
    minY = Math.min(minY, region.y)
    maxY = Math.max(maxY, region.y + region.height)
    def serverBuilder = ImageServerProvider.getPreferredUriImageSupport(BufferedImage.class, f.toURI().toString()).getBuilders().get(0)
    builder.jsonRegion(region, 1.0, serverBuilder)
    validTiles++
    println "Added tile ${f.name}: x=${region.x}, y=${region.y}, width=${region.width}, height=${region.height}"
}
if (validTiles == 0) {
    print "ERROR: No valid tiles were added to the server"
    return
}
int totalWidth = maxX - minX
int totalHeight = maxY - minY
print "Coordinate bounds: x=[${minX}, ${maxX}], y=[${minY}, ${maxY}]"
print "Output image size: width=${totalWidth}, height=${totalHeight}"
print "Building server..."
def server = builder.build()
server = ImageServers.pyramidalize(server, 1.0) // Single resolution
println "Server metadata: ${server.getMetadata()}"

// Verify server content at multiple regions
def lastTile = files.find { f ->
    def matcher = Pattern.compile("slide_${slideId}_tile_(\\d+)_(\\d+)\\.png").matcher(f.name)
    if (matcher.matches()) {
        return matcher.group(1).toInteger() == (maxX - minX - 4096) &&
               matcher.group(2).toInteger() == (maxY - minY - 4096)
    }
    return false
}
def lastImg = lastTile ? safeReadImage(lastTile) : null
def testRegions = [
    [0, 0, Math.min(4096, totalWidth), Math.min(4096, totalHeight)],
    [maxX - minX - (lastImg ? lastImg.width : 4096), maxY - minY - (lastImg ? lastImg.height : 4096), lastImg ? lastImg.width : 4096, lastImg ? lastImg.height : 4096],
    [totalWidth/2 as int, totalHeight/2 as int, Math.min(4096, totalWidth), Math.min(4096, totalHeight)]
]
testRegions.eachWithIndex { coords, i ->
    def (x, y, w, h) = coords
    def region = RegionRequest.createInstance(server.getPath(), 1.0, x, y, w, h)
    def testImg
    try {
        testImg = server.readBufferedImage(region)
    } catch (Exception e) {
        println "ERROR: Failed to read test region ${i} (x=${x}, y=${y}, ${w}x${h}): ${e.getMessage()}"
        return
    }
    println "Test region ${i} (x=${x}, y=${y}, ${w}x${h}) non-empty: ${testImg != null}"
    if (testImg != null) {
        // Save test region
        def testFile = new File(dir, "test_region_${i}.png")
        try {
            ImageIO.write(testImg, "PNG", testFile)
            println "Saved test region ${i} to ${testFile}"
        } catch (Exception e) {
            println "ERROR: Failed to save test region ${i}: ${e.getMessage()}"
        }
        // Check pixel values
        def raster = testImg.getRaster()
        boolean hasNonZero = false
        for (int py = 0; py < testImg.height; py++) {
            for (int px = 0; px < testImg.width; px++) {
                for (int b = 0; b < raster.numBands; b++) {
                    if (raster.getSample(px, py, b) != 0) {
                        hasNonZero = true
                        break
                    }
                }
            }
        }
        println "Test region ${i} has non-zero pixels: ${hasNonZero}"
    }
}
if (testRegions.every { coords ->
    def (x, y, w, h) = coords
    def region = RegionRequest.createInstance(server.getPath(), 1.0, x, y, w, h)
    def testImg
    try {
        testImg = server.readBufferedImage(region)
    } catch (Exception e) {
        return true // Treat error as empty
    }
    testImg == null || testImg.getRaster().getSamples(0, 0, testImg.width, testImg.height, 0, (int[])null).every { it == 0 }
}) {
    print "ERROR: All test regions are empty or black, check input tiles"
    return
}

// Write the OME-TIFF
long startTime = System.currentTimeMillis()
String pathOutput = fileOutput.getAbsolutePath()
try {
    new OMEPyramidWriter.Builder(server)
            .downsamples(1.0)            // Single resolution
            .tileSize(4096)              // Matches input tile size
            .channelsInterleaved()       // RGB brightfield
            .parallelize(false)          // Avoid threading issues
            .compression(CompressionType.LZW) // Compatible with QuPath 0.2.x
            .build()
            .writePyramid(pathOutput)
} catch (Exception e) {
    println "ERROR: Failed to write OME-TIFF: ${e.getMessage()}"
    return
}
long endTime = System.currentTimeMillis()
print("Image written to ${pathOutput} in ${GeneralTools.formatNumber((endTime - startTime)/1000.0, 1)} s")
server.close()

/**
 * Safely read an image with detailed error handling.
 * @param file image file
 * @return BufferedImage or null if reading fails
 */
static BufferedImage safeReadImage(File file) {
    try {
        def img = ImageIO.read(file)
        if (img == null) {
            print "ERROR: ImageIO.read returned null for ${file}"
            return null
        }
        return img
    } catch (Exception e) {
        print "ERROR: Could not read image ${file}: ${e.getMessage()}"
        return null
    }
}

/**
 * Parse an ImageRegion from the filename using the slide_<id>_tile_<x>_<y>.png convention.
 * @param file image file
 * @param slideId slide ID to match
 * @param useTileIndices if true, treat x,y as tile indices and multiply by tile dimensions
 * @param z index of z plane
 * @param t index of timepoint
 * @return ImageRegion or null if parsing fails
 */
static ImageRegion parseRegionFromFilename(File file, String slideId, boolean useTileIndices, int z = 0, int t = 0) {
    def pattern = Pattern.compile("slide_${slideId}_tile_(\\d+)_(\\d+)\\.png")
    def matcher = pattern.matcher(file.name)
    if (!matcher.matches()) {
        print "ERROR: No match for ${file.name}"
        return null
    }
    def img = safeReadImage(file)
    if (img == null) {
        return null
    }
    // Verify RGB format
    def colorType = img.colorModel.colorSpace.type
    def isRGB = colorType == java.awt.color.ColorSpace.TYPE_RGB
    print "Tile ${file.name}: colorType=${isRGB ? 'RGB' : colorType}, dimensions=${img.width}x${img.height}"
    if (!isRGB) {
        print "WARNING: Tile ${file.name} is not RGB, may cause rendering issues"
    }
    int width = img.width
    int height = img.height
    int x = matcher.group(1).toInteger()
    int y = matcher.group(2).toInteger()
    if (useTileIndices) {
        x *= width
        y *= height
    }
    print "Tile ${file.name}: x=${x}, y=${y}, width=${width}, height=${height}"
    return ImageRegion.createInstance(x, y, width, height, z, t)
}