package dev.ftcsim.build

import org.gradle.api.Project

/**
 * The computer a build is for, which decides the native libraries it is made with: the one it runs on. Another one can be
 * named with `-Pftcsim.platform=<id>` to check that its libraries resolve and the code compiles against them; such a
 * build cannot be run or packaged here.
 *
 * @property id the end of the aliases `jolt-jni-<id>` and `compose-desktop-<id>` in gradle/libs.versions.toml
 * @property lwjglNatives the classifier of LWJGL's native jars
 */
enum class BuildPlatform(val id: String, val lwjglNatives: String, val isMac: Boolean) {
    WINDOWS_X64("windows-x64", "natives-windows", false),
    MAC_ARM64("mac-arm64", "natives-macos-arm64", true),
    MAC_X64("mac-x64", "natives-macos", true);

    /** The file name of a program, such as `java`. */
    fun executable(program: String) = if (isMac) program else "$program.exe"

    companion object {
        /** The computer this build runs on. */
        fun host(): BuildPlatform {
            val os = System.getProperty("os.name")
            val architecture = System.getProperty("os.arch")
            return when {
                os.startsWith("Windows") -> WINDOWS_X64
                os.startsWith("Mac") -> if (architecture == "aarch64") MAC_ARM64 else MAC_X64
                else -> error("FTC-Sim is built on Windows and macOS, not on $os $architecture")
            }
        }

        fun of(project: Project): BuildPlatform {
            val id = project.providers.gradleProperty("ftcsim.platform").orNull ?: return host()
            return entries.firstOrNull { it.id == id } ?: error("ftcsim.platform is one of ${entries.map { it.id }}, not $id")
        }
    }
}
