package dev.ftcsim.platform;

import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.SymbolLookup;
import java.lang.foreign.ValueLayout;
import java.lang.invoke.MethodHandle;

/**
 * Tells macOS that this program is doing something its user asked for, so that App Nap does not slow it down while its
 * window is covered, for instance by a browser with a dashboard. Reached through the foreign function API, like
 * {@link WindowsWaitableTimer}. Call it on a Mac only.
 */
@SuppressWarnings("restricted")
public final class MacActivity {
    /** {@code NSActivityUserInitiatedAllowingIdleSystemSleep}: no App Nap, and the Mac may still go to sleep by itself. */
    private static final long USER_INITIATED_ALLOWING_SLEEP = 0x00EFFFFFL;

    private MacActivity() {}

    /**
     * Begins an activity that lasts until this program ends.
     *
     * @param reason what the program does, which macOS shows in its diagnostics
     * @throws IllegalStateException if macOS cannot be told
     */
    public static void beginForThisProgram(String reason) {
        try (Arena arena = Arena.ofConfined()) {
            Linker linker = Linker.nativeLinker();
            SymbolLookup objc = SymbolLookup.libraryLookup("/usr/lib/libobjc.A.dylib", Arena.global());
            // Loading Foundation is what makes its classes known.
            SymbolLookup.libraryLookup("/System/Library/Frameworks/Foundation.framework/Foundation", Arena.global());
            FunctionDescriptor byName = FunctionDescriptor.of(ValueLayout.ADDRESS, ValueLayout.ADDRESS);
            MethodHandle classNamed = linker.downcallHandle(objc.findOrThrow("objc_getClass"), byName);
            MethodHandle selectorNamed = linker.downcallHandle(objc.findOrThrow("sel_registerName"), byName);
            // objc_msgSend has to be called as the method it reaches, so there is one handle for each signature.
            MemorySegment send = objc.findOrThrow("objc_msgSend");
            MethodHandle plain = linker.downcallHandle(send, FunctionDescriptor.of(
                    ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.ADDRESS));
            MethodHandle withText = linker.downcallHandle(send, FunctionDescriptor.of(
                    ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.ADDRESS));
            MethodHandle withOptions = linker.downcallHandle(send, FunctionDescriptor.of(
                    ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.ADDRESS, ValueLayout.JAVA_LONG, ValueLayout.ADDRESS));

            MemorySegment text = (MemorySegment) withText.invoke(
                    (MemorySegment) classNamed.invoke(arena.allocateFrom("NSString")),
                    (MemorySegment) selectorNamed.invoke(arena.allocateFrom("stringWithUTF8String:")),
                    arena.allocateFrom(reason));
            MemorySegment process = (MemorySegment) plain.invoke(
                    (MemorySegment) classNamed.invoke(arena.allocateFrom("NSProcessInfo")),
                    (MemorySegment) selectorNamed.invoke(arena.allocateFrom("processInfo")));
            MemorySegment activity = (MemorySegment) withOptions.invoke(
                    process,
                    (MemorySegment) selectorNamed.invoke(arena.allocateFrom("beginActivityWithOptions:reason:")),
                    USER_INITIATED_ALLOWING_SLEEP,
                    text);
            if (activity.address() == 0L) {
                throw new IllegalStateException("macOS began no activity");
            }
            // The activity ends when its object goes, so it is kept.
            MemorySegment kept = (MemorySegment) plain.invoke(
                    activity, (MemorySegment) selectorNamed.invoke(arena.allocateFrom("retain")));
            assert kept.address() == activity.address() : "retain returned another object";
        } catch (Error error) {
            throw error;
        } catch (Throwable failure) {
            throw new IllegalStateException("App Nap could not be turned off: " + failure.getMessage(), failure);
        }
    }
}
