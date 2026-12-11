package app.sdocx.core;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Creates a Samsung Notes (.sdocx / WDoc) document containing a title and plain body text.
 *
 * The byte layout mirrors documents written by Samsung Notes itself (format version 5400):
 * note.note (title + flowing body text, SHA-256 trailer), one UUID.page per text page,
 * pageIdInfo.dat (note hash + page hashes), media/mediaInfo.dat and end_tag.bin, plus the
 * end tag appended after the ZIP end-of-central-directory record.
 */
public final class SdocxWriter {

    private static final int FORMAT_VERSION = 5400;
    private static final int PAGE_FORMAT_VERSION = 4000;
    private static final int PAGE_WIDTH = 1080;
    private static final int PAGE_HEIGHT = 1527;
    private static final int PAGE_GAP = 24;
    private static final float FONT_SIZE = 17f;
    private static final long TEXT_COLOR = 0xff252525L;

    // Layout estimate used for the per-page text sections (Samsung Notes re-flows on edit).
    private static final int CHARS_PER_LINE = 48;
    private static final int LINES_PER_PAGE = 30;
    private static final int FIRST_PAGE_LINES = 26;

    private static final String SHAPE_BASE_FRAME =
            "4200000006001b0000000100010c0000000004000000000000000013000000010002000000ff00"
                    + "00000000000000000000000c000000000000000000000000000000";
    private static final String TEXTBOX_FRAME = "0f0000000200000000000100020000";

    private SdocxWriter() {}

    public static void write(String title, String body, OutputStream target) throws IOException {
        if (title == null) title = "";
        if (body == null) body = "";
        body = normalize(body);
        title = normalize(title).replace('\n', ' ').trim();

        long nowMicros = System.currentTimeMillis() * 1000L;
        List<int[]> sections = computeSections(body);
        int pageCount = sections.size();
        int flowHeight = pageCount * PAGE_HEIGHT + (pageCount - 1) * PAGE_GAP;

        byte[] note = buildNote(title, body, sections, flowHeight, nowMicros);
        byte[] noteHash = Arrays2.copyTail(note, 32);

        List<String> pageIds = new ArrayList<>();
        List<byte[]> pages = new ArrayList<>();
        List<byte[]> pageHashes = new ArrayList<>();
        for (int i = 0; i < pageCount; i++) {
            String pageId = UUID.randomUUID().toString();
            byte[] page = buildPage(pageId, nowMicros + 10 + i);
            pageIds.add(pageId);
            pages.add(page);
            pageHashes.add(Arrays2.slice(page, page.length - 58, 32));
        }

        LeBuffer idInfo = new LeBuffer().bytes(noteHash).u16(pageCount);
        for (int i = 0; i < pageCount; i++) {
            idInfo.utf16Short(pageIds.get(i)).bytes(pageHashes.get(i));
        }

        byte[] mediaInfo = new LeBuffer().u32(5500).u16(0).bytes(ascii("EOFX")).toBytes();
        byte[] innerTag = buildEndTag(flowHeight, nowMicros, nowMicros, false);
        byte[] outerTag = buildEndTag(flowHeight, nowMicros, nowMicros, true);

        ZipOutputStream zip = new ZipOutputStream(new NonClosingStream(target));
        zip.setLevel(6);
        put(zip, "pageIdInfo.dat", idInfo.toBytes());
        for (int i = 0; i < pageCount; i++) put(zip, pageIds.get(i) + ".page", pages.get(i));
        put(zip, "media/mediaInfo.dat", mediaInfo);
        put(zip, "note.note", note);
        put(zip, "end_tag.bin", innerTag);
        zip.finish();
        zip.flush();
        target.write(outerTag);
        target.flush();
    }

    // ---------------------------------------------------------------- note.note

    private static byte[] buildNote(String title, String body, List<int[]> sections,
                                    int flowHeight, long now) {
        LeBuffer b = new LeBuffer();
        b.u32(0);                          // flexible data offset (back-filled)
        b.u8(4).u32(0x08);                 // property mask: dark-mode compatible background
        b.u8(4).u32(0x000c0a80);           // field mask: bits 7, 9, 11, 18, 19
        b.u32(FORMAT_VERSION);
        b.utf16Short("");                  // note id
        b.u32(1);                          // file revision
        b.i64(now).i64(now);               // created / modified (microseconds)
        b.u32(PAGE_WIDTH).u32(flowHeight);
        b.u32(0).u32(PAGE_GAP);            // page padding
        b.u32(FORMAT_VERSION);             // minimum format version

        byte[] titleObj = textObject(titleCommon(title), 0x1, false, 4000, now);
        byte[] bodyObj = textObject(bodyCommon(body, sections), 0x2001, true, FORMAT_VERSION, now + 1);
        b.u32(titleObj.length).bytes(titleObj);
        b.u32(bodyObj.length).bytes(bodyObj);
        b.u32(PAGE_WIDTH).u32(PAGE_HEIGHT); // default page width / height

        int flexOffset = b.size();
        b.u32(0);                          // bit 7: last edited page index
        b.u32(0xffffffffL).i64(0);         // bit 9: last edited page image id + time
        b.u32(0);                          // bit 11: body text font size delta
        b.u32(2);                          // bit 18: fixed text direction
        b.u32(2);                          // bit 19: fixed background theme

        byte[] data = b.toBytes();
        LeBuffer.putU32(data, 0, flexOffset);
        return Arrays2.concat(data, sha256(data));
    }

    /** Text object = frames 0 (object base) + 6 (shape base) + 7 (shape text) + 2 (text box). */
    private static byte[] textObject(byte[] textCommon, int frame7Fields, boolean autoFit,
                                     int baseVersion, long time) {
        LeBuffer f0 = new LeBuffer();
        f0.u32(113).u16(0).u32(105);
        f0.u8(2).u16(0x01bf);              // selectable, movable, visible, ...
        f0.u8(4).u32(0x4000);              // flexible field 14: owner page width/height
        f0.u32(baseVersion);
        f0.utf8Short(UUID.randomUUID().toString());
        f0.i64(time);
        f0.f64(0).f64(0).f64(0).f64(0);    // bounds
        f0.u32(0).u8(0);                   // replay timestamp, resize mode
        f0.u32(PAGE_WIDTH).u32(0);

        LeBuffer f7 = new LeBuffer();
        f7.u32(0).u16(7).u32(62);
        f7.u8(1).u8(0x04);                 // text editable
        f7.u8(4).u32(frame7Fields);
        f7.u32(4);                         // shape type
        f7.f64(0).f64(0).f64(0).f64(0);    // original rect
        f7.f32(0);                         // original angle
        f7.u32(0);                         // template path size
        f7.u8(0);                          // control point count
        f7.u32(textCommon.length).bytes(textCommon);
        if (autoFit) f7.u8(2);             // bit 13: text auto-fit type
        byte[] frame7 = f7.toBytes();
        LeBuffer.putU32(frame7, 0, frame7.length);

        return new LeBuffer().bytes(f0.toBytes()).hex(SHAPE_BASE_FRAME)
                .bytes(frame7).hex(TEXTBOX_FRAME).toBytes();
    }

    private static byte[] titleCommon(String title) {
        LeBuffer t = new LeBuffer();
        t.utf16Long(title);
        t.u32(0);                          // spans
        t.u32(1);                          // paragraphs
        paragraph(t, 6, 0, 1, 0, 0);
        t.f32(11.25f).f32(0).f32(11.25f).f32(0);
        t.u8(0);                           // gravity top
        t.u16(0);                          // page text sections
        t.u32(0).u32(0);                   // inline object flags
        return t.toBytes();
    }

    private static byte[] bodyCommon(String body, List<int[]> sections) {
        int len = body.length();
        int paragraphs = 1;
        for (int i = 0; i < len; i++) if (body.charAt(i) == '\n') paragraphs++;

        LeBuffer t = new LeBuffer();
        t.utf16Long(body);
        t.u32(2);
        span(t, 3, 0, len, Float.floatToIntBits(FONT_SIZE) & 0xffffffffL);  // font size
        span(t, 1, 0, len, TEXT_COLOR);                                      // text colour
        t.u32(5);
        paragraph(t, 2, 0, paragraphs, 0, 1);
        paragraph(t, 3, 0, paragraphs, 0, 0);
        paragraph(t, 4, 0, paragraphs, 1, Float.floatToIntBits(1.6f) & 0xffffffffL);
        paragraph(t, 6, 0, paragraphs, 1, 0);
        paragraph(t, 10, 0, paragraphs, 3, 3);
        t.f32(16).f32(10).f32(16).f32(10);
        t.u8(0);
        t.u16(sections.size());
        for (int[] s : sections) t.u32(s[0]).u32(s[1]);
        t.u32(0).u32(0);
        return t.toBytes();
    }

    private static void span(LeBuffer t, int type, int start, int end, long value) {
        t.u16(24).u32(type).u32(start).u32(end).u32(1).u32(value).u32(0);
    }

    private static void paragraph(LeBuffer t, int type, int start, int end, long a, long b) {
        t.u16(20).u32(type).u32(start).u32(end).u32(a).u32(b);
    }

    /** Splits the body into per-page (start, length) UTF-16 sections. */
    static List<int[]> computeSections(String body) {
        List<int[]> result = new ArrayList<>();
        int len = body.length();
        int pageStart = 0;
        int budget = FIRST_PAGE_LINES;
        int pos = 0;
        while (pos < len) {
            int nl = body.indexOf('\n', pos);
            int lineEnd = nl < 0 ? len : nl + 1;
            int chars = lineEnd - pos;
            int lines = Math.max(1, (chars + CHARS_PER_LINE - 1) / CHARS_PER_LINE);
            if (lines <= budget) {
                budget -= lines;
                pos = lineEnd;
                continue;
            }
            if (pos > pageStart && lines <= LINES_PER_PAGE) {
                result.add(new int[]{pageStart, pos - pageStart});   // break before paragraph
                pageStart = pos;
            } else {
                int cut = pos + budget * CHARS_PER_LINE;             // break inside paragraph
                if (cut < len && Character.isLowSurrogate(body.charAt(cut))) cut++;
                if (cut <= pageStart) cut = Math.min(len, pageStart + CHARS_PER_LINE);
                result.add(new int[]{pageStart, cut - pageStart});
                pageStart = cut;
                pos = cut;
            }
            budget = LINES_PER_PAGE;
        }
        if (len > pageStart || result.isEmpty()) result.add(new int[]{pageStart, len - pageStart});
        // Samsung Notes always stores a trailing blank "compatibility" page with an empty section.
        result.add(new int[]{len, 0});
        return result;
    }

    // ---------------------------------------------------------------- pages

    private static byte[] buildPage(String pageId, long time) {
        String layerId = UUID.randomUUID().toString();
        long layerTime = time - 80;

        LeBuffer p = new LeBuffer();
        p.u32(0).u32(0);                   // layer offset, flexible offset (back-filled)
        p.u8(4).u32(0);                    // property mask
        p.u8(4).u32(0x70);                 // fields: background mode, colour, width
        p.u32(0).u32(PAGE_WIDTH).u32(PAGE_HEIGHT).u32(0).u32(0);
        p.utf16Short(pageId);
        p.i64(time);
        p.u32(PAGE_FORMAT_VERSION).u32(PAGE_FORMAT_VERSION);
        int flex = p.size();
        p.u32(2).u32(0xfffcfcfcL).u32(PAGE_WIDTH);
        int layerOffset = p.size();
        p.u16(1).u16(0);                   // layer count, current layer index
        int layerStart = p.size();
        p.u32(98).u32(layerStart + 16);    // layer header size, absolute flexible offset
        p.u8(1).u8(0x02);                  // event forwardable
        p.u8(1).u8(0x18);                  // fields: UUID + modified time
        p.u32(0);                          // layer number
        p.utf16Short(layerId).i64(layerTime);
        p.u32(0);                          // top-level object count

        byte[] layerHash = sha256(identity(layerId, layerTime));
        byte[] pageHash = sha256(Arrays2.concat(layerHash, identity(pageId, time)));
        p.bytes(layerHash).bytes(pageHash).bytes(ascii("Page for SAMSUNG S-Pen SDK"));

        byte[] data = p.toBytes();
        LeBuffer.putU32(data, 0, layerOffset);
        LeBuffer.putU32(data, 4, flex);
        return data;
    }

    // ---------------------------------------------------------------- end tag

    private static byte[] buildEndTag(int flowHeight, long created, long modified, boolean outer) {
        long displayCreated = outer ? created / 1000 : created;
        long displayModified = outer ? modified / 1000 : created;
        LeBuffer t = new LeBuffer();
        t.u32(FORMAT_VERSION).utf16Short("").i64(modified).u32(0).utf16Short("");
        t.u32(PAGE_WIDTH).f32(flowHeight);
        t.utf16Short("").u32(0xffffffffL).u32(0xffffffffL).utf16Short("");
        t.u32(FORMAT_VERSION).i64(created).u32(0).u16(0).u16(0).utf16Short("");
        t.u32(0).u32(0);                   // reserved + encryption blobs
        t.i64(displayCreated).i64(displayModified).i64(0);
        t.utf16Short("").u32(2).u32(2).i64(-1).u32(0).u32(0);
        t.u32(0);                          // application custom data (empty)
        t.bytes(ascii("Document for S-Pen SDK"));
        byte[] payload = t.toBytes();
        return new LeBuffer().u16(payload.length).bytes(payload).toBytes();
    }

    // ---------------------------------------------------------------- helpers

    static String normalize(String s) {
        if (!s.isEmpty() && s.charAt(0) == (char) 0xFEFF) s = s.substring(1);
        return s.replace("\r\n", "\n").replace('\r', '\n');
    }

    private static byte[] identity(String id, long time) {
        return sha256((id + time).getBytes(StandardCharsets.UTF_8));
    }

    static byte[] sha256(byte[] data) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(data);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static byte[] ascii(String s) { return s.getBytes(StandardCharsets.US_ASCII); }

    private static void put(ZipOutputStream zip, String name, byte[] data) throws IOException {
        ZipEntry e = new ZipEntry(name);
        e.setTime(System.currentTimeMillis());
        zip.putNextEntry(e);
        zip.write(data);
        zip.closeEntry();
    }

    private static final class NonClosingStream extends OutputStream {
        private final OutputStream inner;
        NonClosingStream(OutputStream inner) { this.inner = inner; }
        @Override public void write(int b) throws IOException { inner.write(b); }
        @Override public void write(byte[] b, int off, int len) throws IOException { inner.write(b, off, len); }
        @Override public void flush() throws IOException { inner.flush(); }
        @Override public void close() throws IOException { inner.flush(); }
    }
}
