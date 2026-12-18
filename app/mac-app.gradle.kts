import javax.inject.Inject
import org.gradle.process.ExecOperations

// The Mac application: FTC-Sim.app, made by the JDK's jpackage from the jars and the runtime of the distribution folder, and
// its zip, which is what a release holds and what an installed FTC-Sim updates itself from (dev.ftcsim.app.update.MacUpdate).
// jpackage signs it "ad hoc", which needs no Apple account: an Apple Silicon Mac runs nothing unsigned, and the person has to
// allow the application once. Only a Mac can make it, so this script is applied on a Mac only.

abstract class MacApp @Inject constructor(private val exec: ExecOperations, private val files: FileSystemOperations) : DefaultTask() {
    /** The distribution folder: lib, runtime, the notices and the licences. */
    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val distribution: DirectoryProperty

    @get:Internal
    abstract val jdkHome: DirectoryProperty

    @get:Input
    abstract val javaOptions: ListProperty<String>

    @get:Input
    abstract val appVersion: Property<String>

    /** The window's icon, a PNG of 256 by 256 pixels. */
    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val icon: RegularFileProperty

    @get:OutputDirectory
    abstract val output: DirectoryProperty

    @get:OutputFile
    abstract val zip: RegularFileProperty

    @TaskAction
    fun make() {
        val folder = distribution.get().asFile
        val input = temporaryDir.resolve("input")
        files.sync {
            from(folder.resolve("lib"), folder.resolve("THIRD-PARTY-NOTICES.txt"))
            from(folder.resolve("licenses")) { into("licenses") }
            into(input)
        }
        val icns = temporaryDir.resolve("FTC-Sim.icns")
        icns.writeBytes(icns(icon.get().asFile.readBytes()))
        val target = output.get().asFile
        files.delete { delete(target, zip) }
        target.mkdirs()
        exec.exec {
            executable = jdkHome.get().file("bin/jpackage").asFile.path
            args(
                "--type", "app-image", "--name", "FTC-Sim", "--dest", target.path,
                "--input", input.path, "--main-jar", "app.jar", "--main-class", "dev.ftcsim.app.Main",
                "--runtime-image", folder.resolve("runtime").path,
                "--app-version", bundleVersion(appVersion.get()), "--mac-package-identifier", "dev.ftcsim.app",
                "--icon", icns.path,
            )
            javaOptions.get().forEach { args("--java-options", it) }
        }
        // ditto, unlike Gradle's zip, keeps the permissions, the links and the signature of an application.
        exec.exec {
            executable = "/usr/bin/ditto"
            args("-c", "-k", "--keepParent", target.resolve("FTC-Sim.app").path, zip.get().asFile.path)
        }
    }

    /** The PNG as a Mac icon file: "icns" and the length of the file, then "ic08" (256 by 256 pixels), the length of that part and the PNG. */
    private fun icns(png: ByteArray): ByteArray {
        val header = java.nio.ByteBuffer.wrap(png)
        check(header.getInt(16) == 256 && header.getInt(20) == 256) { "the icon must have 256 by 256 pixels" }
        return java.nio.ByteBuffer.allocate(16 + png.size)
            .put("icns".toByteArray()).putInt(16 + png.size).put("ic08".toByteArray()).putInt(8 + png.size).put(png).array()
    }

    /** macOS wants up to three numbers, the first not 0. Only the Finder shows it; FTC-Sim's own version is in version.properties. */
    private fun bundleVersion(version: String): String {
        val numbers = version.substringBefore('-').split('.').map { it.toInt() }
        return (listOf(maxOf(1, numbers.first())) + numbers.drop(1)).joinToString(".")
    }
}

@Suppress("UNCHECKED_CAST")
val runtimeJdkHome = extra["runtimeJdkHome"] as Provider<File>

val macApp = tasks.register<MacApp>("macApp") {
    group = "distribution"
    description = "Makes build/dist/mac/FTC-Sim.app and its zip, build/dist/FTC-Sim-mac-<processor>.zip."
    distribution.set(layout.dir(tasks.named<Sync>("distFolder").map { it.destinationDir }))
    jdkHome.set(layout.dir(runtimeJdkHome))
    javaOptions.set(
        layout.projectDirectory.file("src/dist/runtime-options").asFile.readLines().map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") } +
            listOf("-XX:-CreateCoredumpOnCrash", "-Dstdout.encoding=UTF-8", "-Dstderr.encoding=UTF-8"),
    )
    icon.set(rootProject.layout.projectDirectory.file("desktop-ui/src/main/resources/dev/ftcsim/ui/icon.png"))
    appVersion.set(providers.gradleProperty("appVersion").orElse("0.0.0-dev"))
    output.set(layout.buildDirectory.dir("dist/mac"))
    zip.set(layout.buildDirectory.file("dist/FTC-Sim-${project.extra["hostId"]}.zip"))
}

tasks.named("dist") { dependsOn(macApp) }
