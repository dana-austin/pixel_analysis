import qupath.lib.objects.PathObjects
import qupath.lib.roi.ROIs
import qupath.lib.regions.ImagePlane
import qupath.lib.objects.utils.Tiler.Builder

def imageData = getCurrentImageData()
def plane = getCurrentViewer().getImagePlane()
def server = imageData.getServer()
def hierarchy = getCurrentHierarchy()
int tileSize = 13000

def entry = getProjectEntry()
def imageName = entry.getImageName()
def nameWithoutExtension = imageName.replace(".svs", "")
def file_name = nameWithoutExtension +'.csv'
def annotation_name = nameWithoutExtension + '_wmzones.geojson'
def annotation_path = '/ix/jkofler/drj21/WMH Data Folder/LFBHE_analysis/wm_zone_annotations/'+ annotation_name
println annotation_path
def outputFilePath = buildFilePath('/ix/jkofler/drj21/WMH Data Folder/LFBHE_analysis/LFBHE_wmzones/',file_name)
println outputFilePath

clearAnnotations()
importObjectsFromFile(annotation_path)

int height = server.getHeight()
int width = server.getWidth()

int y_tiles = height/tileSize
int x_tiles = width/tileSize

println "Y tiles: ${y_tiles}"
println "X tiles: ${x_tiles}"

measurementsList = []
regions = ["superficial", "deeperwm", "deepestwm"]

for (region in regions){
    
    regionAnnotation = getAnnotationObjects().find{it.getPathClass() == getPathClass(region)}
    regionGeom = regionAnnotation.getROI().getGeometry()
    
    for (int y = 0; y < server.getHeight() - tileSize; y += tileSize) {
        for (int x = 0; x < server.getWidth() - tileSize; x += tileSize) {
            def roi = ROIs.createRectangleROI(x, y, tileSize, tileSize, plane)
            tile = PathObjects.createAnnotationObject(roi, getPathClass("Tile"))
            currentGeom = tile.getROI().getGeometry()
            
            if (currentGeom.intersects(regionGeom)){
                tileGeom = regionGeom.intersection(currentGeom)
                
                //Create the new object
                tileROI = GeometryTools.geometryToROI(tileGeom, ImagePlane.getDefaultPlane())
                newTile = PathObjects.createAnnotationObject(tileROI, getPathClass("Tile") )
                addObject(newTile)
                selectObjects(newTile)
                
                // Add pixel classifier measurements
                addPixelClassifierMeasurements("LFBHE_Full_v1", "LFBHE_Full_v1")
                addShapeMeasurements("AREA")
        
                // Retrieve measurements for the tile
                def measurements = newTile.getMeasurementList()
                def LFB_percent = measurements.getMeasurementValue("LFBHE_Full_v1: LFB %")
                def LFB_area = measurements.getMeasurementValue("LFBHE_Full_v1: LFB area µm^2")
                def TILE_area = measurements.getMeasurementValue("Area µm^2")
        
                // Add the annotation and tile-specific measurements to the dataframe
                measurementsList << [
                    tileX: x,
                    tileY: y,
                    region: region,
                    lfb_percent: LFB_percent,
                    lfb_area: LFB_area,
                    tile_area: TILE_area
                ]
                removeObject(newTile, false)
            }
        }
    }
}

// Save the measurementsList to a file
def outputFile = new File(outputFilePath)

// Write the header
outputFile.withWriter { writer ->
    writer.writeLine("Region,TileX,TileY,lfb_percent,lfb_area,tile_area")
    
    // Write each row
    measurementsList.each { row ->
        //def measurements = row.measurements.collect { k, v -> "${k}:${v}" }.join(";")
        writer.writeLine("${row.region},${row.tileX},${row.tileY},${row.lfb_percent},${row.lfb_area},${row.tile_area}")
    }
}

println("Tile measurements saved to ${outputFilePath}")