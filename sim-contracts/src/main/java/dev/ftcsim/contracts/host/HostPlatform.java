package dev.ftcsim.contracts.host;

import java.nio.file.Path;
import java.util.Arrays;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import java.util.function.UnaryOperator;

/**
 * A kind of computer FTC-Sim runs on: the operating system and the processor its Java was made for. What differs
 * between them for one module only, such as the name of a native library, stays in that module.
 */
public enum HostPlatform {
    WINDOWS_X64(false, Set.of("amd64", "x86_64")),
    MAC_ARM64(true, Set.of("aarch64", "arm64")),
    MAC_X64(true, Set.of("amd64", "x86_64"));

    private final boolean mac;
    private final Set<String> architectures;

    HostPlatform(boolean mac, Set<String> architectures) {
        this.mac = mac;
        this.architectures = architectures;
    }

    /** The platform of the Java that runs this. */
    public static HostPlatform current() {
        String os = System.getProperty("os.name", "");
        String architecture = System.getProperty("os.arch", "");
        return find(os, architecture).orElseThrow(() -> new UnsupportedOperationException(
                "FTC-Sim runs on 64-bit x64 Windows and on macOS, not on " + os + " " + architecture));
    }

    /** The platform of a Java that names itself this way in {@code os.name} and {@code os.arch}, if FTC-Sim runs on it. */
    public static Optional<HostPlatform> find(String osName, String architecture) {
        String os = osName.toLowerCase(Locale.ROOT);
        boolean mac = os.startsWith("mac");
        if (!mac && !os.startsWith("windows")) {
            return Optional.empty();
        }
        return Arrays.stream(values()).filter(each -> each.mac == mac && each.runs(architecture)).findFirst();
    }

    public boolean isMac() {
        return mac;
    }

    /** Whether a program for this processor, named as Java or a JDK's release file names it, is native to the platform. */
    public boolean runs(String architecture) {
        return architectures.contains(architecture.toLowerCase(Locale.ROOT));
    }

    /** The file name of a program, such as {@code java}. */
    public String executable(String program) {
        return mac ? program : program + ".exe";
    }

    /**
     * The folder programs keep one user's data in: {@code %LOCALAPPDATA%} on Windows (or {@code AppData\Local} of the
     * user's home when that is not set) and {@code ~/Library/Application Support} on a Mac.
     *
     * @param environment the value of an environment variable by name, or null when it is not set
     */
    public Path userData(UnaryOperator<String> environment) {
        if (mac) {
            return home(environment).resolve("Library").resolve("Application Support");
        }
        String local = environment.apply("LOCALAPPDATA");
        return local == null || local.isBlank() ? home(name -> null).resolve("AppData").resolve("Local") : Path.of(local);
    }

    /** The user's home folder: {@code HOME} on a Mac, and what Java says where that is not set. */
    public Path home(UnaryOperator<String> environment) {
        String home = mac ? environment.apply("HOME") : null;
        return Path.of(home == null || home.isBlank() ? System.getProperty("user.home") : home);
    }
}
