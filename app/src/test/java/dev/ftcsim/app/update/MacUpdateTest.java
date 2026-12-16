package dev.ftcsim.app.update;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.ftcsim.contracts.host.HostPlatform;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;

class MacUpdateTest {

    @TempDir
    Path temp;

    private static Path jarOf(Path application) {
        return application.resolve("Contents").resolve("app").resolve("app.jar");
    }

    @Test
    void eachProcessorHasAZipOfItsOwn() {
        assertTrue(MacUpdate.zipName(HostPlatform.MAC_ARM64).matcher("FTC-Sim-1.2.0-mac-arm64.zip").matches());
        assertTrue(MacUpdate.zipName(HostPlatform.MAC_X64).matcher("FTC-Sim-1.2.0-mac-x64.zip").matches());
        for (String other : List.of("FTC-Sim-1.2.0-mac-x64.zip", "FTC-Sim-1.2.0.zip", "FTC-Sim-1.2.0-Setup.exe")) {
            assertFalse(MacUpdate.zipName(HostPlatform.MAC_ARM64).matcher(other).matches(), other);
        }
    }

    @Test
    void theApplicationAroundTheJarIsTheOneThatIsReplaced() throws IOException {
        Path application = Files.createDirectories(temp.resolve("Applications").resolve("FTC-Sim.app"));
        MacUpdate update = new MacUpdate(jarOf(application));

        assertDoesNotThrow(update::check);
        assertEquals(
                List.of("/bin/sh", "script", "42", temp.resolve("new.zip").toAbsolutePath().toString(), application.toString()),
                update.command(Path.of("script"), 42, temp.resolve("new.zip")));
    }

    @Test
    void whatCannotBeReplacedIsRefusedAndSaysWhatToDo() {
        assertThrows(IOException.class, new MacUpdate(null)::check);
        assertThrows(IOException.class, new MacUpdate(temp.resolve("lib").resolve("app.jar"))::check);
        IOException nowhere = assertThrows(IOException.class, new MacUpdate(jarOf(temp.resolve("gone").resolve("FTC-Sim.app")))::check);
        assertTrue(nowhere.getMessage().contains("move FTC-Sim to the Applications folder"), nowhere.getMessage());
    }

    /** The script itself, with the Mac's own ditto; only {@code open} is stood in for, so that nothing is started. */
    @Test
    @EnabledOnOs(OS.MAC)
    void theScriptPutsTheNewApplicationInPlaceAndKeepsTheOldOneWhenTheZipIsBad() throws Exception {
        Path application = application(temp.resolve("Applications"), "old");
        Path zip = temp.resolve("new.zip");
        run(List.of("/usr/bin/ditto", "-c", "-k", "--keepParent", application(temp.resolve("build"), "new").toString(), zip.toString()));
        Path bad = Files.writeString(temp.resolve("bad.zip"), "not a zip");

        assertEquals("old", afterUpdate(application, bad));
        assertEquals("new", afterUpdate(application, zip));
        try (var left = Files.list(application.getParent())) {
            assertEquals(List.of(application), left.toList(), "nothing is left beside the application");
        }
    }

    private String afterUpdate(Path application, Path zip) throws Exception {
        Path script = Path.of(MacUpdate.class.getResource("replace-mac-app.sh").toURI());
        Path open = Files.createDirectories(temp.resolve("bin")).resolve("open");
        Files.writeString(open, "#!/bin/sh\n");
        assertTrue(open.toFile().setExecutable(true));
        Process ended = new ProcessBuilder("/usr/bin/true").start();
        assertTrue(ended.waitFor(10, TimeUnit.SECONDS));
        run(new MacUpdate(jarOf(application)).command(script, ended.pid(), zip));
        return Files.readString(application.resolve("Contents").resolve("MacOS").resolve("FTC-Sim"));
    }

    private void run(List<String> command) throws Exception {
        ProcessBuilder builder = new ProcessBuilder(command).inheritIO();
        builder.environment().merge("PATH", temp.resolve("bin").toString(), (path, first) -> first + ":" + path);
        assertTrue(builder.start().waitFor(60, TimeUnit.SECONDS));
    }

    private static Path application(Path folder, String content) throws IOException {
        Path application = folder.resolve("FTC-Sim.app");
        Path program = Files.createDirectories(application.resolve("Contents").resolve("MacOS")).resolve("FTC-Sim");
        Files.writeString(program, content);
        assertTrue(program.toFile().setExecutable(true));
        return application;
    }
}
