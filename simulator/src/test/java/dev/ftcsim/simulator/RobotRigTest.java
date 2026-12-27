package dev.ftcsim.simulator;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.ftcsim.contracts.field.FieldTag;
import dev.ftcsim.contracts.field.Pose3;
import dev.ftcsim.contracts.hardware.CameraWire;
import dev.ftcsim.contracts.hardware.HardwareDirectory;
import dev.ftcsim.contracts.hardware.HubWire;
import dev.ftcsim.contracts.snapshot.RobotJoint;
import dev.ftcsim.hardware.device.bosch.Bno055Model;
import dev.ftcsim.hardware.device.gobilda.GoBildaPinpointModel;
import dev.ftcsim.hardware.device.rev.RevColorSensorV3Model;
import dev.ftcsim.hardware.lynx.Datagram;
import dev.ftcsim.hardware.lynx.DekaCommand;
import dev.ftcsim.hardware.lynx.MalformedFrameException;
import dev.ftcsim.simulator.robot.MotorCatalog;
import dev.ftcsim.simulator.robot.RobotProfiles;
import dev.ftcsim.simulator.robot.RobotSpec;
import dev.ftcsim.simulator.robot.ServoCatalog;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

/** The rig of a robot without wheels (so that no physics world is needed): its sensors, camera and idle pins, found as robot code would. */
class RobotRigTest {

    private static final int CONTROL_HUB = 173;
    private static final int EXPANSION_HUB = 2;
    private static final long STEP_NANOS = 4_166_667L;

    /** An upright tag two metres ahead of a robot at the origin, its face turned back at the robot. */
    private static final FieldTag TAG = new FieldTag(20, 0.1651, -1, new Pose3(2.0, 0.0, 0.45, -0.5, -0.5, 0.5, 0.5));

    private final AtomicLong clock = new AtomicLong();

    private static RobotSpec bareSpec(String name) {
        RobotSpec hornet = RobotProfiles.hornet();
        return new RobotSpec(
                name, hornet.hubs(), null, Map.of(), Map.of(), null, List.of(), List.of(), List.of(),
                hornet.imu(), List.of(), hornet.limelight(), RobotSpec.Joints.NONE);
    }

    private RobotRig rig(RobotSpec spec, long seed) {
        return RobotRig.build(
                spec, null, 1, 0, 0, 0, clock::get, (origin, direction, maxMeters) -> null,
                new RobotRig.Vision(List.of(TAG), id -> {
                    throw new IllegalArgumentException("no bodies");
                }, seed));
    }

    private static RobotSpec withColorSensors(RobotSpec spec, List<RobotSpec.ColorSensor> sensors) {
        return new RobotSpec(
                spec.name(), spec.hubs(), spec.chassis(), spec.motors(), spec.servos(), spec.turret(), spec.storages(), spec.captures(),
                spec.launches(), spec.imu(), sensors, spec.limelight(), spec.joints());
    }

    private RobotRig rigOf(RobotSpec spec) {
        return rig(spec, 1);
    }

    private RobotRig rig() {
        RobotSpec base = bareSpec("sensors");
        RobotSpec spec = new RobotSpec(
                base.name(), base.hubs(), null,
                Map.of("slide", new RobotSpec.Motor(EXPANSION_HUB, 0, MotorCatalog.GOBILDA_BARE, null, new RobotSpec.Shaft(1.0e-4, 5.0e-3))),
                Map.of(), null, List.of(), List.of(), List.of(), base.imu(),
                List.of(new RobotSpec.ColorSensor("upSensor", CONTROL_HUB, 2, 0.0, 0.0, 0.2, 0.0)),
                base.limelight(), RobotSpec.Joints.NONE);
        return rig(spec, 1);
    }

    private void runFor(RobotRig rig, long nanos) {
        long end = clock.get() + nanos;
        while (clock.get() < end) {
            clock.addAndGet(STEP_NANOS);
            rig.stepDevices(clock.get());
        }
    }

    private static String results(RobotRig rig, String camera, long now) {
        CameraWire.Reply reply = rig.cameras().get(camera, "/results", now);
        assertTrue(reply.ok(), "GET /results answered " + reply.status());
        return reply.body();
    }

    private static int numberAfter(String json, String key) {
        Matcher matcher = Pattern.compile("\"" + key + "\"\\s*:\\s*(\\d+)").matcher(json);
        assertTrue(matcher.find(), key + " is in " + json);
        return Integer.parseInt(matcher.group(1));
    }

    private Datagram send(RobotRig rig, int hub, DekaCommand command, int... payload) {
        byte[] bytes = new byte[payload.length];
        for (int i = 0; i < bytes.length; i++) {
            bytes[i] = (byte) payload[i];
        }
        HubWire.Exchange exchange = rig.bus().transmit(new Datagram(hub, 0, 1, 0, command.number(), bytes).encode());
        assertEquals(1, exchange.replies().size(), command.name());
        try {
            return Datagram.parse(exchange.replies().get(0));
        } catch (MalformedFrameException malformed) {
            throw new AssertionError(malformed);
        }
    }

    private ByteBuffer ask(RobotRig rig, int hub, DekaCommand command, int... payload) {
        Datagram reply = send(rig, hub, command, payload);
        assertEquals(0x8000 | command.number(), reply.packetId(), command + " was not answered");
        return ByteBuffer.wrap(reply.payload()).order(ByteOrder.LITTLE_ENDIAN);
    }

    @Test
    void everyRobotHasTheControlHubsImuThePinpointAndItsDeclaredColourSensorOnTheirBuses() {
        RobotRig rig = rig();

        assertTrue(rig.hub(CONTROL_HUB).answersAt(HardwareDirectory.EMBEDDED_IMU_BUS, Bno055Model.ADDRESS));
        assertTrue(rig.hub(CONTROL_HUB).answersAt(HardwareDirectory.Sensor.PINPOINT.bus(), GoBildaPinpointModel.ADDRESS));
        assertTrue(rig.hub(CONTROL_HUB).answersAt(2, RevColorSensorV3Model.ADDRESS));
        assertFalse(rig.hub(EXPANSION_HUB).answersAt(HardwareDirectory.EMBEDDED_IMU_BUS, Bno055Model.ADDRESS), "the Expansion Hub has no IMU of its own here");
    }

    @Test
    void aTurretServoTurnsTheTurretWhileTheHubSendsItAPulseAndStopsWhenTheOutputIsSwitchedOff() {
        RobotSpec base = bareSpec("servo");
        RobotSpec spec = new RobotSpec(
                base.name(), base.hubs(), null, Map.of(),
                Map.of("turretServo", new RobotSpec.Servo(CONTROL_HUB, 0, ServoCatalog.AXON_MINI_PLUS)),
                new RobotSpec.Turret("turretServo", 2.75, 1, 0, 0, false, List.of()),
                List.of(), List.of(), List.of(), base.imu(), List.of(), base.limelight(), RobotSpec.Joints.NONE);
        RobotRig rig = RobotRig.build(
                spec, null, 1, 0, 0, 0, clock::get, (origin, direction, maxMeters) -> null, RobotRig.Vision.NONE);
        assertEquals(new HardwareDirectory.ServoWiring(CONTROL_HUB, 0, true), rig.wiring().servo("turretServo"));
        assertEquals(0.0, rig.turretYawRadians());

        send(rig, CONTROL_HUB, DekaCommand.SET_SERVO_CONFIGURATION, 0, 0x20, 0x4E);
        send(rig, CONTROL_HUB, DekaCommand.SET_SERVO_PULSE_WIDTH, 0, 0x08, 0x07);
        send(rig, CONTROL_HUB, DekaCommand.SET_SERVO_ENABLE, 0, 1);
        tickFor(rig, 1.0);

        double settled = 0.3 * ServoCatalog.noLoadRadPerSec("axon-mini-plus");
        assertEquals(settled * (1.0 - 0.03) / 2.75, rig.turretYawRadians(), 0.002, "a pulse of 1800 us is 0.3 of full speed, 2.75 servo turns to a turret turn");
        assertEquals(settled, rig.plantView().shaftSpeedRadPerSec("turretServo"), 1e-3);

        send(rig, CONTROL_HUB, DekaCommand.SET_SERVO_ENABLE, 0, 0);
        tickFor(rig, 0.5);
        double stopped = rig.turretYawRadians();
        tickFor(rig, 0.5);
        assertEquals(stopped, rig.turretYawRadians(), 1e-6, "with its output off the servo holds still");
    }

    @Test
    void biobuzzDualSixVoltTurretNeedsItsMirroredServoReversedAndOutpacesThePreviousProfile() {
        RobotSpec bio = RobotProfiles.biobuzz();
        RobotRig rig = rigOf(new RobotSpec(
                bio.name(), bio.hubs(), null, Map.of(), bio.servos(), bio.turret(), List.of(), List.of(), List.of(),
                bio.imu(), bio.colorSensors(), bio.limelight(), bio.joints()));
        int left = rig.wiring().servo("turretLeft").port();
        int right = rig.wiring().servo("turretRight").port();
        assertEquals(new HardwareDirectory.ServoWiring(CONTROL_HUB, 0, true), rig.wiring().servo("turretLeft"));
        assertEquals(new HardwareDirectory.ServoWiring(CONTROL_HUB, 5, true), rig.wiring().servo("turretRight"));

        // The right servo faces the left one. Drive the left at full command (2500 us = 0x09C4) and the right at the
        // opposite one (500 us = 0x01F4) for 1 s and compare against the previous 5 V, 2.75:1 profile.
        send(rig, CONTROL_HUB, DekaCommand.SET_SERVO_CONFIGURATION, left, 0x20, 0x4E);
        send(rig, CONTROL_HUB, DekaCommand.SET_SERVO_PULSE_WIDTH, left, 0xC4, 0x09);
        send(rig, CONTROL_HUB, DekaCommand.SET_SERVO_ENABLE, left, 1);
        send(rig, CONTROL_HUB, DekaCommand.SET_SERVO_CONFIGURATION, right, 0x20, 0x4E);
        send(rig, CONTROL_HUB, DekaCommand.SET_SERVO_PULSE_WIDTH, right, 0xF4, 0x01);
        send(rig, CONTROL_HUB, DekaCommand.SET_SERVO_ENABLE, right, 1);
        tickFor(rig, 1.0);

        double newSettled = ServoCatalog.noLoadRadPerSec(ServoCatalog.AXON_MINI_MK2_6V);
        double expectedNewYaw = newSettled * (1.0 - 0.03) / 1.53;
        double previousYaw = ServoCatalog.noLoadRadPerSec(ServoCatalog.AXON_MINI_PLUS) * (1.0 - 0.03) / 2.75;
        assertEquals(expectedNewYaw, rig.turretYawRadians(), 0.005);
        assertTrue(rig.turretYawRadians() / previousYaw > 2.1, "6 V Mk2 at 1.53:1 is more than 2.1x faster than 5 V Mini+ at 2.75:1");

        // Equal-strength averaging: the same command to both makes them push against each other, so the turret holds its yaw.
        send(rig, CONTROL_HUB, DekaCommand.SET_SERVO_PULSE_WIDTH, right, 0xC4, 0x09); // 2500 us (+1.0), as the left
        tickFor(rig, 0.25);
        double settledOpposed = rig.turretYawRadians();
        tickFor(rig, 0.5);
        assertEquals(settledOpposed, rig.turretYawRadians(), 1e-4, "the same command to servos that face each other cancels out once settled");
    }

    @Test
    void theJoinedColibriArmsShareOneAngleWhenTheirServoCommandsDiffer() {
        RobotSpec bio = RobotProfiles.biobuzz();
        RobotRig rig = rigOf(new RobotSpec(
                bio.name(), bio.hubs(), null, Map.of(), bio.servos(), bio.turret(), List.of(), List.of(), List.of(),
                bio.imu(), bio.colorSensors(), bio.limelight(), bio.joints()));
        int left = rig.wiring().servo("colibriLeft").port();
        int right = rig.wiring().servo("colibriRight").port();
        send(rig, CONTROL_HUB, DekaCommand.SET_SERVO_CONFIGURATION, left, 0x20, 0x4E);
        send(rig, CONTROL_HUB, DekaCommand.SET_SERVO_PULSE_WIDTH, left, 0xCA, 0x05); // 1482 us (pos 0.49, mirrored -> 0 degrees)
        send(rig, CONTROL_HUB, DekaCommand.SET_SERVO_ENABLE, left, 1);
        send(rig, CONTROL_HUB, DekaCommand.SET_SERVO_CONFIGURATION, right, 0x20, 0x4E);
        send(rig, CONTROL_HUB, DekaCommand.SET_SERVO_PULSE_WIDTH, right, 0xBE, 0x08); // 2238 us (pos 0.91 -> 90 degrees)
        send(rig, CONTROL_HUB, DekaCommand.SET_SERVO_ENABLE, right, 1);
        tickFor(rig, 1.5);
        for (RobotJoint joint : List.of(RobotJoint.COLIBRI_LEFT, RobotJoint.COLIBRI_RIGHT)) {
            double angle = rig.jointBodies().stream().filter(b -> b.kind() == joint.kind()).findFirst().orElseThrow().x();
            assertEquals(45, Math.toDegrees(angle), 0.5);
        }
    }

    private void tickFor(RobotRig rig, double seconds) {
        for (int i = 0; i < Math.round(seconds * 1000); i++) {
            clock.addAndGet(1_000_000L);
            rig.tick(clock.get());
        }
    }

    @Test
    void theSensorsAreFoundByKindOrDeclaredNameAndAreNotReportedAsUnmappedButASecondNameIsRefused() {
        RobotRig rig = rig();

        assertEquals(new HardwareDirectory.I2cWiring(CONTROL_HUB, 1, true), rig.wiring().sensor("odopods", HardwareDirectory.Sensor.PINPOINT));
        assertEquals(new HardwareDirectory.I2cWiring(CONTROL_HUB, 2, true), rig.wiring().colorSensor("upSensor"));
        assertEquals(new HardwareDirectory.I2cWiring(CONTROL_HUB, 0, true), rig.wiring().imu("gyro"));
        assertEquals(List.of(), rig.wiring().unmappedNames());
        assertThrows(IllegalStateException.class, () -> rig.wiring().sensor("second", HardwareDirectory.Sensor.PINPOINT));
        assertThrows(IllegalArgumentException.class, () -> rig.wiring().colorSensor("whatever"));
    }

    @Test
    void everyDeclaredColourSensorIsAttachedOnItsOwnHubAndBusAndARobotWithoutOneHasNone() {
        RobotSpec design = bareSpec("sensors");
        RobotRig two = rigOf(withColorSensors(design, List.of(
                new RobotSpec.ColorSensor("upSensor", CONTROL_HUB, 2, 0.0, 0.0, 0.2, 0.0),
                new RobotSpec.ColorSensor("intakeSensor", EXPANSION_HUB, 0, 0.0, 0.0, 0.2, 0.0))));
        RobotRig none = rigOf(withColorSensors(design, List.of()));

        assertEquals(new HardwareDirectory.I2cWiring(CONTROL_HUB, 2, true), two.wiring().colorSensor("upSensor"));
        assertEquals(new HardwareDirectory.I2cWiring(EXPANSION_HUB, 0, true), two.wiring().colorSensor("intakeSensor"));
        assertTrue(two.hub(CONTROL_HUB).answersAt(2, RevColorSensorV3Model.ADDRESS));
        assertTrue(two.hub(EXPANSION_HUB).answersAt(0, RevColorSensorV3Model.ADDRESS));
        assertFalse(none.hub(CONTROL_HUB).answersAt(2, RevColorSensorV3Model.ADDRESS));
        assertEquals(List.of(), none.wiring().colorSensorNames());
    }

    @Test
    void theLimelightIsPluggedInUnderTheFirstNameThatAsksAndSeesTheFieldsTagsThroughTheMappedMount() {
        RobotRig rig = rig();

        assertTrue(rig.environment().cameras().connect("limelight"));
        runFor(rig, 300_000_000L);
        String json = results(rig, "limelight", clock.get());

        assertEquals(1, numberAfter(json, "v"));
        assertEquals(20, numberAfter(json, "fID"));
        assertEquals(1, numberAfter(json, "botpose_tagcount"));
        assertEquals(List.of(), rig.cameras().problems());

        assertFalse(rig.environment().cameras().connect("webcam"));
        assertEquals(1, rig.cameras().problems().size());
        assertTrue(rig.cameras().problems().get(0).contains("\"webcam\"") && rig.cameras().problems().get(0).contains("\"limelight\""));
    }

    @Test
    void aLimelightMountedTurnedAwayFromTheTagDoesNotSeeIt() {
        RobotSpec base = bareSpec("turned");
        RobotSpec turned = new RobotSpec(
                base.name(), base.hubs(), null, Map.of(), Map.of(), null, List.of(), List.of(), List.of(),
                base.imu(), List.of(),
                new RobotSpec.Limelight(new RobotSpec.CameraMount(0.16, 0.0, 0.25, 90.0, 20.0, 0.0), "field", "1280x960"),
                RobotSpec.Joints.NONE);
        RobotRig rig = rig(turned, 1);
        rig.environment().cameras().connect("limelight");

        runFor(rig, 300_000_000L);

        assertEquals(0, numberAfter(results(rig, "limelight", clock.get()), "v"), "yawed 90 degrees left, it looks at the wall, not at the tag");
    }

    @Test
    void theFieldSeedFixesTheNoiseOfTheImage() {
        String[] replies = new String[3];
        long[] seeds = {7, 7, 8};
        for (int i = 0; i < seeds.length; i++) {
            clock.set(0);
            RobotRig rig = rig(bareSpec("noise"), seeds[i]);
            rig.environment().cameras().connect("limelight");
            runFor(rig, 300_000_000L);
            replies[i] = results(rig, "limelight", clock.get());
        }

        assertEquals(replies[0], replies[1], "the same seed gives the same bytes");
        assertNotEquals(replies[0], replies[2], "another seed gives other noise");
    }

    @Test
    void pinsNothingIsConnectedToReadIdleAndAreReportedOnceRead() {
        RobotRig rig = rig();

        assertEquals(0xFF, ask(rig, CONTROL_HUB, DekaCommand.GET_ALL_DIO_INPUTS).get() & 0xFF, "open pins are pulled high");
        assertEquals(0, ask(rig, CONTROL_HUB, DekaCommand.GET_ADC, 1, 0).getShort(), "an unconnected analog pin reads 0 V");
        assertEquals(0xFF, ask(rig, EXPANSION_HUB, DekaCommand.GET_ALL_DIO_INPUTS).get() & 0xFF);
        ask(rig, CONTROL_HUB, DekaCommand.GET_SINGLE_DIO_INPUT, 6);

        assertTrue(rig.hub(CONTROL_HUB).unboundDigitalPorts().contains(6));
        assertTrue(rig.hub(CONTROL_HUB).unboundAnalogPorts().contains(1));
    }

    @Test
    void aPinNameRobotCodeAsksForGetsTheNextFreeChannelAndIsReportedAsUnmapped() {
        RobotRig rig = rig();

        assertEquals(new HardwareDirectory.DigitalWiring(CONTROL_HUB, 0, false), rig.wiring().digital("limit"));
        assertEquals(new HardwareDirectory.DigitalWiring(CONTROL_HUB, 1, false), rig.wiring().digital("beam"));
        assertEquals(new HardwareDirectory.AnalogWiring(CONTROL_HUB, 0, false), rig.wiring().analog("pot"));
        assertEquals(List.of("limit", "beam", "pot"), rig.wiring().unmappedNames());
    }
}
