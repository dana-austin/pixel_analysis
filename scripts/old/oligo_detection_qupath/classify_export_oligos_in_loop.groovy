import qupath.lib.objects.PathObjects
import qupath.lib.roi.ROIs
import qupath.lib.regions.ImagePlane
import qupath.lib.objects.utils.Tiler.Builder
import static qupath.lib.gui.scripting.QPEx.*

setColorDeconvolutionStains('{"Name" : "H-DAB modified", "Stain 1" : "Hematoxylin", "Values 1" : "0.83292 0.47195 0.28897", "Stain 2" : "DAB", "Values 2" : "-0.30398 -0.18299 0.93494", "Stain 3" : "Residual", "Values 3" : "0.13696 0.79877 0.58583", "Background" : " 255 255 255"}')

def imageData = getCurrentImageData()
def plane = getCurrentViewer().getImagePlane()
def server = imageData.getServer()
def hierarchy = getCurrentHierarchy()
int tileSize = 13000

int height = server.getHeight()
int width = server.getWidth()

int y_tiles = height/tileSize
int x_tiles = width/tileSize

println "Y tiles: ${y_tiles}"
println "X tiles: ${x_tiles}"

whiteAnnotation = getAnnotationObjects().find{it.getPathClass() == getPathClass("White Matter")}
whiteGeom = whiteAnnotation.getROI().getGeometry()

for (int y = 0; y < server.getHeight(); y += tileSize) {
    for (int x = 0; x < server.getWidth(); x += tileSize) {
        // Calculate tile width and height, accounting for edges
        int currentTileWidth = Math.min(tileSize, server.getWidth() - x)
        int currentTileHeight = Math.min(tileSize, server.getHeight() - y)
        //create tiles
        def roi = ROIs.createRectangleROI(x, y, tileSize, tileSize, plane)
        tile = PathObjects.createAnnotationObject(roi, getPathClass("Tile"))
        currentGeom = tile.getROI().getGeometry()
        
        //proces tile
        if (currentGeom.intersects(whiteGeom)){
            tileGeom = whiteGeom.intersection(currentGeom)
            
            //Create the new object
            tileROI = GeometryTools.geometryToROI(tileGeom, ImagePlane.getDefaultPlane())
            newTile = PathObjects.createAnnotationObject(tileROI, getPathClass("Tile") )
            addObject(newTile)
            selectObjects(newTile)
            
            print "Finding oligos in tile..."
            runPlugin('qupath.imagej.detect.cells.WatershedCellDetection', '{"detectionImageBrightfield":"Hematoxylin OD","requestedPixelSizeMicrons":0.5,"backgroundRadiusMicrons":30.0,"backgroundByReconstruction":true,"medianRadiusMicrons":0.4,"sigmaMicrons":3.2,"minAreaMicrons":2.0,"maxAreaMicrons":400.0,"threshold":0.06,"maxBackground":2.0,"watershedPostProcess":true,"excludeDAB":false,"cellExpansionMicrons":5.0,"includeNuclei":true,"smoothBoundaries":true,"makeMeasurements":true}')
            def cells = getCellObjects()
            print "All oligos found!"
            //selectObjects(newTile)
            runObjectClassifier("Oligo_Neuropil_ANN_v5")
            neuropil = getDetectionObjects().findAll{it.getPathClass() == getPathClass("Tissue")}
            removeObjects(neuropil, true)
            removeObject(newTile, true)
        }
    }
}

// Save the measurementsList to a file
def directory = buildFilePath("/Volumes/One Touch/Oligo_Counts/wmh_prelim")
//def name = GeneralTools.stripExtension(imageData.getServer().getMetadata().getName())
def name = imageData.getServer().getMetadata().getName()
def withoutEx = name.split("\\.")[0]
def path = buildFilePath(directory, name + "oligos.geojson")
print "File path established"


//Export PLP annotation objects
def cells = getCellObjects()
exportObjectsToGeoJson(cells, path, "PRETTY_JSON", "FEATURE_COLLECTION")
print "Cells exported as geojson"

print "Done!"