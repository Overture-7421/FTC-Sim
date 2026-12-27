package dev.ftcsim.scenarios.opmodes;

import com.qualcomm.hardware.digitalchickenlabs.OctoQuad;
import com.qualcomm.hardware.gobilda.GoBildaPinpointDriver;
import com.qualcomm.hardware.limelightvision.Limelight3A;
import com.qualcomm.robotcore.hardware.CRServo;
import com.qualcomm.robotcore.hardware.ColorRangeSensor;
import com.qualcomm.robotcore.hardware.DcMotor;
import com.qualcomm.robotcore.hardware.DcMotorEx;
import com.qualcomm.robotcore.hardware.DcMotorSimple;
import com.qualcomm.robotcore.hardware.HardwareMap;
import com.qualcomm.robotcore.hardware.PwmControl;
import com.qualcomm.robotcore.hardware.Servo;
import org.firstinspires.ftc.robotcore.external.navigation.AngleUnit;
import org.firstinspires.ftc.robotcore.external.navigation.DistanceUnit;
import org.firstinspires.ftc.robotcore.external.navigation.Pose2D;

/**
 * The BIOBUZZ robot's hardware as the robot's configuration names it, set up as the programs of this robot need it, with the few
 * things every program does with it: the mecanum drive, the turret's angle from its two absolute encoders and the stop. It is
 * written as a team writes it and knows nothing about the simulator, so the same file runs on the real robot once its names and
 * offsets are checked: copy it into {@code TeamCode} with the OpModes and change the package line.
 */
public final class BiobuzzHardware {
    /**
     * The odometry pods in the robot's CAD, from the centre of its four wheels: the forward-measuring pod sits 70.4 mm to the
     * right of it (so -2.772 in to the left) and the strafe-measuring pod 58.9 mm ahead of it (2.319 in). The Pinpoint takes
     * them as the left offset of the forward pod and the forward offset of the strafe pod.
     */
    private static final double FORWARD_POD_LEFT_INCHES = -2.772;
    private static final double STRAFE_POD_FORWARD_INCHES = 2.319;
    /** The pulse a REV Through Bore Encoder (version 1) sends over a turn, in microseconds. */
    private static final int PULSE_MIN_US = 1;
    private static final int PULSE_MAX_US = 1024;
    /** Turns of each encoder to one of the turret: the 32-tooth gear's, then the 28-tooth gear's. */
    private static final double TURNS_A = 5.5;
    private static final double TURNS_B = 44.0 / 7.0;

    /** Intake roller power, the indexer's power while it carries balls up to the shut stopper, and its power to feed a shot. */
    public static final double INTAKE_POWER = 1.0;
    public static final double STAGING_POWER = 0.6;
    public static final double FEED_POWER = BiobuzzHoldShooter.FEED_POWER;
    /**
     * The team's calibrated stopper positions: 150 degrees shut and 300 open on a Super Speed servo, about 0.13 s of travel.
     * The colibri arms' servos are 300 degree Torque servos: 0.49 is down at FLOWER height (0 degrees) and 0.05 stows them up (99 degrees).
     */
    public static final double STOPPER_SHUT = 0.5;
    public static final double STOPPER_OPEN = 1.0;
    public static final double COLIBRI_DOWN = 0.49;
    public static final double COLIBRI_UP = 0.05;

    public final DcMotor frontLeft;
    public final DcMotor backLeft;
    public final DcMotor frontRight;
    public final DcMotor backRight;
    public final DcMotor intake;
    public final DcMotor indexer;
    public final DcMotorEx shooterLeft;
    public final DcMotorEx shooterRight;
    public final Servo hood;
    public final Servo stopper;
    public final Servo colibriLeft;
    public final Servo colibriRight;
    public final GoBildaPinpointDriver odo;
    public final Limelight3A limelight;
    public final CRServo turretLeft;
    public final CRServo turretRight;
    public final OctoQuad octoquad;
    /** The two colour sensors: one where a ball waits against the stopper, one near the intake that sees the fourth ball of the queue. */
    public final ColorRangeSensor upSensor;
    public final ColorRangeSensor intakeSensor;

    /** Looks everything up and sets it up: the Pinpoint at the origin, the Limelight running, the stopper shut and the hood at 0. */
    public BiobuzzHardware(HardwareMap hardwareMap) {
        frontLeft = hardwareMap.get(DcMotor.class, "lf");
        backLeft = hardwareMap.get(DcMotor.class, "lr");
        frontRight = hardwareMap.get(DcMotor.class, "rf");
        backRight = hardwareMap.get(DcMotor.class, "rr");
        frontLeft.setDirection(DcMotorSimple.Direction.REVERSE);
        backLeft.setDirection(DcMotorSimple.Direction.REVERSE);
        for (DcMotor motor : new DcMotor[] {frontLeft, backLeft, frontRight, backRight}) {
            motor.setMode(DcMotor.RunMode.RUN_WITHOUT_ENCODER);
            // The robot stops when the stick is let go instead of coasting on.
            motor.setZeroPowerBehavior(DcMotor.ZeroPowerBehavior.BRAKE);
        }

        odo = hardwareMap.get(GoBildaPinpointDriver.class, "odopods");
        odo.setOffsets(FORWARD_POD_LEFT_INCHES, STRAFE_POD_FORWARD_INCHES, DistanceUnit.INCH);
        odo.setEncoderResolution(GoBildaPinpointDriver.GoBildaOdometryPods.goBILDA_4_BAR_POD);
        odo.setEncoderDirections(GoBildaPinpointDriver.EncoderDirection.REVERSED, GoBildaPinpointDriver.EncoderDirection.REVERSED);
        odo.resetPosAndIMU();
        odo.setPosition(new Pose2D(DistanceUnit.MM, 0, 0, AngleUnit.RADIANS, 0));

        limelight = hardwareMap.get(Limelight3A.class, "limelight");
        limelight.setPollRateHz(100);
        limelight.pipelineSwitch(0);
        limelight.start();

        turretLeft = hardwareMap.get(CRServo.class, "turretLeft");
        turretRight = hardwareMap.get(CRServo.class, "turretRight");
        PwmControl.PwmRange turretRange = new PwmControl.PwmRange(500, 2500, 5000);
        ((PwmControl) turretLeft).setPwmRange(turretRange);
        ((PwmControl) turretRight).setPwmRange(turretRange);
        octoquad = hardwareMap.get(OctoQuad.class, "octoquad");
        octoquad.setChannelBankConfig(OctoQuad.ChannelBankConfig.ALL_PULSE_WIDTH);
        octoquad.setSingleChannelPulseWidthParams(5, PULSE_MIN_US, PULSE_MAX_US);
        octoquad.setSingleChannelPulseWidthParams(4, PULSE_MIN_US, PULSE_MAX_US);

        upSensor = hardwareMap.get(ColorRangeSensor.class, "upperSensor");
        intakeSensor = hardwareMap.get(ColorRangeSensor.class, "lowerSensor");

        intake = hardwareMap.get(DcMotor.class, "intake");
        indexer = hardwareMap.get(DcMotor.class, "indexer");
        intake.setDirection(DcMotorSimple.Direction.REVERSE);
        indexer.setDirection(DcMotorSimple.Direction.REVERSE);
        shooterLeft = hardwareMap.get(DcMotorEx.class, "shooterLeft");
        shooterRight = hardwareMap.get(DcMotorEx.class, "shooterRight");
        for (DcMotor motor : new DcMotor[] {intake, indexer, shooterLeft, shooterRight}) {
            motor.setMode(DcMotor.RunMode.RUN_WITHOUT_ENCODER);
        }
        // The roller and the indexer stop at once when the power goes (brake), instead of running on for a second; the flywheels coast.
        intake.setZeroPowerBehavior(DcMotor.ZeroPowerBehavior.BRAKE);
        indexer.setZeroPowerBehavior(DcMotor.ZeroPowerBehavior.BRAKE);
        hood = hardwareMap.get(Servo.class, "hood");
        stopper = hardwareMap.get(Servo.class, "brake");
        colibriLeft = hardwareMap.get(Servo.class, "colibriLeft");
        colibriRight = hardwareMap.get(Servo.class, "colibriRight");
        colibriRight.setDirection(Servo.Direction.REVERSE);
        stopper.setPosition(STOPPER_SHUT);
        colibriLeft.setPosition(COLIBRI_DOWN);
        colibriRight.setPosition(COLIBRI_DOWN);
        hood.setPosition(0.0);
    }

    /** Mecanum drive on the robot's own axes: forward, strafe to the right, turn to the right (clockwise), each from -1 to 1. */
    public void drive(double forward, double strafe, double turn) {
        double scale = Math.max(1.0, Math.abs(forward) + Math.abs(strafe) + Math.abs(turn));
        frontLeft.setPower((forward + strafe + turn) / scale);
        backLeft.setPower((forward - strafe + turn) / scale);
        frontRight.setPower((forward - strafe - turn) / scale);
        backRight.setPower((forward + strafe - turn) / scale);
    }

    /** The two absolute encoders' pulse widths, in microseconds. */
    public int[] readPulses() {
        return octoquad.readAllEncoderData().positions;
    }

    /** Where the turret points, in degrees left of the robot's front, from the two absolute encoders. */
    public static double turretDegrees(int[] pulses) {
        double a = 0.0 - (pulses[5] - PULSE_MIN_US) / (double) (PULSE_MAX_US - PULSE_MIN_US + 1);
        double b = 0.45605 - (pulses[4] - PULSE_MIN_US) / (double) (PULSE_MAX_US - PULSE_MIN_US + 1);
        a -= Math.floor(a);
        b -= Math.floor(b);
        double difference = b - a - Math.floor(b - a);
        // The difference of their turns repeats every 1/(B - A) turret turns, a little more than one: take the window -0.5 to +0.77.
        double period = 1.0 / (TURNS_B - TURNS_A);
        double coarse = difference * period;
        if (coarse >= period - 0.5) {
            coarse -= period;
        }
        double turns = (Math.round(TURNS_A * coarse - a) + a) / TURNS_A;
        // Not wrapped to +-180: the turret can be past a half turn to the left, which is how far it has to go to reach a HIVE behind it.
        return turns * 360.0;
    }

    /** The flywheels' speed, ticks a second: the two motors' average. */
    public double flywheelTicks() {
        return 0.5 * (shooterLeft.getVelocity() + shooterRight.getVelocity());
    }

    public void setFlywheels(double power) {
        shooterLeft.setPower(power);
        shooterRight.setPower(power);
    }

    /** Turns the turret: the right servo faces the left one, so it is sent the opposite power. */
    public void setTurretPower(double power) {
        turretLeft.setPower(power);
        turretRight.setPower(-power);
    }

    /** Everything off. */
    public void stop() {
        drive(0, 0, 0);
        setTurretPower(0);
        intake.setPower(0);
        indexer.setPower(0);
        setFlywheels(0);
        limelight.stop();
    }
}
