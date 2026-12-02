package android.graphics;

import android.Unsupported;
import java.io.OutputStream;

/**
 * An Android raster image. Camera streaming is not simulated, so {@code Bitmap} exists so libraries whose public
 * signatures accept or encode bitmaps link cleanly; actual pixel operations fail loudly through {@link Unsupported}.
 */
public final class Bitmap {

    /** Compression formats offered by {@link #compress(CompressFormat, int, OutputStream)}. */
    public enum CompressFormat {
        JPEG,
        PNG,
        WEBP
    }

    private Bitmap() {}

    public boolean compress(CompressFormat format, int quality, OutputStream stream) {
        throw Unsupported.member(Bitmap.class.getName(), "compress(CompressFormat, int, OutputStream)");
    }
}
