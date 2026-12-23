package com.camdeco.launcher;

import android.app.PendingIntent;
import android.content.ComponentName;
import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.media.MediaMetadata;
import android.media.session.MediaController;
import android.media.session.MediaSessionManager;
import android.media.session.PlaybackState;
import android.os.Handler;
import android.os.SystemClock;
import android.provider.Settings;

import java.util.List;

/**
 * Follows whatever media is playing (Spotify, YouTube Music, a podcast app...) through Android's
 * media sessions. Seeing other apps' sessions needs notification access, see MediaListenerService.
 */
final class NowPlaying implements MediaSessionManager.OnActiveSessionsChangedListener {

    interface Listener {
        void onNowPlayingChanged();
    }

    /** A snapshot of the playing track, for the Now playing row and the hero. */
    static final class Track {
        final String packageName;
        final String app;
        final String title;
        final String artist;
        final String album;
        final Bitmap art;
        final boolean playing;
        final long position;
        final long duration;
        final long updatedAt;
        final float speed;
        /** What the player lets others do ({@link PlaybackState#getActions}), or 0 if it doesn't say. */
        final long actions;

        Track(String packageName, String app, String title, String artist, String album, Bitmap art,
              boolean playing, long position, long duration, long updatedAt, float speed, long actions) {
            this.packageName = packageName;
            this.app = app;
            this.title = title;
            this.artist = artist;
            this.album = album;
            this.art = art;
            this.playing = playing;
            this.position = position;
            this.duration = duration;
            this.updatedAt = updatedAt;
            this.speed = speed;
            this.actions = actions;
        }

        /**
         * Which song this is, whatever its picture: app, title, artist and album. Players often send
         * the same song's cover again as a new picture, or for a moment without one, so the picture
         * can't tell one song from the next.
         */
        String song() {
            return packageName + '\n' + title + '\n' + artist + '\n' + album;
        }

        /** Whether the player takes this action; one that doesn't say what it takes is asked anyway. */
        boolean takes(long action) {
            return actions == 0 || (actions & action) != 0;
        }

        /** Where playback is now, moving on from the last reported position while playing. */
        long positionAt(long elapsedRealtime) {
            long now = playing && updatedAt > 0
                    ? position + (long) ((elapsedRealtime - updatedAt) * speed) : position;
            return duration > 0 ? Math.max(0, Math.min(now, duration)) : Math.max(0, now);
        }
    }

    private final Context context;
    private final MediaSessionManager sessions;
    private final ComponentName component;
    private final Handler handler;
    private final Listener listener;
    private MediaController current;
    private boolean listening;
    /**
     * What the player being followed says it's playing, and its state, kept from its own news. Asking it each time
     * would copy the cover over from the player at every question, enough to hold up the light show, and give a new
     * picture each time, which looks like the cover changing.
     */
    private MediaMetadata details;
    private PlaybackState state;
    /** Whether the current player's news is coming in, so what's kept is up to date. */
    private boolean following;

    /**
     * How long a song's cover must stay changed before it's taken up. Players send the song's details again when
     * you skip to another part of it, often without the cover for a moment or with a stand-in (the app's logo)
     * until it's loaded again: the cover on show stays rather than blinking away and back.
     */
    static final long COVER_SETTLE_MS = 1500;
    /** The song last shown and the cover kept for it, and a different picture waiting to settle, since when. */
    private Track steady;
    private Bitmap steadyArt;
    private boolean pictureChanging;
    /** The last picture found to be another copy of the steady cover. */
    private Bitmap copy;
    private long pictureChangingSince;
    private Bitmap changing;
    private final Runnable pictureSettled = this::pictureSettled;

    private final MediaController.Callback callback = new MediaController.Callback() {
        @Override
        public void onPlaybackStateChanged(PlaybackState now) {
            boolean playingOn = isPlaying(state) && isPlaying(now);
            state = now;
            if (playingOn && listening) listener.onNowPlayingChanged(); // only where it is in the song
            else refresh();
        }

        @Override
        public void onMetadataChanged(MediaMetadata metadata) {
            details = metadata;
            listener.onNowPlayingChanged();
        }

        @Override
        public void onSessionDestroyed() {
            refresh();
        }
    };

    NowPlaying(Context context, Handler handler, Listener listener) {
        this.context = context;
        this.sessions = context.getSystemService(MediaSessionManager.class);
        this.component = new ComponentName(context, MediaListenerService.class);
        this.handler = handler;
        this.listener = listener;
    }

    /** Whether notification access is on, which is what lets the launcher see other apps' media. */
    boolean hasAccess() {
        String enabled = Settings.Secure.getString(context.getContentResolver(), "enabled_notification_listeners");
        return enabled != null
                && (enabled.contains(component.flattenToString()) || enabled.contains(component.flattenToShortString()));
    }

    /** Starts following media sessions. Does nothing without notification access. */
    void start() {
        if (listening || sessions == null) return;
        try {
            sessions.addOnActiveSessionsChangedListener(this, component, handler);
            listening = true;
            onActiveSessionsChanged(sessions.getActiveSessions(component));
        } catch (SecurityException e) {
            listening = false; // notification access is off
            setCurrent(null);
        }
    }

    /** Stops listening while the launcher is in the background; the last track is kept. */
    void stop() {
        if (!listening) return;
        sessions.removeOnActiveSessionsChangedListener(this);
        if (current != null) current.unregisterCallback(callback);
        following = false;
        listening = false;
    }

    @Override
    public void onActiveSessionsChanged(List<MediaController> controllers) {
        MediaController best = null;
        MediaController sameAsCurrent = null;
        if (controllers != null) {
            for (MediaController c : controllers) {
                boolean same = current != null && c.getSessionToken().equals(current.getSessionToken());
                if (same) sameAsCurrent = c;
                PlaybackState s = c.getPlaybackState();
                if (!shows(s) || !titled(same && following ? details : c.getMetadata())) continue;
                if (isPlaying(s)) {
                    best = c;
                    break;
                }
                if (best == null) best = c;
            }
        }
        // Nothing playing this instant (the player buffering or between states for a moment, or
        // paused): stay with the player being followed while it's still worth showing, rather than
        // jumping to some other app's paused session that happens to come first. Only a player
        // that's actually playing takes over.
        if ((best == null || !isPlaying(best.getPlaybackState())) && sameAsCurrent != null
                && shows(sameAsCurrent.getPlaybackState())
                && titled(following ? details : sameAsCurrent.getMetadata())) {
            best = sameAsCurrent;
        }
        // Nothing worth showing right now, but the last player is still around (stopped for a
        // moment between songs, say): keep following it so it's heard the moment it plays again.
        // track() is null meanwhile.
        setCurrent(best != null ? best : sameAsCurrent);
    }

    private void refresh() {
        if (!listening) {
            listener.onNowPlayingChanged();
            return;
        }
        try {
            onActiveSessionsChanged(sessions.getActiveSessions(component));
        } catch (SecurityException e) {
            setCurrent(null);
        }
    }

    private void setCurrent(MediaController controller) {
        if (following && controller != null && controller.getSessionToken().equals(current.getSessionToken())) {
            state = current.getPlaybackState(); // the same player: its details come by themselves
            listener.onNowPlayingChanged();
            return;
        }
        if (current != null) current.unregisterCallback(callback);
        current = controller;
        following = current != null;
        if (current != null) current.registerCallback(callback, handler);
        details = current == null ? null : current.getMetadata();
        state = current == null ? null : current.getPlaybackState();
        listener.onNowPlayingChanged();
    }

    /** The track to show, or null when nothing is playing or paused. */
    Track track() {
        MediaController c = current;
        if (c == null || !shows(state) || !titled(details)) return null;
        Track now = snapshot(context, c.getPackageName(), details, state);
        return now == null ? null : steadied(now, now());
    }

    /**
     * The track with a steady cover. While it's the same song, a moment without its cover or with another picture
     * (skipping to another part of the song, players resend its details without the cover or with their logo until
     * it's loaded again) keeps the cover on show; a different picture is only taken up once it has stayed for
     * {@link #COVER_SETTLE_MS}. Details that drop out for a moment (the artist, the album) are kept too, so it's
     * still the same song. A new song is taken as it comes.
     */
    Track steadied(Track now, long at) {
        Track last = steady;
        if (last == null || !sameSong(last, now)) {
            steady = now;
            steadyArt = now.art;
            copy = null;
            stopPictureChange();
            return now;
        }
        String artist = now.artist != null ? now.artist : last.artist;
        String album = now.album != null ? now.album : last.album;
        Bitmap art = now.art;
        if (art == null || art == steadyArt || isCopy(art)) {
            stopPictureChange(); // a moment without it, or the same picture: the cover stays
            art = steadyArt;
        } else if (steadyArt == null) {
            steadyArt = art; // the song's first picture: no waiting
            stopPictureChange();
        } else if (!pictureChanging) {
            pictureChanging = true;
            changing = art;
            pictureChangingSince = at;
            handler.removeCallbacks(pictureSettled);
            handler.postDelayed(pictureSettled, COVER_SETTLE_MS);
            art = steadyArt;
        } else if (at - pictureChangingSince >= COVER_SETTLE_MS) {
            steadyArt = art; // still a different picture: it's the song's cover now
            copy = null;
            stopPictureChange();
        } else {
            art = steadyArt;
        }
        Track kept = new Track(now.packageName, now.app, now.title, artist, album, art, now.playing, now.position,
                now.duration, now.updatedAt, now.speed, now.actions);
        steady = kept;
        return kept;
    }

    /** Whether this is the steady cover again as another copy; compared once for each picture that comes. */
    private boolean isCopy(Bitmap art) {
        if (steadyArt == null) return false;
        if (art == copy) return true;
        if (pictureChanging && art == changing) return false;
        if (!art.sameAs(steadyArt)) return false;
        copy = art;
        return true;
    }

    private void pictureSettled() {
        listener.onNowPlayingChanged();
    }

    private void stopPictureChange() {
        pictureChanging = false;
        changing = null;
        handler.removeCallbacks(pictureSettled);
    }

    /** The same song from the same app, allowing for the artist or album missing from one of them. */
    private static boolean sameSong(Track a, Track b) {
        return a.packageName.equals(b.packageName) && a.title.equals(b.title)
                && (a.artist == null || b.artist == null || a.artist.equals(b.artist))
                && (a.album == null || b.album == null || a.album.equals(b.album));
    }

    /** A session's current track whatever its state (for the history), or null without a title. */
    static Track snapshot(Context context, MediaController c) {
        return snapshot(context, c.getPackageName(), c.getMetadata(), c.getPlaybackState());
    }

    private static Track snapshot(Context context, String player, MediaMetadata m, PlaybackState s) {
        String title = text(m, MediaMetadata.METADATA_KEY_TITLE, MediaMetadata.METADATA_KEY_DISPLAY_TITLE);
        if (title == null) return null;
        String artist = text(m, MediaMetadata.METADATA_KEY_ARTIST, MediaMetadata.METADATA_KEY_ALBUM_ARTIST,
                MediaMetadata.METADATA_KEY_DISPLAY_SUBTITLE);
        String album = text(m, MediaMetadata.METADATA_KEY_ALBUM);
        Bitmap art = m.getBitmap(MediaMetadata.METADATA_KEY_ART);
        if (art == null) art = m.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART);
        if (art == null) art = m.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON);
        long duration = m.getLong(MediaMetadata.METADATA_KEY_DURATION);
        float speed = s == null || s.getPlaybackSpeed() == 0 ? 1f : s.getPlaybackSpeed();
        return new Track(player, appLabel(context, player), title, artist, album, art,
                isPlaying(s), s == null ? 0 : s.getPosition(), duration,
                s == null ? 0 : s.getLastPositionUpdateTime(), speed,
                s == null ? 0 : s.getActions());
    }

    void playPause() {
        if (current == null) return;
        if (isPlaying(current.getPlaybackState())) current.getTransportControls().pause();
        else current.getTransportControls().play();
    }

    void next() {
        if (current != null) current.getTransportControls().skipToNext();
    }

    void previous() {
        if (current != null) current.getTransportControls().skipToPrevious();
    }

    /** Goes to this part of the song (ms). It counts from there at once; the player's own news follows. */
    void seekTo(long position) {
        if (current == null) return;
        current.getTransportControls().seekTo(position);
        if (state == null) return;
        state = new PlaybackState.Builder(state)
                .setState(state.getState(), position, state.getPlaybackSpeed(), now()).build();
        listener.onNowPlayingChanged();
    }

    /** The player app's own screen for this media, if it offers one. */
    PendingIntent sessionActivity() {
        return current == null ? null : current.getSessionActivity();
    }

    String packageName() {
        return current == null ? null : current.getPackageName();
    }

    static long now() {
        return SystemClock.elapsedRealtime();
    }

    // ---- Helpers ----

    private static boolean titled(MediaMetadata m) {
        return text(m, MediaMetadata.METADATA_KEY_TITLE, MediaMetadata.METADATA_KEY_DISPLAY_TITLE) != null;
    }

    /** Whether a player in this state has something to show. */
    private static boolean shows(PlaybackState s) {
        if (s == null) return false;
        switch (s.getState()) {
            case PlaybackState.STATE_PLAYING:
            case PlaybackState.STATE_PAUSED:
            case PlaybackState.STATE_BUFFERING:
            case PlaybackState.STATE_CONNECTING:
            case PlaybackState.STATE_FAST_FORWARDING:
            case PlaybackState.STATE_REWINDING:
            case PlaybackState.STATE_SKIPPING_TO_NEXT:
            case PlaybackState.STATE_SKIPPING_TO_PREVIOUS:
            case PlaybackState.STATE_SKIPPING_TO_QUEUE_ITEM:
                return true;
            default:
                return false; // stopped, error, none
        }
    }

    private static boolean isPlaying(PlaybackState s) {
        return s != null && (s.getState() == PlaybackState.STATE_PLAYING
                || s.getState() == PlaybackState.STATE_BUFFERING);
    }

    private static String text(MediaMetadata m, String... keys) {
        if (m == null) return null;
        for (String key : keys) {
            CharSequence value = m.getText(key);
            if (value != null && value.length() > 0) return value.toString();
        }
        return null;
    }

    private static String appLabel(Context context, String packageName) {
        PackageManager pm = context.getPackageManager();
        try {
            return pm.getApplicationLabel(pm.getApplicationInfo(packageName, 0)).toString();
        } catch (PackageManager.NameNotFoundException | RuntimeException e) {
            return packageName;
        }
    }
}
