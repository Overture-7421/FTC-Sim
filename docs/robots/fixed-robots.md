# The built-in robots

This page says which robots FTC-Sim simulates: Hornet's and BIOBUZZ's, both built into the simulator. A team's project is run on the robot of the game it plays; nothing about the robot is read from the team's project.

**The robots are fixed, and sensors are fixed and ideal.** The simulator is the team's own, so its two robots are built directly into code: `dev.ftcsim.simulator.robot.RobotProfiles` produces each as a `RobotSpec` (which motor name of the team's code is on which port, the motor model, ratio and mirroring, the body numbers, the hub mounting, the Limelight mount, the servos, the colour sensors and the fitted mechanism numbers: [hornet-fit.md](hornet-fit.md)). Nothing is edited in a window and no file is read from a project: the session request names a field, and the worker builds the robot of that field with `RobotProfiles.forField(field)` ([link](../architecture/link.md)). To refit a robot, edit `RobotProfiles` ([development](../development.md)); `RobotProfilesTest` pins every number of both.

| Field | Robot |
|---|---|
| `biobuzz` | BIOBUZZ's profile (`RobotProfiles.biobuzz()`). |
| `decode` and any other field, the bare floor too | Hornet's profile (`RobotProfiles.hornet()`). |

A name the team's code asks the hardware map for that the profile lacks (a second flywheel it calls something else, another servo) is not an error: it gets a free port, appears in `SessionStatus.unmapped`, and the problems list says the robot has no part by that name (below).

## The designs

| Game | Robot |
|---|---|
| DECODE | Four mecanum wheels, an intake roller, a conveyor, a shooter of two flywheels. No turret. |
| BIOBUZZ | The same robot plus a **turret** that turns the launcher (and the Limelight) about the vertical axis, driven by a continuous-rotation servo, with two absolute encoders on an OctoQuad, a hood, a stopper and two colibri arms. |

**Each part has its own rotor load and friction (`RobotProfiles`).** `RobotProfilesTest` spells out every constant of both Hornet's and BIOBUZZ's `RobotSpec`, so changing a fitted number fails a test.

| Part | Design |
|---|---|
| Chassis | Generic 18 inch mecanum (0.36 m wheelbase and track) with the fitted losses; mass, wheel diameter, drive motor and its ratio come from the profile. Without all four wheels there is no drivetrain. |
| Hubs | Control Hub (address 173, embedded) and Expansion Hub (address 2). |
| Storage | One path (DECODE's: three points, three pieces; BIOBUZZ's: seven, through the indexer of the CAD, [biobuzz-cad](biobuzz-cad.md), four pieces). A session or world reset starts it full: DECODE two purple and a green artifact, BIOBUZZ four POLLEN, all its preloads (`FieldRun.robotPreloads`). |
| Intake, conveyor | The intake takes in the game's pieces (DECODE 0.10 to 0.15 m across, BIOBUZZ 0.06 to 0.085 m) in a zone in front while its roller turns in at 10 rad/s or more. The roller (radius 0.025 m) drives the first 0.20 m of the path (0.24 m on BIOBUZZ, seating balls up to the stopper queue); the conveyor (radius 0.02 m) drives from 0.15 m on. |
| Shooter | Launcher 55 degrees up and forward (DECODE; BIOBUZZ's 51 degrees plus the hood, from where the hood's end lets the ball go off the flywheels' rim, which swings with the hood and turns with the turret), efficiency 0.49 on DECODE and 0.70 on BIOBUZZ, flywheels of 0.05 m radius (BIOBUZZ's 3 in wheels: 0.0381 m). A piece leaves when it is at the end of the path, the first conveyor motor feeds forward at 20 rad/s or more, and the flywheels spin. Exit velocity = chassis velocity + launch direction x efficiency x the flywheels' average rim speed; the flywheels pay the piece's kinetic energy, so a shot slows them. No spin, no air drag. |
| Sensors, camera | The Pinpoint, the IMU, the Limelight and the OctoQuad are found by the driver class the code asks for, under any name ([adding a device](../architecture/adding-a-device.md)): goBILDA Pinpoint ([page](../devices/pinpoint.md)), Control Hub IMU ([page](../devices/bno055-imu.md)), Limelight ([page](../devices/limelight.md)), and on BIOBUZZ's robot, whose turret has encoders, the OctoQuad ([page](../devices/octoquad.md)). REV colour sensors are found by the name the profile declares for each (below; [page](../devices/color-sensor.md)). |

**Unsupported and unmapped devices.** A device the robot has no model for (an external IMU, a colour sensor under a name the profile does not declare, a webcam, an OctoQuad on Hornet's robot) is unsupported and listed among the session's problems. A motor, servo or pin the profile does not name gets a free port, appears in `SessionStatus.unmapped`, and the problems list says the name is not on the robot. An unmapped servo accepts commands and does nothing; an unmapped digital pin reads high (hub pull-up); an unmapped analog pin reads 0 V.

## The profile

`RobotProfiles` builds each robot directly into a `RobotSpec` (hubs, chassis, motors, servos, turret, mechanisms, IMU, colour sensors, Limelight and visual joints), and `RobotProfilesTest` pins every number of both.

| Field | Meaning |
|---|---|
| `name` | The robot's name. |
| `motors` | Each motor by the name the code gives it: slot, catalogue model, mirrored, ratio. |
| `massKg`, `wheelDiameterMm` | Mass and drive wheel diameter. |
| `driveMotor`, `driveRatio` | Catalogue motor on all four wheels and the motor turns to one turn of a wheel (the same for all four). |
| `turretRatio` | BIOBUZZ only: servo turns per turret turn. |
| `hubLogo`, `hubUsb` | Which way the Control Hub's logo and USB ports face (`UP`, `DOWN`, `FORWARD`, `BACKWARD`, `LEFT`, `RIGHT`), at right angles. |
| `camera` | Limelight position (X forward, Y left, Z up, metres from the robot's centre) and yaw, pitch, roll in degrees. |
| `turretParts` | The turret's servo, its OctoQuad encoders, its axis, whether the Limelight turns with it, and the positional servos (hood, stopper, colibri arms). |
| `colorSensors` | The REV Color Sensors by name and mount. |

### Hornet's profile (DECODE)

From the numbers Hornet was fitted on ([hornet-fit.md](hornet-fit.md)): name `Hornet 2026 (estimated)`, 11.3 kg, 96 mm wheels, `goBILDA-bare-6000` at 13.7:1 on the wheels (the 6000 rpm Yellow Jacket behind 13.7 is the 435 rpm motor), hub `UP`/`FORWARD`, Limelight at 0.16, 0, 0.25 m with pitch 20 degrees.

| Name in the code | Slot | Mirrored | Ratio |
|---|---|---|---|
| `frontLeft`, `backLeft` | wheels | yes | 13.7 (the drive ratio) |
| `frontRight`, `backRight` | wheels | no | 13.7 |
| `shooterLeft`, `shooterRight` | `SHOOTER` | no | 1 |
| `intake` | `INTAKE` | no | 13.7 |
| `upMotor` | `CONVEYOR` | yes | 13.7 |

One colour sensor, `upSensor`, on the Control Hub's I2C bus 2, 0.12 m behind the centre, 0.09 m left, 0.26 m up, looking right (the end of the conveyor). It is an estimate.

### BIOBUZZ's profile

From the team's post-competition robot code (`Overture/FRC-23619-2027`, branch `sim-pruebas` commit `3dd1160`), its competition match kinematics (`PlayOffs_M7/speeds.csv`) and its CAD (`RobotProfiles`, `MotorCatalog`, `ServoCatalog`). Name `BIOBUZZ`, 112 mm wheels, CAD chassis length 0.409 m and wheel centres at 0.2424 m wheelbase by 0.3544 m track, hub `UP`/`FORWARD`, Limelight on the turret at `RobotProfiles.BIOBUZZ_CAMERA` (0.2275, 0, 0.2486 m from the chassis centre: 5.435 in ahead of the turret pivot, 16.969 in above the floor, pitch 41 degrees).

| Mechanism | Motor or servo | Ratio | In the simulator |
|---|---|---|---|
| Chassis (4: `lf`, `lr` mirrored, `rf`, `rr`) | SWYFT Spike 550 motor | 12.7:1 motor to mecanum | `swyft-spike-6000`, `driveRatio` 12.7: 6000 rpm, 1.47 kg cm and 9.2 A at stall; wheels 112 mm, wheelbase 0.2424 m, track 0.3544 m. Fitted to the competition match speeds and coasting decelerations (below) |
| Intake (`intake`) and indexer (`indexer`) | goBILDA Yellow Jacket, 6000 rpm, both inverted in the code | 2.5:1 | `goBILDA-bare-6000`, ratio 2.5, mirrored |
| Shooter (`shooterLeft`, `shooterRight`) | goBILDA Yellow Jacket, 6000 rpm | 43/30 = 1.4333 to the main roller | `goBILDA-bare-6000`, ratio 43/30, viscous load 5.54e-5 N m s/rad (from `kF` 0.00046 at 11.8 V); a ball leaves at 0.70 of the rim speed of a 3 in wheel (`BIOBUZZ_FLYWHEEL_RADIUS_M`) |
| Turret (`turretLeft`, `turretRight`) | 2 × Axon Mini Mk2 servos, powered at 6.0 V via a voltage hub | 1.53 servo to turret | `axon-mini-mk2-6v` (0.090 s per 60 degrees at 6.0 V, 11.64 rad/s / 666.7 deg/s), Control Hub ports 0 and 5, facing each other (`turretRight` mirrored, so the code reverses it), averaged as equal-strength; `turretRatio` 1.53 (max turret speed 7.60 rad/s / 435.7 deg/s, 2.13× the previous single 5 V 2.75:1 profile) |
| Colibri arms (`colibriLeft`, `colibriRight`) | goBILDA Torque servo, 300 degrees (`colibriRight` inverted in the code) | 40/30 servo to shaft | `gobilda-2000-torque` (`colibriLeft` mirrored), `COLIBRI_RATIO`, `COLIBRI_REST_RADIANS` (0.05 stowed up at 99 degrees, 0.48–0.49 down at FLOWER height; the kinematic contact plate caps its upward swing at the CAD's 60-degree stowed pose) |
| Hood (`hood`) | goBILDA Super Speed servo, 300 degrees | (28/14) x (365/72) = 365/36 = 10.1389 servo to hood | `gobilda-2000-superspeed`, `HOOD_RATIO`, base launch elevation 51 degrees, stop 27 degrees (up to 78 degrees) |
| Stopper (`brake`) | goBILDA Super Speed servo, 300 degrees (the owner's word; the code only commands 0.5 shut and 1.0 open) | 1:1 | `gobilda-2000-superspeed`; it holds the balls at the foot of the column while shut (below) |
| Turret encoders | REV Through Bore Encoders (V1 pulse, 1 to 1024) on the OctoQuad, both inverted | 5.5 (32T, channel 5), 44/7 = 6.2857 (28T, channel 4) turns per turret turn | `rev-tbe-v1`, mirrored, zero offsets 0.0 turn (channel 5) and 0.45605 turn (channel 4) from the competition code's calibration |
| Turret axis | | | x 3.522 in = 0.0894588 m, y 0 (team code) |

**Drivetrain fit.** Fitted jointly to the competition video kinematics (`PlayOffs_M7/speeds.csv`: peak straight sprint 86.0 in/s, pure strafe 64.9 in/s, p99.5 yaw rate 5.77 rad/s at 85 % turn authority, p95 acceleration 264.3 in/s^2) and Pedro's natural coasting decelerations (-29.97 and -62.23 in/s^2), verified by `DrivetrainCalibrationTest` and `KatanaTests`: forward sprint 86.3 in/s (83.6 at 48 in), sideways sprint 66.0 in/s (65.6 at 48 in), spin at 85 % turn 5.83 rad/s (6.94 at full), peak launch acceleration 361 in/s^2, and coasting decelerations -29.17 (-2.7 %) and -62.97 (+1.2 %) in/s^2. Uses CAD wheelbase 0.2424 m, track 0.3544 m, traction friction 1.30, wheel damping 0.0102 N m s/rad, roller viscous drag 1.65 N s/m, wheel friction 0.075 N m and roller rolling resistance 0.046. The Pinpoint pod offsets in the code are accepted and ignored: the Pinpoint is ideal.

**Fitted to the competition shot table:** `LaunchConstants` (24.3 to 64.1 in, 1150 to 1375 ticks/s, hood command +0.50 down to -0.75) puts every row cleanly through the HIVE CELL opening with the CAD's 28:14 + 365:72 hood gear train (`365:36`), base elevation 51 degrees, 27-degree stop and flywheel efficiency 0.70. The stopper's release angle is estimated at 225 degrees, halfway between 0.5 shut and 1.0 open.

**Colour sensors** (REV Color Sensor V3, two, found by name): `upperSensor` before the stopper, `lowerSensor` near the intake. The sensor sees one ball position along the path ([biobuzz-cad](biobuzz-cad.md): the stopper is the gate at path point 4, and the queue is 0.0711 m apart, a POLLEN's diameter). Both are on the robot's left wall at y = +0.065 m looking right (azimuth -90 degrees), so a ball in front is 2.9 cm from the sensor's face (Hornet's is about 2.7 cm, where its code reads under 5 cm as "a ball").

| Name | Hub and bus | Mount (robot frame, m) | Reads a ball when |
|---|---|---|---|
| `upperSensor` | Control Hub, I2C bus 2 | (0.089, 0.065, 0.060) | a ball waits at the stopper (piece 1 of the queue) |
| `lowerSensor` | Expansion Hub, I2C bus 0 | (0.187, 0.065, -0.112) | four balls are queued, so the robot is full (piece 4) |

At the start the four preloads wait at the stopper, so both read a ball; after four shots both read nothing. **These mounts are estimates**: the simulation uses the estimated queue positions. Replace them with measured numbers when the real ones are mounted, in `RobotProfiles.biobuzz()` ([the colour sensor page](../devices/color-sensor.md)). The Control Hub's four I2C buses are taken (IMU 0, Pinpoint 1, first colour sensor 2, OctoQuad 3), which is why the second sensor is on the Expansion Hub.

## Motors

| Rule | Detail |
|---|---|
| Slots | `FRONT_LEFT`, `FRONT_RIGHT`, `REAR_LEFT`, `REAR_RIGHT` (one motor each; all four or none), `INTAKE` (the roller), `CONVEYOR`, `SHOOTER` (a flywheel), `TURRET` (a motor turret; BIOBUZZ's is a servo). A motor has one slot; intake, conveyor and shooter take any number. |
| Catalogue | `MotorCatalog`: `goBILDA-bare-6000` (the goBILDA Yellow Jacket's winding with no gearbox, from the measured 435 rpm motor Hornet was fitted on) and `swyft-spike-6000` (SWYFT Spike 550, published numbers at 12 V: free speed, stall torque, stall current, encoder counts), each with a ratio on top; the rotor's inertia is an estimate. A roller's inertia and friction scale with its ratio. |
| Ratio | Motor turns to one turn of the part it drives (the reduction between them; 2 for 2:1, 43/30 for a belt). It is all the simulator knows of the gearing: a roller's surface speed is the motor's speed times its radius over the ratio, a flywheel's rim the same, and the window turns the picture's rollers by it. The encoder counts the motor's turns, as a real one does. A wheel's is `driveRatio` (the motor's torque goes up and its speed down by it, and the encoder counts it times as many for a turn of the wheel). A turret's is `turretRatio`. |
| Mirrored | The motor is mounted the other way round, so positive power turns its part backwards. Hornet inverts `frontLeft`, `backLeft` (Pedro's `REVERSE`) and `upMotor` (`setInverted(true)`) and nothing else. On a wheel it is the motor's direction. An unmirrored conveyor feeds the shooter turning forward, a mirrored one backward (Hornet's belt is mirrored). Shooter wheels that get the same power are all unmirrored; if one is mirrored and the other not, one spins against the other, the shot falls short and the session reports a problem. |
| Ports | Two hubs of four ports. Wheels take Control Hub ports 0 to 3 (front left 0, rear left 1, front right 2, rear right 3); the others take the Expansion Hub first, then the Control Hub's free ports. Code finds motors by name, so ports are never asked. |
| Turret | A ratio of 3.5 means 3.5 motor (or servo) turns per turret turn; no mechanical limit; zero is forward at session start. The launch direction turns about the robot's Z axis (positive left) by `sign * shaftAngle / ratio` (`PlantView.shaftAngleRad`, radians since the session began; `sign` -1 if mirrored). On DECODE's generic path only the direction turns and the piece leaves from the end of the path; on BIOBUZZ's the stretch of the path inside the turret and the opening the shot leaves from turn with it ([biobuzz-cad](biobuzz-cad.md)). |

**The turret has four ways to be verified.** A motor turret by a fixture (`MechanismsSessionTest`, the `Turret Aim` OpMode: a P loop on a "turret" motor; a preloaded piece leaves along the held heading, 0, +45, -90 degrees, -45 with a mirrored motor). A servo turret by `MechanismsSessionTest` with the `Turret Servo` fixture. The stand-in BIOBUZZ programs by `BiobuzzStubSessionTest` and `BiobuzzAllianceSessionTest` ([biobuzz-stub](biobuzz-stub.md)), and the unmodified competition program (`FRC-23619-2027`) by `KatanaTests` (`-Pftcsim.katanaPackage`).

### A turret turned by continuous-rotation servos

BIOBUZZ's turret is turned by two Axon Mini Mk2 continuous-rotation servos (`turretLeft` on Control Hub servo port 0 and `turretRight` on port 5), powered at 6.0 V through a voltage hub, at 1.53 turns of servo to one of the turret. Each servo is a `CRServo` in the code. The two face each other: `turretRight` is mirrored, so the same command turns it against `turretLeft`, and the code has to reverse one of them (`setDirection(REVERSE)` or the opposite power). The simulator averages their angles and velocities as an equal-strength approximation, so a program that sends both the same command sees a turret that does not move. A turret has motor(s) or servo(s), not both.

| Part | Model |
|---|---|
| Command | The pulse the hub sends: 1500 microseconds is stopped and 500 or 2500 is full speed either way (`FULL_SPEED_SPAN_MICROS` 1000). A dead band of 2 microseconds around the middle. |
| Speed | The servo's no-load speed at its supply voltage (`ServoCatalog`): `axon-mini-mk2-6v` 11.64 rad/s (0.090 s per 60 degrees at 6.0 V via the voltage hub; at 1.53:1 that is 435.7 deg/s at the turret, 2.13× the previous 5 V `axon-mini-plus` at 2.75:1), `axon-mini-plus` 9.8 rad/s (interpolated to 5 V between 0.110 s at 4.8 V and 0.090 s at 6 V), `gobilda-2000-superspeed` 19.8 rad/s (0.055 s and 0.043 s), `gobilda-2000-torque` and `gobilda-2000-torque-5turn` 4.4 rad/s. |
| Lag | 30 milliseconds, first order, an estimate. Torque, load and the servo's own position feedback are not modelled: the servo is a speed. |
| Direction | Positive power turns the turret left (counter-clockwise from above), a mirrored servo the other way. |

### Encoders and the OctoQuad

BIOBUZZ's turret carries two V1 REV Through Bore Encoders, on OctoQuad ports 5 (the 32-tooth gear's, 5.5 turns per turret turn) and 4 (the 28-tooth gear's, 44/7 = 6.285714). An encoder has a model (`rev-tbe-v2`, absolute pulse 3.884 to 998.06 microseconds, or `rev-tbe-v1`, 1 to 1024), turns of the encoder per turn of the turret, a zero offset (where it reads zero with the turret forward, in degrees of the encoder) and a mirrored flag (the real encoder's direction is not known from its datasheet, so check it on the robot). Any encoder puts an OctoQuad on the robot; code finds it by the class `OctoQuad`, under any name. Details and limits: [octoquad](../devices/octoquad.md).

**Ambiguity.** An absolute encoder repeats every turn of itself, so two encoders whose ratios are not whole numbers tell the turret's angle only within one turn of the turret (the vernier the team's code computes). Past one full turn of the turret the encoders show what the real ones would, which is not the first turn's reading again. The turret has no mechanical limit in the simulator; a real one has cables.

### Positional servos: the hood, the stopper and the colibri arms

BIOBUZZ has four more servos that go to a position (`servo.setPosition`): the hood and stopper are Super Speed (300 degrees) and the colibri arms are Torque servos (300 degrees, left mirrored so closed 0.05 stows up and open 0.49 lowers to the FLOWER). They take Control Hub servo ports after the turret servo's (hood 1, stopper 2, left colibri 3, right 4). `PositionServoPlant`: the SDK's 600 to 2400 microseconds are positions 0 to 1, the shaft travels 300 degrees (1800 for the 5-turn model) at the servo's top speed (19.8 rad/s for the Super Speed, 4.4 for the Torque model), holds when the hub stops pulsing, and a mirrored servo has its travel the other way round and starts at its far end.

| Part | What it does in the simulation |
|---|---|
| Hood | Sets the launch elevation: 51 degrees at the servo's 0 plus the hood's angle, which is the servo's angle over 10.1389 (28:14 spur gears and 365:72 hood arc), up to the hood's stop at **27 degrees**: 51 degrees at position 0, 78 from position 0.9125 of the Super Speed servo on (`HOOD_RANGE_RADIANS`). A robot with no hood servo launches at its fixed 55 degrees |
| Stopper | Holds the piece at the end of the indexer: no piece leaves until its servo has turned 225 degrees (halfway between the team's 0.5 shut and 1.0 open on a 300 degree Super Speed servo), whatever the belt and flywheels do. A robot with no stopper servo has nothing holding it |
| Colibri arms | A 3D-printed plate joins the two Lexan arms across their noses. Both arms and the contact surface use the same angle (the physics contact plate caps its upward swing at the CAD's 60-degree stowed pose so it stays ahead of the turret). When the servos disagree, the model averages their geared shaft angles as an equal-strength approximation. Raising or backing out with the plate nudges the bottom POLLEN over the lip and lets the stack fall toward the intake. Intake checks for static obstructions at the centre and underside of the ball |

All four are estimates where the CAD has no number ([biobuzz-cad](biobuzz-cad.md)). Verified by `PositionServoPlantTest`, `MechanismsSessionTest` (the `Hood Stopper` fixture: closed stopper holds, open releases, the hood changes the elevation by 9.9 degrees) and `BiobuzzStubSessionTest`.

### The picture

`RobotInfo.model` is `biobuzz` for a robot with a turret, and the window draws it from the CAD ([biobuzz-cad](biobuzz-cad.md)): the wheels, intake, indexer, flywheel, hood, stopper, colibri arms, encoder gears and turret each move with their motor or servo.

### The Limelight on the turret

BIOBUZZ's Limelight mount is given with the turret facing forward and the camera turns with the turret about the turret's axis (metres from the robot's centre, X forward, Y left), so what it sees, and the tag bearings it reports, follow the turret. The window draws the turret as its own body (`BodyKinds.TURRET`).
