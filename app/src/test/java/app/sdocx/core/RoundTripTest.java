package app.sdocx.core;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import org.junit.Test;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;

/** TXT → SDOCX → TXT must give back the same text. */
public class RoundTripTest {

    private static SdocxReader.Note roundTrip(String title, String body) throws IOException {
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        SdocxWriter.write(title, body, bo);
        return SdocxReader.read(new ByteArrayInputStream(bo.toByteArray()));
    }

    @Test
    public void simpleText() throws IOException {
        SdocxReader.Note n = roundTrip("Shopping", "Milk\nBread\nApples");
        assertEquals("Milk\nBread\nApples", n.toPlainText(false).trim());
        assertTrue(n.toPlainText(true).startsWith("Shopping"));
    }

    @Test
    public void unicodeAndLineEndings() throws IOException {
        String body = "Grüße – ½ € ✓ «Ça va?»\r\nСтрока 2\r\n第三行 😀\n\nالسطر الخامس";
        SdocxReader.Note n = roundTrip("Unicode", body);
        assertEquals(body.replace("\r\n", "\n"), n.toPlainText(false).trim());
    }

    @Test
    public void emptyNote() throws IOException {
        SdocxReader.Note n = roundTrip("", "");
        assertEquals("", n.toPlainText(false).trim());
    }

    @Test
    public void longText() throws IOException {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < 20_000; i++) sb.append("Line ").append(i).append('\n');
        String body = sb.toString().trim();
        assertEquals(body, roundTrip("Long", body).toPlainText(false).trim());
    }

    @Test
    public void bomIsRemovedWhenReadingTxt() {
        byte[] withBom = "﻿Hello".getBytes(StandardCharsets.UTF_8);
        assertEquals("Hello", TextCodec.decode(withBom));
    }

    @Test
    public void garbageIsRejected() {
        try {
            SdocxReader.read(new ByteArrayInputStream("not a note".getBytes(StandardCharsets.UTF_8)));
            fail("expected an exception");
        } catch (Exception expected) {
            // fine
        }
    }
}
