import static qupath.lib.gui.scripting.QPEx.*

//Save geojson files with cell information intact
def imageData = getCurrentImageData()
print "Image Data: $imageData"

setColorDeconvolutionStains('{"Name" : "H-DAB modified", "Stain 1" : "Hematoxylin", "Values 1" : "0.83292 0.47195 0.28897", "Stain 2" : "DAB", "Values 2" : "-0.30398 -0.18299 0.93494", "Stain 3" : "Residual", "Values 3" : "0.13696 0.79877 0.58583", "Background" : " 255 255 255"}');

print "Finding all oligos..."
runPlugin('qupath.imagej.detect.cells.WatershedCellDetection', '{"detectionImageBrightfield":"Hematoxylin OD","requestedPixelSizeMicrons":0.5,"backgroundRadiusMicrons":30.0,"backgroundByReconstruction":true,"medianRadiusMicrons":0.4,"sigmaMicrons":3.2,"minAreaMicrons":15.0,"maxAreaMicrons":400.0,"threshold":0.16,"maxBackground":2.0,"watershedPostProcess":false,"excludeDAB":false,"cellExpansionMicrons":5.0,"includeNuclei":true,"smoothBoundaries":true,"makeMeasurements":true}')
def cells = getCellObjects()
print "All oligos found!"

def directory = buildFilePath("/Volumes/Danas Drive/WMH QuPath Master Folder/COL4 Pos Pixels/Pos Pixels")
//def name = GeneralTools.stripExtension(imageData.getServer().getMetadata().getName())
def name = imageData.getServer().getMetadata().getName()
def withoutEx = name.split("\\.")[0]
def path = buildFilePath(directory, name + "oligos.geojson")
print "File path established"


//Export PLP annotation objects
exportObjectsToGeoJson(cells, path, "PRETTY_JSON", "FEATURE_COLLECTION")
print "Cells exported as geojson"

removeObjects(cells, true)

print "Cell Objects Cleared"

print "Done!"



