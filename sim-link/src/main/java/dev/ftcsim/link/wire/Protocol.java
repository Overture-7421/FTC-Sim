package dev.ftcsim.link.wire;

/**
 * The constants both ends of the wire agree on: the protocol version, the magic number that starts a handshake and
 * every bound the reader enforces. A reader never allocates more than these bounds allow, whatever a corrupt stream
 * claims.
 */
public final class Protocol {

    /** The ASCII letters FTCS, which start every handshake frame. */
    public static final int MAGIC = 0x46544353;

    /** Changes whenever a message gains, loses or reorders a field. Both ends must speak the same one. */
    public static final int VERSION = 15;

    /** The longest payload of one frame, kind byte included. */
    public static final int MAX_FRAME_BYTES = 16 * 1024 * 1024;

    /** The longest text in one field, in UTF-8 bytes; the writer cuts longer text and ends it with an ellipsis. */
    public static final int MAX_STRING_BYTES = 1024 * 1024;

    /** The most entries any list of a message may have. */
    public static final int MAX_LIST = 100_000;

    /** The longest launch token, in characters. */
    public static final int MAX_TOKEN_CHARS = 128;

    static final int HELLO = 0x01;
    static final int WELCOME = 0x02;
    static final int HANDSHAKE_REFUSED = 0x03;

    private Protocol() {}
}
