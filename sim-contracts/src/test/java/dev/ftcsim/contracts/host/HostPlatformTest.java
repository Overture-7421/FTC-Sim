package dev.ftcsim.contracts.host;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Path;
import java.util.Map;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class HostPlatformTest {

    @Test
    void aJavaIsRecognisedByTheNamesItGivesItselfAndOtherComputersAreNot() {
        assertEquals(Optional.of(HostPlatform.WINDOWS_X64), HostPlatform.find("Windows 11", "amd64"));
        assertEquals(Optional.of(HostPlatform.MAC_ARM64), HostPlatform.find("Mac OS X", "aarch64"));
        assertEquals(Optional.of(HostPlatform.MAC_X64), HostPlatform.find("Mac OS X", "x86_64"));
        assertEquals(Optional.empty(), HostPlatform.find("Windows 11", "aarch64"));
        assertEquals(Optional.empty(), HostPlatform.find("Linux", "amd64"));
        assertEquals(Optional.empty(), HostPlatform.find("Darwin", "aarch64"), "Java on a Mac never says Darwin");
    }

    @Test
    void programsAndProcessorsAreNamedAsThePlatformNamesThem() {
        assertEquals("java.exe", HostPlatform.WINDOWS_X64.executable("java"));
        assertEquals("java", HostPlatform.MAC_ARM64.executable("java"));
        assertTrue(HostPlatform.MAC_ARM64.runs("aarch64") && HostPlatform.MAC_X64.runs("x86_64") && HostPlatform.WINDOWS_X64.runs("AMD64"));
        assertFalse(HostPlatform.MAC_ARM64.runs("x86_64") || HostPlatform.MAC_X64.runs("aarch64") || HostPlatform.WINDOWS_X64.runs("aarch64"));
    }

    @Test
    void userDataIsWhereThePlatformKeepsItAndAnUnsetVariableFallsBackToTheHomeFolder() {
        Path home = Path.of(System.getProperty("user.home"));
        Map<String, String> set = Map.of("LOCALAPPDATA", "local", "HOME", "house");

        assertEquals(Path.of("local"), HostPlatform.WINDOWS_X64.userData(set::get));
        assertEquals(home.resolve("AppData").resolve("Local"), HostPlatform.WINDOWS_X64.userData(name -> " "));
        assertEquals(Path.of("house", "Library", "Application Support"), HostPlatform.MAC_ARM64.userData(set::get));
        assertEquals(home.resolve("Library").resolve("Application Support"), HostPlatform.MAC_X64.userData(name -> null));
    }
}
