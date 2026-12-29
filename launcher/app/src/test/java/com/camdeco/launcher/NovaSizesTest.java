package com.camdeco.launcher;

import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** The layouts keep to Nova's sizes: four of type, and between things 4, 12, 16 or 24 dp. */
public class NovaSizesTest {
    /** In a layout, {@code textSize="14sp"}; in a style, {@code textSize">14sp}. */
    private static final Pattern SIZE = Pattern.compile("(textSize|padding\\w*|layout_margin\\w*)(?:=\"|\">)([\\d.]+)(?:sp|dp)");
    private static final List<Double> TYPE = List.of(24.0, 20.0, 14.0, 12.0), GAPS = List.of(0.0, 4.0, 12.0, 16.0, 24.0);

    @Test
    public void everySizeIsOneOfNovas() throws Exception {
        List<File> files = new ArrayList<>(List.of(new File("src/main/res/layout").listFiles()));
        files.add(new File("src/main/res/values/themes.xml"));
        List<String> others = new ArrayList<>();
        int seen = 0;
        for (File file : files) {
            String tag = "";
            for (String line : new String(Files.readAllBytes(file.toPath()), StandardCharsets.UTF_8).split("\n")) {
                if (line.trim().startsWith("<") && !line.contains("<item")) tag = line.trim();
                Matcher m = SIZE.matcher(line);
                while (m.find()) {
                    seen++;
                    String what = m.group(1);
                    double size = Double.parseDouble(m.group(2));
                    boolean icon = size == 8 && what.equals("padding") && (tag.contains("ImageButton") || tag.contains("TabIcon")); // 16 dp in a key of 32
                    boolean place = !what.equals("textSize") && size > 24; // where something stands on the screen
                    if (!icon && !place && !(what.equals("textSize") ? TYPE : GAPS).contains(size)) others.add(file.getName() + ": " + line.trim());
                }
            }
        }
        assertTrue("found them: " + seen, seen > 60);
        assertTrue(others.toString(), others.isEmpty());
    }
}
