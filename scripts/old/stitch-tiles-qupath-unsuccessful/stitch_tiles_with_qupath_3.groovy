import qupath.fx.dialogs.FileChoosers
import qupath.lib.common.GeneralTools
import qupath.lib.images.servers.ImageServerProvider
import qupath.lib.images.servers.ImageServers
import qupath.lib.images.servers.SparseImageServer
import qupath.lib.images.writers.ome.OMEPyramidWriter
import qupath.lib.regions.ImageRegion
import qupath.lib.regions.RegionRequest
import qupath.lib.images.servers.PixelType
import qupath.lib.images.servers.ImageChannel

import java.awt.image.BufferedImage
import javax.imageio.ImageIO
import java.util.regex.Pattern

// Set to true to prompt for files, false to use a directory
boolean promptForFiles = false

// Slide ID for your tiles (e.g., "100249")
String slideId = "100249"

// Base name for output file
String baseName = "Merged_image_${slideId}"

File dir
List<File> files
if (promptForFiles) {
    files = FileChoosers.promptForMultipleFiles("Choose input files",
            FileChoosers.createExtensionFilter("PNG files", ".png"))
} else {
    // Specify the directory containing your tiles
    dir = new File("/ix/jkofler/drj21/WMH Data Folder/LFBHE_analysis/predx_tiles/slide_100249")
    // Regex pattern to match your tile naming convention
    def pattern = Pattern.compile("slide_${slideId}_tile_(\\d+)_(\\d+)\\.png")
    files = dir.listFiles().findAll { it.isFile() && pattern.matcher(it.name).matches() }
}

if (!files) {
    print "No PNG files found for slide_${slideId}"
    return
}

File fileOutput
if (promptForFiles) {
    fileOutput = FileChoosers.promptToSaveFile("Output file", null,
            FileChoosers.createExtensionFilter("OME-TIFF", ".ome.tif"))
} else {
    // Ensure unique output name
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
files.each { f -> // Changed from parallelStream to avoid threading issues
    def region = parseRegionFromFilename(f, slideId)
    if (region == null) {
        print "WARN: Could not parse region for ${f}"
        return
    }
    def serverBuilder = ImageServerProvider.getPreferredUriImageSupport(BufferedImage.class, f.toURI().toString()).getBuilders().get(0)
    builder.jsonRegion(region, 1.0, serverBuilder)
    println "Added tile ${f.name}: x=${region.x}, y=${region.y}, width=${region.width}, height=${region.height}"
}
print "Building server..."
def server = builder.build()

// Calculate total image dimensions for verification
int maxX = files.collect { f ->
    def matcher = Pattern.compile("slide_${slideId}_tile_(\\d+)_(\\d+)\\.png").matcher(f.name)
    if (matcher.matches()) return matcher.group(1).toInteger()
    return 0
}.max() ?: 0
int maxY = files.collect { f ->
    def matcher = Pattern.compile("slide_${slideId}_tile_(\\d+)_(\\d+)\\.png").matcher(f.name)
    if (matcher.matches()) return matcher.group(2).toInteger()
    return 0
}.max() ?: 0
def lastTile = files.find { f ->
    def matcher = Pattern.compile("slide_${slideId}_tile_(\\d+)_(\\d+)\\.png").matcher(f.name)
    if (matcher.matches()) {
        return matcher.group(1).toInteger() == maxX && matcher.group(2).toInteger() == maxY
    }
    return false
}
def lastImg = lastTile ? ImageIO.read(lastTile) : null
int totalWidth = lastImg ? (maxX + lastImg.width) : (maxX + 4096)
int totalHeight = lastImg ? (maxY + lastImg.height) : (maxY + 4096)
println "Estimated total image size: ${totalWidth}x${totalHeight}"

// Set explicit metadata for the server (compatible with older QuPath versions)
def metadata = new ImageServerMetadata(
    server.getPath(),
    totalWidth,
    totalHeight,
    3, // 3 channels for RGB
    1, // nZ
    1, // nT
    PixelType.UINT8,
    [ImageChannel.getInstance("Red", 0xFF0000),
     ImageChannel.getInstance("Green", 0x00FF00),
     ImageChannel.getInstance("Blue", 0x0000FF)],
    1.0, // pixelWidth
    1.0, // pixelHeight
    ImageServerMetadata.PixelCalibration.UNSET,
    ImageServerMetadata.PixelCalibration.UNSET
)
server = new SparseImageServer(server.getRegions(), server.getPath(), metadata, server.getTileRequestManager())
server = ImageServers.pyramidalize(server)
println "Server metadata: ${server.getMetadata()}"

// Verify server content at multiple regions
def testRegions = [
    [0, 0, Math.min(4096, totalWidth), Math.min(4096, totalHeight)],
    [maxX, maxY, lastImg ? lastImg.width : 4096, lastImg ? lastImg.height : 4096],
    [totalWidth/2 as int, totalHeight/2 as int, Math.min(4096, totalWidth), Math.min(4096, totalHeight)]
]
testRegions.eachWithIndex { coords, i ->
    def (x, y, w, h) = coords
    def region = RegionRequest.createInstance(server.getPath(), 1.0, x, y, w, h)
    def testImg = server.readBufferedImage(region)
    println "Test region ${i} (x=${x}, y=${y}, ${w}x${h}) non-empty: ${testImg != null}"
    if (testImg != null) {
        // Save test region for inspection
        ImageIO.write(testImg, "PNG", new File(dir, "test_region_${i}.png"))
        println "Saved test region ${i} to ${dir}/test_region_${i}.png"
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

// Write the OME-TIFF
long startTime = System.currentTimeMillis()
String pathOutput = fileOutput.getAbsolutePath()
new OMEPyramidWriter.Builder(server)
        .downsamples(server.getPreferredDownsamples())
        .tileSize(4096)              // Match export tile size
        .channelsInterleaved()       // RGB tiles from regular ImageServer
        .parallelize(false)          // Disable parallel writing to avoid threading issues
        .compressed()                // Use lossy compression to reduce memory demands
        .build()
        .writePyramid(pathOutput)
long endTime = System.currentTimeMillis()
print("Image written to ${pathOutput} in ${GeneralTools.formatNumber((endTime - startTime)/1000.0, 1)} s")
server.close()

/**
 * Parse an ImageRegion from the filename using the slide_<id>_tile_<x>_<y>.png convention.
 * @param file image file
 * @param slideId slide ID to match
 * @param z index of z plane
 * @param t index of timepoint
 * @return ImageRegion or null if parsing fails
 */
static ImageRegion parseRegionFromFilename(File file, String slideId, int z = 0, int t = 0) {
    def pattern = Pattern.compile("slide_${slideId}_tile_(\\d+)_(\\d+)\\.png")
    def matcher = pattern.matcher(file.name)
    if (!matcher.matches()) {
        println "Filename ${file.name} does not match expected pattern"
        return null
    }
    int x = matcher.group(1).toInteger()
    int y = matcher.group(2).toInteger()
    
    // Get actual image dimensions
    def img = ImageIO.read(file)
    if (img == null) {
        println "Failed to read image: ${file.name}"
        return null
    }
    int width = img.width
    int height = img.height
    
    println "Parsed ${file.name}: x=${x}, y=${y}, width=${width}, height=${height}"
    return ImageRegion.createInstance(x, y, width, height, z, t)