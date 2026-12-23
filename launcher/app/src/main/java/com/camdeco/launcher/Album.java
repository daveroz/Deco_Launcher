package com.camdeco.launcher;

import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.os.Handler;
import android.os.SystemClock;
import android.util.JsonReader;
import android.util.JsonToken;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The photos of a shared Lightroom album, for the wallpaper: anyone's album whose link is open to anyone who has it.
 * This is the only thing in the launcher that uses the internet, and only while an album is the background.
 * <p>
 * It reads what Lightroom's own page of the album reads (there's no official way without signing in to Adobe): the
 * page for the album's id, then the list of its photos, a hundred at a time. Only the horizontal ones are kept; the
 * others would lose most of themselves on a TV. The list is read again once a day. An album can have thousands of
 * photos, so only the last {@link #KEEP} shown stay on the TV: each change brings one more and lets the oldest go, and
 * when there's no internet, or Adobe changes its page, those take turns.
 */
final class Album {
    /** Opens an address (tests bring their own). */
    interface Web {
        InputStream open(String url) throws IOException;
    }

    interface Listener {
        /** A photo to show, on the main thread. */
        void onPhoto(Bitmap photo);

        /** How reading a new link went: how many photos it has, or 0 if it can't be read. */
        void onRead(int photos);
    }

    static final int KEEP = 30;
    private static final long DAY_MS = 24 * 3600_000L, RETRY_MS = 3600_000L;
    private static final String SERVICE = "https://photos.adobe.io/v2/spaces/", KEY = "api_key=LightroomMobileWeb1";
    private static final int MAX_PAGE = 8 << 20, MAX_PHOTO = 12 << 20, MAX_PAGES = 200;
    private static final Pattern LINK = Pattern.compile("(?:https?://)?(adobe\\.ly/[A-Za-z0-9]+|lightroom\\.adobe\\.com/shares/[0-9a-f]{32})/?(?:[?#].*)?");
    /** The end of a short link, all that needs typing. */
    private static final Pattern CODE = Pattern.compile("[A-Za-z0-9]+");
    static final String SHORT = "adobe.ly/";
    private static final Pattern SPACE = Pattern.compile("\"href\":\"spaces/([0-9a-f]{32})/albums/([0-9a-f]{32})\"");
    private static final Pattern PHOTO = Pattern.compile("assets/([0-9a-f]{32})/revisions/[0-9a-f]{32}/renditions/[0-9a-f]{32}");
    private static final Pattern NEXT = Pattern.compile("albums/[0-9a-f]{32}/assets\\?[A-Za-z0-9%&=_.:;+-]+");

    private final SharedPreferences prefs;
    private final File folder, index;
    private final Web web;
    private final Handler main;
    private final Listener listener;
    private final ExecutorService work = Executors.newSingleThreadExecutor();
    private final Random random = new Random();
    // Only touched on the work thread.
    private Map<String, String> photos;
    private String space;
    private String shown;
    private long triedAt;
    /** Set as soon as another link is given, so work for the last one is dropped. */
    private volatile int turn;

    Album(Context context, Handler main, Web web, Listener listener) {
        prefs = context.getSharedPreferences("album", Context.MODE_PRIVATE);
        folder = new File(context.getNoBackupFilesDir(), "album");
        index = new File(folder, "index.txt");
        this.main = main;
        this.web = web;
        this.listener = listener;
    }

    /** The link as it should be, from its code or the whole of it; null if it isn't one to a shared Lightroom album. */
    static String clean(String typed) {
        if (CODE.matcher(typed.trim()).matches()) return "https://" + SHORT + typed.trim();
        Matcher m = LINK.matcher(typed.trim());
        return m.matches() ? "https://" + m.group(1) : null;
    }

    String link() {
        return prefs.getString("link", null);
    }

    /** Shows this album from now on. The answer comes to {@link Listener#onRead}, and its first photo before it. */
    void setLink(String link) {
        prefs.edit().putString("link", link).remove("read").apply();
        int mine = ++turn;
        run(() -> {
            clear();
            int count = 0;
            try {
                if (read(link, mine)) count = photos().size();
            } catch (IOException | RuntimeException e) {
                count = photos().size(); // some of it, maybe
            }
            int found = count;
            if (mine == turn) main.post(() -> listener.onRead(found));
        });
    }

    /** Another photo: one kept from before at once if {@code quick}, otherwise a new one if it can be had. */
    void next(boolean quick) {
        String link = link();
        if (link == null) return;
        int mine = turn;
        run(() -> {
            File file = quick ? kept() : null;
            if (file == null) file = fetch(mine);
            if (file == null) file = kept();
            show(file, mine);
            long age = System.currentTimeMillis() - prefs.getLong("read", 0);
            boolean tried = triedAt != 0 && !photos().isEmpty() && SystemClock.elapsedRealtime() - triedAt < RETRY_MS;
            if ((age > DAY_MS || age < 0) && !tried) {
                try {
                    read(link, mine);
                } catch (IOException | RuntimeException e) {
                    // No internet, or the page has changed: what's here goes on.
                }
            }
        });
    }

    /** Whether there are photos on the TV already, to show at once. */
    boolean ready() {
        return link() != null && files().length > 0;
    }

    void close() {
        turn++;
        work.shutdownNow();
    }

    private void run(Runnable task) {
        if (!work.isShutdown()) work.execute(task);
    }

    // ---- On the work thread ----

    private void clear() {
        File[] files = folder.listFiles();
        if (files != null) for (File f : files) f.delete();
        photos = new LinkedHashMap<>();
        space = shown = null;
    }

    private Map<String, String> photos() {
        if (photos != null) return photos;
        photos = new LinkedHashMap<>();
        if (!index.exists()) return photos;
        try {
            List<String> lines = Files.readAllLines(index.toPath());
            for (String line : lines) {
                if (space == null) space = line;
                else add(photos, line);
            }
        } catch (IOException | RuntimeException e) {
            space = null;
        }
        return photos;
    }

    private static void add(Map<String, String> to, String address) {
        Matcher m = PHOTO.matcher(address);
        if (m.matches()) to.put(m.group(1), address);
    }

    /** Reads the album's list of photos. A new album shows one as soon as the first of them are known. */
    private boolean read(String link, int mine) throws IOException {
        triedAt = SystemClock.elapsedRealtime();
        photos();
        String page = new String(bytes(link, MAX_PAGE), StandardCharsets.UTF_8);
        Matcher m = SPACE.matcher(page);
        if (!m.find()) return false;
        String from = m.group(1);
        Map<String, String> all = new LinkedHashMap<>();
        String next = "albums/" + m.group(2) + "/assets?embed=asset&subtype=image&limit=100";
        for (int i = 0; next != null && i < MAX_PAGES; i++) {
            if (mine != turn) return false;
            if (!NEXT.matcher(next).matches()) return false;
            next = list(SERVICE + from + "/" + next + "&" + KEY, all);
            if (photos.isEmpty() && !all.isEmpty()) {
                space = from;
                photos = new LinkedHashMap<>(all);
                show(fetch(mine), mine);
            }
        }
        if (all.isEmpty() || mine != turn) return false;
        space = from;
        photos = all;
        save();
        for (File f : files()) if (!all.containsKey(id(f))) f.delete(); // no longer in the album
        prefs.edit().putLong("read", System.currentTimeMillis()).apply();
        return true;
    }

    private void save() throws IOException {
        folder.mkdirs();
        List<String> lines = new ArrayList<>();
        lines.add(space);
        lines.addAll(photos.values());
        File part = new File(folder, "index.part");
        Files.write(part.toPath(), lines);
        if (!part.renameTo(index)) throw new IOException("index");
    }

    /** One page of the list into {@code into}; the address of the next, or null. */
    private String list(String url, Map<String, String> into) throws IOException {
        String next = null;
        try (BufferedReader text = new BufferedReader(new InputStreamReader(web.open(url), StandardCharsets.UTF_8))) {
            // It starts with "while (1) {}", so that no page can run it as a script.
            text.mark(64);
            char[] start = new char[12];
            int n = text.read(start);
            if (n < start.length || !new String(start).equals("while (1) {}")) text.reset();
            JsonReader json = new JsonReader(text);
            json.beginObject();
            while (json.hasNext()) {
                String name = json.nextName();
                if (name.equals("resources")) {
                    json.beginArray();
                    while (json.hasNext()) photo(json, into);
                    json.endArray();
                } else if (name.equals("links")) {
                    next = href(json, "next");
                } else {
                    json.skipValue();
                }
            }
        }
        return next;
    }

    private static void photo(JsonReader json, Map<String, String> into) throws IOException {
        json.beginObject();
        while (json.hasNext()) {
            if (!json.nextName().equals("asset") || json.peek() != JsonToken.BEGIN_OBJECT) {
                json.skipValue();
                continue;
            }
            String address = null;
            double shape = 0;
            json.beginObject();
            while (json.hasNext()) {
                String name = json.nextName();
                if (name.equals("links")) address = href(json, "/rels/rendition_type/2048");
                else if (name.equals("payload")) shape = shape(json);
                else json.skipValue();
            }
            json.endObject();
            if (address != null && shape > 1.2) add(into, address);
        }
        json.endObject();
    }

    /** {@code {"next": {"href": "…"}}}: the address of the one called this, or null. */
    private static String href(JsonReader json, String wanted) throws IOException {
        String found = null;
        json.beginObject();
        while (json.hasNext()) {
            if (!json.nextName().equals(wanted)) {
                json.skipValue();
                continue;
            }
            json.beginObject();
            while (json.hasNext()) {
                if (json.nextName().equals("href")) found = json.nextString();
                else json.skipValue();
            }
            json.endObject();
        }
        json.endObject();
        return found;
    }

    /** How wide a photo is for its height, as cropped in Lightroom; 0 if it doesn't say. */
    private static double shape(JsonReader json) throws IOException {
        double width = 0, height = 0;
        json.beginObject();
        while (json.hasNext()) {
            if (!json.nextName().equals("develop") || json.peek() != JsonToken.BEGIN_OBJECT) {
                json.skipValue();
                continue;
            }
            json.beginObject();
            while (json.hasNext()) {
                String name = json.nextName();
                if (name.equals("croppedWidth") && json.peek() == JsonToken.NUMBER) width = json.nextDouble();
                else if (name.equals("croppedHeight") && json.peek() == JsonToken.NUMBER) height = json.nextDouble();
                else json.skipValue();
            }
            json.endObject();
        }
        json.endObject();
        return height > 0 ? width / height : 0;
    }

    /** Brings a photo that isn't on the TV yet; null if none can be had. */
    private File fetch(int mine) {
        if (photos().isEmpty() || space == null) return null;
        Set<String> here = new HashSet<>();
        for (File f : files()) here.add(id(f));
        List<String> others = new ArrayList<>();
        for (Map.Entry<String, String> e : photos.entrySet()) if (!here.contains(e.getKey())) others.add(e.getValue());
        if (others.isEmpty()) return null;
        String address = others.get(random.nextInt(others.size()));
        Matcher m = PHOTO.matcher(address);
        if (!m.matches()) return null;
        try {
            byte[] picture = bytes(SERVICE + space + "/" + address + "?" + KEY, MAX_PHOTO);
            if (mine != turn) return null;
            folder.mkdirs();
            File part = new File(folder, "photo.part"), file = new File(folder, m.group(1) + ".jpg");
            try (FileOutputStream out = new FileOutputStream(part)) {
                out.write(picture);
            }
            if (!part.renameTo(file)) return null;
            File[] all = files();
            Arrays.sort(all, (a, b) -> Long.compare(a.lastModified(), b.lastModified()));
            for (int i = 0; i < all.length - KEEP; i++) if (!all[i].equals(file)) all[i].delete();
            return file;
        } catch (IOException e) {
            return null;
        }
    }

    /** A photo already on the TV, not the one on show if there's another; or null. */
    private File kept() {
        List<File> all = new ArrayList<>(Arrays.asList(files()));
        if (all.size() > 1) all.removeIf(f -> id(f).equals(shown));
        return all.isEmpty() ? null : all.get(random.nextInt(all.size()));
    }

    private void show(File file, int mine) {
        if (file == null || mine != turn) return;
        Bitmap photo = BitmapFactory.decodeFile(file.getPath());
        if (photo == null) {
            file.delete(); // not a picture after all
            return;
        }
        shown = id(file);
        photo.prepareToDraw(); // on its way to the graphics chip before the fade starts
        main.post(() -> {
            if (mine == turn) listener.onPhoto(photo);
        });
    }

    private File[] files() {
        File[] files = folder.listFiles((dir, name) -> name.endsWith(".jpg"));
        return files == null ? new File[0] : files;
    }

    private static String id(File file) {
        return file.getName().replace(".jpg", "");
    }

    private byte[] bytes(String url, int most) throws IOException {
        try (InputStream in = web.open(url)) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] part = new byte[16384];
            for (int n; (n = in.read(part)) > 0; ) {
                out.write(part, 0, n);
                if (out.size() > most) throw new IOException("too large");
            }
            return out.toByteArray();
        }
    }

    /** The real internet. */
    static InputStream open(String url) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(15000);
        c.setReadTimeout(20000);
        c.setRequestProperty("User-Agent", "Mozilla/5.0 (Android TV)");
        if (c.getResponseCode() != 200) {
            c.disconnect();
            throw new IOException("HTTP " + c.getResponseCode());
        }
        return c.getInputStream();
    }
}
