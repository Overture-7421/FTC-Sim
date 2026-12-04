package dev.ftcsim.worker;

import dev.ftcsim.link.WorkerEnvironment;
import dev.ftcsim.link.wire.Frames;
import dev.ftcsim.link.wire.Handshake;
import java.io.BufferedOutputStream;
import java.io.Closeable;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.Socket;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Objects;
import java.util.function.BiFunction;
import java.util.function.Consumer;

/**
 * The worker's connection lifecycle: greets the launcher with its token, manages per-run storage when none was given,
 * wires {@link SessionFactory} and {@link WorkerServer}, and drains the transport on exit so the launcher sees the last
 * frame before the connection closes.
 *
 * <p>{@link WorkerMain} supplies the process-level shell (CLI arguments, {@code System.out}/{@code System.err} capture,
 * parent-process watch and {@code Runtime.halt}); tests supply an in-process {@link Transport}.
 */
final class WorkerRuntime {

    static final int EXIT_NO_LAUNCHER = 6;
    private static final int HANDSHAKE_TIMEOUT_MILLIS = 10_000;
    private static final int DRAIN_MILLIS = 500;

    /** The byte-stream connection to the launcher. */
    interface Transport extends Closeable {
        InputStream input() throws IOException;

        OutputStream output() throws IOException;

        void setReadTimeout(int millis) throws IOException;

        void shutdownOutput() throws IOException;
    }

    private final List<ProgramResolver> programs;
    private final FieldRegistry fields;
    private final Path natives;
    private final Path storage;
    private final WorkerLog log;
    private final Consumer<String> diagnostics;
    private final BiFunction<SessionFactory, Path, SessionOpener> sessionsFactory;

    WorkerRuntime(
            List<ProgramResolver> programs,
            FieldRegistry fields,
            Path natives,
            Path storage,
            WorkerLog log,
            Consumer<String> diagnostics) {
        this(programs, fields, natives, storage, log, diagnostics, LiveSessions::new);
    }

    WorkerRuntime(
            List<ProgramResolver> programs,
            FieldRegistry fields,
            Path natives,
            Path storage,
            WorkerLog log,
            Consumer<String> diagnostics,
            BiFunction<SessionFactory, Path, SessionOpener> sessionsFactory) {
        this.programs = Objects.requireNonNull(programs, "programs");
        this.fields = Objects.requireNonNull(fields, "fields");
        this.natives = Objects.requireNonNull(natives, "natives");
        this.storage = storage;
        this.log = Objects.requireNonNull(log, "log");
        this.diagnostics = Objects.requireNonNull(diagnostics, "diagnostics");
        this.sessionsFactory = Objects.requireNonNull(sessionsFactory, "sessionsFactory");
    }

    /** Runs handshake, serves until closed or failed, cleans up owned storage, and drains the transport. */
    int serve(Transport transport, String token, long pid, Runnable afterHandshake) throws IOException {
        try {
            greet(transport, token, pid);
        } catch (IOException failure) {
            diagnostics.accept("handshake with the launcher failed: " + failure.getMessage());
            closeQuietly(transport);
            return EXIT_NO_LAUNCHER;
        }
        afterHandshake.run();
        Path runStorage = storage;
        boolean ownStorage = runStorage == null;
        if (ownStorage) {
            runStorage = Files.createTempDirectory("ftcsim-storage-");
        }
        int code;
        try {
            SessionFactory factory = new SessionFactory(programs, fields, natives, log);
            OutputStream out = new BufferedOutputStream(transport.output());
            WorkerServer server = new WorkerServer(
                    transport.input(),
                    out,
                    transport,
                    sessionsFactory.apply(factory, runStorage),
                    factory.catalogue(),
                    diagnostics);
            log.sink(server::log);
            code = server.serve();
        } finally {
            if (ownStorage) {
                WorkerEnvironment.deleteTree(runStorage);
            }
        }
        goodbye(transport, code);
        return code;
    }

    static Transport socketTransport(Socket socket) {
        return new Transport() {
            @Override
            public InputStream input() throws IOException {
                return socket.getInputStream();
            }

            @Override
            public OutputStream output() throws IOException {
                return socket.getOutputStream();
            }

            @Override
            public void setReadTimeout(int millis) throws IOException {
                socket.setSoTimeout(millis);
            }

            @Override
            public void shutdownOutput() throws IOException {
                socket.shutdownOutput();
            }

            @Override
            public void close() throws IOException {
                socket.close();
            }
        };
    }

    private static void greet(Transport transport, String token, long pid) throws IOException {
        transport.setReadTimeout(HANDSHAKE_TIMEOUT_MILLIS);
        OutputStream out = transport.output();
        Frames.write(out, Handshake.hello(token, pid));
        out.flush();
        byte[] answer = Frames.read(transport.input());
        if (answer == null) {
            throw new IOException("the launcher closed the connection instead of answering the hello");
        }
        Handshake.readWelcome(answer);
        transport.setReadTimeout(0);
    }

    /**
     * Ends the connection without losing the last thing written to it: a socket closed with unread data resets the
     * connection, and a reset makes the other end drop what it had received but not yet read.
     */
    private static void goodbye(Transport transport, int code) {
        if (code != WorkerServer.EXIT_CLOSED) {
            try {
                transport.shutdownOutput();
                transport.setReadTimeout(DRAIN_MILLIS);
                byte[] trash = new byte[4096];
                while (transport.input().read(trash) >= 0) {
                    // The other end sees the end of what we wrote when it has been read, and closes.
                }
            } catch (IOException done) {
                // Whatever ended the drain ends the connection too.
            }
        }
        closeQuietly(transport);
    }

    static void closeQuietly(Closeable closeable) {
        try {
            closeable.close();
        } catch (IOException alreadyClosed) {
            // Nothing is left to release.
        }
    }
}
