group = "app.morphe"

patches {
    about {
        name = "Gboard Liquid Glass Patches"
        description = "Liquid Glass translucent theme patch for Gboard"
        source = "git@github.com:X0M-123/Gboard-patches-luquid-2.git"
        author = "X0M-123"
        contact = "noreply@github.com"
        website = "https://github.com/X0M-123/Gboard-patches-luquid-2"
        license = "GNU General Public License v3.0"
    }
}

val patchListGeneratorClasspath = configurations.create("patchListGeneratorClasspath")

dependencies {
    compileOnly(libs.gson)
    patchListGeneratorClasspath(libs.gson)
}

tasks {
    val patchesFile = jar.flatMap { it.archiveFile }

    register<JavaExec>("generatePatchesList") {
        description = "Build patch with patch list"
        dependsOn(build)
        classpath = sourceSets["main"].runtimeClasspath + patchListGeneratorClasspath
        mainClass.set("util.PatchListGeneratorKt")
        argumentProviders.add(CommandLineArgumentProvider {
            listOf(patchesFile.get().asFile.absolutePath)
        })
    }

    publish {
        dependsOn("generatePatchesList")
    }
}
