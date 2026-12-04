package dev.ftcsim.worker;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.ftcsim.link.wire.Command;
import dev.ftcsim.link.wire.Event;
import dev.ftcsim.link.wire.Frames;
import dev.ftcsim.link.wire.Handshake;
import dev.ftcsim.link.wire.WireCodec;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.PipedInputStream;
import java.io.PipedOutputStream;
import java.io.PrintStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class WorkerRuntimeTest {

    @Test
    void greetsLauncherSendsCatalogueServesCloseAndCleansOwnedStorage(@TempDir Path natives) throws Exception {
        PipeTransport transport = new PipeTransport();
        AtomicReference<Path> seenStorage = new AtomicReference<>();
        AtomicBoolean afterHandshakeRan = new AtomicBoolean();
        List<String> diagnostics = new ArrayList<>();

        try (WorkerLog log = new WorkerLog(new PrintStream(new ByteArrayOutputStream()))) {
            WorkerRuntime runtime = new WorkerRuntime(
                    List.of(),
                    new FieldRegistry(),
                    natives,
                    null,
                    log,
                    diagnostics::add,
                    (factory, storage) -> {
                        seenStorage.set(storage);
                        assertTrue(Files.isDirectory(storage), "owned temp storage should exist while serving");
                        return new FakeSessions();
                    });

            Thread worker = new Thread(() -> {
                try {
                    int code = runtime.serve(transport, "secret-token", 4242L, () -> afterHandshakeRan.set(true));
                    assertEquals(WorkerServer.EXIT_CLOSED, code);
                } catch (IOException e) {
                    throw new AssertionError(e);
                }
            });
            worker.start();

            byte[] helloFrame = Frames.read(transport.launcherIn);
            Handshake.Hello hello = Handshake.readHello(helloFrame, "secret-token");
            assertEquals(4242L, hello.pid());

            Frames.write(transport.launcherOut, Handshake.welcome());
            transport.launcherOut.flush();

            Event first = WireCodec.decodeEvent(Frames.read(transport.launcherIn));
            assertInstanceOf(Event.Catalogue.class, first);

            Frames.write(transport.launcherOut, WireCodec.encode(new Command.Close()));
            transport.launcherOut.flush();

            worker.join(5_000);
            assertFalse(worker.isAlive(), "worker runtime should finish after Close");
        }

        assertTrue(afterHandshakeRan.get(), "afterHandshake hook should run after welcome");
        assertTrue(transport.closed.get(), "transport should be closed");
        assertFalse(Files.exists(seenStorage.get()), "owned temp storage should be deleted on exit");
        assertTrue(diagnostics.isEmpty(), "unexpected diagnostics: " + diagnostics);
    }

    @Test
    void handshakeRefusalReturnsNoLauncherAndClosesTransport(@TempDir Path natives) throws Exception {
        PipeTransport transport = new PipeTransport();
        AtomicBoolean afterHandshakeRan = new AtomicBoolean();
        List<String> diagnostics = new ArrayList<>();

        try (WorkerLog log = new WorkerLog(new PrintStream(new ByteArrayOutputStream()))) {
            WorkerRuntime runtime = new WorkerRuntime(
                    List.of(), new FieldRegistry(), natives, null, log, diagnostics::add, (f, s) -> new FakeSessions());

            Thread launcher = new Thread(() -> {
                try {
                    Frames.read(transport.launcherIn);
                    Frames.write(transport.launcherOut, Handshake.refused("wrong version"));
                    transport.launcherOut.flush();
                } catch (IOException ignored) {
                }
            });
            launcher.start();

            int code = runtime.serve(transport, "tok", 1L, () -> afterHandshakeRan.set(true));
            launcher.join(5_000);

            assertEquals(WorkerRuntime.EXIT_NO_LAUNCHER, code);
        }

        assertFalse(afterHandshakeRan.get(), "afterHandshake must not run on failed handshake");
        assertTrue(transport.closed.get());
        assertFalse(diagnostics.isEmpty(), "handshake failure should report a diagnostic");
    }

    @Test
    void nonCloseExitShutsDownOutputAndDrainsInputBeforeClosing(@TempDir Path natives, @TempDir Path explicitStorage)
            throws Exception {
        PipeTransport transport = new PipeTransport();
        try (WorkerLog log = new WorkerLog(new PrintStream(new ByteArrayOutputStream()))) {
            WorkerRuntime runtime = new WorkerRuntime(
                    List.of(), new FieldRegistry(), natives, explicitStorage, log, msg -> {}, (f, s) -> new FakeSessions());

            Thread launcher = new Thread(() -> {
                try {
                    Frames.read(transport.launcherIn);
                    Frames.write(transport.launcherOut, Handshake.welcome());
                    transport.launcherOut.flush();
                    // Read the catalogue, then close launcher side so server exits on EOF (non-EXIT_CLOSED).
                    Frames.read(transport.launcherIn);
                    transport.launcherOut.close();
                } catch (IOException ignored) {
                }
            });
            launcher.start();

            int code = runtime.serve(transport, "tok", 1L, () -> {});
            launcher.join(5_000);

            assertEquals(WorkerServer.EXIT_CONNECTION_LOST, code);
        }

        assertTrue(transport.outputShutdown.get(), "non-close exit should shut down output before closing");
        assertTrue(transport.closed.get());
        assertTrue(Files.isDirectory(explicitStorage), "caller-owned storage must not be deleted");
    }

    private static final class PipeTransport implements WorkerRuntime.Transport {
        final PipedOutputStream launcherOut = new PipedOutputStream();
        final PipedInputStream workerIn;
        final PipedOutputStream workerOut = new PipedOutputStream();
        final PipedInputStream launcherIn;
        final AtomicBoolean outputShutdown = new AtomicBoolean();
        final AtomicBoolean closed = new AtomicBoolean();

        PipeTransport() throws IOException {
            this.workerIn = new PipedInputStream(launcherOut, 16_384);
            this.launcherIn = new PipedInputStream(workerOut, 16_384);
        }

        @Override
        public InputStream input() {
            return workerIn;
        }

        @Override
        public OutputStream output() {
            return workerOut;
        }

        @Override
        public void setReadTimeout(int millis) {}

        @Override
        public void shutdownOutput() throws IOException {
            outputShutdown.set(true);
            workerOut.close();
        }

        @Override
        public void close() throws IOException {
            closed.set(true);
            workerOut.close();
            workerIn.close();
        }
    }
}
