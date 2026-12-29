package com.camdeco.launcher;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;
import static org.robolectric.Shadows.shadowOf;

import android.graphics.Bitmap;
import android.os.Handler;
import android.os.Looper;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.RuntimeEnvironment;
import org.robolectric.annotation.GraphicsMode;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;

/** The order the albums' photos come in. */
@RunWith(RobolectricTestRunner.class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
public class AlbumTest {
    private static final String SPACE = "a".repeat(32);
    /** Two albums, "1" and "2", of 40 and 6, one of them gone: more than stay on the TV. Each photo has a day of its own. */
    private static final int FIRST = 40, ALL = 45;
    private final List<String> days = new ArrayList<>();
    private boolean read;
    private volatile boolean offline;

    @Test
    public void everyPhotoHasItsTurnBeforeAnyComesAgain() throws Exception {
        Album album = album();
        album.add("https://adobe.ly/1");
        waitFor(() -> read);
        read = false;
        album.add("https://adobe.ly/2");
        waitFor(() -> read);
        while (days.size() < 20) turn(album, false);

        // The next one is here by the time the launcher starts again; if not, it shows one it has rather than wait for it.
        waitFor(() -> {
            String ahead = RuntimeEnvironment.getApplication().getSharedPreferences("album", 0).getString("ahead", "");
            return !ahead.isEmpty() && !days.contains(LocalDate.of(2025, 1, 1).plusDays(Integer.parseInt(ahead, 16)).toString());
        });
        // The launcher starts again: what was shown isn't, from the first photo on.
        album.close();
        album = album();
        turn(album, true);
        while (days.size() < ALL) turn(album, false);
        assertEquals("each once", ALL, new HashSet<>(days).size());

        // Then all of them again.
        while (days.size() < 2 * ALL) turn(album, false);
        assertEquals("each once more", ALL, new HashSet<>(days.subList(ALL, 2 * ALL)).size());
        assertNotEquals("not twice in a row", days.get(ALL - 1), days.get(ALL));
        assertTrue("in another order", !days.subList(0, ALL).equals(days.subList(ALL, 2 * ALL)));

        // No internet: what's on the TV goes on.
        offline = true;
        for (int i = 0; i < 5; i++) turn(album, false);
        album.close();
    }

    private Album album() {
        return new Album(RuntimeEnvironment.getApplication(), new Handler(Looper.getMainLooper()), this::web, new Album.Listener() {
            @Override
            public void onPhoto(Bitmap photo, String name, String day) {
                days.add(day);
            }

            @Override
            public void onRead(int photos) {
                read = true;
            }
        });
    }

    private void turn(Album album, boolean quick) throws Exception {
        int before = days.size();
        album.next(quick);
        waitFor(() -> days.size() > before);
        assertEquals(before + 1, days.size());
    }

    private InputStream web(String url) throws IOException {
        if (offline) throw new IOException("offline");
        if (url.contains("/renditions/")) {
            if (url.contains(String.format("%032x", ALL))) throw new FileNotFoundException(url);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            Bitmap.createBitmap(30, 20, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.JPEG, 90, out);
            return new ByteArrayInputStream(out.toByteArray());
        }
        boolean first = url.equals("https://adobe.ly/1") || url.contains("1".repeat(32));
        String text;
        if (url.startsWith("https://adobe.ly/")) {
            text = "\"href\":\"spaces/" + SPACE + "/albums/" + (first ? "1" : "2").repeat(32) + "\"";
        } else if (url.contains("/assets?")) {
            List<String> photos = new ArrayList<>();
            for (int i = first ? 0 : FIRST; i < (first ? FIRST : ALL + 1); i++) {
                String id = String.format("%032x", i);
                photos.add("{\"asset\":{\"links\":{\"/rels/rendition_type/2048\":{\"href\":\"assets/" + id + "/revisions/" + id
                        + "/renditions/" + id + "\"}},\"payload\":{\"captureDate\":\"" + LocalDate.of(2025, 1, 1).plusDays(i)
                        + "T10:00\",\"develop\":{\"croppedWidth\":300,\"croppedHeight\":200}}}}");
            }
            text = "while (1) {}\n{\"resources\":[" + String.join(",", photos) + "],\"links\":{}}";
        } else {
            text = "while (1) {}\n{\"payload\":{\"name\":\"An album\"}}";
        }
        return new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8));
    }

    private interface Check {
        boolean done();
    }

    private static void waitFor(Check check) throws Exception {
        for (int i = 0; i < 1000 && !check.done(); i++) {
            Thread.sleep(5);
            shadowOf(Looper.getMainLooper()).idle();
        }
        assertTrue(check.done());
    }
}
