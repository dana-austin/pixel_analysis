import qupath.lib.objects.PathObjects
import qupath.lib.roi.ROIs
import qupath.lib.regions.ImagePlane
import qupath.lib.objects.utils.Tiler.Builder

def analyzeRegion(region, tileSize, plane, server, classifierName) {
    def measurementsList = []

    // Get the annotation object for the specified region
    def regionAnnotation = getAnnotationObjects().find { it.getPathClass() == getPathClass(region) }
    def regionGeom = regionAnnotation.getROI().getGeometry()

    // Loop through tiles
    for (int y = 0; y < server.getHeight() - tileSize; y += tileSize) {
        for (int x = 0; x < server.getWidth() - tileSize; x += tileSize) {
            def roi = ROIs.createRectangleROI(x, y, tileSize, tileSize, plane)
            def tile = PathObjects.createAnnotationObject(roi, getPathClass("Tile"))
            def currentGeom = tile.getROI().getGeometry()

            if (currentGeom.intersects(regionGeom)) {
                def tileGeom = regionGeom.intersection(currentGeom)

                // Create a new annotation object for the intersected tile
                def tileROI = GeometryTools.geometryToROI(tileGeom, ImagePlane.getDefaultPlane())
                def newTile = PathObjects.createAnnotationObject(tileROI, getPathClass("Tile"))
                addObject(newTile)
                selectObjects(newTile)

                // Add pixel classifier measurements
                addPixelClassifierMeasurements(classifierName, classifierName)
                addShapeMeasurements("AREA")

                // Retrieve measurements for the tile
                def measurements = newTile.getMeasurementList()
                def LFB_percent = measurements.getMeasurementValue("${classifierName}: LFB %")
                def LFB_area = measurements.getMeasurementValue("${classifierName}: LFB area µm^2")
                def TILE_area = measurements.getMeasurementValue("Area µm^2")

                // Store the measurements in the list
                measurementsList << [
                    tileX: x,
                    tileY: y,
                    region: region,
                    lfb_percent: LFB_percent,
                    lfb_area: LFB_area,
                    tile_area: TILE_area
                ]

                // Clean up
                removeObject(newTile, false)
            }
        }
    }

    return measurementsList
}

def regions = ["superficial", "deeperwm", "deepestwm"] // Replace with your actual region names
def tileSize = 13000 // Example tile size
def classifierName = "LFBHE_Full_v1" // Replace with your classifier name

//Get files from directory
def directoryPath = "//ix/jkofler/drj21/WMH Data Folder/LFBHE_analysis/Pos Pixels/"
def slideFiles = new File(directoryPath).listFiles().findAll { 
    it.name.startsWith("slide") && it.name.endsWith(".csv") 
}
// Extract the first part of each filename (before the extension)
def slideNames = slideFiles.collect { 
    it.name.replace(".csv", ".svs") // Remove the extension
}
def file_list = slideNames.size() > 10 ? slideNames.subList(0, 4) : slideNames

for (entry in project.getImageList()) {
    def imageName = entry.getImageName()
    def allMetrics = []

    if (file_list.contains(imageName)) {
        def server = getCurrentServer()
        def plane = ImagePlane.getDefaultPlane()
        def nameWithoutExtension = imageName.replace(".svs", "")
        def file_name = nameWithoutExtension + '_wmzones.csv'
        def annotation_name = nameWithoutExtension + '_wmzones.geojson'
        def pathInput = '/ix/jkofler/drj21/WMH Data Folder/LFBHE_analysis/wm_zone_annotations/' + annotation_name
        def hierarchy = getCurrentHierarchy()
        def outputFilePath = '/ix/jkofler/drj21/WMH Data Folder/LFBHE_analysis/' + file_name

        // Import annotation objects from the GeoJSON file
        importObjectsFromFile(pathInput)

        for (region in regions) {
            def regionMetrics = analyzeRegion(region, tileSize, plane, server, classifierName)
            allMetrics.addAll(regionMetrics)
        }

        // Save the measurementsList to a file
        def outputFile = new File(outputFilePath)
        outputFile.withWriter { writer ->
            // Write the header
            writer.writeLine("Region,TileX,TileY,lfb_percent,lfb_area,tile_area")

            // Write each row
            allMetrics.each { row ->
                writer.writeLine("${row.region},${row.tileX},${row.tileY},${row.lfb_percent},${row.lfb_area},${row.tile_area}")
            }
        }

        println("Tile measurements saved to ${outputFilePath}")
    }
}