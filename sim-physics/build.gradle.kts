import dev.ftcsim.build.BuildPlatform
import org.gradle.process.CommandLineArgumentProvider

plugins {
    id("ftcsim.java-conventions")
}

val joltJni = versionCatalogs.named("libs").findLibrary("jolt-jni-${BuildPlatform.of(project).id}").get()

val debugNatives by configurations.creating {
    isCanBeConsumed = false
    isCanBeResolved = true
}

dependencies {
    api(project(":sim-contracts"))
    implementation(joltJni)
    runtimeOnly(variantOf(joltJni) { classifier("ReleaseSp") })
    debugNatives(variantOf(joltJni) { classifier("DebugSp") })
}

// The native library is extracted below build/ so that no test or benchmark writes outside the project.
val joltNativeDirectory = layout.buildDirectory.dir("jolt-natives")

val joltJvmArguments = CommandLineArgumentProvider {
    listOf(
        "--enable-native-access=ALL-UNNAMED",
        "-Dftcsim.nativeDirectory=${joltNativeDirectory.get().asFile}",
        "-Dftcsim.releaseNativesJar=${configurations.runtimeClasspath.get().files.single { it.name.endsWith("-ReleaseSp.jar") }}",
        "-Dftcsim.debugNativesJar=${debugNatives.singleFile}",
    )
}

tasks.test {
    jvmArgumentProviders.add(joltJvmArguments)
    // The debug natives are only read by NativeImportsTest, so Gradle would not see them on the test classpath.
    inputs.files(debugNatives).withPropertyName("debugNatives")
}
