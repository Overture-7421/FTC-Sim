package dev.ftcsim.simulator.robot;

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
import dev.ftcsim.simulator.robot.RobotSpec.Joints;
import dev.ftcsim.simulator.robot.RobotSpec.Limelight;
import dev.ftcsim.simulator.robot.RobotSpec.Motor;
import dev.ftcsim.simulator.robot.RobotSpec.Servo;
import dev.ftcsim.simulator.robot.RobotSpec.ServoJoint;
import dev.ftcsim.simulator.robot.RobotSpec.Shaft;
import dev.ftcsim.simulator.robot.RobotSpec.Turret;
import dev.ftcsim.simulator.robot.RobotSpec.TurretEncoder;
import dev.ftcsim.simulator.robot.RobotSpec.Wheel;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The two built-in robots of the simulator: Hornet (on DECODE and the bare floor) and BIOBUZZ. They are the team's own
 * robots, so refitting one means editing the numbers here.
 *
 * <p>Hornet's are the numbers it was fitted on ({@code docs/robots/hornet-fit.md}). BIOBUZZ's come from the team's
 * actuator table, CAD and calibrated team code; the colour sensors' mounts are estimates from the ball path, not
 * measured.
 */
public final class RobotProfiles {

    private static final int CONTROL_HUB = 173;
    private static final int EXPANSION_HUB = 2;
    private static final String YELLOW_JACKET = MotorCatalog.GOBILDA_BARE;

    private static final String STORAGE = "magazine";
    private static final String INTAKE = "front";
    private static final String LAUNCHER = "shooter";

    /**
     * BIOBUZZ's calibrated Limelight pose: 5.434666889764 inches ahead of the turret's 3.522 inch pivot,
     * 16.96944346457 inches above the floor, pitched 41 degrees up. The profile uses the chassis box centre, 0.1824 m
     * above the floor, as its origin.
     */
    public static final CameraMount BIOBUZZ_CAMERA = new CameraMount(
            (3.522 + 5.434666889764) * 0.0254, 0.0, 16.96944346457 * 0.0254 - 0.1824, 0.0, 41.0, 0.0);

    /** Servo turns to one turn of a colibri arm (the CAD's 40:30 gears). */
    public static final double COLIBRI_RATIO = 40.0 / 30.0;

    /**
     * The colibri arm's angle when its 300-degree servo is at 0 rad (position 1.0 on the mirrored left servo):
     * calibrated so the team's open position (0.49) puts the arms down at 0 degrees (FLOWER height) and closed (0.05)
     * stows them up at 99 degrees.
     */
    public static final double COLIBRI_REST_RADIANS = -Math.toRadians((1.0 - 0.49) * 300.0 / COLIBRI_RATIO);

    /** Servo turns to one turn of the hood (the CAD's 28:14 spur stage and 365:72 hood arc: 365:36 = 10.1389). */
    public static final double HOOD_RATIO = 365.0 / 36.0;

    /** Servo turns to one turn of the stopper. */
    public static final double STOPPER_RATIO = 1.0;

    /** The hood's angle above level with its servo's shaft at 0: the lower limit of its range in the CAD. */
    public static final double HOOD_REST_RADIANS = Math.toRadians(1.0);

    /** How high a piece leaves with the servo's shaft at 0, the hood at its 1 degree: 51 degrees, and the hood's angle adds to it. */
    public static final double HOOD_BASE_ELEVATION_RADIANS = Math.toRadians(51.0);

    /**
     * How far the hood turns from its rest to its stop: 27 degrees, which sends a piece up at 51 to 78 degrees, fitted
     * to the team's competition shot table ({@code LaunchConstants}, 24.3 to 64.1 in). The servo (a Super Speed, 300
     * degrees) reaches it at position 0.9125.
     */
    public static final double HOOD_RANGE_RADIANS = Math.toRadians(27.0);

    /** Estimated release point halfway between the calibrated stopper commands: 150 degrees shut, 300 open. */
    public static final double STOPPER_OPEN_RADIANS = Math.toRadians(225.0);

    /** The radius of BIOBUZZ's flywheels: 3 in Stealth wheels. */
    public static final double BIOBUZZ_FLYWHEEL_RADIUS_M = 0.0381;

    /** The shooter wheels' axle in the CAD (robot frame, metres), under the hood's pivot. */
    public static final Vec3 BIOBUZZ_WHEEL_AXLE = new Vec3(0.162, 0.0, 0.2146);

    /** How far from the axle a POLLEN's centre is as it rides round the wheels' rim: the wheel's radius and the piece's (1.40 in). */
    public static final double BIOBUZZ_EXIT_RADIUS_M = BIOBUZZ_FLYWHEEL_RADIUS_M + 0.0356;

    /** BIOBUZZ's robot holds four POLLEN, its preloads (the manual allows four), in a column long enough for them to queue. */
    public static final int BIOBUZZ_CAPACITY = 4;

    private static final int DECODE_CAPACITY = 3;
    private static final double BIOBUZZ_COLUMN_X = 0.089;
    private static final int BIOBUZZ_TURNED_FROM_POINT = 5;
    private static final int BIOBUZZ_GATE_POINT = 4;

    /** DECODE's path: in at the front, up and back to a fixed launcher over the rear. */
    private static final List<Vec3> DECODE_PATH = List.of(
            new Vec3(0.27, 0.0, -0.10), new Vec3(0.05, 0.0, 0.0), new Vec3(-0.12, 0.0, 0.26));

    /** Where a BIOBUZZ piece waits for the shot: pinched between the feeder roller and the wheels. From the CAD. */
    private static final Vec3 BIOBUZZ_WAIT = new Vec3(0.092, 0.0, 0.233);

    /**
     * BIOBUZZ's path in the CAD, for the centre of a POLLEN (robot frame, metres): in at the intake roller, up the
     * curve of compliant wheels, up the column under the turret and through the turret to {@link #BIOBUZZ_WAIT}. The
     * last two points are inside the turret and turn with it.
     */
    private static final List<Vec3> BIOBUZZ_PATH = List.of(
            new Vec3(0.27, 0.0, -0.14), new Vec3(0.15, 0.0, -0.10), new Vec3(0.115, 0.0, -0.05), new Vec3(0.098, 0.0, 0.0),
            new Vec3(BIOBUZZ_COLUMN_X, 0.0, 0.06), new Vec3(BIOBUZZ_COLUMN_X, 0.0, 0.215), BIOBUZZ_WAIT);

    private static final LaunchSpec.Exit BIOBUZZ_EXIT = new LaunchSpec.Exit(BIOBUZZ_WHEEL_AXLE, BIOBUZZ_EXIT_RADIUS_M);
    private static final double BIOBUZZ_FIXED_ELEVATION_RADIANS = Math.atan2(0.8192, 0.5736);

    private RobotProfiles() {}

    /** The robot a field has: BIOBUZZ's on its field, Hornet's on any other. */
    public static RobotSpec forField(String fieldId) {
        return "biobuzz".equals(fieldId) ? biobuzz() : hornet();
    }

    /** Hornet 2026, the fitted DECODE robot; its 435 rpm Yellow Jackets are the 6000 rpm motor behind 13.7:1. */
    public static RobotSpec hornet() {
        double intakeRatio = 13.7;
        double conveyorRatio = 13.7;
        Map<String, Motor> motors = new LinkedHashMap<>();
        motors.put("frontLeft", wheel(0, WheelPosition.FRONT_LEFT, -1));
        motors.put("backLeft", wheel(1, WheelPosition.REAR_LEFT, -1));
        motors.put("frontRight", wheel(2, WheelPosition.FRONT_RIGHT, 1));
        motors.put("backRight", wheel(3, WheelPosition.REAR_RIGHT, 1));
        motors.put("shooterLeft", shaft(0, YELLOW_JACKET, 2.5e-4, 8.0e-5));
        motors.put("shooterRight", shaft(1, YELLOW_JACKET, 2.5e-4, 8.0e-5));
        motors.put("intake", shaft(2, YELLOW_JACKET, 2.0e-4 / (intakeRatio * intakeRatio), rollerFriction(YELLOW_JACKET)));
        motors.put("upMotor", shaft(3, YELLOW_JACKET, 1.0e-4 / (conveyorRatio * conveyorRatio), rollerFriction(YELLOW_JACKET)));

        double pathLength = new StorageSpec(STORAGE, DECODE_CAPACITY, DECODE_PATH, List.of()).lengthMeters();
        StorageSpec storage = new StorageSpec(
                STORAGE, DECODE_CAPACITY, DECODE_PATH,
                List.of(
                        new StorageSpec.Drive("intake", 0.025 / intakeRatio, 1, 0.0, 0.20),
                        new StorageSpec.Drive("upMotor", 0.02 / conveyorRatio, -1, 0.15, pathLength)));
        CaptureSpec capture = new CaptureSpec(
                INTAKE, STORAGE, new Volume(new Vec3(0.30, 0.0, -0.12), new Vec3(0.06, 0.20, 0.07)),
                List.of(Condition.atLeast("intake", 10.0 * intakeRatio)), 0.10, 0.15);
        LaunchSpec launch = new LaunchSpec(
                LAUNCHER, STORAGE, List.of(Condition.atMost("upMotor", -20.0 * conveyorRatio)),
                List.of(new LaunchSpec.Wheel("shooterLeft", 0.05, 1), new LaunchSpec.Wheel("shooterRight", 0.05, 1)),
                0.49, new Vec3(0.5736, 0.0, 0.8192), 0.3);

        Joints joints = new Joints(
                "intake", 1, intakeRatio,
                "upMotor", -1, conveyorRatio,
                "shooterLeft", 1, 1.0,
                List.of());

        return new RobotSpec(
                "Hornet 2026 (estimated)",
                hubs(),
                hornetChassis(),
                motors,
                Map.of(),
                null,
                List.of(storage),
                List.of(capture),
                List.of(launch),
                new ImuMount("UP", "FORWARD"),
                List.of(new ColorSensor("upSensor", CONTROL_HUB, 2, -0.12, 0.09, 0.26, -90.0)),
                new Limelight(new CameraMount(0.16, 0.0, 0.25, 0.0, 20.0, 0.0), "field", "1280x960", false),
                joints);
    }

    /**
     * BIOBUZZ's robot: SWYFT Spike drive motors at 12.7:1 on 112 mm wheels, Yellow Jackets 2.5:1 to the intake and the
     * indexer and 43:30 to the flywheels, two 6 V Axon Mini Mk2 servos ({@code turretLeft} and {@code turretRight})
     * turning the turret 1.53 turns to its one and mounted facing each other (the right one mirrored, so the code
     * reverses it), two through-bore encoders on the turret, a Super Speed hood and stopper, and colibri arms on
     * 300-degree Torque servos (left mirrored so closed 0.05 stows up and open 0.49 lowers to the FLOWER). The sensors
     * sit where the first and fourth ball of the queue wait, on the left wall looking right.
     */
    public static RobotSpec biobuzz() {
        double intakeRatio = 2.5;
        double indexerRatio = 2.5;
        double shooterRatio = 43.0 / 30.0;
        double turretAxisX = 3.522 * 0.0254;

        Map<String, Motor> motors = new LinkedHashMap<>();
        motors.put("lf", wheel(0, WheelPosition.FRONT_LEFT, -1));
        motors.put("lr", wheel(1, WheelPosition.REAR_LEFT, -1));
        motors.put("rf", wheel(2, WheelPosition.FRONT_RIGHT, 1));
        motors.put("rr", wheel(3, WheelPosition.REAR_RIGHT, 1));
        motors.put("intake", shaft(0, YELLOW_JACKET, 4.0e-5 / (intakeRatio * intakeRatio), rollerFriction(YELLOW_JACKET)));
        motors.put("indexer", shaft(1, YELLOW_JACKET, 1.0e-4 / (indexerRatio * indexerRatio), rollerFriction(YELLOW_JACKET)));
        motors.put("shooterLeft", shaft(2, YELLOW_JACKET, 2.5e-4, 5.54e-5));
        motors.put("shooterRight", shaft(3, YELLOW_JACKET, 2.5e-4, 5.54e-5));

        Map<String, Servo> servos = new LinkedHashMap<>();
        servos.put("turretLeft", new Servo(CONTROL_HUB, 0, ServoCatalog.AXON_MINI_MK2_6V));
        servos.put("turretRight", new Servo(CONTROL_HUB, 5, ServoCatalog.AXON_MINI_MK2_6V, false, true));
        servos.put("hood", new Servo(CONTROL_HUB, 1, ServoCatalog.GOBILDA_SUPER_SPEED, true, false));
        servos.put("brake", new Servo(CONTROL_HUB, 2, ServoCatalog.GOBILDA_SUPER_SPEED, true, false));
        servos.put("colibriLeft", new Servo(CONTROL_HUB, 3, ServoCatalog.GOBILDA_TORQUE, true, true));
        servos.put("colibriRight", new Servo(CONTROL_HUB, 4, ServoCatalog.GOBILDA_TORQUE, true, false));

        Turret turret = new Turret(
                List.of("turretLeft", "turretRight"), 1.53, 1, turretAxisX, 0.0, true,
                List.of(
                        new TurretEncoder(5, ThroughBoreEncoder.V1, 5.5, 0.0, true),
                        new TurretEncoder(4, ThroughBoreEncoder.V1, 44.0 / 7.0, 0.45605 * 360.0, true)));

        double pathLength = new StorageSpec(STORAGE, BIOBUZZ_CAPACITY, BIOBUZZ_PATH, List.of()).lengthMeters();
        StorageSpec storage = new StorageSpec(
                STORAGE, BIOBUZZ_CAPACITY, BIOBUZZ_PATH,
                List.of(
                        new StorageSpec.Drive("intake", 0.025 / intakeRatio, -1, 0.0, 0.24),
                        new StorageSpec.Drive("indexer", 0.02 / indexerRatio, -1, 0.15, pathLength)),
                new StorageSpec.Turned(BIOBUZZ_TURNED_FROM_POINT, turretAxisX, 0.0),
                new StorageSpec.Gate(BIOBUZZ_GATE_POINT, "brake", STOPPER_OPEN_RADIANS));
        CaptureSpec capture = new CaptureSpec(
                INTAKE, STORAGE, new Volume(new Vec3(0.25, 0.0, -0.12), new Vec3(0.06, 0.23, 0.07)),
                List.of(Condition.atMost("intake", -10.0 * intakeRatio)), 0.06, 0.085);
        LaunchSpec launch = new LaunchSpec(
                LAUNCHER, STORAGE,
                List.of(Condition.atMost("indexer", -20.0 * indexerRatio)),
                List.of(
                        new LaunchSpec.Wheel("shooterLeft", BIOBUZZ_FLYWHEEL_RADIUS_M / shooterRatio, 1),
                        new LaunchSpec.Wheel("shooterRight", BIOBUZZ_FLYWHEEL_RADIUS_M / shooterRatio, 1)),
                0.70, new Vec3(0.5736, 0.0, 0.8192), 0.3,
                turret.aim(),
                new LaunchSpec.Hood("hood", HOOD_RATIO, HOOD_BASE_ELEVATION_RADIANS, HOOD_RANGE_RADIANS, BIOBUZZ_EXIT),
                BIOBUZZ_EXIT.at(BIOBUZZ_FIXED_ELEVATION_RADIANS, 1.0, 0.0));

        Joints joints = new Joints(
                "intake", -1, intakeRatio,
                "indexer", -1, indexerRatio,
                "shooterLeft", 1, shooterRatio,
                List.of(
                        new ServoJoint(RobotJoint.HOOD, "hood", HOOD_RATIO, HOOD_REST_RADIANS, HOOD_RANGE_RADIANS),
                        new ServoJoint(RobotJoint.STOPPER, "brake", STOPPER_RATIO, 0.0),
                        new ServoJoint(RobotJoint.COLIBRI_LEFT, "colibriLeft", COLIBRI_RATIO, COLIBRI_REST_RADIANS),
                        new ServoJoint(RobotJoint.COLIBRI_RIGHT, "colibriRight", COLIBRI_RATIO, COLIBRI_REST_RADIANS)));

        return new RobotSpec(
                "BIOBUZZ",
                hubs(),
                biobuzzChassis(),
                motors,
                servos,
                turret,
                List.of(storage),
                List.of(capture),
                List.of(launch),
                new ImuMount("UP", "FORWARD"),
                List.of(
                        new ColorSensor("upperSensor", CONTROL_HUB, 2, 0.089, 0.065, 0.060, -90.0),
                        new ColorSensor("lowerSensor", EXPANSION_HUB, 0, 0.187, 0.065, -0.112, -90.0)),
                new Limelight(BIOBUZZ_CAMERA, "field", "1280x960", true),
                joints);
    }

    private static List<HardwareDirectory.Hub> hubs() {
        return List.of(
                new HardwareDirectory.Hub(CONTROL_HUB, "Control Hub", true, true),
                new HardwareDirectory.Hub(EXPANSION_HUB, "Expansion Hub " + EXPANSION_HUB, false, false));
    }

    private static MecanumConfig hornetChassis() {
        MecanumConfig generic = MecanumConfig.generic18Inch();
        return new MecanumConfig(
                11.3, generic.lengthM(), generic.widthM(), generic.heightM(), generic.groundClearanceM(),
                generic.comHeightM(), 96.0 / 2000.0,
                generic.wheelbaseM(), generic.trackM(),
                MotorCatalog.motor(YELLOW_JACKET, 13.7), generic.wheelInertiaKgM2(),
                0.0034, generic.tireStiffnessNPerM(),
                generic.tireDampingNsPerM(), generic.tractionFriction(), generic.slipStiffnessNsPerM(),
                0.5, 2.2, 0.12, 0.053);
    }

    private static MecanumConfig biobuzzChassis() {
        MecanumConfig generic = MecanumConfig.generic18Inch();
        return new MecanumConfig(
                11.3, 0.409, generic.widthM(), generic.heightM(), generic.groundClearanceM(),
                generic.comHeightM(), 112.0 / 2000.0,
                0.2424, 0.3544,
                MotorCatalog.motor(MotorCatalog.SWYFT_SPIKE, 12.7), generic.wheelInertiaKgM2(),
                0.0102, generic.tireStiffnessNPerM(),
                generic.tireDampingNsPerM(), 1.30, generic.slipStiffnessNsPerM(),
                0.5, 1.65, 0.075, 0.046);
    }

    private static Motor wheel(int port, WheelPosition position, int polarity) {
        return new Motor(CONTROL_HUB, port, null, new Wheel(position, polarity), null);
    }

    private static Motor shaft(int port, String model, double loadInertiaKgM2, double frictionNmsPerRad) {
        return new Motor(EXPANSION_HUB, port, model, null, new Shaft(loadInertiaKgM2, frictionNmsPerRad));
    }

    /** Five percent of the motor's own curve (stall torque over free speed), estimated for rollers. */
    private static double rollerFriction(String model) {
        DcMotor catalogue = MotorCatalog.motor(model);
        return 0.05 * catalogue.stallTorqueNm() / catalogue.freeSpeedRadPerSec();
    }
}
