package app.sdocx;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;
import org.w3c.dom.Document;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

import java.io.File;
import java.util.Map;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import javax.xml.parsers.DocumentBuilderFactory;

/** All 11 languages must contain every text, with the same placeholders. */
public class StringResourcesTest {

    private static final Pattern PLACEHOLDER = Pattern.compile("%(\\d+\\$)?[sd]");

    private static Map<String, String> load(String folder) throws Exception {
        File f = new File("src/main/res/" + folder + "/strings.xml");
        assertTrue("missing " + f, f.isFile());
        Document doc = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(f);
        NodeList list = doc.getElementsByTagName("string");
        Map<String, String> out = new TreeMap<>();
        for (int i = 0; i < list.getLength(); i++) {
            Element e = (Element) list.item(i);
            if ("false".equals(e.getAttribute("translatable"))) continue;
            out.put(e.getAttribute("name"), e.getTextContent());
        }
        return out;
    }

    private static TreeSet<String> placeholders(String s) {
        TreeSet<String> set = new TreeSet<>();
        Matcher m = PLACEHOLDER.matcher(s);
        while (m.find()) set.add(m.group());
        return set;
    }

    @Test
    public void elevenLanguagesComplete() throws Exception {
        assertEquals(11, Lang.CODES.length);
        Map<String, String> base = load("values");
        assertTrue(base.size() > 80);
        for (String code : Lang.CODES) {
            if (code.equals("de")) continue;
            Map<String, String> tr = load("values-" + code);
            assertEquals("keys of " + code, base.keySet(), tr.keySet());
            for (Map.Entry<String, String> e : base.entrySet()) {
                String t = tr.get(e.getKey());
                assertTrue(code + "/" + e.getKey() + " empty", t != null && !t.trim().isEmpty());
                assertEquals(code + "/" + e.getKey() + " placeholders", placeholders(e.getValue()), placeholders(t));
            }
        }
    }

    @Test
    public void appNameIsNotTranslated() throws Exception {
        for (String code : Lang.CODES) {
            String folder = code.equals("de") ? "values" : "values-" + code;
            assertTrue(code, !load(folder).containsKey("app_name"));
        }
    }
}
