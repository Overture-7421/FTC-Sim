package dev.ftcsim.acceptance;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.ftcsim.app.Machine;
import dev.ftcsim.app.RealHost;
import dev.ftcsim.contracts.field.Alliance;
import dev.ftcsim.contracts.field.StartPose;
import dev.ftcsim.contracts.robot.GamepadState;
import dev.ftcsim.contracts.robot.OpModeDescriptor;
import dev.ftcsim.contracts.robot.RobotPhase;
import dev.ftcsim.contracts.session.FieldChoice;
import dev.ftcsim.contracts.session.Readout;
import dev.ftcsim.contracts.session.SessionRequest;
import dev.ftcsim.contracts.snapshot.BodyState;
import dev.ftcsim.contracts.snapshot.RobotJoint;
import dev.ftcsim.contracts.world.BodyPose;
import dev.ftcsim.field.EntityIds;
import dev.ftcsim.field.FieldSetup;
import dev.ftcsim.game.biobuzz.BiobuzzField;
import dev.ftcsim.game.biobuzz.BiobuzzIds;
import dev.ftcsim.importer.pack.PreparedProgram;
import dev.ftcsim.link.RemoteSimulatorLink;
import dev.ftcsim.simulator.RobotProgram;
import dev.ftcsim.simulator.SimulationSession;
import dev.ftcsim.simulator.robot.RobotDesign;
import dev.ftcsim.simulator.robot.RobotSpec;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.OptionalInt;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.junit.jupiter.api.io.TempDir;

/**
 * End-to-end validation of Katana (Overture 23619's post-competition BIOBUZZ code, {@code FRC-23619-2027}) on the
 * built-in BIOBUZZ robot and field: every OpMode, every mechanism, autonomous routines and TeleOp chassis speeds
 * against {@code PlayOffs_M7/speeds.csv}. Runs when {@code -Pftcsim.katanaPackage=<folder>} is supplied.
 */
@Timeout(3600)
class KatanaTests {

    private static final long SECOND = 1_000_000_000L;
    private static final double INCH = 0.0254;
    private static final BiobuzzField FIELD = new BiobuzzField();

    private static void report(String line) {
        System.out.println("KATANA> " + line);
    }

    private static StartPose startPose(String name) {
        return FIELD.description().startPoses().stream()
                .filter(p -> p.name().equals(name))
                .findFirst()
                .orElseThrow();
    }

    private static int scoreCount(SimulationSession session, String label) {
        return session.score().lines().stream()
                .filter(l -> l.label().equals(label))
                .mapToInt(l -> l.count())
                .sum();
    }

    private static double jointDegrees(SimulationSession session, RobotJoint joint) {
        BodyState body = session.snapshot().bodies().stream()
                .filter(b -> b.kind() == joint.kind())
                .findFirst()
                .orElseThrow();
        return Math.toDegrees(body.x());
    }

    @Test
    void everyOpModeInitialisesStartsAndStopsCleanly() throws Exception {
        PreparedProgram prepared = KatanaFixture.prepared();
        RobotProgram program = KatanaFixture.program(prepared);
        RobotSpec profile = RobotDesign.biobuzz().spec();

        List<OpModeDescriptor> opModes;
        StartPose first = startPose("RED wall, centre");
        try (TestSessions.Handle handle = TestSessions.open(
                profile, program, FIELD, new FieldSetup(1, Alliance.RED), first.x(), first.y(), first.headingRadians())) {
            opModes = handle.session.opModes();
        }
        report("SDK " + prepared.sdkVersion() + " lists " + opModes.size() + " OpModes: "
                + opModes.stream().map(OpModeDescriptor::name).toList());
        assertTrue(opModes.size() >= 11, opModes.toString());

        for (OpModeDescriptor opMode : opModes) {
            Alliance alliance = opMode.name().toLowerCase(Locale.ROOT).contains("blue") ? Alliance.BLUE : Alliance.RED;
            StartPose start = startPose((alliance == Alliance.RED ? "RED" : "BLUE") + " wall, centre");
            try (TestSessions.Handle handle = TestSessions.open(
                    profile, program, FIELD, new FieldSetup(1, alliance), start.x(), start.y(), start.headingRadians())) {
                SimulationSession session = handle.session;
                session.init(opMode.name());
                session.runFor(2 * SECOND);
                assertEquals(RobotPhase.INIT, session.phase(), opMode.name() + " did not reach INIT: " + session.telemetry().error());
                session.start();
                session.runFor(3 * SECOND);
                session.stop();
                session.runFor(SECOND);
                assertEquals(RobotPhase.IDLE, session.phase(), opMode.name() + " did not stop");
                assertEquals(List.of(), session.unmapped(), opMode.name() + " unmapped devices");
                assertEquals(List.of(), session.problems(), opMode.name() + " session problems");
                assertTrue(session.telemetry().warnings().isBlank(), opMode.name() + " warnings: " + session.telemetry().warnings());
                assertTrue(session.telemetry().error().isBlank(), opMode.name() + " error: " + session.telemetry().error());
            }
        }
    }

    @Test
    void autoTippingTipsTheHiveFromPreloadsCollectsGardenAndFlowerBallsAndParksOnBothAlliances() throws Exception {
        PreparedProgram prepared = KatanaFixture.prepared();
        RobotProgram program = KatanaFixture.program(prepared);
        RobotSpec profile = RobotDesign.biobuzz().spec();

        for (Alliance alliance : List.of(Alliance.RED, Alliance.BLUE)) {
            StartPose start = startPose(alliance == Alliance.RED ? "RED audience wall" : "BLUE scoring wall");
            String autoName = alliance == Alliance.RED ? "AutoTipping - Red" : "AutoTipping - Blue";
            String teleName = alliance == Alliance.RED ? "Teleop - Red" : "Teleop - Blue";
            int bestTips = 0;
            int bestPoints = 0;
            for (int attempt = 1; attempt <= 2 && bestTips < 2; attempt++) {
                try (TestSessions.Handle handle = TestSessions.open(
                        profile, program, FIELD, new FieldSetup(attempt, alliance), start.x(), start.y(), start.headingRadians())) {
                    SimulationSession session = handle.session;
                    session.armMatch(autoName, teleName);
                    session.runFor(2 * SECOND);
                    session.startMatch();
                    for (int s = 1; s <= 30; s++) {
                        session.runFor(SECOND);
                        BodyPose pose = session.world().bodyPose(EntityIds.CHASSIS);
                        String hw = session.hardware().stream()
                                .filter(r -> r.name().equals("storage magazine") || r.name().equals("shooterLeft"))
                                .map((Readout r) -> r.name() + "=" + r.value().split("  ")[0])
                                .collect(Collectors.joining(", "));
                        String sc = session.score().lines().stream()
                                .filter(l -> l.count() > 0)
                                .map(l -> l.label() + ":" + l.count() + "(" + l.points() + ")")
                                .collect(Collectors.joining("; "));
                        report(String.format(Locale.ROOT, "[%s #%d] t=%2ds pose=(%.2f,%.2f,%.2f) tur=%.1f | %s | %s",
                                autoName, attempt, s, pose.x(), pose.y(), pose.yaw(),
                                Math.toDegrees(session.rig().turretYawRadians()), sc, hw));
                    }
                    int tips = scoreCount(session, "HIVE TIP in AUTO");
                    int leave = scoreCount(session, "LEAVE");
                    int park = scoreCount(session, "AUTO PARK");
                    bestTips = Math.max(bestTips, tips);
                    bestPoints = Math.max(bestPoints, session.score().total());
                    assertEquals(1, leave, autoName + " should score LEAVE");
                    assertEquals(1, park, autoName + " should score AUTO PARK");
                    assertEquals(List.of(), session.problems(), autoName + " problems");
                }
            }
            report(autoName + " best HIVE TIPs=" + bestTips + " best total=" + bestPoints);
            assertTrue(bestTips >= 2, autoName + " should complete both HIVE TIPs (preloads + garden + flower): bestTips=" + bestTips);
        }
    }

    @Test
    void autoParkWaitsAndParksInTheLoadingZoneOnBothAlliances() throws Exception {
        PreparedProgram prepared = KatanaFixture.prepared();
        RobotProgram program = KatanaFixture.program(prepared);
        RobotSpec profile = RobotDesign.biobuzz().spec();

        for (Alliance alliance : List.of(Alliance.RED, Alliance.BLUE)) {
            StartPose start = startPose(alliance == Alliance.RED ? "RED wall, scoring corner" : "BLUE wall, audience corner");
            String autoName = alliance == Alliance.RED ? "AutoPark - Red" : "AutoPark - Blue";
            String teleName = alliance == Alliance.RED ? "Teleop - Red" : "Teleop - Blue";
            try (TestSessions.Handle handle = TestSessions.open(
                    profile, program, FIELD, new FieldSetup(1, alliance), start.x(), start.y(), start.headingRadians())) {
                SimulationSession session = handle.session;
                session.armMatch(autoName, teleName);
                session.runFor(2 * SECOND);
                session.startMatch();
                session.runFor(30 * SECOND);
                assertEquals(1, scoreCount(session, "LEAVE"), autoName + " LEAVE: " + session.score());
                assertEquals(1, scoreCount(session, "AUTO PARK"), autoName + " AUTO PARK: " + session.score());
                assertEquals(List.of(), session.problems());
            }
        }
    }

    @Test
    void teleopExercisesEveryMechanismAndReplicatesCompetitionChassisSpeeds() throws Exception {
        PreparedProgram prepared = KatanaFixture.prepared();
        RobotProgram program = KatanaFixture.program(prepared);
        RobotSpec profile = RobotDesign.biobuzz().spec();
        StartPose start = startPose("RED wall, centre");

        try (TestSessions.Handle handle = TestSessions.open(
                profile, program, FIELD, new FieldSetup(1, Alliance.RED), start.x(), start.y(), start.headingRadians())) {
            SimulationSession session = handle.session;
            session.init("Teleop - Red");
            session.runFor(2 * SECOND);
            session.start();
            session.runFor(2 * SECOND);

            // 1. Drive onto the open Audience side of the Red HIVE, then hold right trigger to aim, open brake and tip it
            session.setGamepad(1, GamepadState.sticks(1f, -0.3f, 0f, 0f));
            session.runFor(SECOND);
            session.setGamepad(1, GamepadState.NEUTRAL);
            session.runFor(SECOND);
            GamepadState rightTrigger = new GamepadState(
                    0f, 0f, 0f, 0f, 0f, 1f, false, false, false, false, false, false, false, false, false, false, false, false,
                    false, false, false);
            session.setGamepad(1, rightTrigger);
            for (int i = 0; i < 60 && scoreCount(session, "HIVE TIP in TELEOP") == 0; i++) {
                session.runFor(SECOND / 10);
            }
            session.setGamepad(1, GamepadState.NEUTRAL);
            session.runFor(SECOND / 2);
            assertEquals(1, scoreCount(session, "HIVE TIP in TELEOP"),
                    "right trigger tips the Red HIVE in TeleOp: " + session.telemetry().lines());

            // 2. Colibri arms: Button A lowers arms (~2.25 deg), releasing A stows them (~99 deg)
            double stowed = jointDegrees(session, RobotJoint.COLIBRI_LEFT);
            assertTrue(stowed > 90.0, "colibri starts stowed up: " + stowed);
            GamepadState buttonA = new GamepadState(
                    0f, 0f, 0f, 0f, 0f, 0f, false, false, false, false, true, false, false, false, false, false, false, false,
                    false, false, false);
            session.setGamepad(1, buttonA);
            session.runFor(SECOND);
            double lowered = jointDegrees(session, RobotJoint.COLIBRI_LEFT);
            assertTrue(lowered < 5.0, "button A lowers colibri plate to FLOWER height: " + lowered);
            session.setGamepad(1, GamepadState.NEUTRAL);
            session.runFor(SECOND);
            assertTrue(jointDegrees(session, RobotJoint.COLIBRI_LEFT) > 90.0, "releasing A stows colibri back up");

            // 3. Intake + sensors + Outtake (Button B): spawn a POLLEN in front of the intake, intake it, then outtake it
            BodyPose here = session.world().bodyPose(EntityIds.CHASSIS);
            int extraPollen = 9500;
            session.world().spawnPiece(
                    extraPollen, BiobuzzIds.KIND_POLLEN, FIELD.pieceSpecs().get(BiobuzzIds.KIND_POLLEN),
                    new dev.ftcsim.physics.Vector3(here.x() + 0.30 * Math.cos(here.yaw()), here.y() + 0.30 * Math.sin(here.yaw()), 0.04),
                    dev.ftcsim.physics.Vector3.ZERO);
            GamepadState leftTrigger = new GamepadState(
                    0f, 0f, 0f, 0f, 1f, 0f, false, false, false, false, false, false, false, false, false, false, false, false,
                    false, false, false);
            session.setGamepad(1, leftTrigger);
            session.runFor(SECOND);
            assertTrue(!session.world().hasPiece(extraPollen), "left trigger intakes the POLLEN into storage");
            GamepadState buttonB = new GamepadState(
                    0f, 0f, 0f, 0f, 0f, 0f, false, false, false, false, false, true, false, false, false, false, false, false,
                    false, false, false);
            session.setGamepad(1, buttonB);
            session.runFor(SECOND);
            session.setGamepad(1, GamepadState.NEUTRAL);
            assertTrue(session.world().hasPiece(extraPollen), "button B outtakes the POLLEN back onto the field");
            assertEquals(List.of(), session.problems());
        }

        // 4. TeleOp chassis speed envelope on open floor through Katana's own Drive + Follower + Constants:
        //    replicates PlayOffs_M7/speeds.csv sprint forward (~86 in/s), strafe (~65 in/s) and spin (~5.8 rad/s at 0.85 turnMultiplier)
        double maxVxInS = 0;
        double maxVyInS = 0;
        double maxWz = 0;
        for (int maneuver = 0; maneuver < 3; maneuver++) {
            try (TestSessions.Handle handle = TestSessions.open(profile, program, null, null, 0, 0, Math.PI / 2)) {
                SimulationSession session = handle.session;
                session.init("Teleop - Red");
                session.runFor(2 * SECOND);
                session.start();
                session.runFor(SECOND / 2);
                GamepadState input = switch (maneuver) {
                    case 0 -> GamepadState.sticks(0f, -1f, 0f, 0f);
                    case 1 -> GamepadState.sticks(-1f, 0f, 0f, 0f);
                    default -> GamepadState.sticks(0f, 0f, -1f, 0f);
                };
                session.setGamepad(1, input);
                for (int i = 0; i < 40; i++) {
                    session.runFor(SECOND / 20);
                    BodyPose p = session.world().bodyPose(EntityIds.CHASSIS);
                    double vxLocal = (p.vx() * Math.cos(p.yaw()) + p.vy() * Math.sin(p.yaw())) / INCH;
                    double vyLocal = (-p.vx() * Math.sin(p.yaw()) + p.vy() * Math.cos(p.yaw())) / INCH;
                    if (maneuver == 0) {
                        maxVxInS = Math.max(maxVxInS, Math.abs(vxLocal));
                    } else if (maneuver == 1) {
                        maxVyInS = Math.max(maxVyInS, Math.abs(vyLocal));
                    } else {
                        maxWz = Math.max(maxWz, Math.abs(p.wz()));
                    }
                }
                session.stop();
                session.runFor(SECOND / 2);
                assertEquals(List.of(), session.problems());
            }
        }
        report(String.format(Locale.ROOT, "TeleOp speeds: maxVx=%.2f in/s, maxVy=%.2f in/s, maxWz=%.2f rad/s",
                maxVxInS, maxVyInS, maxWz));
        assertTrue(maxVxInS >= 82.0 && maxVxInS <= 90.0, "TeleOp forward sprint replicates PlayOffs_M7 (~86 in/s): " + maxVxInS);
        assertTrue(maxVyInS >= 61.0 && maxVyInS <= 69.0, "TeleOp strafe sprint replicates PlayOffs_M7 (~65 in/s): " + maxVyInS);
        assertTrue(maxWz >= 5.4 && maxWz <= 6.3, "TeleOp spin at 0.85 turnMultiplier replicates PlayOffs_M7 p99.5 (~5.8 rad/s): " + maxWz);
    }

    @Test
    void katanaOpensAndRunsInTheRealTwoProcessWorker(@TempDir Path temp) throws Exception {
        PreparedProgram prepared = KatanaFixture.prepared();
        RealHost host = WorkerFixtures.realHost(temp, Machine.real());
        RemoteSimulatorLink link = (RemoteSimulatorLink) host.openLink();
        long pid = link.workerPid().orElseThrow();
        LinkRecorder ui = new LinkRecorder(link, Duration.ofMinutes(5));
        try {
            ui.waitFor(() -> !ui.catalogues.isEmpty(), "catalogue");
            FieldChoice field = ui.catalogues.get(0).fields().stream()
                    .filter(c -> c.id().equals("biobuzz"))
                    .findFirst()
                    .orElseThrow();
            StartPose start = field.startPoses().get(0);
            link.open(new SessionRequest(
                    prepared.directory().toString(), field.id(), Alliance.RED, 1L,
                    start.x(), start.y(), start.headingRadians(), 1.0));
            ui.waitFor(() -> !ui.opened.isEmpty(), "session opened");
            assertTrue(ui.opened.get(0).opModes().stream().anyMatch(o -> o.name().equals("Teleop - Red")));

            link.init("Teleop - Red");
            ui.waitFor(() -> ui.status != null && ui.status.phase() == RobotPhase.INIT, "Teleop - Red INIT");
            link.start();
            ui.waitFor(() -> ui.status.phase() == RobotPhase.RUNNING, "Teleop - Red RUNNING");
            ui.waitFor(() -> ui.status.telemetry().lines().stream().anyMatch(l -> l.contains("Turret Health: OK")),
                    "healthy turret telemetry");
            assertEquals(List.of(), ui.failures);
            assertEquals(List.of(), ui.refusals);
            assertEquals("", ui.status.telemetry().error());
            assertEquals(List.of(), ui.status.problems());

            link.close();
            assertEquals(OptionalInt.of(0), link.workerExitCode());
            assertFalse(WorkerFixtures.alive(pid));
            List<String> log = Files.readAllLines(link.workerLog().orElseThrow());
            assertEquals(List.of(), log.stream().filter(l -> l.contains("[stderr] WARNING")).toList());
        } finally {
            link.close();
            ProcessHandle.of(pid).ifPresent(ProcessHandle::destroyForcibly);
            host.close();
        }
    }
}
