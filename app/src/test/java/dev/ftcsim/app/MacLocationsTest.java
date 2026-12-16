package dev.ftcsim.app;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.ftcsim.app.JdkDiscovery.Jdk;
import dev.ftcsim.app.JdkDiscovery.Search;
import dev.ftcsim.contracts.host.HostPlatform;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** Where things are on a Mac, with the home folder of its user in a folder of the test. */
class MacLocationsTest {

    @TempDir
    Path home;

    private Search search(HostPlatform platform) throws IOException {
        // Only the places below the home folder: the others are the real ones of the computer that runs the test.
        List<String> patterns = JdkPatterns.bundled(platform).stream().filter(pattern -> pattern.startsWith("%HOME%")).toList();
        return new JdkDiscovery(FakeMachine.mac(home, platform), patterns).search();
    }

    private Path jdk(String path, String version, String architecture) throws IOException {
        return FakeMachine.jdk(home.resolve(path), version, architecture, "Test", HostPlatform.MAC_ARM64);
    }

    @Test
    void aJdkIsFoundWhereAndroidStudioGradleAndTheInstallersPutIt() throws IOException {
        List<Path> homes = List.of(
                jdk("Applications/Android Studio Meerkat.app/Contents/jbr/Contents/Home", "21.0.5", "aarch64"),
                jdk("Library/Java/JavaVirtualMachines/temurin-17.jdk/Contents/Home", "17.0.9", "aarch64"),
                jdk(".gradle/jdks/eclipse_adoptium-21-aarch64-os_x.2/jdk-21.0.5+11/Contents/Home", "21.0.5", "aarch64"),
                jdk(".sdkman/candidates/java/21.0.5-tem", "21.0.5", "aarch64"));

        assertEquals(homes.stream().sorted().toList(), search(HostPlatform.MAC_ARM64).usable().stream().map(Jdk::home).sorted().toList());
    }

    @Test
    void onlyAJdkForTheProcessorOfTheMacIsUsed() throws IOException {
        Path arm = jdk("Library/Java/JavaVirtualMachines/arm.jdk/Contents/Home", "21.0.5", "aarch64");
        Path intel = jdk("Library/Java/JavaVirtualMachines/intel.jdk/Contents/Home", "21.0.5", "x86_64");

        assertEquals(List.of(arm), search(HostPlatform.MAC_ARM64).usable().stream().map(Jdk::home).toList());
        assertEquals(List.of(intel), search(HostPlatform.MAC_X64).usable().stream().map(Jdk::home).toList());
        assertTrue(search(HostPlatform.MAC_ARM64).rejected().get(0).contains("only Apple Silicon (aarch64) is supported"));
    }

    @Test
    void thePlacesOfTheWholeMacAreAbsolutePathsThatCanBeLookedAt() throws IOException {
        List<String> patterns = JdkPatterns.bundled(HostPlatform.MAC_ARM64);

        assertTrue(patterns.contains("/Applications/Android Studio*.app/Contents/jbr/Contents/Home"), patterns.toString());
        assertTrue(patterns.stream().allMatch(pattern -> pattern.startsWith("/") || pattern.startsWith("%HOME%/")), patterns.toString());
        // A pattern from the root of the disk, as a Mac's are, whatever computer runs this.
        Path folder = Files.createDirectories(home.resolve("one").resolve("two")).toAbsolutePath();
        String fromRoot = "/" + folder.getRoot().relativize(folder).toString().replace('\\', '/');
        if (folder.getRoot().equals(Path.of("/").toAbsolutePath().getRoot())) {
            assertEquals(1, PathPatterns.folders(fromRoot.replaceFirst("one/two$", "*/two")).size(), fromRoot);
        }
    }

    @Test
    void theAndroidSdkAndTheFoldersOfFtcSimAreInTheUsersLibrary() {
        Machine mac = FakeMachine.mac(home, HostPlatform.MAC_ARM64);

        assertEquals(home.resolve("Library/Android/sdk"), new AndroidSdkDiscovery(mac).find());
        assertEquals(home.resolve("Library/Application Support/FTC-Sim").toAbsolutePath(), AppFolders.forThisUser(mac).base());
    }
}
