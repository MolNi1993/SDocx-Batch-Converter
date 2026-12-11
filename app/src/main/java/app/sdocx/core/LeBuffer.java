package app.sdocx.core;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;

/** Little-endian byte builder used by the SDOCX writer. */
final class LeBuffer {
    private final ByteArrayOutputStream out = new ByteArrayOutputStream(256);

    LeBuffer u8(int v) { out.write(v & 0xff); return this; }

    LeBuffer u16(int v) { u8(v); u8(v >>> 8); return this; }

    LeBuffer u32(long v) {
        u8((int) v); u8((int) (v >>> 8)); u8((int) (v >>> 16)); u8((int) (v >>> 24));
        return this;
    }

    LeBuffer i64(long v) {
        for (int i = 0; i < 8; i++) u8((int) (v >>> (8 * i)));
        return this;
    }

    LeBuffer f32(float v) { return u32(Float.floatToIntBits(v) & 0xffffffffL); }

    LeBuffer f64(double v) { return i64(Double.doubleToLongBits(v)); }

    LeBuffer bytes(byte[] b) { out.write(b, 0, b.length); return this; }

    LeBuffer zeros(int n) { for (int i = 0; i < n; i++) out.write(0); return this; }

    /** u16 UTF-16 code-unit count followed by UTF-16LE units. */
    LeBuffer utf16Short(String s) {
        u16(s.length());
        return bytes(s.getBytes(StandardCharsets.UTF_16LE));
    }

    /** u32 UTF-16 code-unit count followed by UTF-16LE units. */
    LeBuffer utf16Long(String s) {
        u32(s.length());
        return bytes(s.getBytes(StandardCharsets.UTF_16LE));
    }

    /** u16 byte count followed by UTF-8 bytes. */
    LeBuffer utf8Short(String s) {
        byte[] b = s.getBytes(StandardCharsets.UTF_8);
        u16(b.length);
        return bytes(b);
    }

    LeBuffer hex(String hex) {
        for (int i = 0; i < hex.length(); i += 2) {
            out.write(Integer.parseInt(hex.substring(i, i + 2), 16));
        }
        return this;
    }

    int size() { return out.size(); }

    byte[] toBytes() { return out.toByteArray(); }

    static void putU32(byte[] target, int offset, long v) {
        target[offset] = (byte) v;
        target[offset + 1] = (byte) (v >>> 8);
        target[offset + 2] = (byte) (v >>> 16);
        target[offset + 3] = (byte) (v >>> 24);
    }
}
