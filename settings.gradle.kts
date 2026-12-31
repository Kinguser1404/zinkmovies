rootProject.name = "zinkmovies-cloudstream"

// Automatically include every plugin folder containing a build.gradle.kts file
File(rootDir, ".").listFiles()
    ?.filter { it.isDirectory && !it.name.startsWith(".") && File(it, "build.gradle.kts").exists() }
    ?.forEach { include(it.name) }
