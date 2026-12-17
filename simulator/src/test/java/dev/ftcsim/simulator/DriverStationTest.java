package dev.ftcsim.simulator;

import static org.junit.jupiter.api.Assertions.assertEquals;

import dev.ftcsim.contracts.hooks.Hooks;
import dev.ftcsim.contracts.robot.RobotHost;
import dev.ftcsim.core.kernel.FixedRateWorld;
import dev.ftcsim.core.kernel.KernelConfig;
import dev.ftcsim.core.kernel.SimulationKernel;
import java.lang.reflect.Proxy;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/** The controller starts a thread for its idle OpMode when it boots and after a Stop; on a busy computer that takes a while. */
@Timeout(60)
class DriverStationTest {
    private static final long MS = 1_000_000L;

    private final SimulationKernel kernel =
            new SimulationKernel(new FixedRateWorld(), KernelConfig.defaults(SimulationSession::isOpModeThread));
    private final AtomicLong arrivedAt = new AtomicLong(-1);
    private Thread idle;

    /** Starts an OpMode thread that the operating system takes 100 ms to get to its first hook. */
    private void startIdleOpMode() {
        idle = new Thread(() -> {
            long end = System.nanoTime() + 100 * MS;
            while (System.nanoTime() < end) {
                Thread.onSpinWait();
            }
            Hooks.threadStarted();
            arrivedAt.set(Hooks.nanoTime());
        }, "OpModeThread");
        idle.setDaemon(true);
        idle.start();
    }

    private RobotHost hostThatStartsItsIdleOpModeOnStop() {
        return (RobotHost) Proxy.newProxyInstance(RobotHost.class.getClassLoader(), new Class<?>[] {RobotHost.class}, (proxy, method, arguments) -> {
            if (method.getName().equals("stop")) {
                startIdleOpMode();
            }
            return null;
        });
    }

    private void letTimePassAndJoin() throws InterruptedException {
        kernel.runFor(5_000 * MS);
        idle.join(20_000);
    }

    @AfterEach
    void removeTheHooks() {
        Hooks.installDefault();
    }

    @Test
    void theIdleOpModeOfABootedControllerIsThereBeforeTimePasses() throws Exception {
        Hooks.install(kernel.hooks());
        startIdleOpMode();

        new DriverStation(kernel, hostThatStartsItsIdleOpModeOnStop());
        letTimePassAndJoin();

        assertEquals(0, Math.floorDiv(arrivedAt.get(), MS), "the simulated millisecond at which the thread arrived");
    }

    @Test
    void theIdleOpModeThatFollowsAStopIsThereBeforeTimePasses() throws Exception {
        Hooks.install(kernel.hooks());
        DriverStation station = new DriverStation(kernel, hostThatStartsItsIdleOpModeOnStop());
        kernel.runFor(7 * MS);

        station.stop();
        letTimePassAndJoin();

        assertEquals(7, Math.floorDiv(arrivedAt.get(), MS), "the simulated millisecond at which the thread arrived");
    }
}
