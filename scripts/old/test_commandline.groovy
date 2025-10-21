// test_command_line.groovy
import qupath.lib.projects.Project
import qupath.lib.gui.scripting.QPEx

// Get the current project
def project = QPEx.getProject()

// Check if project is loaded
if (project == null) {
    println "No project found! Please ensure the project is specified correctly."
    return
}

// Iterate through all images in the project
def imageEntries = project.getImageList()
println "Processing ${imageEntries.size()} images in the project"

imageEntries.eachWithIndex { entry, idx ->
    println "Processing image ${idx + 1}/${imageEntries.size()}: ${entry.getImageName()}"

    // Open the image
    def imageData = entry.readImageData()
    if (imageData == null) {
        println "Failed to load image data for ${entry.getImageName()}"
        return
    }

    // Example: Perform some processing (modify as needed)
    // E.g., run a detection or analysis task
    // QPEx.runPlugin(imageData, 'pluginName', '{"param1": value1, "param2": value2}')
    println "Processing ${entry.getImageName()}..."

    // Save the updated image data
    entry.saveImageData(imageData)
    println "Saved image data for ${entry.getImageName()}"
}

println "Batch processing complete!"