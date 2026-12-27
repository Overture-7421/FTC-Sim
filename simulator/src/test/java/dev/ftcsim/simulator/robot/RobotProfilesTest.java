package dev.ftcsim.simulator.robot;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import dev.ftcsim.contracts.hardware.HardwareDirectory;
import dev.ftcsim.contracts.snapshot.RobotJoint;
import dev.ftcsim.contracts.world.Vec3;
import dev.ftcsim.hardware.device.rev.ThroughBoreEncoder;
import dev.ftcsim.mechanisms.CaptureSpec;
import dev.ftcsim.mechanisms.Condition;
import dev.ftcsim.mechanisms.LaunchSpec;
import dev.ftcsim.mechanisms.StorageSpec;
import dev.ftcsim.mechanisms.Volume;
import dev.ftcsim.physics.DcMotor;
import dev.ftcsim.physics.MecanumConfig;
import dev.ftcsim.physics.WheelPosition;
import dev.ftcsim.simulator.robot.RobotSpec.CameraMount;
import dev.ftcsim.simulator.robot.RobotSpec.ColorSensor;
import dev.ftcsim.simulator.robot.RobotSpec.ImuMount;
import dev.ftcsim.simulator.robot.RobotSpec.Limelight;
import dev.ftcsim.simulator.robot.RobotSpec.Motor;
import dev.ftcsim.simulator.robot.RobotSpec.Servo;
import dev.ftcsim.simulator.robot.RobotSpec.ServoJoint;
import dev.ftcsim.simulator.robot.RobotSpec.Shaft;
import dev.ftcsim.simulator.robot.RobotSpec.Turret;
import dev.ftcsim.simulator.robot.RobotSpec.TurretEncoder;
import dev.ftcsim.simulator.robot.RobotSpec.Wheel;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Every number of the two built-in robots, spelled out, so that a change to any of them fails here and is made on purpose. */
class RobotProfilesTest {

    private static final String BARE = MotorCatalog.GOBILDA_BARE;
    private static final List<Vec3> DECODE_PATH = List.of(
            new Vec3(0.27, 0.0, -0.10), new Vec3(0.05, 0.0, 0.0), new Vec3(-0.12, 0.0, 0.26));

    private static double rollerFriction() {
        DcMotor bare = MotorCatalog.motor(BARE);
        return 0.05 * bare.stallTorqueNm() / bare.freeSpeedRadPerSec();
    }

    private static Motor wheel(int port, WheelPosition position, int polarity) {
        return new Motor(173, port, null, new Wheel(position, polarity), null);
    }

    private static Motor shaft(int port, String model, double inertia, double friction) {
        return new Motor(2, port, model, null, new Shaft(inertia, friction));
    }

    @Test
    void hornetsProfileHasTheNumbersItWasFittedWith() {
        RobotSpec spec = RobotProfiles.hornet();

        assertEquals("Hornet 2026 (estimated)", spec.name());
        assertEquals(
                List.of(
                        new HardwareDirectory.Hub(173, "Control Hub", true, true),
                        new HardwareDirectory.Hub(2, "Expansion Hub 2", false, false)),
                spec.hubs());
        assertEquals(173, spec.parentAddress());

        MecanumConfig chassis = new MecanumConfig(
                11.3, 0.4572, 0.4572, 0.3048, 0.03, 0.08, 0.048, 0.36, 0.36, MotorCatalog.motor(BARE, 13.7), 2.3e-4,
                0.0034, 9_200, 300, 0.8, 300, 0.5, 2.2, 0.12, 0.053);
        assertEquals(chassis, spec.chassis(), "every number of the chassis");

        assertEquals(
                Map.of(
                        "frontLeft", wheel(0, WheelPosition.FRONT_LEFT, -1),
                        "backLeft", wheel(1, WheelPosition.REAR_LEFT, -1),
                        "frontRight", wheel(2, WheelPosition.FRONT_RIGHT, 1),
                        "backRight", wheel(3, WheelPosition.REAR_RIGHT, 1),
                        "shooterLeft", shaft(0, BARE, 2.5e-4, 8.0e-5),
                        "shooterRight", shaft(1, BARE, 2.5e-4, 8.0e-5),
                        "intake", shaft(2, BARE, 2.0e-4 / (13.7 * 13.7), rollerFriction()),
                        "upMotor", shaft(3, BARE, 1.0e-4 / (13.7 * 13.7), rollerFriction())),
                spec.motors());
        assertEquals(
                List.of("frontLeft", "backLeft", "frontRight", "backRight", "shooterLeft", "shooterRight", "intake", "upMotor"),
                List.copyOf(spec.motors().keySet()));
        assertTrue(spec.servos().isEmpty());
        assertNull(spec.turret());

        List<StorageSpec.Drive> drives = List.of(
                new StorageSpec.Drive("intake", 0.025 / 13.7, 1, 0.0, 0.20),
                new StorageSpec.Drive("upMotor", 0.02 / 13.7, -1, 0.15, new StorageSpec("magazine", 3, DECODE_PATH, List.of()).lengthMeters()));
        assertEquals(List.of(new StorageSpec("magazine", 3, DECODE_PATH, drives)), spec.storages());
        assertEquals(
                List.of(new CaptureSpec(
                        "front", "magazine", new Volume(new Vec3(0.30, 0.0, -0.12), new Vec3(0.06, 0.20, 0.07)),
                        List.of(Condition.atLeast("intake", 10.0 * 13.7)), 0.10, 0.15)),
                spec.captures());
        assertEquals(
                List.of(new LaunchSpec(
                        "shooter", "magazine", List.of(Condition.atMost("upMotor", -20.0 * 13.7)),
                        List.of(new LaunchSpec.Wheel("shooterLeft", 0.05, 1), new LaunchSpec.Wheel("shooterRight", 0.05, 1)),
                        0.49, new Vec3(0.5736, 0.0, 0.8192), 0.3)),
                spec.launches());
        assertEquals(List.of(new ColorSensor("upSensor", 173, 2, -0.12, 0.09, 0.26, -90.0)), spec.colorSensors());
        assertEquals(new Limelight(new CameraMount(0.16, 0.0, 0.25, 0.0, 20.0, 0.0), "field", "1280x960"), spec.limelight());
        assertEquals(new ImuMount("UP", "FORWARD"), spec.imu());
    }

    @Test
    void biobuzzsProfileHasTheTeamsCalibratedHardware() {
        RobotSpec spec = RobotProfiles.biobuzz();

        assertEquals("BIOBUZZ", spec.name());
        assertEquals(11.3, spec.chassis().massKg());
        assertEquals(112.0 / 2000.0, spec.chassis().wheelRadiusM(), 1e-12);
        assertEquals(MotorCatalog.motor(MotorCatalog.SWYFT_SPIKE, 12.7), spec.chassis().motor());
        assertEquals(
                Map.of(
                        "lf", wheel(0, WheelPosition.FRONT_LEFT, -1),
                        "lr", wheel(1, WheelPosition.REAR_LEFT, -1),
                        "rf", wheel(2, WheelPosition.FRONT_RIGHT, 1),
                        "rr", wheel(3, WheelPosition.REAR_RIGHT, 1),
                        "intake", shaft(0, BARE, 4.0e-5 / (2.5 * 2.5), rollerFriction()),
                        "indexer", shaft(1, BARE, 1.0e-4 / (2.5 * 2.5), rollerFriction()),
                        "shooterLeft", shaft(2, BARE, 2.5e-4, 5.54e-5),
                        "shooterRight", shaft(3, BARE, 2.5e-4, 5.54e-5)),
                spec.motors());
        assertEquals(
                List.of("lf", "lr", "rf", "rr", "intake", "indexer", "shooterLeft", "shooterRight"),
                List.copyOf(spec.motors().keySet()));
        assertEquals(
                Map.of(
                        "turretLeft", new Servo(173, 0, ServoCatalog.AXON_MINI_MK2_6V),
                        "turretRight", new Servo(173, 5, ServoCatalog.AXON_MINI_MK2_6V, false, true),
                        "hood", new Servo(173, 1, ServoCatalog.GOBILDA_SUPER_SPEED, true, false),
                        "brake", new Servo(173, 2, ServoCatalog.GOBILDA_SUPER_SPEED, true, false),
                        "colibriLeft", new Servo(173, 3, ServoCatalog.GOBILDA_TORQUE, true, true),
                        "colibriRight", new Servo(173, 4, ServoCatalog.GOBILDA_TORQUE, true, false)),
                spec.servos());
        assertEquals(
                new Turret(
                        List.of("turretLeft", "turretRight"), 1.53, 1, 3.522 * 0.0254, 0.0, true,
                        List.of(
                                new TurretEncoder(5, ThroughBoreEncoder.V1, 5.5, 0.0, true),
                                new TurretEncoder(4, ThroughBoreEncoder.V1, 44.0 / 7.0, 0.45605 * 360.0, true))),
                spec.turret());
        assertEquals(new ImuMount("UP", "FORWARD"), spec.imu());
        CameraMount camera = spec.limelight().mount();
        assertEquals((3.522 + 5.434666889764) * 0.0254, camera.x(), 1e-12);
        assertEquals(0.0, camera.y());
        assertEquals(16.96944346457 * 0.0254 - 0.1824, camera.z(), 1e-12);
        assertEquals(0.0, camera.yawDegrees());
        assertEquals(41.0, camera.pitchDegrees());
        assertEquals(0.0, camera.rollDegrees());
        assertTrue(spec.limelight().onTurret());
        assertEquals(
                List.of(
                        new ColorSensor("upperSensor", 173, 2, 0.089, 0.065, 0.060, -90.0),
                        new ColorSensor("lowerSensor", 2, 0, 0.187, 0.065, -0.112, -90.0)),
                spec.colorSensors());
        assertEquals(
                List.of(
                        new ServoJoint(RobotJoint.HOOD, "hood", RobotProfiles.HOOD_RATIO, RobotProfiles.HOOD_REST_RADIANS, RobotProfiles.HOOD_RANGE_RADIANS),
                        new ServoJoint(RobotJoint.STOPPER, "brake", RobotProfiles.STOPPER_RATIO, 0.0),
                        new ServoJoint(RobotJoint.COLIBRI_LEFT, "colibriLeft", RobotProfiles.COLIBRI_RATIO, RobotProfiles.COLIBRI_REST_RADIANS),
                        new ServoJoint(RobotJoint.COLIBRI_RIGHT, "colibriRight", RobotProfiles.COLIBRI_RATIO, RobotProfiles.COLIBRI_REST_RADIANS)),
                spec.joints().servos());
    }

    @Test
    void theFieldChoosesTheProfile() {
        assertEquals(RobotProfiles.biobuzz(), RobotProfiles.forField("biobuzz"));
        assertEquals(RobotProfiles.hornet(), RobotProfiles.forField("decode"));
        assertEquals(RobotProfiles.hornet(), RobotProfiles.forField("none"));
    }
}
