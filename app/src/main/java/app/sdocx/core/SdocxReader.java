package app.sdocx.core;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

/** Extracts the typed text of a Samsung Notes (.sdocx) document. */
public final class SdocxReader {

    private static final long MAX_ENTRY = 256L * 1024 * 1024;
    private static final int TYPE_TABLE = 22;

    public static final class Note {
        public String title = "";
        public String body = "";
        /** Text of standalone text boxes placed on the pages (handwriting notes). */
        public final List<String> pageTexts = new ArrayList<>();

        public String toPlainText(boolean includeTitle) {
            StringBuilder sb = new StringBuilder();
            if (includeTitle && !title.isEmpty()) sb.append(title).append("\n\n");
            sb.append(body);
            for (String t : pageTexts) {
                if (t.isEmpty()) continue;
                if (sb.length() > 0 && sb.charAt(sb.length() - 1) != '\n') sb.append('\n');
                if (sb.length() > 0) sb.append('\n');
                sb.append(t);
            }
            return sb.toString();
        }
    }

    public static final class FormatException extends IOException {
        public FormatException(String msg) { super(msg); }
    }

    private SdocxReader() {}

    public static Note read(InputStream in) throws IOException {
        Map<String, byte[]> entries = new HashMap<>();
        try (ZipInputStream zip = new ZipInputStream(in)) {
            ZipEntry e;
            while ((e = zip.getNextEntry()) != null) {
                if (e.isDirectory()) continue;
                String name = e.getName();
                if (name.equals("note.note") || name.equals("pageIdInfo.dat") || name.endsWith(".page")) {
                    entries.put(name, readAll(zip));
                }
            }
        } catch (IOException ex) {
            if (entries.isEmpty()) {
                throw new FormatException("not a readable SDOCX archive (possibly a locked note)");
            }
            throw ex;
        }
        byte[] noteBytes = entries.get("note.note");
        if (noteBytes == null) {
            throw new FormatException(entries.isEmpty()
                    ? "not a readable SDOCX archive (possibly a locked note)"
                    : "note.note fehlt – keine Samsung-Notes-Datei");
        }

        Note note = new Note();
        try {
            parseNote(noteBytes, note);
        } catch (RuntimeException ex) {
            throw new FormatException("note.note could not be read: " + ex.getMessage());
        }
        try {
            for (byte[] page : orderedPages(entries)) note.pageTexts.addAll(pageTexts(page));
        } catch (RuntimeException ignored) {
            // Page text boxes are optional extras; the note body was read successfully.
        }
        return note;
    }

    // ---------------------------------------------------------------- note.note

    private static void parseNote(byte[] data, Note note) {
        Le r = new Le(data, 0, data.length);
        r.u32();                     // flexible data offset
        r.skipMask();
        r.skipMask();
        r.u32();                     // format version
        r.utf16Short();              // note id
        r.u32();                     // revision
        r.i64();
        r.i64();
        r.skip(20);                  // width, height, paddings, min version
        int titleLen = (int) r.u32();
        int titleStart = r.pos;
        r.skip(titleLen);
        int bodyLen = (int) r.u32();
        int bodyStart = r.pos;
        r.skip(bodyLen);
        note.title = objectText(data, titleStart, titleLen).replace('\n', ' ').trim();
        note.body = objectText(data, bodyStart, bodyLen);
    }

    /** Walks the typed frames of a text object and returns the text of its type-7 frame. */
    private static String objectText(byte[] data, int start, int len) {
        int p = start;
        int end = start + len;
        while (p + 10 <= end) {
            long size = Le.u32(data, p);
            int type = Le.u16(data, p + 4);
            if (size < 10 || p + size > end) break;
            if (type == 7) {
                String t = shapeFrameText(data, p, (int) size);
                if (t != null) return t;
            }
            p += (int) size;
        }
        return "";
    }

    /** Parses a frame of type 7 at {@code p}; returns its text or null when absent/invalid. */
    private static String shapeFrameText(byte[] data, int p, int size) {
        Le r = new Le(data, p, p + size);
        r.u32();
        if (r.u16() != 7) return null;
        long flex = r.u32();
        if (r.maskBytes() > 4) return null;
        r.skipMask();                // property mask
        if (r.maskBytes() > 4) return null;
        int fields = r.readMaskValue();
        if ((fields & 1) == 0 || flex <= 0 || flex >= size) return null;
        r.pos = p + (int) flex;
        long tcLen = r.u32();
        if (tcLen < 4 || r.pos + tcLen > p + size) return null;
        return textCommon(data, r.pos, (int) tcLen);
    }

    /** Decodes a TextCommon record, substituting inline objects (tables, code blocks). */
    private static String textCommon(byte[] data, int start, int len) {
        Le r = new Le(data, start, start + len);
        long n = r.u32();
        if (n * 2 > len) throw new IllegalStateException("invalid text length");
        String text = new String(data, r.pos, (int) n * 2, StandardCharsets.UTF_16LE);
        r.skip((int) n * 2);
        List<String> objectTexts = new ArrayList<>();
        try {
            long spans = r.u32();
            for (long i = 0; i < spans; i++) r.skip(r.u16());
            long paras = r.u32();
            for (long i = 0; i < paras; i++) r.skip(r.u16());
            r.skip(16);
            r.u8();
            int sections = r.u16();
            r.skip(sections * 8);
            if (r.remaining() >= 8) {
                long flags = r.u32();
                r.u32();
                if ((flags & 1) != 0) {
                    long count = r.u32();
                    for (long i = 0; i < count; i++) {
                        int spanSize = (int) r.u32();
                        int spanStart = r.pos;
                        int objSize = (int) r.u32();
                        int objType = (int) r.u32();
                        objectTexts.add(inlineObjectText(data, r.pos, objSize, objType));
                        r.pos = spanStart + spanSize;
                    }
                }
            }
        } catch (RuntimeException ignored) {
            // Formatting records are not needed for the plain text.
        }
        if (objectTexts.isEmpty() || text.indexOf((char) 0xFFFC) < 0) return text;
        StringBuilder sb = new StringBuilder(text.length() + 64);
        int k = 0;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == (char) 0xFFFC && k < objectTexts.size()) sb.append(objectTexts.get(k++));
            else sb.append(c);
        }
        return sb.toString();
    }

    /** Collects the texts of nested type-7 frames inside an embedded object (table/code block). */
    private static String inlineObjectText(byte[] data, int start, int len, int type) {
        List<String> parts = new ArrayList<>();
        int end = Math.min(data.length, start + len);
        int p = start;
        while (p + 17 <= end) {
            long size = Le.u32(data, p);
            if (Le.u16(data, p + 4) == 7 && size >= 17 && p + size <= end) {
                String t = null;
                try {
                    t = shapeFrameText(data, p, (int) size);
                } catch (RuntimeException ignored) {
                    // not a frame
                }
                if (t != null) {
                    parts.add(t);
                    p += (int) size;
                    continue;
                }
            }
            p++;
        }
        StringBuilder sb = new StringBuilder();
        String sep = type == TYPE_TABLE ? "\t" : "\n";
        for (int i = 0; i < parts.size(); i++) {
            if (i > 0) sb.append(sep);
            sb.append(parts.get(i).replace("\n", type == TYPE_TABLE ? " " : "\n"));
        }
        return sb.toString();
    }

    // ---------------------------------------------------------------- pages

    private static List<byte[]> orderedPages(Map<String, byte[]> entries) {
        List<byte[]> pages = new ArrayList<>();
        byte[] info = entries.get("pageIdInfo.dat");
        if (info != null && info.length >= 34) {
            Le r = new Le(info, 32, info.length);
            int count = r.u16();
            for (int i = 0; i < count; i++) {
                String id = r.utf16Short();
                r.skip(32);
                byte[] page = entries.get(id + ".page");
                if (page != null) pages.add(page);
            }
        }
        if (pages.isEmpty()) {
            for (Map.Entry<String, byte[]> e : entries.entrySet()) {
                if (e.getKey().endsWith(".page")) pages.add(e.getValue());
            }
        }
        return pages;
    }

    private static List<String> pageTexts(byte[] page) {
        List<String> out = new ArrayList<>();
        Le r = new Le(page, 0, page.length);
        int layerOffset = (int) r.u32();
        r.pos = layerOffset;
        int layers = r.u16();
        r.u16();
        for (int l = 0; l < layers; l++) {
            int layerStart = r.pos;
            long header = r.u32();
            r.pos = layerStart + (int) header;
            long objects = r.u32();
            for (long i = 0; i < objects; i++) walkObject(page, r, out, 0);
            r.skip(32);
        }
        return out;
    }

    private static void walkObject(byte[] page, Le r, List<String> out, int depth) {
        if (depth > 64) throw new IllegalStateException("nested too deeply");
        int type = r.u8();
        int children = r.u16();
        long size = r.u32();
        int payload = r.pos;
        r.skip((int) size);
        if (type == 2) {
            String t = objectText(page, payload, (int) size - 32);
            if (!t.isEmpty()) out.add(t);
        }
        for (int c = 0; c < children; c++) walkObject(page, r, out, depth + 1);
    }

    // ---------------------------------------------------------------- utilities

    private static byte[] readAll(InputStream in) throws IOException {
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        byte[] buf = new byte[16384];
        long total = 0;
        int n;
        while ((n = in.read(buf)) > 0) {
            total += n;
            if (total > MAX_ENTRY) throw new FormatException("entry too large");
            bo.write(buf, 0, n);
        }
        return bo.toByteArray();
    }

    /** Bounds-checked little-endian reader. */
    private static final class Le {
        final byte[] b;
        int pos;
        final int end;

        Le(byte[] b, int pos, int end) { this.b = b; this.pos = pos; this.end = Math.min(end, b.length); }

        void need(int n) {
            if (n < 0 || pos + n > end) throw new IndexOutOfBoundsException("file truncated");
        }

        int remaining() { return end - pos; }

        int u8() { need(1); return b[pos++] & 0xff; }

        int u16() { need(2); int v = u16(b, pos); pos += 2; return v; }

        long u32() { need(4); long v = u32(b, pos); pos += 4; return v; }

        long i64() { need(8); long lo = u32(b, pos), hi = u32(b, pos + 4); pos += 8; return lo | (hi << 32); }

        void skip(int n) { need(n); pos += n; }

        void skipMask() { skip(u8()); }

        int maskBytes() { return b[pos] & 0xff; }

        int readMaskValue() {
            int n = u8();
            need(n);
            int v = 0;
            for (int i = 0; i < n; i++) v |= (b[pos + i] & 0xff) << (8 * i);
            pos += n;
            return v;
        }

        String utf16Short() {
            int n = u16();
            if (n == 0xffff) return "";
            need(n * 2);
            String s = new String(b, pos, n * 2, StandardCharsets.UTF_16LE);
            pos += n * 2;
            return s;
        }

        static int u16(byte[] b, int p) {
            if (p + 2 > b.length) throw new IndexOutOfBoundsException();
            return (b[p] & 0xff) | ((b[p + 1] & 0xff) << 8);
        }

        static long u32(byte[] b, int p) {
            if (p + 4 > b.length) throw new IndexOutOfBoundsException();
            return (b[p] & 0xffL) | ((b[p + 1] & 0xffL) << 8) | ((b[p + 2] & 0xffL) << 16) | ((b[p + 3] & 0xffL) << 24);
        }
    }
}
