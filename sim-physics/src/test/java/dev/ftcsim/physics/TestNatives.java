package dev.ftcsim.physics;

import dev.ftcsim.contracts.host.HostPlatform;
import java.nio.file.Path;

/** Where the tests find the native library and what the one that comes with the build must hash to. */
final class TestNatives {

    static final String RELEASE_SHA256 = switch (HostPlatform.current()) {
        case WINDOWS_X64 -> "f74b89d91fb305876df3a3c577121d4b2742cb3b0ed642e6828c419755b45b75";
        case MAC_ARM64 -> "338daab6439ded5979e5f375cdf00cb6ce880f8c9817185c94a7129e643c9cfe";
        case MAC_X64 -> "9bc1bdc5bb0886fb547e82eeabe542cc23ab3b1d74a6128c34f1750f091b972b";
    };

    private TestNatives() {}

    static Path directory() {
        return Path.of(System.getProperty("ftcsim.nativeDirectory"));
    }

    static PhysicsWorld newWorld() {
        return PhysicsWorld.create(directory());
    }
}
