// Define your file list with the file names to process
def file_list = [
    "slide_81027.svs",
    "slide_130288.svs",
    "slide_88859.svs",
    "slide_81853.svs",
    "slide_122978.svs",
    "slide_100532.svs",
    "slide_91276.svs",
    "slide_100489.svs",
    "slide_104747.svs",
    "slide_106177.svs",
    "slide_81546.svs",
    "slide_81955.svs",
    "slide_131052.svs",
    "slide_137716.svs",
    "slide_70844.svs",
    "slide_106476.svs",
]

// Get the current QuPath project
def project = getProject()
if (project == null) {
    print "No project open!"
    return
}

// Iterate through all entries in the project
for (entry in project.getImageList()) {
    def image_name = entry.getImageName() // Get the file name of the image
    
    // Check if the file name is in the file list
    if (file_list.contains(image_name)) {
        print "Processing image: ${image_name}"
        
        // Open the image
        def image_data = entry.readImageData()
        if (image_data == null) {
            print "Unable to open image: ${image_name}"
            continue
        }

    } else {
        print "Skipping image: ${image_name}"
    }
}

print "Processing complete!"
