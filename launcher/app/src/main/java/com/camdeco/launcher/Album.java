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
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardOpenOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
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
 * The photos of shared Lightroom albums, for the wallpaper: any album whose link is open to anyone who has it. This is
 * the only thing in the launcher that uses the internet, and only while an album is the background.
 * <p>
 * It reads what Lightroom's own page of an album reads (there's no official way without signing in to Adobe): the
 * page for the album's id, its name, then the list of its photos, a hundred at a time. Only the horizontal ones are
 * kept; the others would lose most of themselves on a TV. Each list is read again once a day. An album can have
 * thousands of photos, so only the last {@link #KEEP} stay on the TV: each change brings one more, and lets the oldest
 * go. Every photo of all the albums has its turn, in no order, before any comes again. When there's no internet, or
 * Adobe changes its page, those on the TV take turns.
 */
final class Album {
    /** Opens an address (tests bring their own). */
    interface Web {
        InputStream open(String url) throws IOException;
    }

    interface Listener {
        /** A photo to show, on the main thread; its album's name and the day it was taken (2025-09-30), if known. */
        void onPhoto(Bitmap photo, String album, String day);

        /** How reading a new album went: how many photos it has, or 0 if it can't be read (it isn't kept). */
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

    private static final Pattern DAY = Pattern.compile("[0-9]{4}-[0-9]{2}-[0-9]{2}");

    private final SharedPreferences prefs;
    private final File folder;
    private final Web web;
    private final Handler main;
    private final Listener listener;
    private final ExecutorService work = Executors.newSingleThreadExecutor();
    private final Random random = new Random();
    // Only touched on the work thread.
    private final Map<String, Source> sources = new HashMap<>();
    private String shown;
    private Set<String> seen;
    /** How many photos couldn't be had though the internet is there. */
    private int skips;
    private volatile boolean closed;

    /** One album: where its photos are, by their ids. */
    private static final class Source {
        final String link;
        String space;
        Map<String, Photo> photos = new LinkedHashMap<>();
        long triedAt;

        Source(String link) {
            this.link = link;
        }
    }

    private static final class Photo {
        final String address, day;

        Photo(String address, String day) {
            this.address = address;
            this.day = day;
        }
    }

    Album(Context context, Handler main, Web web, Listener listener) {
        prefs = context.getSharedPreferences("album", Context.MODE_PRIVATE);
        folder = new File(context.getNoBackupFilesDir(), "album");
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

    /** The albums, in the order they were added. */
    List<String> links() {
        String all = prefs.getString("links", prefs.getString("link", "")); // until 5.6 there was only one
        return all.isEmpty() ? new ArrayList<>() : new ArrayList<>(Arrays.asList(all.split("\n")));
    }

    private void setLinks(List<String> links) {
        prefs.edit().putString("links", String.join("\n", links)).remove("link").remove("read").apply();
    }

    /** What an album is called; its short link until that's known. */
    String name(String link) {
        return prefs.getString("name " + link, link.replace("https://", ""));
    }

    /** Shows this album's photos too. The answer comes to {@link Listener#onRead}, and its first photo before it. */
    void add(String link) {
        List<String> links = links();
        boolean known = links.contains(link);
        if (!known) {
            links.add(link);
            setLinks(links);
        }
        run(() -> {
            Source source = source(link);
            try {
                read(source, true);
            } catch (IOException | RuntimeException e) {
                // some of it, maybe
            }
            bringAhead();
            int found = source.photos.size();
            main.post(() -> {
                if (closed || !links().contains(link)) return;
                if (found == 0 && !known) remove(link);
                listener.onRead(found);
            });
        });
    }

    void remove(String link) {
        List<String> links = links();
        links.remove(link);
        setLinks(links);
        prefs.edit().remove("name " + link).remove("read " + link).apply();
        run(() -> {
            Source gone = source(link);
            sources.remove(link);
            index(link).delete();
            boolean last = links().isEmpty();
            if (last) {
                seen().clear();
                save(false);
            }
            for (File f : files()) if (last || gone.photos.containsKey(id(f)) && of(id(f)) == null) f.delete();
        });
    }

    /** Another photo, one that hasn't had its turn if it can be had; {@code quick}: without waiting for the internet. */
    void next(boolean quick) {
        if (links().isEmpty()) return;
        run(() -> {
            File file = ahead();
            if (file == null && quick) file = kept();
            if (file == null) file = pick();
            if (file == null) file = kept();
            show(file);
            bringAhead();
            for (Source source : all()) {
                long age = System.currentTimeMillis() - prefs.getLong("read " + source.link, 0);
                boolean tried = source.triedAt != 0 && !source.photos.isEmpty()
                        && SystemClock.elapsedRealtime() - source.triedAt < RETRY_MS;
                if (age >= 0 && age <= DAY_MS && !source.photos.isEmpty() || tried) continue;
                try {
                    read(source, source.photos.isEmpty());
                } catch (IOException | RuntimeException e) {
                    // No internet, or the page has changed: what's here goes on.
                }
            }
            bringAhead();
        });
    }

    /** Whether there are photos on the TV already, to show at once. */
    boolean ready() {
        return !links().isEmpty() && files().length > 0;
    }

    void close() {
        closed = true;
        work.shutdownNow();
    }

    private void run(Runnable task) {
        if (!work.isShutdown()) work.execute(task);
    }

    // ---- On the work thread ----

    private boolean dropped(Source source) {
        return closed || !links().contains(source.link);
    }

    private List<Source> all() {
        List<Source> all = new ArrayList<>();
        for (String link : links()) all.add(source(link));
        return all;
    }

    /** The album a photo is in, or null. */
    private Source of(String id) {
        for (Source source : all()) if (source.photos.containsKey(id)) return source;
        return null;
    }

    private File index(String link) {
        return new File(folder, link.replaceAll("[^A-Za-z0-9]", "_") + ".txt");
    }

    /** An album with its list as it was last read: its space, then a line for each photo, its address and day. */
    private Source source(String link) {
        Source source = sources.get(link);
        if (source != null) return source;
        source = new Source(link);
        sources.put(link, source);
        File index = index(link);
        if (!index.exists()) return source;
        try {
            for (String line : Files.readAllLines(index.toPath())) {
                if (source.space == null) source.space = line;
                else {
                    String[] parts = line.split(" ");
                    add(source.photos, parts[0], parts.length > 1 ? parts[1] : null);
                }
            }
        } catch (IOException | RuntimeException e) {
            source.photos.clear();
        }
        return source;
    }

    private static void add(Map<String, Photo> to, String address, String day) {
        Matcher m = PHOTO.matcher(address);
        if (m.matches()) to.put(m.group(1), new Photo(address, day));
    }

    /** Reads an album's list of photos. {@code show}: shows one as soon as the first of them are known. */
    private void read(Source source, boolean show) throws IOException {
        source.triedAt = SystemClock.elapsedRealtime();
        String page = new String(bytes(source.link, MAX_PAGE), StandardCharsets.UTF_8);
        Matcher m = SPACE.matcher(page);
        if (!m.find()) return;
        String space = m.group(1), album = "albums/" + m.group(2);
        try {
            String name = readName(SERVICE + space + "/" + album + "?" + KEY);
            if (name != null && !dropped(source)) prefs.edit().putString("name " + source.link, name).apply();
        } catch (IOException | RuntimeException e) {
            // it does without
        }
        Map<String, Photo> all = new LinkedHashMap<>();
        String next = album + "/assets?embed=asset&subtype=image&limit=100";
        for (int i = 0; next != null && i < MAX_PAGES; i++) {
            if (dropped(source) || !NEXT.matcher(next).matches()) return;
            next = list(SERVICE + space + "/" + next + "&" + KEY, all);
            if (all.isEmpty()) continue;
            if (source.photos.isEmpty()) {
                source.space = space;
                source.photos = new LinkedHashMap<>(all);
            }
            if (show) show(first(source));
            show = false;
        }
        if (all.isEmpty() || dropped(source)) return;
        source.space = space;
        source.photos = all;
        save(source);
        prefs.edit().putLong("read " + source.link, System.currentTimeMillis()).apply();
        for (Source other : all()) if (other.photos.isEmpty()) return; // not read yet: what's in it isn't known
        for (File f : files()) if (of(id(f)) == null) f.delete(); // no longer in any album
    }

    private void save(Source source) throws IOException {
        folder.mkdirs();
        List<String> lines = new ArrayList<>();
        lines.add(source.space);
        for (Photo photo : source.photos.values()) lines.add(photo.day == null ? photo.address : photo.address + " " + photo.day);
        File part = new File(folder, "index.part");
        Files.write(part.toPath(), lines);
        if (!part.renameTo(index(source.link))) throw new IOException("index");
        new File(folder, "index.txt").delete(); // the one from before 5.7
    }

    /** What's at this address, past the "while (1) {}" it starts with, so that no page can run it as a script. */
    private JsonReader json(String url) throws IOException {
        BufferedReader text = new BufferedReader(new InputStreamReader(web.open(url), StandardCharsets.UTF_8));
        text.mark(64);
        char[] start = new char[12];
        int n = text.read(start);
        if (n < start.length || !new String(start).equals("while (1) {}")) text.reset();
        return new JsonReader(text);
    }

    /** The album's name, in its payload. */
    private String readName(String url) throws IOException {
        String name = null;
        try (JsonReader json = json(url)) {
            json.beginObject();
            while (json.hasNext()) {
                if (!json.nextName().equals("payload") || json.peek() != JsonToken.BEGIN_OBJECT) {
                    json.skipValue();
                    continue;
                }
                json.beginObject();
                while (json.hasNext()) {
                    if (json.nextName().equals("name") && json.peek() == JsonToken.STRING) name = json.nextString().trim();
                    else json.skipValue();
                }
                json.endObject();
            }
        }
        return name == null || name.isEmpty() ? null : name;
    }

    /** One page of the list into {@code into}; the address of the next, or null. */
    private String list(String url, Map<String, Photo> into) throws IOException {
        String next = null;
        try (JsonReader json = json(url)) {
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

    private static void photo(JsonReader json, Map<String, Photo> into) throws IOException {
        json.beginObject();
        while (json.hasNext()) {
            if (!json.nextName().equals("asset") || json.peek() != JsonToken.BEGIN_OBJECT) {
                json.skipValue();
                continue;
            }
            String address = null;
            String[] day = new String[1];
            double shape = 0;
            json.beginObject();
            while (json.hasNext()) {
                String name = json.nextName();
                if (name.equals("links")) address = href(json, "/rels/rendition_type/2048");
                else if (name.equals("payload")) shape = shape(json, day);
                else json.skipValue();
            }
            json.endObject();
            if (address != null && shape > 1.2) add(into, address, day[0]);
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

    /** How wide a photo is for its height, as cropped in Lightroom, 0 if it doesn't say; and the day it was taken. */
    private static double shape(JsonReader json, String[] day) throws IOException {
        double width = 0, height = 0;
        json.beginObject();
        while (json.hasNext()) {
            String part = json.nextName();
            if (part.equals("captureDate") && json.peek() == JsonToken.STRING) {
                Matcher m = DAY.matcher(json.nextString());
                if (m.lookingAt()) day[0] = m.group();
                continue;
            }
            if (!part.equals("develop") || json.peek() != JsonToken.BEGIN_OBJECT) {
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

    /**
     * A photo that hasn't had its turn, at random from all of these albums'; null if it can't be had. Once every photo
     * has had one, they all may again. Those still on the TV are the latest shown: they come last.
     */
    private File pick() {
        for (int i = 0; i < 3; i++) {
            int skipped = skips;
            File file = pickOne();
            if (file != null || skipped == skips) return file;
        }
        return null;
    }

    private File pickOne() {
        List<Source> all = all();
        Map<String, Source> left = left(all);
        if (left.isEmpty()) {
            seen.clear();
            save(false);
            left = left(all);
            if (left.size() > 1) left.remove(shown); // not twice in a row
        }
        return bring(left);
    }

    /** One of a new album's, to show at once. */
    private File first(Source source) {
        Map<String, Source> left = left(Collections.singletonList(source));
        if (left.isEmpty()) for (String id : source.photos.keySet()) left.put(id, source);
        return bring(left);
    }

    /** The photos of these albums that haven't had their turn. One that's in two albums has one. */
    private Map<String, Source> left(List<Source> from) {
        seen();
        Map<String, Source> left = new LinkedHashMap<>();
        for (Source source : from) {
            if (source.space == null) continue;
            for (String id : source.photos.keySet()) if (!seen.contains(id)) left.putIfAbsent(id, source);
        }
        return left;
    }

    private File bring(Map<String, Source> left) {
        List<String> ids = new ArrayList<>(left.keySet());
        for (File f : files()) ids.remove(id(f));
        if (ids.isEmpty()) ids.addAll(left.keySet());
        if (ids.isEmpty()) return null;
        String id = ids.get(random.nextInt(ids.size()));
        File here = new File(folder, id + ".jpg");
        if (here.exists()) {
            here.setLastModified(System.currentTimeMillis()); // as if it had just come
            return here;
        }
        return fetch(left.get(id), left.get(id).photos.get(id).address);
    }

    /** The photo that's here for the next turn, or null. */
    private File ahead() {
        String id = prefs.getString("ahead", "");
        File file = new File(folder, id + ".jpg");
        return !seen().contains(id) && file.exists() && of(id) != null ? file : null;
    }

    /** Has the next photo here before it's needed, so there's a new one at once even when the launcher starts. */
    private void bringAhead() {
        if (closed || ahead() != null) return;
        File file = pick();
        if (file != null) prefs.edit().putString("ahead", id(file)).apply();
    }

    /** The photos that have had their turn, kept over restarts, a line each. */
    private Set<String> seen() {
        if (seen != null) return seen;
        seen = new HashSet<>();
        try {
            if (seenFile().exists()) {
                seen.addAll(Files.readAllLines(seenFile().toPath()));
            } else { // until 5.9 it wasn't kept: those on the TV have been shown
                for (File f : files()) seen.add(id(f));
                save(false);
            }
        } catch (IOException | RuntimeException e) {
            // they begin again
        }
        return seen;
    }

    private File seenFile() {
        return new File(folder, "seen.list");
    }

    /** Writes them all down, or only the one on show after the others. */
    private void save(boolean onlyShown) {
        try {
            folder.mkdirs();
            if (onlyShown) Files.write(seenFile().toPath(), Collections.singletonList(shown), StandardOpenOption.CREATE, StandardOpenOption.APPEND);
            else Files.write(seenFile().toPath(), seen);
        } catch (IOException e) {
            // no room: it may come again after a restart
        }
    }

    private File fetch(Source source, String address) {
        Matcher m = PHOTO.matcher(address);
        if (!m.matches()) return null;
        try {
            byte[] picture = bytes(SERVICE + source.space + "/" + address + "?" + KEY, MAX_PHOTO);
            if (dropped(source)) return null;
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
        } catch (FileNotFoundException e) { // it's gone, or it's too large: its turn passes
            skips++;
            seen().add(m.group(1));
            save(false);
            return null;
        } catch (IOException e) {
            return null;
        }
    }

    /** A photo already on the TV, one that hasn't had its turn if there is, and not the one on show; or null. */
    private File kept() {
        List<File> all = new ArrayList<>(Arrays.asList(files())), fresh = new ArrayList<>(all);
        fresh.removeIf(f -> seen().contains(id(f)));
        if (!fresh.isEmpty()) all = fresh;
        if (all.size() > 1) all.removeIf(f -> id(f).equals(shown));
        return all.isEmpty() ? null : all.get(random.nextInt(all.size()));
    }

    private void show(File file) {
        if (file == null || closed) return;
        shown = id(file);
        if (seen().add(shown)) save(true);
        Bitmap photo = BitmapFactory.decodeFile(file.getPath());
        if (photo == null) {
            file.delete(); // not a picture after all
            return;
        }
        photo.prepareToDraw(); // on its way to the graphics chip before the fade starts
        Source source = of(shown);
        String album = source == null ? null : prefs.getString("name " + source.link, null);
        String day = source == null ? null : source.photos.get(shown).day;
        main.post(() -> {
            if (!closed) listener.onPhoto(photo, album, day);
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
                if (out.size() > most) throw new FileNotFoundException("too large");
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
        int answer = c.getResponseCode();
        if (answer != 200) {
            c.disconnect();
            if (answer == 404 || answer == 410) throw new FileNotFoundException(url);
            throw new IOException("HTTP " + answer);
        }
        return c.getInputStream();
    }
}
