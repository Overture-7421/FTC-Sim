package dev.ftcsim.physics;

import dev.ftcsim.contracts.host.HostPlatform;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Arrays;

/**
 * Extracts the jolt-jni library from the classpath into a folder named after its SHA-256 and loads it once per JVM. The
 * folder name keeps the files of different builds apart: Windows cannot replace one that another JVM has loaded.
 */
final class NativeLibrary {

    private static final String RESOURCE = resource(HostPlatform.current());

    /** The file name of this platform's library. */
    static final String FILE_NAME = RESOURCE.substring(RESOURCE.lastIndexOf('/') + 1);

    private static String loadedSha256;

    private NativeLibrary() {}

    private static String resource(HostPlatform platform) {
        return switch (platform) {
            case WINDOWS_X64 -> "/windows/x86-64/com/github/stephengold/joltjni.dll";
            case MAC_ARM64 -> "/osx/aarch64/com/github/stephengold/libjoltjni.dylib";
            case MAC_X64 -> "/osx/x86-64/com/github/stephengold/libjoltjni.dylib";
        };
    }

    /**
     * @param directory extraction root; the library lands in a subdirectory named after its hash
     * @return the SHA-256 of the loaded library
     */
    @SuppressWarnings("restricted")
    static synchronized String load(Path directory) {
        if (loadedSha256 != null) {
            return loadedSha256;
        }
        byte[] library = readResource();
        String actual = Sha256.hex(library);
        System.load(extract(directory.resolve(actual), library).toAbsolutePath().toString());
        loadedSha256 = actual;
        return actual;
    }

    private static byte[] readResource() {
        try (InputStream in = NativeLibrary.class.getResourceAsStream(RESOURCE)) {
            if (in == null) {
                throw new IllegalStateException(FILE_NAME + " is not on the classpath: " + RESOURCE);
            }
            return in.readAllBytes();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    // A DLL that another JVM has already loaded cannot be replaced on Windows, so an existing file
    // with identical content is reused and a lost extraction race is tolerated.
    private static Path extract(Path directory, byte[] library) {
        Path target = directory.resolve(FILE_NAME);
        try {
            if (hasContent(target, library)) {
                return target;
            }
            Files.createDirectories(directory);
            Path partial = Files.createTempFile(directory, "joltjni", ".part");
            try {
                Files.write(partial, library);
                Files.move(partial, target, StandardCopyOption.REPLACE_EXISTING);
            } catch (IOException e) {
                Files.deleteIfExists(partial);
                if (!hasContent(target, library)) {
                    throw e;
                }
            }
            return target;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static boolean hasContent(Path file, byte[] expected) throws IOException {
        return Files.isRegularFile(file) && Arrays.equals(Files.readAllBytes(file), expected);
    }
}
