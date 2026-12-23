package dev.ftcsim.app.update;

import dev.ftcsim.contracts.host.HostPlatform;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.regex.Pattern;

/**
 * How a Mac is updated: a release holds the application zipped for each processor, and a small script that outlives this
 * program swaps the application for the one in the zip and starts it. What FTC-Sim fetches itself does not carry the mark
 * macOS gives to downloads, so the person is not asked again whether to open it.
 */
final class MacUpdate implements GitHubUpdater.InstallerLauncher {
    private static final String SCRIPT = "replace-mac-app.sh";

    private final Path application;

    /** @param applicationJar the jar this program runs from, {@code FTC-Sim.app/Contents/app/app.jar}; null when it runs from none */
    MacUpdate(Path applicationJar) {
        this.application = applicationOf(applicationJar);
    }

    /** The zip of a release for this kind of Mac: {@code FTC-Sim-<version>-mac-arm64.zip} or {@code -mac-x64.zip}. */
    static Pattern zipName(HostPlatform platform) {
        String processor = platform == HostPlatform.MAC_ARM64 ? "arm64" : "x64";
        return Pattern.compile("FTC-Sim-(\\d[0-9A-Za-z.+-]*)-mac-" + processor + "\\.zip");
    }

    private static Path applicationOf(Path jar) {
        for (Path folder = jar; folder != null; folder = folder.getParent()) {
            if (folder.getFileName() != null && folder.getFileName().toString().endsWith(".app")) {
                return folder;
            }
        }
        return null;
    }

    @Override
    public void check() throws IOException {
        if (application == null) {
            throw new IOException("this FTC-Sim does not run from FTC-Sim.app, so it cannot replace itself");
        }
        // macOS runs a downloaded application that was never moved from a hidden, read-only copy.
        if (application.toString().contains("/AppTranslocation/") || !Files.isWritable(application.getParent())) {
            throw new IOException("FTC-Sim cannot replace itself where it is. Close it, move FTC-Sim to the Applications folder, "
                    + "open it from there and update again");
        }
    }

    @Override
    public void launch(Path zip) throws IOException {
        Path folder = zip.toAbsolutePath().getParent();
        Path script = folder.resolve(SCRIPT);
        try (InputStream in = MacUpdate.class.getResourceAsStream(SCRIPT)) {
            if (in == null) {
                throw new IOException(SCRIPT + " is missing from the application");
            }
            Files.copy(in, script, StandardCopyOption.REPLACE_EXISTING);
        }
        new ProcessBuilder(command(script, ProcessHandle.current().pid(), zip))
                .directory(folder.toFile())
                .redirectErrorStream(true)
                .redirectOutput(folder.resolve("update.log").toFile())
                .start();
    }

    List<String> command(Path script, long pid, Path zip) {
        return List.of("/bin/sh", script.toString(), Long.toString(pid), zip.toAbsolutePath().toString(), application.toString());
    }
}
