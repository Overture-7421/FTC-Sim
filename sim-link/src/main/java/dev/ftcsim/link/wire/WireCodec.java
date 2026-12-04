package dev.ftcsim.link.wire;

import dev.ftcsim.contracts.field.Alliance;
import dev.ftcsim.contracts.field.BodyKind;
import dev.ftcsim.contracts.field.FieldDescription;
import dev.ftcsim.contracts.field.FieldPart;
import dev.ftcsim.contracts.field.FieldTag;
import dev.ftcsim.contracts.field.HumanAction;
import dev.ftcsim.contracts.field.Pose3;
import dev.ftcsim.contracts.field.Scenery;
import dev.ftcsim.contracts.field.Score;
import dev.ftcsim.contracts.field.Shape;
import dev.ftcsim.contracts.field.StartPose;
import dev.ftcsim.contracts.hardware.UnmappedDevice;
import dev.ftcsim.contracts.robot.GamepadState;
import dev.ftcsim.contracts.robot.OpModeDescriptor;
import dev.ftcsim.contracts.robot.OpModeKind;
import dev.ftcsim.contracts.robot.RobotPhase;
import dev.ftcsim.contracts.robot.TelemetrySnapshot;
import dev.ftcsim.contracts.session.Catalogue;
import dev.ftcsim.contracts.session.FieldChoice;
import dev.ftcsim.contracts.session.MatchState;
import dev.ftcsim.contracts.session.MatchStatus;
import dev.ftcsim.contracts.session.Readout;
import dev.ftcsim.contracts.session.RobotInfo;
import dev.ftcsim.contracts.session.SessionInfo;
import dev.ftcsim.contracts.session.SessionRequest;
import dev.ftcsim.contracts.session.SessionStatus;
import dev.ftcsim.contracts.snapshot.BodyState;
import dev.ftcsim.contracts.snapshot.WorldSnapshot;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Turns the commands and events of the port into frame payloads and back. A payload is one kind byte followed by the
 * fields of that kind, written in declaration order with explicit enumeration codes and bounded lists; see the package
 * description for the layout. Decoding is strict: an unknown kind, a field out of bounds, a payload that ends early or
 * has bytes left over is a {@link WireException}, never skipped.
 */
public final class WireCodec {

    static final int OPEN = 0x10;
    static final int INIT = 0x11;
    static final int START = 0x12;
    static final int STOP = 0x13;
    static final int SET_GAMEPAD = 0x14;
    static final int HUMAN_ACTION = 0x15;
    static final int SET_PAUSED = 0x16;
    static final int SET_SPEED = 0x17;
    static final int RESET = 0x18;
    static final int CLOSE = 0x19;
    static final int ARM_MATCH = 0x1A;
    static final int START_MATCH = 0x1B;

    static final int OPENED = 0x40;
    static final int SNAPSHOT = 0x41;
    static final int STATUS = 0x42;
    static final int FAILED = 0x43;
    static final int CATALOGUE = 0x44;
    static final int COMMAND_REFUSED = 0x45;
    static final int LOG = 0x46;

    private static final int GAMEPAD_FLAGS = 15;
    private static final int POSE_BYTES = 7 * 8;
    private static final int STRING_BYTES = 4;
    private static final int PART_BYTES = 1 + 8 + POSE_BYTES + 4 + 4;

    private WireCodec() {}

    /** @throws IllegalArgumentException if the command cannot be represented, for example a list beyond the bound */
    public static byte[] encode(Command command) {
        WireWriter w = new WireWriter(64);
        switch (command) {
            case Command.Open open -> {
                w.unsignedByte(OPEN);
                writeRequest(w, open.request());
            }
            case Command.Init init -> {
                w.unsignedByte(INIT);
                w.string(init.opMode());
            }
            case Command.Start _ -> w.unsignedByte(START);
            case Command.Stop _ -> w.unsignedByte(STOP);
            case Command.SetGamepad pad -> {
                w.unsignedByte(SET_GAMEPAD);
                w.unsignedByte(pad.gamepad());
                writeGamepad(w, pad.state());
            }
            case Command.PerformHumanAction action -> {
                w.unsignedByte(HUMAN_ACTION);
                w.string(action.actionId());
            }
            case Command.SetPaused paused -> {
                w.unsignedByte(SET_PAUSED);
                w.bool(paused.paused());
            }
            case Command.SetSpeed speed -> {
                w.unsignedByte(SET_SPEED);
                w.doubleBits(speed.speed());
            }
            case Command.Reset _ -> w.unsignedByte(RESET);
            case Command.Close _ -> w.unsignedByte(CLOSE);
            case Command.ArmMatch arm -> {
                w.unsignedByte(ARM_MATCH);
                w.string(arm.autoOpMode());
                w.string(arm.teleOpMode());
            }
            case Command.StartMatch _ -> w.unsignedByte(START_MATCH);
        }
        return w.finish();
    }

    /** @throws IllegalArgumentException if the event cannot be represented, for example a list beyond the bound */
    public static byte[] encode(Event event) {
        WireWriter w = new WireWriter(event instanceof Event.Snapshot snapshot ? 32 + 36 * snapshot.snapshot().bodies().size() : 256);
        switch (event) {
            case Event.Opened opened -> {
                w.unsignedByte(OPENED);
                writeInfo(w, opened.info());
            }
            case Event.Snapshot snapshot -> {
                w.unsignedByte(SNAPSHOT);
                writeSnapshot(w, snapshot.snapshot());
            }
            case Event.Status status -> {
                w.unsignedByte(STATUS);
                writeStatus(w, status.status());
            }
            case Event.Failed failed -> {
                w.unsignedByte(FAILED);
                w.string(failed.message());
            }
            case Event.Catalogue catalogue -> {
                w.unsignedByte(CATALOGUE);
                writeCatalogue(w, catalogue.catalogue());
            }
            case Event.Refused refused -> {
                w.unsignedByte(COMMAND_REFUSED);
                w.string(refused.message());
            }
            case Event.Log log -> {
                w.unsignedByte(LOG);
                writeStrings(w, log.lines(), "the log lines");
            }
        }
        return w.finish();
    }

    public static Command decodeCommand(byte[] payload) throws WireException {
        WireReader r = new WireReader(payload);
        int kind = r.unsignedByte();
        try {
            Command command =
                    switch (kind) {
                        case OPEN -> new Command.Open(readRequest(r));
                        case INIT -> new Command.Init(r.string("the OpMode name"));
                        case START -> new Command.Start();
                        case STOP -> new Command.Stop();
                        case SET_GAMEPAD -> new Command.SetGamepad(r.unsignedByte(), readGamepad(r));
                        case HUMAN_ACTION -> new Command.PerformHumanAction(r.string("the human action id"));
                        case SET_PAUSED -> new Command.SetPaused(r.bool());
                        case SET_SPEED -> new Command.SetSpeed(r.doubleBits());
                        case RESET -> new Command.Reset();
                        case CLOSE -> new Command.Close();
                        case ARM_MATCH ->
                                new Command.ArmMatch(r.string("the autonomous OpMode name"), r.string("the driver-controlled OpMode name"));
                        case START_MATCH -> new Command.StartMatch();
                        default -> throw new WireException("protocol version " + Protocol.VERSION + " has no command of that kind");
                    };
            r.end();
            return command;
        } catch (IllegalArgumentException | NullPointerException invalid) {
            throw new WireException("a command of kind 0x" + Integer.toHexString(kind) + " is invalid: " + invalid.getMessage(), invalid);
        } catch (WireException bad) {
            throw new WireException("a command of kind 0x" + Integer.toHexString(kind) + " is malformed: " + bad.getMessage(), bad);
        }
    }

    public static Event decodeEvent(byte[] payload) throws WireException {
        WireReader r = new WireReader(payload);
        int kind = r.unsignedByte();
        try {
            Event event =
                    switch (kind) {
                        case OPENED -> new Event.Opened(readInfo(r));
                        case SNAPSHOT -> new Event.Snapshot(readSnapshot(r));
                        case STATUS -> new Event.Status(readStatus(r));
                        case FAILED -> new Event.Failed(r.string("the failure message"));
                        case CATALOGUE -> new Event.Catalogue(readCatalogue(r));
                        case COMMAND_REFUSED -> new Event.Refused(r.string("the refusal message"));
                        case LOG -> new Event.Log(readStrings(r, "the log lines"));
                        default -> throw new WireException("protocol version " + Protocol.VERSION + " has no event of that kind");
                    };
            r.end();
            return event;
        } catch (IllegalArgumentException | NullPointerException invalid) {
            throw new WireException("an event of kind 0x" + Integer.toHexString(kind) + " is invalid: " + invalid.getMessage(), invalid);
        } catch (WireException bad) {
            throw new WireException("an event of kind 0x" + Integer.toHexString(kind) + " is malformed: " + bad.getMessage(), bad);
        }
    }

    // Open (0x10) and Opened (0x40) ---------------------------------------------------------------------------

    private static void writeRequest(WireWriter w, SessionRequest request) {
        w.string(request.program());
        w.string(request.field());
        w.unsignedByte(code(request.alliance()));
        w.longInteger(request.seed());
        w.doubleBits(request.startX());
        w.doubleBits(request.startY());
        w.doubleBits(request.startHeading());
        w.doubleBits(request.speed());
    }

    private static SessionRequest readRequest(WireReader r) throws WireException {
        String program = r.string("the program");
        String field = r.string("the field");
        Alliance alliance = alliance(r.unsignedByte());
        return new SessionRequest(
                program, field, alliance, r.longInteger(), r.doubleBits(), r.doubleBits(), r.doubleBits(), r.doubleBits());
    }

    private static void writeInfo(WireWriter w, SessionInfo info) {
        w.bool(info.field() != null);
        if (info.field() != null) {
            writeField(w, info.field());
        }
        w.count(info.opModes().size(), "the OpModes");
        for (OpModeDescriptor opMode : info.opModes()) {
            w.string(opMode.name());
            w.string(opMode.group());
            w.unsignedByte(code(opMode.kind()));
            w.string(opMode.className());
        }
        RobotInfo robot = info.robot();
        w.string(robot.name());
        w.doubleBits(robot.lengthM());
        w.doubleBits(robot.widthM());
        w.doubleBits(robot.heightM());
        writeStrings(w, robot.motors(), "the motors");
        writeStrings(w, robot.servos(), "the servos");
        writeStrings(w, robot.devices(), "the devices");
        w.string(robot.model());
    }

    private static SessionInfo readInfo(WireReader r) throws WireException {
        FieldDescription field = r.bool() ? readField(r) : null;
        int count = r.count(3 * STRING_BYTES + 1, "the OpModes");
        List<OpModeDescriptor> opModes = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            String name = r.string("an OpMode name");
            String group = r.string("an OpMode group");
            OpModeKind kind = opModeKind(r.unsignedByte());
            opModes.add(new OpModeDescriptor(name, group, kind, r.string("an OpMode class name")));
        }
        RobotInfo robot = new RobotInfo(
                r.string("the robot name"), r.doubleBits(), r.doubleBits(), r.doubleBits(), readStrings(r, "the motors"),
                readStrings(r, "the servos"), readStrings(r, "the devices"), r.string("the robot model"));
        return new SessionInfo(field, opModes, robot);
    }

    // Fields and Catalogue (0x44) -----------------------------------------------------------------------------

    private static void writeField(WireWriter w, FieldDescription field) {
        w.string(field.id());
        w.string(field.displayName());
        w.count(field.scenery().size(), "the scenery");
        for (Scenery scenery : field.scenery()) {
            w.string(scenery.name());
            writePart(w, scenery.part());
            writePose(w, scenery.pose());
        }
        w.count(field.bodyKinds().size(), "the body kinds");
        for (BodyKind kind : field.bodyKinds()) {
            w.integer(kind.id());
            w.string(kind.name());
            w.count(kind.parts().size(), "the parts of body kind " + kind.name());
            for (FieldPart part : kind.parts()) {
                writePart(w, part);
            }
        }
        w.count(field.tags().size(), "the tags");
        for (FieldTag tag : field.tags()) {
            w.integer(tag.id());
            w.doubleBits(tag.sizeMeters());
            w.integer(tag.hostEntityId());
            writePose(w, tag.local());
        }
        writeStartPoses(w, field.startPoses());
        writeHumanActions(w, field.humanActions());
    }

    private static FieldDescription readField(WireReader r) throws WireException {
        String id = r.string("the field id");
        String displayName = r.string("the field name");
        int sceneryCount = r.count(STRING_BYTES + PART_BYTES + POSE_BYTES, "the scenery");
        List<Scenery> scenery = new ArrayList<>(sceneryCount);
        for (int i = 0; i < sceneryCount; i++) {
            String name = r.string("a scenery name");
            FieldPart part = readPart(r);
            scenery.add(new Scenery(name, part, readPose(r)));
        }
        int kindCount = r.count(4 + STRING_BYTES + 4, "the body kinds");
        List<BodyKind> kinds = new ArrayList<>(kindCount);
        for (int i = 0; i < kindCount; i++) {
            int kindId = r.integer();
            String name = r.string("a body kind name");
            int partCount = r.count(PART_BYTES, "the parts of body kind " + name);
            List<FieldPart> parts = new ArrayList<>(partCount);
            for (int j = 0; j < partCount; j++) {
                parts.add(readPart(r));
            }
            kinds.add(new BodyKind(kindId, name, parts));
        }
        int tagCount = r.count(4 + 8 + 4 + POSE_BYTES, "the tags");
        List<FieldTag> tags = new ArrayList<>(tagCount);
        for (int i = 0; i < tagCount; i++) {
            tags.add(new FieldTag(r.integer(), r.doubleBits(), r.integer(), readPose(r)));
        }
        List<StartPose> starts = readStartPoses(r);
        List<HumanAction> actions = readHumanActions(r);
        return new FieldDescription(id, displayName, scenery, kinds, tags, starts, actions);
    }

    private static void writeCatalogue(WireWriter w, Catalogue catalogue) {
        w.count(catalogue.fields().size(), "the fields");
        for (FieldChoice field : catalogue.fields()) {
            w.string(field.id());
            w.string(field.displayName());
            writeStartPoses(w, field.startPoses());
            writeHumanActions(w, field.humanActions());
        }
    }

    private static Catalogue readCatalogue(WireReader r) throws WireException {
        int count = r.count(4 * STRING_BYTES, "the fields");
        List<FieldChoice> fields = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            String id = r.string("a field id");
            String displayName = r.string("a field name");
            List<StartPose> starts = readStartPoses(r);
            fields.add(new FieldChoice(id, displayName, starts, readHumanActions(r)));
        }
        return new Catalogue(fields);
    }

    private static void writeStartPoses(WireWriter w, List<StartPose> poses) {
        w.count(poses.size(), "the start poses");
        for (StartPose pose : poses) {
            w.string(pose.name());
            w.doubleBits(pose.x());
            w.doubleBits(pose.y());
            w.doubleBits(pose.headingRadians());
        }
    }

    private static List<StartPose> readStartPoses(WireReader r) throws WireException {
        int count = r.count(STRING_BYTES + 3 * 8, "the start poses");
        List<StartPose> poses = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            poses.add(new StartPose(r.string("a start pose name"), r.doubleBits(), r.doubleBits(), r.doubleBits()));
        }
        return poses;
    }

    private static void writeHumanActions(WireWriter w, List<HumanAction> actions) {
        w.count(actions.size(), "the human actions");
        for (HumanAction action : actions) {
            w.string(action.id());
            w.string(action.label());
        }
    }

    private static List<HumanAction> readHumanActions(WireReader r) throws WireException {
        int count = r.count(2 * STRING_BYTES, "the human actions");
        List<HumanAction> actions = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            actions.add(new HumanAction(r.string("a human action id"), r.string("a human action label")));
        }
        return actions;
    }

    private static void writePart(WireWriter w, FieldPart part) {
        switch (part.shape()) {
            case Shape.Box box -> {
                w.unsignedByte(0);
                w.doubleBits(box.halfX());
                w.doubleBits(box.halfY());
                w.doubleBits(box.halfZ());
            }
            case Shape.Sphere sphere -> {
                w.unsignedByte(1);
                w.doubleBits(sphere.radius());
            }
            case Shape.Cylinder cylinder -> {
                w.unsignedByte(2);
                w.doubleBits(cylinder.radius());
                w.doubleBits(cylinder.halfHeight());
            }
            case Shape.Wedge wedge -> {
                w.unsignedByte(3);
                w.doubleBits(wedge.halfX());
                w.doubleBits(wedge.halfY());
                w.doubleBits(wedge.halfZ());
            }
        }
        writePose(w, part.local());
        w.integer(part.rgb());
        w.floatBits(part.alpha());
    }

    private static FieldPart readPart(WireReader r) throws WireException {
        int tag = r.unsignedByte();
        Shape shape =
                switch (tag) {
                    case 0 -> new Shape.Box(r.doubleBits(), r.doubleBits(), r.doubleBits());
                    case 1 -> new Shape.Sphere(r.doubleBits());
                    case 2 -> new Shape.Cylinder(r.doubleBits(), r.doubleBits());
                    case 3 -> new Shape.Wedge(r.doubleBits(), r.doubleBits(), r.doubleBits());
                    default -> throw new WireException("unknown shape code " + tag);
                };
        Pose3 local = readPose(r);
        return new FieldPart(shape, local, r.integer(), r.floatBits());
    }

    private static void writePose(WireWriter w, Pose3 pose) {
        w.doubleBits(pose.x());
        w.doubleBits(pose.y());
        w.doubleBits(pose.z());
        w.doubleBits(pose.qw());
        w.doubleBits(pose.qx());
        w.doubleBits(pose.qy());
        w.doubleBits(pose.qz());
    }

    private static Pose3 readPose(WireReader r) throws WireException {
        return new Pose3(r.doubleBits(), r.doubleBits(), r.doubleBits(), r.doubleBits(), r.doubleBits(), r.doubleBits(), r.doubleBits());
    }

    // Snapshot (0x41) and Status (0x42) -----------------------------------------------------------------------

    private static void writeSnapshot(WireWriter w, WorldSnapshot snapshot) {
        w.longInteger(snapshot.stepIndex());
        w.longInteger(snapshot.simTimeNanos());
        w.count(snapshot.bodies().size(), "the bodies");
        for (BodyState body : snapshot.bodies()) {
            w.integer(body.entityId());
            w.integer(body.kind());
            w.floatBits(body.x());
            w.floatBits(body.y());
            w.floatBits(body.z());
            w.floatBits(body.qx());
            w.floatBits(body.qy());
            w.floatBits(body.qz());
            w.floatBits(body.qw());
        }
        w.count(snapshot.visibleTagIds().size(), "the visible tags");
        for (int id : snapshot.visibleTagIds()) {
            w.integer(id);
        }
    }

    private static WorldSnapshot readSnapshot(WireReader r) throws WireException {
        long stepIndex = r.longInteger();
        long simTimeNanos = r.longInteger();
        int count = r.count(2 * 4 + 7 * 4, "the bodies");
        List<BodyState> bodies = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            bodies.add(new BodyState(
                    r.integer(), r.integer(), r.floatBits(), r.floatBits(), r.floatBits(), r.floatBits(), r.floatBits(),
                    r.floatBits(), r.floatBits()));
        }
        int tagCount = r.count(4, "the visible tags");
        List<Integer> visibleTags = new ArrayList<>(tagCount);
        for (int i = 0; i < tagCount; i++) {
            visibleTags.add(r.integer());
        }
        return new WorldSnapshot(stepIndex, simTimeNanos, bodies, visibleTags);
    }

    private static void writeStatus(WireWriter w, SessionStatus status) {
        w.longInteger(status.simTimeNanos());
        w.unsignedByte(code(status.phase()));
        TelemetrySnapshot telemetry = Objects.requireNonNull(status.telemetry(), "telemetry");
        writeStrings(w, telemetry.lines(), "the telemetry lines");
        w.string(telemetry.warnings());
        w.string(telemetry.error());
        Score score = Objects.requireNonNull(status.score(), "score");
        w.count(score.lines().size(), "the score lines");
        for (Score.Line line : score.lines()) {
            w.string(line.label());
            w.integer(line.count());
            w.integer(line.points());
        }
        writeStrings(w, status.problems(), "the problems");
        w.count(status.hardware().size(), "the hardware readouts");
        for (Readout readout : status.hardware()) {
            w.string(readout.name());
            w.string(readout.value());
        }
        w.doubleBits(status.speed());
        w.doubleBits(status.achievedSpeed());
        w.bool(status.paused());
        MatchStatus match = Objects.requireNonNull(status.match(), "match");
        w.unsignedByte(code(match.state()));
        w.longInteger(match.phaseElapsedNanos());
        w.longInteger(match.phaseDurationNanos());
        w.count(status.unmapped().size(), "the unplaced names");
        for (UnmappedDevice device : status.unmapped()) {
            w.unsignedByte(code(device.kind()));
            w.string(device.name());
        }
        w.string(status.dashboardUrl());
    }

    private static SessionStatus readStatus(WireReader r) throws WireException {
        long simTimeNanos = r.longInteger();
        RobotPhase phase = phase(r.unsignedByte());
        List<String> lines = readStrings(r, "the telemetry lines");
        TelemetrySnapshot telemetry = new TelemetrySnapshot(lines, r.string("the warnings"), r.string("the error text"));
        int scoreCount = r.count(STRING_BYTES + 8, "the score lines");
        List<Score.Line> scoreLines = new ArrayList<>(scoreCount);
        for (int i = 0; i < scoreCount; i++) {
            scoreLines.add(new Score.Line(r.string("a score label"), r.integer(), r.integer()));
        }
        List<String> problems = readStrings(r, "the problems");
        int readoutCount = r.count(2 * STRING_BYTES, "the hardware readouts");
        List<Readout> readouts = new ArrayList<>(readoutCount);
        for (int i = 0; i < readoutCount; i++) {
            readouts.add(new Readout(r.string("a readout name"), r.string("a readout value")));
        }
        double speed = r.doubleBits();
        double achievedSpeed = r.doubleBits();
        boolean paused = r.bool();
        MatchStatus match = new MatchStatus(matchState(r.unsignedByte()), r.longInteger(), r.longInteger());
        int unmappedCount = r.count(1 + STRING_BYTES, "the unplaced names");
        List<UnmappedDevice> unmapped = new ArrayList<>(unmappedCount);
        for (int i = 0; i < unmappedCount; i++) {
            unmapped.add(new UnmappedDevice(unmappedKind(r.unsignedByte()), r.string("an unplaced name")));
        }
        String dashboardUrl = r.string("the dashboard address");
        return new SessionStatus(
                simTimeNanos, phase, telemetry, new Score(scoreLines), problems, readouts, speed, achievedSpeed, paused, match, unmapped,
                dashboardUrl);
    }

    // SetGamepad (0x14) ---------------------------------------------------------------------------------------

    private static void writeGamepad(WireWriter w, GamepadState pad) {
        w.floatBits(pad.leftStickX());
        w.floatBits(pad.leftStickY());
        w.floatBits(pad.rightStickX());
        w.floatBits(pad.rightStickY());
        w.floatBits(pad.leftTrigger());
        w.floatBits(pad.rightTrigger());
        boolean[] buttons = {
            pad.dpadUp(), pad.dpadDown(), pad.dpadLeft(), pad.dpadRight(), pad.a(), pad.b(), pad.x(), pad.y(),
            pad.leftBumper(), pad.rightBumper(), pad.leftStickButton(), pad.rightStickButton(), pad.start(), pad.back(),
            pad.guide()
        };
        int flags = 0;
        for (int i = 0; i < buttons.length; i++) {
            flags |= buttons[i] ? 1 << i : 0;
        }
        w.unsignedShort(flags);
    }

    private static GamepadState readGamepad(WireReader r) throws WireException {
        float leftStickX = r.floatBits();
        float leftStickY = r.floatBits();
        float rightStickX = r.floatBits();
        float rightStickY = r.floatBits();
        float leftTrigger = r.floatBits();
        float rightTrigger = r.floatBits();
        int flags = r.unsignedShort();
        if (flags >>> GAMEPAD_FLAGS != 0) {
            throw new WireException("a gamepad reports button bits beyond the " + GAMEPAD_FLAGS + " it has: 0x" + Integer.toHexString(flags));
        }
        return new GamepadState(
                leftStickX, leftStickY, rightStickX, rightStickY, leftTrigger, rightTrigger, bit(flags, 0), bit(flags, 1),
                bit(flags, 2), bit(flags, 3), bit(flags, 4), bit(flags, 5), bit(flags, 6), bit(flags, 7), bit(flags, 8),
                bit(flags, 9), bit(flags, 10), bit(flags, 11), bit(flags, 12), bit(flags, 13), bit(flags, 14));
    }

    private static boolean bit(int flags, int index) {
        return (flags >>> index & 1) != 0;
    }

    // Lists and enumerations ----------------------------------------------------------------------------------

    private static void writeStrings(WireWriter w, List<String> strings, String what) {
        w.count(strings.size(), what);
        for (String string : strings) {
            w.string(string);
        }
    }

    private static List<String> readStrings(WireReader r, String what) throws WireException {
        int count = r.count(STRING_BYTES, what);
        List<String> strings = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            strings.add(r.string("an entry of " + what));
        }
        return strings;
    }

    private static int code(Alliance alliance) {
        return switch (Objects.requireNonNull(alliance, "alliance")) {
            case RED -> 0;
            case BLUE -> 1;
        };
    }

    private static Alliance alliance(int code) throws WireException {
        return switch (code) {
            case 0 -> Alliance.RED;
            case 1 -> Alliance.BLUE;
            default -> throw new WireException("unknown alliance code " + code);
        };
    }

    private static int code(RobotPhase phase) {
        return switch (Objects.requireNonNull(phase, "phase")) {
            case IDLE -> 0;
            case INIT -> 1;
            case RUNNING -> 2;
        };
    }

    private static RobotPhase phase(int code) throws WireException {
        return switch (code) {
            case 0 -> RobotPhase.IDLE;
            case 1 -> RobotPhase.INIT;
            case 2 -> RobotPhase.RUNNING;
            default -> throw new WireException("unknown robot phase code " + code);
        };
    }

    private static int code(OpModeKind kind) {
        return switch (Objects.requireNonNull(kind, "kind")) {
            case TELEOP -> 0;
            case AUTONOMOUS -> 1;
        };
    }

    private static OpModeKind opModeKind(int code) throws WireException {
        return switch (code) {
            case 0 -> OpModeKind.TELEOP;
            case 1 -> OpModeKind.AUTONOMOUS;
            default -> throw new WireException("unknown OpMode kind code " + code);
        };
    }

    private static int code(MatchState state) {
        return switch (Objects.requireNonNull(state, "state")) {
            case NONE -> 0;
            case ARMED -> 1;
            case AUTONOMOUS -> 2;
            case TRANSITION -> 3;
            case TELEOP -> 4;
            case ENDED -> 5;
        };
    }

    private static MatchState matchState(int code) throws WireException {
        return switch (code) {
            case 0 -> MatchState.NONE;
            case 1 -> MatchState.ARMED;
            case 2 -> MatchState.AUTONOMOUS;
            case 3 -> MatchState.TRANSITION;
            case 4 -> MatchState.TELEOP;
            case 5 -> MatchState.ENDED;
            default -> throw new WireException("unknown match state code " + code);
        };
    }

    private static int code(UnmappedDevice.Kind kind) {
        return switch (Objects.requireNonNull(kind, "kind")) {
            case MOTOR -> 0;
            case SERVO -> 1;
            case I2C -> 2;
            case DIGITAL -> 3;
            case ANALOG -> 4;
        };
    }

    private static UnmappedDevice.Kind unmappedKind(int code) throws WireException {
        return switch (code) {
            case 0 -> UnmappedDevice.Kind.MOTOR;
            case 1 -> UnmappedDevice.Kind.SERVO;
            case 2 -> UnmappedDevice.Kind.I2C;
            case 3 -> UnmappedDevice.Kind.DIGITAL;
            case 4 -> UnmappedDevice.Kind.ANALOG;
            default -> throw new WireException("unknown unplaced device kind code " + code);
        };
    }
}
