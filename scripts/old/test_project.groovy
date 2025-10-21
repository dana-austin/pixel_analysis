// test_project.groovy
import qupath.lib.gui.scripting.QPEx

def project = QPEx.getProject('/ix/jkofler/drj21/WMH Project Folders/LFBHE/project.qpproj')
if (project == null) {
    println "No project loaded!"
    return
}
println "Project loaded: ${project.getName()}"
println "Images in project: ${project.getImageList().size()}"