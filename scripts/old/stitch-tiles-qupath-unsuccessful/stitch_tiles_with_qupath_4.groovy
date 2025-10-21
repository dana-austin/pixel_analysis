import qupath.lib.common.GeneralTools
import qupath.lib.images.servers.ImageServerProvider
import qupath.lib.images.servers.ImageServers
import qupath.lib.images.servers.SparseImageServer
import qupath.lib.images.writers.ome.OMEPyramidWriter
import qupath.lib.regions.ImageRegion
import qupath.fx.dialogs.FileChoosers

import java.awt.image.BufferedImage
import java.util.regex.Pattern
import javax.imageio.ImageIO

import static qupath.lib.gui.scripting.QPEx.*

// Set to false to use directory-based file selection
boolean promptForFiles = false

// Slide ID for your tiles
String slideId = "100249"

// Base name for output file
String baseName = "Merged_image_${slideId}"

// Set to true if coordinates in filenames are tile indices (e.g., 0, 1, 2) rather than pixel coordinates (e.g., 12288, 32768)
boolean useTileIndices = false // Change to true if coordinates are indices

File dir
List<File> files
if (promptForFiles) {
    files = FileChoosers.promptForMultipleFiles("Choose input files",
            FileChoosers.createExtensionFilter("PNG files", ".png"))
} else {
    // Specify the directory containing your tiles
    dir = new File("/ix/jkofler/drj21/WMH Data Folder/LFBHE_analysis/predx_tiles/slide_100249") // Replace with your tile directory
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
files.parallelStream().forEach { f ->
    def region = parseRegionFromFilename(f, slideId)
    if (region == null) {
        print "WARN: Could not parse region for ${f}"
        return
    }
    // Track min/max coordinates for debugging
    minX = Math.min(minX, region.x)
    maxX = Math.max(maxX, region.x + region.width)
    minY = Math.min(minY, region.y)
    maxY = Math.max(maxY, region.y + region.height)
    def serverBuilder = ImageServerProvider.getPreferredUriImageSupport(BufferedImage.class, f.toURI().toString()).getBuilders().get(0)
    builder.jsonRegion(region, 1.0, serverBuilder)
}
print "Coordinate bounds: x=[${minX}, ${maxX}], y=[${minY}, ${maxY}]"
print "Output image size: width=${maxX - minX}, height=${maxY - minY}"
print "Building server..."
def server = builder.build()
server = ImageServers.pyramidalize(server)

long startTime = System.currentTimeMillis()
String pathOutput = fileOutput.getAbsolutePath()
new OMEPyramidWriter.Builder(server)
        .downsamples(1.0, 2.0, 4.0, 8.0) // Explicit downsamples for consistency
        .tileSize(4096)                 // Matches input tile size
        .channelsInterleaved()          // Suitable for RGB brightfield
        .parallelize()                  // Parallel tile requests
        .losslessCompression()          // Suitable for brightfield
        .build()
        .writePyramid(pathOutput)
long endTime = System.currentTimeMillis()
print("Image written to ${pathOutput} in ${GeneralTools.formatNumber((endTime - startTime)/1000.0, 1)} s")
server.close()

static ImageRegion parseRegionFromFilename(File file, String slideId, int z = 0, int t = 0) {
    def pattern = Pattern.compile("slide_${slideId}_tile_(\\d+)_(\\d+)\\.png")
    def matcher = pattern.matcher(file.name)
    if (!matcher.matches()) {
        print "ERROR: No match for ${file.name}"
        return null
    }
    def img = ImageIO.read(file)
    if (img == null) {
        print "ERROR: Could not read image ${file}"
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
    // Adjust for tile indices if needed
    //if (binding.hasVariable('useTileIndices') && useTileIndices) {
     //   x *= width
      //  y *= height
   // }
    print "Tile ${file.name}: x=${x}, y=${y}, width=${width}, height=${height}"
    return ImageRegion.createInstance(x, y, width, height, z, t)
}