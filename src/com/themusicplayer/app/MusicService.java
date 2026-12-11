package com.themusicplayer.app;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.media.AudioPlaybackConfiguration;
import android.media.audiofx.BassBoost;
import android.media.audiofx.LoudnessEnhancer;
import android.net.Uri;
import android.os.Binder;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.os.PowerManager;
import android.os.Process;
import android.support.v4.media.MediaBrowserCompat;
import android.support.v4.media.MediaDescriptionCompat;
import android.support.v4.media.session.MediaSessionCompat;
import android.util.LruCache;

import androidx.media.MediaBrowserServiceCompat;
import androidx.media3.common.C;
import androidx.media3.common.ForwardingPlayer;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MediaMetadata;
import androidx.media3.common.PlaybackException;
import androidx.media3.common.Player;
import androidx.media3.common.audio.AudioProcessor;
import androidx.media3.exoplayer.DefaultRenderersFactory;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.exoplayer.audio.AudioSink;
import androidx.media3.exoplayer.audio.DefaultAudioSink;
import androidx.media3.session.MediaSession;

import com.google.common.util.concurrent.Futures;
import com.google.common.util.concurrent.ListenableFuture;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

/** Playback engine: queue, crossfade, ReplayGain, equalizer, sleep timer, widget and media session. */
public class MusicService extends MediaBrowserServiceCompat {

    public static final String ACTION_PLAY = "com.themusicplayer.app.PLAY";
    public static final String ACTION_TOGGLE = "com.themusicplayer.app.TOGGLE";
    public static final String ACTION_NEXT = "com.themusicplayer.app.NEXT";
    public static final String ACTION_PREV = "com.themusicplayer.app.PREV";
    public static final String ACTION_STOP = "com.themusicplayer.app.STOP";
    public static final String ACTION_SEEK = "com.themusicplayer.app.SEEK";
    public static final String EXTRA_POSITION = "position";
    public static final String UPDATE = "com.themusicplayer.app.UPDATE";
    public static final String EXTRA_ACCENT = "accent";

    private static final String CHANNEL = "themusicplayer_channel";
    private static final int NOTIFICATION_ID = 42;

    /** Android Auto / media browser tree. */
    private static final String ROOT_ID = "root";
    private static final String SONGS_ID = "songs";
    private static final String ALBUMS_ID = "albums";
    private static final String ARTISTS_ID = "artists";
    private static final String PLAYLISTS_ID = "playlists";
    private static final String ALBUM_PREFIX = "album/";
    private static final String ARTIST_PREFIX = "artist/";
    private static final String PLAYLIST_PREFIX = "playlist/";

    private final IBinder binder = new LocalBinder();
    private ExoPlayer player;
    private ExoPlayer incoming;
    private BalanceProcessor mixer;
    private BalanceProcessor incomingMixer;
    private MediaSession session;
    private EqProcessor eqProcessor;
    private EqProcessor incomingEq;
    private AudioFx fx;
    private AudioFx incomingFx;
    private SharedPreferences prefs;
    /** JPEG bytes for the system media card; keyed by track path. */
    private final LruCache<String, byte[]> artworkCache = new LruCache<>(8);
    /** Downscaled browse icons for Auto; keyed by song path or group id. */
    private final LruCache<String, Bitmap> iconCache = new LruCache<>(12);
    private List<Song> autoSongs;
    private long autoSongsAt;

    private final List<Song> queue = new ArrayList<>();
    private int index = -1;
    private int incomingIndex = -1;
    /** Queue index of the preloaded second item in gapless (crossfade-off) mode, or -1. */
    private int pendingNextIndex = -1;
    private boolean shuffle = false;
    private int repeat = 0;              // 0 off, 1 all, 2 one
    private final Set<Integer> shufflePlayed = new HashSet<>();
    private final List<Integer> shuffleHistory = new ArrayList<>();
    private int shuffleCursor = -1;
    private float speed = 1f;
    private float volume = 1f;
    private float balance = 0.5f;       // 0 = left, 0.5 = centre, 1 = right
    private float crossfeed = 0f;       // 0..0.3
    private boolean mono = false;
    private boolean channelSwap = false;
    private final float[] eqGains = new float[EqProcessor.FREQS.length];
    private boolean eqCustomEnabled = false;
    private boolean eqParametric = false;
    private List<ParametricEq.Band> eqBands = new ArrayList<>();
    private String eqProfileName;
    private float preampDb = 0f;
    private boolean limiterOn = false;
    private boolean skipSilence = false;
    private int abStartMs = -1;
    private int abEndMs = -1;
    private final Map<String, Integer> bookmarks = new HashMap<>();
    private boolean crossfadeOn = true;
    private boolean replayGainOn = true;
    private int fadeMs = 5000;
    private long sleepUntil = 0;
    private boolean sleepAtTrackEnd = false;
    private boolean sleepFading = false;
    private long sleepFadeStart = 0;
    private long sleepFadeMs = 5000;
    private float fadeScale = 1f;
    private long crossStart = 0;
    private boolean prepared = false;
    private boolean autoPlayOnReady = false;
    private boolean incomingPrepared = false;
    private boolean crossfading = false;
    private int accent = 0xFF5B8CFF;
    private Lyrics lyrics = new Lyrics();

    private int bassStrength = 0;      // 0..1000, 0 = off
    private int loudnessMb = 0;        // 0..1200 millibels, 0 = off
    private boolean replayGainAlbum = false;

    private AudioManager audioManager;
    private AudioFocusRequest focusRequest;
    private boolean focusRequested;
    private boolean focusGranted;
    private boolean resumeOnFocusGain;
    private boolean duckPrompts = false;
    private boolean ducked = false;
    private boolean resumeAfterLossPref = true;
    private boolean resumeAfterFocusLoss = false;
    private boolean resumeQuietConfirmed = false;
    private boolean silentFocus = false;
    private int focusResumeAttempts = 0;
    private long lastPlayCallMs = 0;
    private final Runnable focusResumeRetry = this::tryResumeAfterFocusLoss;
    private final Runnable resumeConfirm = this::confirmResumeAfterFocusLoss;
    private final Runnable silentFocusCheck = this::checkSilentFocus;
    private AudioManager.AudioPlaybackCallback playbackCallback;
    private boolean playbackCallbackRegistered;

    /** Pause as soon as another app takes over audio output; resume later when configured. */
    private final AudioManager.OnAudioFocusChangeListener focusListener =
            new AudioManager.OnAudioFocusChangeListener() {
                @Override public void onAudioFocusChange(int change) {
                    if (change == AudioManager.AUDIOFOCUS_GAIN
                            || change == AudioManager.AUDIOFOCUS_GAIN_TRANSIENT
                            || change == AudioManager.AUDIOFOCUS_GAIN_TRANSIENT_MAY_DUCK) {
                        clearSilentFocus();
                        focusGranted = true;
                        ducked = false;
                        applyVolume();
                        if (resumeAfterFocusLoss && !isPlaying()) {
                            // A delayed grant can arrive long after the loss.
                            handler.removeCallbacks(focusResumeRetry);
                            handler.removeCallbacks(resumeConfirm);
                            handler.postDelayed(resumeConfirm, 600);
                        } else {
                            stopFocusMonitor();
                        }
                        if (resumeOnFocusGain) {
                            resumeOnFocusGain = false;
                            play();
                        }
                    } else if (change == AudioManager.AUDIOFOCUS_LOSS) {
                        focusGranted = false;
                        boolean wasPlaying = isPlaying();
                        resumeOnFocusGain = false;
                        ducked = false;
                        abandonFocus();
                        if (wasPlaying && !inCall() && Build.VERSION.SDK_INT >= 26) {
                            // Muted feeds and preparers grab focus before any sound.
                            // Keep playing unless an actual playback appears.
                            beginSilentFocusWatch();
                        } else {
                            // Pause even if isPlaying() is momentarily false while
                            // preparing, so a competing source is never talked over.
                            pause();
                            if (wasPlaying && resumeAfterLossPref) armFocusResume();
                        }
                    } else if (change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT
                            || change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK) {
                        clearSilentFocus();
                        focusGranted = false;
                        boolean wasPlaying = isPlaying();
                        if (change == AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK
                                && duckPrompts && wasPlaying) {
                            ducked = true;
                            resumeOnFocusGain = false;
                            applyVolume();
                        } else {
                            ducked = false;
                            pause();
                            resumeOnFocusGain = wasPlaying;
                            if (wasPlaying && resumeAfterLossPref) armFocusResume();
                        }
                    }
                }
            };

    /** Watches for real audio starting after a silent focus grab. */
    @android.annotation.TargetApi(26)
    private void registerPlaybackWatcher() {
        if (Build.VERSION.SDK_INT < 26 || audioManager == null) return;
        try {
            playbackCallback = new AudioManager.AudioPlaybackCallback() {
                @Override public void onPlaybackConfigChanged(
                        List<AudioPlaybackConfiguration> configs) {
                    int playing = mediaPlaybacks(configs);
                    if (silentFocus && playing > 1) {
                        onOtherAudioStarted();
                    } else if (resumeAfterFocusLoss && playing == 0) {
                        // The other source went quiet; check for silence right away.
                        handler.removeCallbacks(focusResumeRetry);
                        handler.postDelayed(focusResumeRetry, 200);
                    }
                }
            };
            audioManager.registerAudioPlaybackCallback(playbackCallback, handler);
            playbackCallbackRegistered = true;
        } catch (Exception e) {
            playbackCallback = null;
        }
    }

    @android.annotation.TargetApi(26)
    private void unregisterPlaybackWatcher() {
        if (!playbackCallbackRegistered || audioManager == null || playbackCallback == null) return;
        try { audioManager.unregisterAudioPlaybackCallback(playbackCallback); } catch (Exception ignored) {}
        playbackCallbackRegistered = false;
        playbackCallback = null;
    }

    /** A muted feed can hold focus without output; keep playing until sound appears. */
    private void beginSilentFocusWatch() {
        silentFocus = true;
        handler.removeCallbacks(silentFocusCheck);
        handler.postDelayed(silentFocusCheck, 300);
    }

    private void clearSilentFocus() {
        silentFocus = false;
        handler.removeCallbacks(silentFocusCheck);
    }

    private void checkSilentFocus() {
        if (!silentFocus) return;
        if (!isPlaying()) {
            clearSilentFocus();
            return;
        }
        if (activeMediaPlaybacks() > 1) onOtherAudioStarted();
    }

    private void onOtherAudioStarted() {
        if (!silentFocus) return;
        clearSilentFocus();
        pause();
        if (resumeAfterLossPref) armFocusResume();
    }

    private static int mediaPlaybacks(List<AudioPlaybackConfiguration> configs) {
        if (configs == null) return 0;
        int count = 0;
        for (AudioPlaybackConfiguration config : configs) {
            if (config == null) continue;
            AudioAttributes attrs = config.getAudioAttributes();
            int usage = attrs == null ? AudioAttributes.USAGE_UNKNOWN : attrs.getUsage();
            if (usage == AudioAttributes.USAGE_MEDIA || usage == AudioAttributes.USAGE_GAME
                    || usage == AudioAttributes.USAGE_VOICE_COMMUNICATION
                    || usage == AudioAttributes.USAGE_UNKNOWN) count++;
        }
        return count;
    }

    @android.annotation.TargetApi(26)
    private int activeMediaPlaybacks() {
        if (audioManager == null) return -1;
        try {
            return mediaPlaybacks(audioManager.getActivePlaybackConfigurations());
        } catch (Exception e) {
            return -1;
        }
    }

    private boolean inCall() {
        if (audioManager == null) return false;
        int mode = audioManager.getMode();
        return mode == AudioManager.MODE_IN_CALL || mode == AudioManager.MODE_IN_COMMUNICATION;
    }

    /** Pauses when headphones are unplugged, so audio never leaks through the speaker. */
    private final BroadcastReceiver noisyReceiver = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            if (!AudioManager.ACTION_AUDIO_BECOMING_NOISY.equals(intent.getAction())) return;
            // Some devices send this while the output route is still settling right
            // after playback starts; don't let that kill an otherwise valid start.
            if (System.currentTimeMillis() - lastPlayCallMs < 1500) return;
            pause();
        }
    };

    private PowerManager.WakeLock wakeLock;
    private final Random random = new Random();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private boolean tickerRunning;
    private int tickCount = 0;
    private History history;
    private int pendingSeekMs;
    private long lastStateSaveMs;
    private boolean queueDirty = true;
    private boolean uiVisible;

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            maybeCrossfade();
            advanceCrossfade();
            if (sleepUntil > 0 && System.currentTimeMillis() >= sleepUntil) {
                sleepUntil = 0;
                sleepFading = true;
                sleepFadeStart = System.currentTimeMillis();
                sleepFadeMs = 5000;
            }
            if (sleepFading) {
                float f = (System.currentTimeMillis() - sleepFadeStart) / (float) sleepFadeMs;
                if (f >= 1f) {
                    sleepFading = false;
                    fadeScale = 0f;
                    pause();
                } else {
                    fadeScale = Math.max(0f, 1f - f);
                    applyVolume();
                }
            }
            if (abActive() && prepared && position() >= abEndMs) seek(abStartMs);
            broadcast();
            // State is broadcast every 500 ms instead of every tick; explicit user
            // actions still broadcast immediately. Widget work only happens if one exists.
            tickCount++;
            if (isPlaying() && !wakeLock.isHeld()) wakeLock.acquire(10 * 60 * 1000L);
            if (tickCount % 2 == 0) broadcast();
            if (tickCount % 8 == 0)
                MusicWidget.updateProgress(MusicService.this, position(), duration());
            if (needsTicker()) handler.postDelayed(this, 250);
            else tickerRunning = false;
        }
    };

    /** The 250 ms tick is only needed while something can change. */
    private boolean needsTicker() {
        return isPlaying() || crossfading || incoming != null || sleepFading
                || sleepUntil > 0;
    }

    private void ensureTicker() {
        if (tickerRunning) return;
        tickerRunning = true;
        handler.post(tick);
    }

    public class LocalBinder extends Binder {
        public MusicService getService() { return MusicService.this; }
    }

    /**
     * Player facade exposed through the Media3 session. Transport commands are routed
     * back through the service so the notification, wake lock, shuffle history and
     * crossfade behave exactly like the in-app controls. State queries delegate to the
     * active ExoPlayer; the session is pointed at a new facade after each crossfade.
     */
    private final class SessionPlayer extends ForwardingPlayer {
        SessionPlayer(Player player) { super(player); }

        @Override public void play() { MusicService.this.play(); }
        @Override public void pause() { MusicService.this.pause(); }
        @Override public void stop() { MusicService.this.pause(); }

        @Override public void setPlayWhenReady(boolean playWhenReady) {
            if (playWhenReady) MusicService.this.play();
            else MusicService.this.pause();
        }

        @Override public void seekTo(long positionMs) { MusicService.this.seek((int) positionMs); }
        @Override public void seekTo(int mediaItemIndex, long positionMs) {
            MusicService.this.seek((int) positionMs);
        }
        @Override public void seekToNext() { MusicService.this.next(true); }
        @Override public void seekToNextMediaItem() { MusicService.this.next(true); }
        @Override public void seekToPrevious() { MusicService.this.prev(); }
        @Override public void seekToPreviousMediaItem() { MusicService.this.prev(); }
        @Override public void seekBack() { MusicService.this.seek(Math.max(0, position() - 10_000)); }
        @Override public void seekForward() { MusicService.this.seek(position() + 10_000); }
        @Override public void setPlaybackSpeed(float value) { MusicService.this.setSpeed(value); }

        @Override public Player.Commands getAvailableCommands() {
            return super.getAvailableCommands().buildUpon()
                    .addAll(Player.COMMAND_SEEK_TO_NEXT,
                            Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM,
                            Player.COMMAND_SEEK_TO_PREVIOUS,
                            Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM,
                            Player.COMMAND_SEEK_BACK,
                            Player.COMMAND_SEEK_FORWARD)
                    .build();
        }

        @Override public boolean isCommandAvailable(int command) {
            switch (command) {
                case Player.COMMAND_SEEK_TO_NEXT:
                case Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM:
                case Player.COMMAND_SEEK_TO_PREVIOUS:
                case Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM:
                case Player.COMMAND_SEEK_BACK:
                case Player.COMMAND_SEEK_FORWARD:
                    return true;
                default:
                    return super.isCommandAvailable(command);
            }
        }

        // Media3 applies the result of onSetMediaItems/onAddMediaItems to this
        // facade. The service already updated the real queue, so ignore the
        // duplicate so the controller's playlist cannot replace our engine state.
        @Override public void setMediaItems(List<MediaItem> mediaItems) {}
        @Override public void setMediaItems(List<MediaItem> mediaItems, boolean resetPosition) {}
        @Override public void setMediaItems(List<MediaItem> mediaItems, int startIndex, long startPositionMs) {}
        @Override public void setMediaItem(MediaItem mediaItem) {}
        @Override public void setMediaItem(MediaItem mediaItem, long startPositionMs) {}
        @Override public void setMediaItem(MediaItem mediaItem, boolean resetPosition) {}
        @Override public void addMediaItem(MediaItem mediaItem) {}
        @Override public void addMediaItem(int index, MediaItem mediaItem) {}
        @Override public void addMediaItems(List<MediaItem> mediaItems) {}
        @Override public void addMediaItems(int index, List<MediaItem> mediaItems) {}
        @Override public void moveMediaItem(int currentIndex, int newIndex) {}
        @Override public void moveMediaItems(int fromIndex, int toIndex, int newIndex) {}
        @Override public void replaceMediaItem(int index, MediaItem mediaItem) {}
        @Override public void replaceMediaItems(int fromIndex, int toIndex, List<MediaItem> mediaItems) {}
        @Override public void removeMediaItem(int index) {}
        @Override public void removeMediaItems(int fromIndex, int toIndex) {}
        @Override public void clearMediaItems() {}
        @Override public void prepare() {}
    }

    /** Effects bound to one playback session. Crossfade keeps one set per player. */
    private static final class AudioFx {
        final BassBoost bass;
        final LoudnessEnhancer loud;

        AudioFx(int session) {
            BassBoost b = null;
            try { b = new BassBoost(0, session); } catch (Exception ignored) {}
            bass = b;
            LoudnessEnhancer l = null;
            try { l = new LoudnessEnhancer(session); } catch (Exception ignored) {}
            loud = l;
        }

        void apply(int bassValue, int boostMb) {
            if (bass != null) {
                try {
                    int strength = Math.max(0, Math.min(1000, bassValue));
                    bass.setStrength((short) strength);
                    bass.setEnabled(strength > 0);
                } catch (Exception ignored) {}
            }
            if (loud != null) {
                try {
                    int gain = Math.max(0, Math.min(2000, boostMb));
                    loud.setTargetGain(gain);
                    loud.setEnabled(gain > 0);
                } catch (Exception ignored) {}
            }
        }

        void release() {
            if (bass != null) { try { bass.release(); } catch (Exception ignored) {} }
            if (loud != null) { try { loud.release(); } catch (Exception ignored) {} }
        }
    }

    @Override public void onCreate() {
        super.onCreate();
        prefs = getSharedPreferences("tmp_settings", MODE_PRIVATE);
        history = new History(this);
        crossfadeOn = prefs.getBoolean("crossfade", true);
        replayGainOn = prefs.getBoolean("replaygain", true);
        duckPrompts = prefs.getBoolean("duck_prompts", false);
        resumeAfterLossPref = prefs.getBoolean("resume_after_loss", true);
        shuffle = prefs.getBoolean("shuffle", false);
        volume = prefs.getFloat("volume", 1f);
        balance = prefs.getFloat("balance", 0.5f);
        fadeMs = prefs.getInt("fade_ms", 5000);
        bassStrength = prefs.getInt("bass_strength", 0);
        loudnessMb = prefs.getInt("loudness_mb", 0);
        replayGainAlbum = prefs.getBoolean("rg_album", false);
        eqCustomEnabled = prefs.getBoolean("eq_enabled", false);
        eqParametric = prefs.getBoolean("eq_parametric", false);
        eqBands = ParametricEq.fromJson(prefs.getString("eq_bands", ""));
        eqProfileName = prefs.getString("eq_profile_name", "");
        preampDb = prefs.getFloat("preamp_db", 0f);
        limiterOn = prefs.getBoolean("limiter", false);
        crossfeed = prefs.getFloat("crossfeed", 0f);
        mono = prefs.getBoolean("mono", false);
        channelSwap = prefs.getBoolean("swap", false);
        skipSilence = prefs.getBoolean("skip_silence", false);
        String rawEq = prefs.getString("eq_gains", "");
        if (rawEq != null && !rawEq.isEmpty()) {
            try {
                String[] parts = rawEq.split(",");
                for (int i = 0; i < parts.length && i < eqGains.length; i++) {
                    eqGains[i] = Float.parseFloat(parts[i].trim());
                }
            } catch (Exception ignored) {}
        }
        try {
            JSONObject saved = new JSONObject(prefs.getString("bookmarks", "{}"));
            java.util.Iterator<String> keys = saved.keys();
            while (keys.hasNext()) {
                String key = keys.next();
                bookmarks.put(key, saved.optInt(key, 0));
            }
        } catch (Exception ignored) {}

        audioManager = (AudioManager) getSystemService(AUDIO_SERVICE);
        registerAudioWatchers();
        registerPlaybackWatcher();
        player = newPlayer(true);
        session = new MediaSession.Builder(this, new SessionPlayer(player))
                .setId("TheMusicPlayer")
                .setCallback(new SessionCallback())
                .setSessionActivity(PendingIntent.getActivity(this, 0,
                        new Intent(this, MainActivity.class),
                        PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT))
                .build();
        // Exposes the same session to Android Auto's media browser.
        try {
            setSessionToken(MediaSessionCompat.Token.fromToken(session.getPlatformToken()));
        } catch (Exception ignored) {}

        PowerManager pm = (PowerManager) getSystemService(POWER_SERVICE);
        wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "themusicplayer:playback");
        createChannel();
        restoreState();
        // Opening the app never starts playback; the restored queue stays paused.
        resumeOnFocusGain = false;
        ensureTicker();
    }

    /** Pause when headphones are unplugged. */
    private void registerAudioWatchers() {
        IntentFilter noisy = new IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY);
        try {
            if (Build.VERSION.SDK_INT >= 33)
                registerReceiver(noisyReceiver, noisy, Context.RECEIVER_NOT_EXPORTED);
            else
                registerReceiver(noisyReceiver, noisy);
        } catch (Exception ignored) {}
    }

    private void unregisterAudioWatchers() {
        try { unregisterReceiver(noisyReceiver); } catch (Exception ignored) {}
    }

    /** Request media focus before playback; keep it while paused so a GAIN can resume us. */
    private boolean requestFocus() {
        if (audioManager == null) return true;
        if (focusRequested && focusGranted) return true;
        int result;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            if (focusRequest == null) {
                focusRequest = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                        .setAudioAttributes(new AudioAttributes.Builder()
                                .setUsage(AudioAttributes.USAGE_MEDIA)
                                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                                .build())
                        .setOnAudioFocusChangeListener(focusListener)
                        .setWillPauseWhenDucked(true)
                        .build();
            }
            result = audioManager.requestAudioFocus(focusRequest);
        } else {
            result = audioManager.requestAudioFocus(focusListener,
                    AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN);
        }
        focusRequested = true;
        focusGranted = result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED;
        return focusGranted;
    }

    private void abandonFocus() {
        if (audioManager == null || !focusRequested) return;
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && focusRequest != null)
            audioManager.abandonAudioFocusRequest(focusRequest);
        else
            audioManager.abandonAudioFocus(focusListener);
        focusRequested = false;
        focusGranted = false;
        resumeOnFocusGain = false;
    }

    /** Arm a resume attempt for after another app stops; only runs while paused. */
    private void armFocusResume() {
        resumeAfterFocusLoss = true;
        resumeQuietConfirmed = false;
        focusResumeAttempts = 0;
        handler.removeCallbacks(focusResumeRetry);
        handler.removeCallbacks(resumeConfirm);
        handler.postDelayed(focusResumeRetry, 600);
    }

    private void tryResumeAfterFocusLoss() {
        if (!resumeAfterFocusLoss) return;
        if (++focusResumeAttempts > 720) { // about an hour at 5 s intervals
            stopFocusMonitor();
            return;
        }
        boolean musicActive = audioManager != null && audioManager.isMusicActive();
        if (musicActive) {
            resumeQuietConfirmed = false;
            scheduleFocusRetry();
            return;
        }
        if (!resumeQuietConfirmed) {
            // Confirm the silence: a buffering gap or track change in the other
            // app must not make us jump in for a second and get pushed out again.
            resumeQuietConfirmed = true;
            scheduleFocusRetry(350);
            return;
        }
        if (requestFocus()) {
            // Give the other app a moment to take focus back before we start.
            handler.removeCallbacks(resumeConfirm);
            handler.postDelayed(resumeConfirm, 250);
        } else {
            scheduleFocusRetry();
        }
    }

    private void confirmResumeAfterFocusLoss() {
        if (!resumeAfterFocusLoss) return;
        if (!focusGranted || (audioManager != null && audioManager.isMusicActive())) {
            resumeQuietConfirmed = false;
            scheduleFocusRetry(1500);
            return;
        }
        stopFocusMonitor();
        play();
    }

    private void scheduleFocusRetry() {
        // Watch closely around the interruption, then back off.
        scheduleFocusRetry(focusResumeAttempts <= 12 ? 800 : 5000);
    }

    private void scheduleFocusRetry(long delayMs) {
        if (!resumeAfterFocusLoss) return;
        handler.removeCallbacks(focusResumeRetry);
        handler.postDelayed(focusResumeRetry, delayMs);
    }

    private void stopFocusMonitor() {
        resumeAfterFocusLoss = false;
        resumeQuietConfirmed = false;
        handler.removeCallbacks(focusResumeRetry);
        handler.removeCallbacks(resumeConfirm);
    }

    /** Creates a Media3 player with a balance processor wired into its audio sink. */
    private ExoPlayer newPlayer(boolean primary) {
        final EqProcessor eq = new EqProcessor();
        eq.setSettings(eqCustomEnabled, eqGains, preampDb, limiterOn);
        eq.setParametric(eqParametric, eqBands);
        final BalanceProcessor processor = new BalanceProcessor();
        processor.setChannel(balance, crossfeed, mono, channelSwap);
        DefaultRenderersFactory renderers = new DefaultRenderersFactory(this) {
            @Override
            protected AudioSink buildAudioSink(android.content.Context context,
                                               boolean enableFloatOutput,
                                               boolean enableAudioTrackPlaybackParams) {
                return new DefaultAudioSink.Builder(context)
                        .setAudioProcessors(new AudioProcessor[]{eq, processor})
                        .setEnableFloatOutput(enableFloatOutput)
                        .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                        .build();
            }
        };
        ExoPlayer p = new ExoPlayer.Builder(this, renderers).build();
        p.setAudioAttributes(new androidx.media3.common.AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                .build(), false);
        p.setHandleAudioBecomingNoisy(false);
        p.setWakeMode(C.WAKE_MODE_LOCAL);
        p.setSkipSilenceEnabled(skipSilence);
        if (primary) {
            mixer = processor;
            eqProcessor = eq;
        } else {
            incomingMixer = processor;
            incomingEq = eq;
        }
        armPlayer(p);
        return p;
    }

    /** Attaches completion/error behaviour; listeners stay dormant until promoted. */
    private void armPlayer(ExoPlayer p) {
        p.addListener(new Player.Listener() {
            @Override public void onPlaybackStateChanged(int state) {
                if (p == player) {
                    if (state == Player.STATE_READY) onPrimaryReady();
                    else if (state == Player.STATE_ENDED) onPrimaryEnded();
                } else if (p == incoming && state == Player.STATE_READY) {
                    onIncomingReady();
                }
            }

            @Override public void onMediaItemTransition(MediaItem mediaItem, int reason) {
                if (p == player) onWindowTransition(reason);
            }

            @Override public void onPlayerError(PlaybackException error) {
                if (p == incoming) {
                    cancelCrossfade();
                } else if (p == player) {
                    if (windowMode()) {
                        if (pendingNextIndex >= 0) {
                            try { player.seekToNextMediaItem(); } catch (Exception ignored) { pause(); }
                        } else {
                            pause();
                        }
                    } else {
                        advanceAfterCompletion();
                    }
                }
            }

            @Override public void onAudioSessionIdChanged(int audioSessionId) {
                if (p != player || fx != null || audioSessionId <= 0) return;
                fx = new AudioFx(audioSessionId);
                applyFx(fx, current());
            }
        });
    }

    /** The active track finished (or errored). Mirrors the old MediaPlayer behaviour. */
    private void onPrimaryEnded() {
        if (!crossfadeOn) {
            // Gapless playlist reached its end: only stop when no next item exists.
            if (sleepFading) {
                fadeScale = 0f;
                pause();
            } else if (sleepAtTrackEnd) {
                sleepAtTrackEnd = false;
                try { player.seekTo(0); } catch (Exception ignored) {}
                pause();
            } else if (pendingNextIndex >= 0) {
                try { player.seekToNextMediaItem(); } catch (Exception ignored) { pause(); }
            } else {
                pause();
            }
        } else if (crossfading) {
            if (incomingPrepared) finishCrossfade();
            else { cancelCrossfade(); advanceAfterCompletion(); }
        } else if (sleepFading) {
            fadeScale = 0f;
            pause();
        } else if (sleepAtTrackEnd) {
            sleepAtTrackEnd = false;
            try { player.seekTo(0); } catch (Exception ignored) {}
            pause();
        } else {
            advanceAfterCompletion();
        }
    }

    /** Runs once per loaded track when the player becomes ready. */
    private void onPrimaryReady() {
        if (prepared) return;
        prepared = true;
        if (windowMode()) addWindowNext();
        Song song = current();
        fx = createFx(player);
        applyFx(fx, song);
        if (pendingSeekMs > 0) {
            long duration = player.getDuration();
            int target = duration > 0 ? (int) Math.min(pendingSeekMs, duration) : pendingSeekMs;
            try { player.seekTo(target); } catch (Exception ignored) {}
        }
        pendingSeekMs = 0;
        applyVolume();
        if (autoPlayOnReady && focusGranted) {
            lastPlayCallMs = System.currentTimeMillis();
            try { player.play(); } catch (Exception ignored) {}
            applySpeed(player);
            ensureTicker();
            if (!wakeLock.isHeld()) wakeLock.acquire(10 * 60 * 1000L);
            if (song != null) history.record(song);
            markShuffleStarted();
            showForegroundNotification();
        }
        if (song != null) accent = Art.accent(Art.get(this, song));
        notifyWidget();
        broadcast();
    }

    /** Prepares the crossfade-incoming track; the fade starts when it is ready. */
    private void onIncomingReady() {
        if (incoming == null || incomingPrepared) return;
        if (!focusGranted || !isPlaying()) {
            handler.post(this::cancelCrossfade);
            return;
        }
        incomingPrepared = true;
        crossfading = true;
        crossStart = System.currentTimeMillis();
        Song incomingSong = incomingSong();
        incomingFx = createFx(incoming);
        applyFx(incomingFx, incomingSong);
        if (incomingSong != null && !incomingSong.isCue()) {
            int saved = bookmarkFor(incomingSong.path);
            if (saved > 1000 && (incomingSong.durationMs <= 0
                    || saved < incomingSong.durationMs - 1000)) {
                try { incoming.seekTo(saved); } catch (Exception ignored) {}
            }
        }
        incoming.setVolume(0f);
        try { incoming.play(); } catch (Exception ignored) {}
        applySpeed(incoming);
        broadcast();
    }

    /** Auto-advance at the end of a track, honouring repeat and end-of-queue. */
    private void advanceAfterCompletion() {
        if (queue.isEmpty()) return;
        if (repeat == 2) { seek(0); play(); return; }
        int n = computeNextIndex(false, false);
        if (n < 0 || (n == index && queue.size() > 1)) {
            // End of the queue (or the last unplayed shuffle track): stop cleanly.
            pause();
            return;
        }
        index = n;
        playCurrent();
    }

    private void createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            NotificationChannel ch = new NotificationChannel(CHANNEL, "Playback",
                    NotificationManager.IMPORTANCE_LOW);
            ch.setDescription("Music playback controls");
            ch.setShowBadge(false);
            ch.setSound(null, null);
            ch.enableVibration(false);
            ch.setLockscreenVisibility(Notification.VISIBILITY_PUBLIC);
            nm.createNotificationChannel(ch);
        }
    }

    @Override public IBinder onBind(Intent intent) {
        if (intent != null && SERVICE_INTERFACE.equals(intent.getAction())) {
            return super.onBind(intent);
        }
        // The service is exported for the media-browser protocol only; the rich
        // LocalBinder stays private to this app.
        return Binder.getCallingUid() == Process.myUid() ? binder : null;
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        if (intent != null) {
            String action = intent.getAction();
            if (ACTION_TOGGLE.equals(action)) toggle();
            else if (ACTION_NEXT.equals(action)) next(true);
            else if (ACTION_PREV.equals(action)) prev();
            else if (ACTION_STOP.equals(action)) pause();
            else if (ACTION_SEEK.equals(action)) seek(intent.getIntExtra(EXTRA_POSITION, 0));
        }
        return START_STICKY;
    }

    // ------------------------------------------------ Android Auto browsing

    @Override public BrowserRoot onGetRoot(String clientPackageName, int clientUid, Bundle rootHints) {
        return new BrowserRoot(ROOT_ID, null);
    }

    @Override public void onSearch(String query, Bundle extras,
                                   Result<List<MediaBrowserCompat.MediaItem>> result) {
        List<MediaBrowserCompat.MediaItem> out;
        try {
            out = searchItems(query);
        } catch (Exception e) {
            out = Collections.emptyList();
        }
        result.sendResult(out);
    }

    @Override public void onLoadChildren(String parentId, Result<List<MediaBrowserCompat.MediaItem>> result) {
        onLoadChildren(parentId, result, null);
    }

    @Override public void onLoadChildren(String parentId, Result<List<MediaBrowserCompat.MediaItem>> result,
                                         Bundle options) {
        List<MediaBrowserCompat.MediaItem> items;
        try {
            items = browseChildren(parentId);
        } catch (Exception e) {
            items = Collections.emptyList();
        }
        result.sendResult(page(items, options));
    }

    private List<MediaBrowserCompat.MediaItem> browseChildren(String parentId) {
        if (parentId == null) return Collections.emptyList();
        if (ROOT_ID.equals(parentId)) return rootItems();
        if (SONGS_ID.equals(parentId)) return songItems(autoSongs());
        if (ALBUMS_ID.equals(parentId)) return albumItems();
        if (ARTISTS_ID.equals(parentId)) return artistItems();
        if (PLAYLISTS_ID.equals(parentId)) return playlistItems();
        if (parentId.startsWith(ALBUM_PREFIX)) {
            Song rep = albumRepresentative(parentId.substring(ALBUM_PREFIX.length()));
            return rep == null ? Collections.emptyList() : songItems(Library.ofAlbum(autoSongs(), rep));
        }
        if (parentId.startsWith(ARTIST_PREFIX)) {
            Song rep = artistRepresentative(parentId.substring(ARTIST_PREFIX.length()));
            return rep == null ? Collections.emptyList() : songItems(Library.ofArtist(autoSongs(), rep));
        }
        if (parentId.startsWith(PLAYLIST_PREFIX)) {
            return songItems(playlistSongs(parentId.substring(PLAYLIST_PREFIX.length())));
        }
        return Collections.emptyList();
    }

    private List<MediaBrowserCompat.MediaItem> rootItems() {
        List<MediaBrowserCompat.MediaItem> out = new ArrayList<>();
        List<Song> songs = autoSongs();
        Bitmap songsIcon = songs.isEmpty() ? null : iconFor("root/songs", songs.get(0));
        out.add(browseItem(SONGS_ID, "Songs", songs.size() + " tracks", songsIcon));
        out.add(browseItem(ALBUMS_ID, "Albums",
                Library.groupByAlbum(songs).size() + " albums", null));
        out.add(browseItem(ARTISTS_ID, "Artists",
                Library.groupByArtist(songs).size() + " artists", null));
        out.add(browseItem(PLAYLISTS_ID, "Playlists",
                new Playlists(this).names().size() + " playlists", null));
        return out;
    }

    private List<MediaBrowserCompat.MediaItem> albumItems() {
        List<MediaBrowserCompat.MediaItem> out = new ArrayList<>();
        for (Song s : Library.groupByAlbum(autoSongs())) {
            String key = Library.albumKey(s);
            String title = s.album == null || s.album.isEmpty() ? "Unknown album" : s.album;
            out.add(browseItem(ALBUM_PREFIX + key, title, s.albumArtistLabel(),
                    iconFor(ALBUM_PREFIX + key, s)));
        }
        return out;
    }

    private List<MediaBrowserCompat.MediaItem> artistItems() {
        List<MediaBrowserCompat.MediaItem> out = new ArrayList<>();
        for (Song s : Library.groupByArtist(autoSongs())) {
            String key = Library.artistKey(s);
            String title = s.artist == null || s.artist.isEmpty() ? "<unknown>" : s.artist;
            out.add(browseItem(ARTIST_PREFIX + key, title,
                    Library.artistTracks(autoSongs(), s) + " tracks", iconFor(ARTIST_PREFIX + key, s)));
        }
        return out;
    }

    private List<MediaBrowserCompat.MediaItem> playlistItems() {
        List<MediaBrowserCompat.MediaItem> out = new ArrayList<>();
        for (String name : new Playlists(this).names()) {
            List<Song> songs = playlistSongs(name);
            out.add(browseItem(PLAYLIST_PREFIX + name, name, songs.size() + " tracks",
                    songs.isEmpty() ? null : iconFor(PLAYLIST_PREFIX + name, songs.get(0))));
        }
        return out;
    }

    private List<MediaBrowserCompat.MediaItem> songItems(List<Song> songs) {
        List<MediaBrowserCompat.MediaItem> out = new ArrayList<>(songs.size());
        for (Song s : songs) out.add(songItem(s));
        return out;
    }

    private MediaBrowserCompat.MediaItem songItem(Song s) {
        MediaDescriptionCompat.Builder d = new MediaDescriptionCompat.Builder()
                .setMediaId(s.identity() == null ? "" : s.identity())
                .setTitle(text(s.title == null || s.title.isEmpty() ? s.fileName : s.title))
                .setSubtitle(text(s.artist == null || s.artist.isEmpty() ? "<unknown>" : s.artist));
        Bitmap icon = iconFor(s.path, s);
        if (icon != null) d.setIconBitmap(icon);
        return new MediaBrowserCompat.MediaItem(d.build(), MediaBrowserCompat.MediaItem.FLAG_PLAYABLE);
    }

    private MediaBrowserCompat.MediaItem browseItem(String id, String title, String subtitle, Bitmap icon) {
        MediaDescriptionCompat.Builder d = new MediaDescriptionCompat.Builder()
                .setMediaId(id).setTitle(title).setSubtitle(subtitle);
        if (icon != null) d.setIconBitmap(icon);
        return new MediaBrowserCompat.MediaItem(d.build(), MediaBrowserCompat.MediaItem.FLAG_BROWSABLE);
    }

    private Song albumRepresentative(String key) {
        for (Song s : autoSongs()) if (Library.albumKey(s).equals(key)) return s;
        return null;
    }

    private Song artistRepresentative(String key) {
        for (Song s : autoSongs()) if (Library.artistKey(s).equals(key)) return s;
        return null;
    }

    private List<Song> playlistSongs(String name) {
        Map<Long, Song> byId = new LinkedHashMap<>();
        for (Song s : autoSongs()) byId.put(s.id, s);
        List<Song> out = new ArrayList<>();
        for (Long id : new Playlists(this).ids(name)) {
            Song s = byId.get(id);
            if (s != null) out.add(s);
        }
        return out;
    }

    /** Library snapshot for Auto, refreshed once a minute and on failed lookups. */
    private synchronized List<Song> autoSongs() {
        long now = System.currentTimeMillis();
        if (autoSongs != null && now - autoSongsAt <= 60_000L) return autoSongs;
        List<Song> songs;
        try {
            songs = Library.exclude(Library.loadBasic(this), excludedFolders());
            String tree = getSharedPreferences("tmp_settings", MODE_PRIVATE)
                    .getString("art_tree_uri", "");
            if (tree != null && !tree.isEmpty()) {
                try {
                    songs = CueLibrary.expand(this, Uri.parse(tree), songs);
                } catch (Exception ignored) {}
            }
        } catch (Exception e) {
            songs = new ArrayList<>();
        }
        Library.sort(songs, Library.Sort.TITLE, true);
        autoSongs = songs;
        autoSongsAt = now;
        return autoSongs;
    }

    private Set<String> excludedFolders() {
        Set<String> excluded = new HashSet<>();
        String raw = prefs == null ? "" : prefs.getString("excluded_folders", "");
        if (raw != null) {
            for (String folder : raw.split("\n")) if (!folder.isEmpty()) excluded.add(folder);
        }
        return excluded;
    }

    /** Invalidates the Auto browse snapshot after the caller rescans the library. */
    public void refreshLibraryCache() { autoSongs = null; }

    private Song songForMediaId(String mediaId) {
        if (mediaId == null) return null;
        Song found = findAutoSong(mediaId);
        if (found != null) return found;
        // The cached snapshot may be stale (new files, renamed folder); refresh once.
        autoSongs = null;
        found = findAutoSong(mediaId);
        return found;
    }

    private Song findAutoSong(String mediaId) {
        for (Song s : autoSongs()) {
            if (mediaId.equals(s.identity())) return s;
        }
        return null;
    }

    /** Shared by the browser's onSearch and the controller's playFromSearch. */
    private List<Song> searchSongs(String query) {
        if (query == null || query.trim().isEmpty()) return Collections.emptyList();
        List<Song> matches = Library.filter(autoSongs(), query);
        if (matches.size() < 2) return matches;
        // Title matches first, then artist/album/filename matches.
        String q = query.trim().toLowerCase(java.util.Locale.ROOT);
        List<Song> ranked = new ArrayList<>(matches.size());
        for (Song s : matches) {
            if (s.title != null && s.title.toLowerCase(java.util.Locale.ROOT).startsWith(q)) ranked.add(s);
        }
        for (Song s : matches) if (!ranked.contains(s)) ranked.add(s);
        return ranked;
    }

    /** Search results for Auto: matching albums and artists first, then songs. */
    private List<MediaBrowserCompat.MediaItem> searchItems(String query) {
        List<MediaBrowserCompat.MediaItem> out = new ArrayList<>();
        if (query == null || query.trim().isEmpty()) return out;
        String q = query.trim().toLowerCase(java.util.Locale.ROOT);
        List<Song> albums = albumMatches(q);
        for (int i = 0; i < albums.size() && i < 4; i++) {
            Song s = albums.get(i);
            String key = Library.albumKey(s);
            String title = s.album == null || s.album.isEmpty() ? "Unknown album" : s.album;
            out.add(browseItem(ALBUM_PREFIX + key, title, s.albumArtistLabel(),
                    iconFor(ALBUM_PREFIX + key, s)));
        }
        List<Song> artists = artistMatches(q);
        for (int i = 0; i < artists.size() && i < 4; i++) {
            Song s = artists.get(i);
            String key = Library.artistKey(s);
            String title = s.artist == null || s.artist.isEmpty() ? "<unknown>" : s.artist;
            out.add(browseItem(ARTIST_PREFIX + key, title,
                    Library.artistTracks(autoSongs(), s) + " tracks", iconFor(ARTIST_PREFIX + key, s)));
        }
        int songs = 0;
        for (Song s : searchSongs(q)) {
            out.add(songItem(s));
            if (++songs >= 30) break;
        }
        return out;
    }

    private List<Song> albumMatches(String query) {
        String q = query.trim().toLowerCase(java.util.Locale.ROOT);
        List<Song> out = new ArrayList<>();
        for (Song s : Library.groupByAlbum(autoSongs())) {
            if (s.album == null || s.album.isEmpty()) continue;
            if (matchScore(s.album, q) > 0) out.add(s);
        }
        out.sort((a, b) -> Integer.compare(matchScore(b.album, q), matchScore(a.album, q)));
        return out;
    }

    private List<Song> artistMatches(String query) {
        String q = query.trim().toLowerCase(java.util.Locale.ROOT);
        List<Song> out = new ArrayList<>();
        for (Song s : Library.groupByArtist(autoSongs())) {
            if (s.artist == null || s.artist.isEmpty()) continue;
            if (matchScore(s.artist, q) > 0) out.add(s);
        }
        out.sort((a, b) -> Integer.compare(matchScore(b.artist, q), matchScore(a.artist, q)));
        return out;
    }

    /** 4 = exact, 3 = prefix, 2 = contains, 0 = no match. */
    private static int matchScore(String name, String query) {
        if (name == null || query == null) return 0;
        String n = name.toLowerCase(java.util.Locale.ROOT).trim();
        if (n.isEmpty() || query.isEmpty()) return 0;
        if (n.equals(query)) return 4;
        if (n.startsWith(query)) return 3;
        if (n.contains(query)) return 2;
        if (n.length() >= 3 && query.contains(n)) return 2;
        return 0;
    }

    private static final class SearchPlan {
        final List<Song> songs;
        final int index;
        SearchPlan(List<Song> songs, int index) { this.songs = songs; this.index = index; }
    }

    /**
     * Turns "play the album X", "play X" or "play music" into a queue. Album and
     * artist names are recognised before song titles, so a spoken album starts
     * at track one instead of a random matching song.
     */
    private SearchPlan planForSearch(String raw) {
        if (raw == null) return null;
        String q = raw.toLowerCase(java.util.Locale.ROOT).trim();
        if (q.isEmpty()) return null;
        boolean albumIntent = q.contains("album");
        boolean artistIntent = q.contains("artist") || q.contains(" by ");
        String cleaned = q.replaceAll("\\b(play|the|some|my|music|songs|song|album|artist|by)\\b", " ")
                .replaceAll("\\s+", " ").trim();
        if (cleaned.isEmpty()) {
            List<Song> all = autoSongs();
            return all.isEmpty() ? null : new SearchPlan(new ArrayList<>(all), 0);
        }

        List<Song> albumReps = albumMatches(cleaned);
        List<Song> artistReps = artistMatches(cleaned);
        Song album = albumReps.isEmpty() ? null : albumReps.get(0);
        Song artist = artistReps.isEmpty() ? null : artistReps.get(0);

        if (albumIntent && album != null) return albumPlan(album);
        if (artistIntent && artist != null) return artistPlan(artist);
        if (album != null) return albumPlan(album);
        if (artist != null && matchScore(artist.artist, cleaned) >= 4) return artistPlan(artist);

        List<Song> matches = searchSongs(cleaned);
        if (matches.isEmpty() && !q.equals(cleaned)) matches = searchSongs(q);
        if (!matches.isEmpty()) {
            Song picked = matches.get(0);
            List<Song> all = autoSongs();
            int found = indexOfPath(all, picked.path);
            return new SearchPlan(found >= 0 ? new ArrayList<>(all) : new ArrayList<>(matches),
                    found >= 0 ? found : 0);
        }
        if (artist != null) return artistPlan(artist);
        return null;
    }

    private SearchPlan albumPlan(Song representative) {
        List<Song> songs = Library.ofAlbum(autoSongs(), representative);
        return songs.isEmpty() ? null : new SearchPlan(songs, 0);
    }

    private SearchPlan artistPlan(Song representative) {
        List<Song> songs = Library.ofArtist(autoSongs(), representative);
        return songs.isEmpty() ? null : new SearchPlan(songs, 0);
    }

    private static int indexOfPath(List<Song> songs, String path) {
        if (path == null) return -1;
        for (int i = 0; i < songs.size(); i++) {
            if (path.equals(songs.get(i).path)) return i;
        }
        return -1;
    }

    private Bitmap iconFor(String key, Song song) {
        if (song == null || song.path == null) return null;
        Bitmap cached = iconCache.get(key);
        if (cached != null) return cached;
        Bitmap art = Art.get(this, song);
        if (art == null) return null;
        int max = 320;
        Bitmap icon = art;
        if (art.getWidth() > max || art.getHeight() > max) {
            float ratio = Math.min((float) max / art.getWidth(), (float) max / art.getHeight());
            icon = Bitmap.createScaledBitmap(art,
                    Math.max(1, Math.round(art.getWidth() * ratio)),
                    Math.max(1, Math.round(art.getHeight() * ratio)), true);
        }
        iconCache.put(key, icon);
        return icon;
    }

    private static List<MediaBrowserCompat.MediaItem> page(List<MediaBrowserCompat.MediaItem> items, Bundle options) {
        if (options == null) return items;
        int page = options.getInt(MediaBrowserCompat.EXTRA_PAGE, -1);
        int size = options.getInt(MediaBrowserCompat.EXTRA_PAGE_SIZE, -1);
        if (page < 0 || size <= 0) return items;
        int from = page * size;
        if (from >= items.size()) return Collections.emptyList();
        return new ArrayList<>(items.subList(from, Math.min(items.size(), from + size)));
    }

    /**
     * Resolves the media IDs Auto's controller sends (our song paths) back into
     * playable items and routes them through the app's own queue.
     */
    private final class SessionCallback implements MediaSession.Callback {
        @Override public MediaSession.ConnectionResult onConnect(
                MediaSession session, MediaSession.ControllerInfo controller) {
            // The previous framework session let any local controller drive playback
            // (Bluetooth, watch, car). Keep that behaviour instead of Media3's
            // read-only default for untrusted controllers.
            return MediaSession.ConnectionResult.accept(
                    MediaSession.ConnectionResult.DEFAULT_SESSION_COMMANDS,
                    MediaSession.ConnectionResult.DEFAULT_PLAYER_COMMANDS);
        }

        @Override public ListenableFuture<List<MediaItem>> onAddMediaItems(
                MediaSession session, MediaSession.ControllerInfo controller, List<MediaItem> mediaItems) {
            List<Song> songs = resolveSongs(mediaItems);
            if (!songs.isEmpty()) addToQueue(songs);
            List<MediaItem> resolved = new ArrayList<>(songs.size());
            for (Song s : songs) resolved.add(mediaItemFor(s));
            return Futures.immediateFuture(resolved);
        }

        @Override public ListenableFuture<MediaSession.MediaItemsWithStartPosition> onSetMediaItems(
                MediaSession session, MediaSession.ControllerInfo controller,
                List<MediaItem> mediaItems, int startIndex, long startPositionMs) {
            String searchQuery = null;
            for (MediaItem item : mediaItems) {
                if (item.requestMetadata != null && item.requestMetadata.searchQuery != null) {
                    searchQuery = item.requestMetadata.searchQuery;
                    break;
                }
            }
            List<Song> songs = resolveSongs(mediaItems);
            boolean fromSearchPlan = false;
            if (songs.isEmpty() && searchQuery != null && !searchQuery.trim().isEmpty()) {
                SearchPlan plan = planForSearch(searchQuery);
                if (plan != null) {
                    songs = plan.songs;
                    startIndex = plan.index;
                    fromSearchPlan = true;
                }
            }
            if (songs.isEmpty()) {
                return MediaSession.Callback.super.onSetMediaItems(
                        session, controller, mediaItems, startIndex, startPositionMs);
            }

            List<Song> target;
            int at;
            if (!fromSearchPlan && songs.size() == 1) {
                // Auto sends only the tapped song; continue with the full library.
                List<Song> all = autoSongs();
                int found = indexOfPath(all, songs.get(0).path);
                if (found >= 0) {
                    target = new ArrayList<>(all);
                    at = found;
                } else {
                    target = songs;
                    at = 0;
                }
            } else {
                target = songs;
                at = Math.max(0, Math.min(startIndex, songs.size() - 1));
            }
            // Media3 calls play() after setMediaItems when the controller asked for
            // playback, so prepare paused here and let that command start it.
            playQueue(target, at, false);
            MediaItem item = mediaItemFor(target.get(at));
            return Futures.immediateFuture(new MediaSession.MediaItemsWithStartPosition(
                    Collections.singletonList(item), 0, startPositionMs));
        }
    }

    private List<Song> resolveSongs(List<MediaItem> mediaItems) {
        List<Song> songs = new ArrayList<>();
        for (MediaItem item : mediaItems) {
            Song song = songForMediaId(item.mediaId);
            if (song != null) songs.add(song);
        }
        return songs;
    }

    // ---------------------------------------------------------- Queue

    public void playQueue(List<Song> songs, int startIndex) {
        playQueue(songs, startIndex, true);
    }

    /** Replaces the queue; autoPlay=false prepares paused for a controller's play command. */
    private void playQueue(List<Song> songs, int startIndex, boolean autoPlay) {
        cancelCrossfade();
        queue.clear();
        queue.addAll(songs);
        queueDirty = true;
        index = queue.isEmpty() ? -1 : Math.max(0, Math.min(startIndex, queue.size() - 1));
        resetShuffleState();
        if (autoPlay) playCurrent();
        else playCurrent(false);
    }

    public void addToQueue(List<Song> songs) {
        queue.addAll(songs);
        queueDirty = true;
        if (index < 0 && !queue.isEmpty()) { index = 0; playCurrent(); }
        else { refreshWindow(); broadcast(); }
    }

    public void insertNext(Song song) {
        int at = (index < 0 ? 0 : index + 1);
        at = Math.min(at, queue.size());
        queue.add(at, song);
        queueDirty = true;
        shiftShuffleForInsert(at);
        refreshWindow();
        broadcast();
    }

    public void removeAt(int pos) {
        if (pos < 0 || pos >= queue.size()) return;
        boolean wasCurrent = pos == index;
        queue.remove(pos);
        queueDirty = true;
        removeShuffleIndex(pos);
        if (queue.isEmpty()) { index = -1; pause(); return; }
        if (pos < index) index--;
        else if (pos == index) index = Math.min(index, queue.size() - 1);
        if (wasCurrent) playCurrent();
        else { refreshWindow(); broadcast(); }
    }

    /** Batch removal for multi-select; plays the next surviving track if needed. */
    public void removeIds(Set<Long> ids) {
        if (ids == null || ids.isEmpty() || queue.isEmpty()) return;
        boolean removedCurrent = false;
        for (int i = queue.size() - 1; i >= 0; i--) {
            if (!ids.contains(queue.get(i).id)) continue;
            if (i == index) removedCurrent = true;
            queue.remove(i);
            queueDirty = true;
            removeShuffleIndex(i);
            if (i < index) index--;
        }
        if (queue.isEmpty()) { index = -1; pause(); return; }
        index = Math.max(0, Math.min(index, queue.size() - 1));
        if (removedCurrent) playCurrent();
        else { refreshWindow(); broadcast(); }
    }

    public void reorder(int from, int to) {
        if (from < 0 || to < 0 || from >= queue.size() || to >= queue.size() || from == to) return;
        Song moved = queue.remove(from);
        queue.add(to, moved);
        queueDirty = true;
        if (index == from) index = to;
        else if (from < index && to >= index) index--;
        else if (from > index && to <= index) index++;
        resetShuffleState();
        refreshWindow();
        broadcast();
    }

    public void playSongAt(int i) {
        if (i < 0 || i >= queue.size()) return;
        index = i;
        playCurrent();
    }

    // ------------------------------------------------------- Playback

    /** Builds the MediaItem for a track, including the metadata the system UI reads. */
    private MediaItem mediaItemFor(Song song) {
        MediaMetadata.Builder md = new MediaMetadata.Builder()
                .setTitle(song.title == null ? song.fileName : song.title)
                .setArtist(song.artist == null ? "<unknown>" : song.artist)
                .setAlbumArtist(song.albumArtistLabel())
                .setIsPlayable(true);
        if (song.album != null && !song.album.isEmpty()) md.setAlbumTitle(song.album);
        if (song.track > 0) md.setTrackNumber(song.track);
        if (song.disc > 0) md.setDiscNumber(song.disc);
        if (song.year > 0) md.setReleaseYear(song.year);
        if (song.durationMs > 0) md.setDurationMs(song.durationMs);
        Bitmap art = Art.get(this, song);
        if (art != null) {
            byte[] bytes = artworkBytes(song, art);
            if (bytes != null) {
                md.setArtworkData(bytes, MediaMetadata.PICTURE_TYPE_FRONT_COVER);
            }
        }
        MediaItem.Builder item = new MediaItem.Builder()
                .setUri(Uri.fromFile(new File(song.path)))
                .setMediaId(song.identity() == null ? "" : song.identity())
                .setMediaMetadata(md.build());
        if (song.isCue()) {
            item.setClippingConfiguration(new MediaItem.ClippingConfiguration.Builder()
                    .setStartPositionMs(song.cueStartMs)
                    .setEndPositionMs(song.cueEndMs)
                    .build());
        }
        return item.build();
    }

    /** JPEG bytes for the system media card, cached so track changes do not recompress. */
    private byte[] artworkBytes(Song song, Bitmap art) {
        if (song.path == null) return null;
        byte[] cached = artworkCache.get(song.path);
        if (cached != null) return cached;
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            art.compress(Bitmap.CompressFormat.JPEG, 85, out);
            byte[] bytes = out.toByteArray();
            artworkCache.put(song.path, bytes);
            return bytes;
        } catch (Exception ignored) {
            return null;
        }
    }

    private void playCurrent() {
        pendingSeekMs = 0;
        playCurrent(true);
    }

    /** Prepares the active track; autoPlay=false is used when restoring a saved session. */
    private void playCurrent(boolean autoPlay) {
        sleepFading = false;
        fadeScale = 1f;
        cancelCrossfade();
        if (index < 0 || index >= queue.size()) return;
        if (autoPlay) {
            resumeOnFocusGain = false;
            if (!requestFocus()) autoPlay = false;
        }
        final boolean shouldAutoPlay = autoPlay;
        Song song = queue.get(index);
        abStartMs = -1;
        abEndMs = -1;
        ensureTicker();
        if (pendingSeekMs == 0 && autoPlay && !song.isCue()) {
            int saved = bookmarkFor(song.path);
            if (saved > 1000 && (song.durationMs <= 0 || saved < song.durationMs - 1000)) {
                pendingSeekMs = saved;
            }
        }
        prepared = false;
        autoPlayOnReady = shouldAutoPlay;
        if (fx != null) { fx.release(); fx = null; }
        try {
            player.stop();
            pendingNextIndex = -1;
            if (windowMode()) {
                // Two-item window: ExoPlayer preloads the next track and joins them
                // gaplessly; the window slides when the transition fires.
                List<MediaItem> items = new ArrayList<>(2);
                items.add(mediaItemFor(song));
                pendingNextIndex = peekNextIndex();
                if (pendingNextIndex >= 0) items.add(mediaItemFor(queue.get(pendingNextIndex)));
                player.setMediaItems(items, 0, 0);
            } else {
                player.setMediaItem(mediaItemFor(song));
            }
            player.prepare();
        } catch (Exception e) {
            next(true);
        }
    }

    /** True when the player holds a gapless [current, next] window instead of one item. */
    private boolean windowMode() { return !crossfadeOn; }

    /**
     * Predicts the next queue index without consuming shuffle state. The index is
     * committed by markShuffleStarted() only when the track actually starts.
     */
    private int peekNextIndex() {
        if (queue.isEmpty() || index < 0) return -1;
        if (repeat == 2) return index; // gapless repeat-one
        if (sleepAtTrackEnd) return -1;
        if (shuffle && queue.size() > 1) {
            if (shuffleCursor >= 0 && shuffleCursor + 1 < shuffleHistory.size())
                return shuffleHistory.get(shuffleCursor + 1);
            List<Integer> candidates = new ArrayList<>();
            for (int i = 0; i < queue.size(); i++) if (i != index) candidates.add(i);
            if (candidates.isEmpty()) return -1;
            List<Integer> unplayed = new ArrayList<>();
            for (int i : candidates) if (!shufflePlayed.contains(i)) unplayed.add(i);
            if (!unplayed.isEmpty()) return unplayed.get(random.nextInt(unplayed.size()));
            if (repeat == 0) return -1;
            // A full round is complete; pick from everyone but leave the reset to
            // the real advance so history/back remains intact until the track starts.
            return candidates.get(random.nextInt(candidates.size()));
        }
        int n = index + 1;
        if (n < queue.size()) return n;
        return repeat == 0 ? -1 : 0;
    }

    /** Appends the next track when the player currently holds only the active item. */
    private void addWindowNext() {
        if (!windowMode() || player == null || !prepared) return;
        if (player.getMediaItemCount() != 1 || player.getCurrentMediaItemIndex() != 0) return;
        pendingNextIndex = peekNextIndex();
        if (pendingNextIndex < 0 || pendingNextIndex >= queue.size()) return;
        try { player.addMediaItem(mediaItemFor(queue.get(pendingNextIndex))); } catch (Exception ignored) {}
    }

    /** Keeps the window in sync after a queue edit without restarting playback. */
    private void refreshWindow() {
        if (!windowMode() || player == null || !prepared || index < 0 || index >= queue.size()) return;
        try {
            int current = player.getCurrentMediaItemIndex();
            int count = player.getMediaItemCount();
            if (count > current + 1) player.removeMediaItems(current + 1, count);
            if (current > 0) player.removeMediaItems(0, current);
            pendingNextIndex = -1;
            addWindowNext();
        } catch (Exception ignored) {}
    }

    /** Called when ExoPlayer moves to another item; updates queue state and slides the window. */
    private void onWindowTransition(int reason) {
        if (!windowMode() || !prepared) return;
        if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_PLAYLIST_CHANGED) return;

        int newIndex;
        if (reason == Player.MEDIA_ITEM_TRANSITION_REASON_SEEK) {
            MediaItem item = player.getCurrentMediaItem();
            Song picked = item == null ? null : songForMediaId(item.mediaId);
            newIndex = picked == null ? -1 : indexOfPath(queue, picked.path);
        } else {
            newIndex = pendingNextIndex;
        }
        if (newIndex < 0 || newIndex >= queue.size()) return;

        boolean repeatOne = repeat == 2 && newIndex == index;
        if (newIndex == index && !repeatOne) {
            // Caused by our own playlist edit; keep the window valid.
            refreshWindow();
            return;
        }

        index = newIndex;
        if (!repeatOne) {
            Song now = queue.get(index);
            abStartMs = -1;
            abEndMs = -1;
            history.record(now);
            markShuffleStarted();
            accent = Art.accent(Art.get(this, now));
            int saved = now.isCue() ? -1 : bookmarkFor(now.path);
            if (saved > 1000 && (now.durationMs <= 0 || saved < now.durationMs - 1000)) {
                try { player.seekTo(saved); } catch (Exception ignored) {}
            }
        }

        if (sleepAtTrackEnd) {
            sleepAtTrackEnd = false;
            try { player.pause(); player.seekTo(0); } catch (Exception ignored) {}
        }

        try {
            int current = player.getCurrentMediaItemIndex();
            if (current > 0) player.removeMediaItems(0, current);
            int count = player.getMediaItemCount();
            if (count > 1) player.removeMediaItems(1, count);
        } catch (Exception ignored) {}
        pendingNextIndex = -1;
        addWindowNext();
        applyVolume();
        applySpeed(player);
        showForegroundNotification();
        notifyWidget();
        broadcast();
    }

    private void maybeCrossfade() {
        if (!crossfadeOn || crossfading || !isPlaying() || !prepared || abActive()
                || repeat == 2 || sleepAtTrackEnd || sleepFading || queue.size() < 2) return;
        // An incoming player is already being prepared; recreating it every tick would
        // restart preparation and could keep the fade from ever starting.
        if (incoming != null) return;
        int dur = duration();
        int pos = position();
        if (dur <= 0 || pos < dur - fadeMs) return;
        int nextIndex = computeNextIndex(false, true);
        if (nextIndex < 0 || nextIndex == index) return;
        prepareIncoming(nextIndex);
    }

    private void prepareIncoming(int nextIndex) {
        try {
            if (incoming != null) { incoming.release(); incoming = null; }
            // Keep the listeners installed by newPlayer(): once the fade hands this
            // player over it becomes the active player and must keep advancing the
            // queue when its track ends. An error while it is still incoming only
            // abandons the crossfade.
            incomingPrepared = false;
            incomingIndex = nextIndex;
            incoming = newPlayer(false);
            Song incomingSong = queue.get(nextIndex);
            incoming.setMediaItem(mediaItemFor(incomingSong));
            incoming.prepare();
        } catch (Exception e) {
            cancelCrossfade();
        }
    }

    private void advanceCrossfade() {
        if (!crossfading || incoming == null || !incomingPrepared) return;
        if (!focusGranted) { cancelCrossfade(); return; }
        if (!isPlaying()) {
            // The outgoing track ended a moment before this tick could finish the fade.
            // Hand over to the incoming player that is already running instead of
            // dropping it, which would leave playback silent at the track boundary.
            finishCrossfade();
            return;
        }
        float f = Math.max(0f, Math.min(1f,
                (System.currentTimeMillis() - crossStart) / (float) fadeMs));
        float g1 = gain(current());
        float g2 = gain(incomingIndex >= 0 && incomingIndex < queue.size()
                ? queue.get(incomingIndex) : null);
        // Equal-power curve: avoids the ~3 dB dip of a linear amplitude crossfade.
        double angle = f * Math.PI / 2.0;
        float v1 = clamp((float) (volume * fadeScale * g1 * Math.cos(angle)));
        float v2 = clamp((float) (volume * fadeScale * g2 * Math.sin(angle)));
        try { player.setVolume(v1); incoming.setVolume(v2); } catch (Exception ignored) {}
        if (f >= 1f) finishCrossfade();
    }

    private void finishCrossfade() {
        ExoPlayer old = player;
        ExoPlayer next = incoming;
        if (next == null) { crossfading = false; return; }
        player = next;
        session.setPlayer(new SessionPlayer(next));
        mixer = incomingMixer;
        eqProcessor = incomingEq;
        incomingMixer = null;
        incomingEq = null;
        incoming = null;
        index = incomingIndex;
        Song now = current();
        if (now != null) history.record(now);
        markShuffleStarted();
        prepared = true;
        incomingPrepared = false;
        crossfading = false;
        try { old.release(); } catch (Exception ignored) {}
        pendingNextIndex = -1;
        if (fx != null) { fx.release(); fx = null; }
        fx = incomingFx;
        incomingFx = null;
        applyFx(fx, now);
        applySpeed(player);
        applyVolume();
        accent = Art.accent(Art.get(this, current()));
        showForegroundNotification();
        notifyWidget();
        broadcast();
    }

    private void cancelCrossfade() {
        if (incoming != null) {
            try { incoming.release(); } catch (Exception ignored) {}
        }
        if (incomingFx != null) { incomingFx.release(); incomingFx = null; }
        incoming = null;
        incomingMixer = null;
        incomingEq = null;
        incomingPrepared = false;
        crossfading = false;
        incomingIndex = -1;
        applyVolume();
    }

    private int computeNextIndex(boolean byUser, boolean forCrossfade) {
        if (queue.isEmpty()) return -1;
        if (shuffle && queue.size() > 1) {
            // After going back, retrace the same shuffled path before branching.
            if (shuffleCursor >= 0 && shuffleCursor + 1 < shuffleHistory.size())
                return shuffleHistory.get(shuffleCursor + 1);
            List<Integer> candidates = new ArrayList<>();
            for (int i = 0; i < queue.size(); i++)
                if (i != index && !shufflePlayed.contains(i)) candidates.add(i);
            if (candidates.isEmpty()) {
                if (repeat == 0) return -1;
                // A full round is done: start a fresh shuffle anchored on the
                // current track so it is not replayed immediately.
                shufflePlayed.clear();
                shufflePlayed.add(index);
                shuffleHistory.clear();
                shuffleHistory.add(index);
                shuffleCursor = 0;
                for (int i = 0; i < queue.size(); i++)
                    if (i != index) candidates.add(i);
            }
            if (candidates.isEmpty()) return -1;
            return candidates.get(random.nextInt(candidates.size()));
        }
        int n = index + 1;
        if (n >= queue.size()) {
            if (repeat == 0) {
                // No wrap when repeat is off. Manual next rewinds; crossfade and
                // auto-advance stop instead of looping the queue.
                if (forCrossfade) return -1;
                return byUser ? index : -1;
            }
            return 0;
        }
        return n;
    }

    public void next(boolean byUser) {
        if (queue.isEmpty()) return;
        cancelCrossfade();
        if (repeat == 2 && !byUser) { seek(0); if (!isPlaying()) play(); return; }
        int n = computeNextIndex(byUser, false);
        if (n < 0) {
            // End of the queue: actually stop the audio, not just the session state.
            pause();
            return;
        }
        if (n == index && repeat == 0 && byUser) { seek(0); return; }
        index = n;
        playCurrent();
    }

    public void prev() {
        if (queue.isEmpty()) return;
        if (position() > 3000) { seek(0); return; }
        cancelCrossfade();
        if (shuffle) {
            if (shuffleCursor > 0) {
                shuffleCursor--;
                index = shuffleHistory.get(shuffleCursor);
                playCurrent();
            } else {
                seek(0);
            }
            return;
        }
        index = (index - 1 + queue.size()) % queue.size();
        playCurrent();
    }

    /** Clears shuffle memory and anchors it on the current track. */
    private void resetShuffleState() {
        shufflePlayed.clear();
        shuffleHistory.clear();
        shuffleCursor = -1;
        if (index >= 0 && index < queue.size()) {
            shufflePlayed.add(index);
            shuffleHistory.add(index);
            shuffleCursor = 0;
        }
    }

    /** Records the track that actually started, keeping shuffle back/forward intact. */
    private void markShuffleStarted() {
        if (!shuffle || index < 0) return;
        if (shuffleCursor >= 0 && shuffleCursor < shuffleHistory.size()
                && shuffleHistory.get(shuffleCursor) == index) {
            shufflePlayed.add(index);
            return;
        }
        if (shuffleCursor + 1 < shuffleHistory.size()
                && shuffleHistory.get(shuffleCursor + 1) == index) {
            shuffleCursor++;
            shufflePlayed.add(index);
            return;
        }
        while (shuffleHistory.size() > shuffleCursor + 1)
            shuffleHistory.remove(shuffleHistory.size() - 1);
        shuffleHistory.add(index);
        shuffleCursor = shuffleHistory.size() - 1;
        shufflePlayed.add(index);
    }

    private void shiftShuffleForInsert(int at) {
        if (!shuffle) return;
        Set<Integer> played = new HashSet<>();
        for (int i : shufflePlayed) played.add(i >= at ? i + 1 : i);
        shufflePlayed.clear();
        shufflePlayed.addAll(played);
        for (int i = 0; i < shuffleHistory.size(); i++)
            if (shuffleHistory.get(i) >= at)
                shuffleHistory.set(i, shuffleHistory.get(i) + 1);
    }

    private void removeShuffleIndex(int at) {
        if (!shuffle) return;
        shufflePlayed.remove(at);
        Set<Integer> played = new HashSet<>();
        for (int i : shufflePlayed) played.add(i > at ? i - 1 : i);
        shufflePlayed.clear();
        shufflePlayed.addAll(played);
        for (int i = shuffleHistory.size() - 1; i >= 0; i--) {
            int v = shuffleHistory.get(i);
            if (v == at) {
                shuffleHistory.remove(i);
                if (shuffleCursor >= i) shuffleCursor--;
            } else if (v > at) {
                shuffleHistory.set(i, v - 1);
            }
        }
        if (shuffleCursor < 0 && !shuffleHistory.isEmpty()) shuffleCursor = 0;
        if (shuffleCursor >= shuffleHistory.size()) shuffleCursor = shuffleHistory.size() - 1;
    }

    public void toggle() { if (isPlaying()) pause(); else play(); }

    public void play() {
        stopFocusMonitor();
        clearSilentFocus();
        resumeOnFocusGain = false;
        sleepFading = false;
        fadeScale = 1f;
        if (index < 0 && !queue.isEmpty()) index = 0;
        if (index < 0) return;
        if (!isPlaying()) {
            if (!requestFocus()) return;
            if (prepared) {
                try {
                    applyVolume();
                    if (windowMode()) addWindowNext();
                    lastPlayCallMs = System.currentTimeMillis();
                    player.play();
                    applySpeed(player);
                    history.touch(current());
                } catch (Exception e) { playCurrent(); return; }
            } else { playCurrent(); return; }
        }
        if (!wakeLock.isHeld()) wakeLock.acquire(10 * 60 * 1000L);
        ensureTicker();
        showForegroundNotification();
        notifyWidget();
        broadcast();
    }

    public void pause() {
        stopFocusMonitor();
        clearSilentFocus();
        resumeOnFocusGain = false;
        sleepFading = false;
        cancelCrossfade();
        try { if (player != null) player.pause(); } catch (Exception ignored) {}
        if (wakeLock.isHeld()) wakeLock.release();
        stopForeground(false);
        NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
        nm.notify(NOTIFICATION_ID, notification());
        notifyWidget();
        saveState();
        broadcast();
        if (!needsTicker()) {
            handler.removeCallbacks(tick);
            tickerRunning = false;
        }
    }

    public void seek(int ms) {
        cancelCrossfade();
        if (!prepared) return;
        try {
            long duration = player.getDuration();
            long target = duration > 0 ? Math.min(ms, duration) : ms;
            player.seekTo(Math.max(0, target));
        } catch (Exception ignored) {}
        broadcast();
    }

    // --------------------------------------------------------- Extras

    public void setShuffle(boolean value) {
        shuffle = value;
        prefs.edit().putBoolean("shuffle", value).apply();
        resetShuffleState();
        refreshWindow();
        broadcast();
    }
    public void cycleRepeat() {
        repeat = (repeat + 1) % 3;
        refreshWindow();
        broadcast();
    }
    public void setSpeed(float value) {
        speed = value;
        if (isPlaying()) applySpeed(player);
        broadcast();
    }

    private void applySpeed(ExoPlayer mp) {
        if (mp == null) return;
        try { mp.setPlaybackSpeed(speed); } catch (Exception ignored) {}
    }

    public void setSleepTimer(long minutes) {
        sleepAtTrackEnd = false;
        sleepFading = false;
        fadeScale = 1f;
        sleepUntil = minutes <= 0 ? 0 : System.currentTimeMillis() + minutes * 60_000L;
        if (sleepUntil > 0) ensureTicker();
        refreshWindow();
        applyVolume();
        broadcast();
        refreshNotification();
    }

    /** Stops after the current track finishes instead of starting the next one. */
    public void setSleepAtTrackEnd(boolean value) {
        sleepAtTrackEnd = value;
        if (value) {
            sleepUntil = 0;
            sleepFading = false;
            fadeScale = 1f;
            applyVolume();
        }
        refreshWindow();
        broadcast();
        refreshNotification();
    }

    private void refreshNotification() {
        try {
            NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
            if (nm != null) nm.notify(NOTIFICATION_ID, notification());
        } catch (Exception ignored) {}
    }

    public boolean sleepAtTrackEnd() { return sleepAtTrackEnd; }

    public void setVolume(float value) {
        volume = Math.max(0f, Math.min(1f, value));
        prefs.edit().putFloat("volume", volume).apply();
        applyVolume();
        broadcast();
    }

    public void setBalance(float value) {
        balance = Math.max(0f, Math.min(1f, value));
        prefs.edit().putFloat("balance", balance).apply();
        applyVolume();
        broadcast();
    }

    public void setCrossfade(boolean on) {
        boolean was = crossfadeOn;
        crossfadeOn = on;
        prefs.edit().putBoolean("crossfade", on).apply();
        if (!on) {
            cancelCrossfade();
            if (was && prepared && player != null) {
                // Keep the current track playing and append the next one so the
                // switch to gapless mode does not need a restart.
                try {
                    int current = player.getCurrentMediaItemIndex();
                    int count = player.getMediaItemCount();
                    if (count > current + 1) player.removeMediaItems(current + 1, count);
                    if (current > 0) player.removeMediaItems(0, current);
                    pendingNextIndex = -1;
                    addWindowNext();
                } catch (Exception ignored) {}
            }
        } else if (!was && prepared && player != null) {
            // Crossfade owns the boundary again; drop the preloaded item.
            try {
                int current = player.getCurrentMediaItemIndex();
                int count = player.getMediaItemCount();
                if (count > current + 1) player.removeMediaItems(current + 1, count);
                if (current > 0) player.removeMediaItems(0, current);
            } catch (Exception ignored) {}
            pendingNextIndex = -1;
        }
        broadcast();
    }

    public void setReplayGain(boolean on) {
        replayGainOn = on;
        prefs.edit().putBoolean("replaygain", on).apply();
        applyVolume();
        broadcast();
    }

    public void setReplayGainAlbumMode(boolean album) {
        replayGainAlbum = album;
        prefs.edit().putBoolean("rg_album", album).apply();
        applyVolume();
        broadcast();
    }

    public void setFadeSeconds(int seconds) {
        fadeMs = Math.max(1, Math.min(20, seconds)) * 1000;
        prefs.edit().putInt("fade_ms", fadeMs).apply();
        broadcast();
    }

    private float gain(Song song) {
        if (song == null) return 1f;
        return replayGainOn ? ReplayGain.volume(song.path, replayGainAlbum) : 1f;
    }

    private static float clamp(float v) { return Math.max(0f, Math.min(1f, v)); }

    private void applyVolume() {
        if (player == null) return;
        // Media3's volume is a single gain; the stereo balance is applied to the PCM
        // stream by BalanceProcessor, so update it here alongside the gain.
        float v = clamp(volume * fadeScale * gain(current()) * (ducked ? 0.25f : 1f));
        try { player.setVolume(v); } catch (Exception ignored) {}
        if (mixer != null) mixer.setChannel(balance, crossfeed, mono, channelSwap);
        if (incomingMixer != null) incomingMixer.setChannel(balance, crossfeed, mono, channelSwap);
        applyFx(fx, current());
        applyFx(incomingFx, incomingSong());
    }

    private Song incomingSong() {
        return incomingIndex >= 0 && incomingIndex < queue.size() ? queue.get(incomingIndex) : null;
    }

    private AudioFx createFx(ExoPlayer mp) {
        try {
            int session = mp.getAudioSessionId();
            if (session <= 0) return null;
            return new AudioFx(session);
        } catch (Exception ignored) {
            return null;
        }
    }

    /** Applies bass/loudness plus the peak-safe ReplayGain boost for one track. */
    private void applyFx(AudioFx target, Song song) {
        if (target == null) return;
        int boost = replayGainOn && song != null
                ? ReplayGain.boostMilliBel(song.path, replayGainAlbum) : 0;
        target.apply(bassStrength, loudnessMb + boost);
    }

    private void persistEq() {
        StringBuilder sb = new StringBuilder();
        for (float gain : eqGains) {
            if (sb.length() > 0) sb.append(',');
            sb.append(gain);
        }
        prefs.edit()
                .putBoolean("eq_enabled", eqCustomEnabled)
                .putBoolean("eq_parametric", eqParametric)
                .putString("eq_gains", sb.toString())
                .putString("eq_bands", ParametricEq.toJson(eqBands))
                .putString("eq_profile_name", eqProfileName == null ? "" : eqProfileName)
                .putFloat("preamp_db", preampDb)
                .putBoolean("limiter", limiterOn)
                .apply();
    }

    private void applyEq() {
        if (eqProcessor != null) {
            eqProcessor.setSettings(eqCustomEnabled, eqGains, preampDb, limiterOn);
            eqProcessor.setParametric(eqParametric, eqBands);
        }
        if (incomingEq != null) {
            incomingEq.setSettings(eqCustomEnabled, eqGains, preampDb, limiterOn);
            incomingEq.setParametric(eqParametric, eqBands);
        }
    }

    public boolean bassBoostAvailable() { return fx != null && fx.bass != null; }
    public boolean loudnessAvailable() { return fx != null && fx.loud != null; }
    public int bassStrength() { return bassStrength; }
    public int loudnessBoost() { return loudnessMb; }

    public boolean eqEnabled() { return eqCustomEnabled; }
    public boolean eqParametric() { return eqParametric; }
    public List<ParametricEq.Band> eqBands() { return new ArrayList<>(eqBands); }
    public String eqProfileName() {
        return eqProfileName == null || eqProfileName.isEmpty() ? null : eqProfileName;
    }
    public void setEqProfileName(String name) {
        eqProfileName = name == null || name.trim().isEmpty() ? null : name.trim();
        persistEq();
        broadcast();
    }
    public float[] eqGains() { return eqGains.clone(); }
    public float preampDb() { return preampDb; }
    public boolean limiter() { return limiterOn; }
    public float crossfeed() { return crossfeed; }
    public boolean mono() { return mono; }
    public boolean channelSwap() { return channelSwap; }
    public boolean skipSilence() { return skipSilence; }

    public void setEqEnabled(boolean on) {
        eqCustomEnabled = on;
        persistEq();
        applyEq();
        broadcast();
    }

    public void setEqBand(int band, float db) {
        if (band < 0 || band >= eqGains.length) return;
        eqGains[band] = Math.max(-12f, Math.min(12f, db));
        persistEq();
        applyEq();
        broadcast();
    }

    public void setEqGains(float[] gains) {
        if (gains == null) return;
        for (int i = 0; i < eqGains.length; i++) {
            eqGains[i] = i < gains.length ? Math.max(-12f, Math.min(12f, gains[i])) : 0f;
        }
        persistEq();
        applyEq();
        broadcast();
    }

    public void setEqParametric(boolean on) {
        eqParametric = on;
        persistEq();
        applyEq();
        broadcast();
    }

    public void setEqBands(List<ParametricEq.Band> bands) {
        eqBands = bands == null ? new ArrayList<>() : new ArrayList<>(bands);
        persistEq();
        applyEq();
        broadcast();
    }

    public void setPreamp(float db) {
        preampDb = Math.max(-24f, Math.min(24f, db));
        persistEq();
        applyEq();
        broadcast();
    }

    public void setLimiter(boolean on) {
        limiterOn = on;
        persistEq();
        applyEq();
        broadcast();
    }

    public void setCrossfeed(float value) {
        crossfeed = Math.max(0f, Math.min(0.3f, value));
        prefs.edit().putFloat("crossfeed", crossfeed).apply();
        applyVolume();
        broadcast();
    }

    public void setMono(boolean on) {
        mono = on;
        prefs.edit().putBoolean("mono", on).apply();
        applyVolume();
        broadcast();
    }

    public void setChannelSwap(boolean on) {
        channelSwap = on;
        prefs.edit().putBoolean("swap", on).apply();
        applyVolume();
        broadcast();
    }

    public void setSkipSilence(boolean on) {
        skipSilence = on;
        prefs.edit().putBoolean("skip_silence", on).apply();
        try { if (player != null) player.setSkipSilenceEnabled(on); } catch (Exception ignored) {}
        try { if (incoming != null) incoming.setSkipSilenceEnabled(on); } catch (Exception ignored) {}
        broadcast();
    }

    public void setBassStrength(int strength) {
        bassStrength = Math.max(0, Math.min(1000, strength));
        prefs.edit().putInt("bass_strength", bassStrength).apply();
        applyFx(fx, current());
        applyFx(incomingFx, incomingSong());
        broadcast();
    }

    public void setLoudnessBoost(int boostMb) {
        loudnessMb = Math.max(0, Math.min(1200, boostMb));
        prefs.edit().putInt("loudness_mb", loudnessMb).apply();
        applyFx(fx, current());
        applyFx(incomingFx, incomingSong());
        broadcast();
    }

    // ------------------------------------------------------- A-B repeat

    public void setABStart() {
        abStartMs = Math.max(0, position());
        abEndMs = -1;
        broadcast();
    }

    public void setABEndAndLoop() {
        int p = position();
        if (abStartMs >= 0 && p > abStartMs + 500) {
            abEndMs = p;
            seek(abStartMs);
        }
        broadcast();
    }

    public void clearAB() {
        abStartMs = -1;
        abEndMs = -1;
        broadcast();
    }

    public boolean abActive() { return abStartMs >= 0 && abEndMs > abStartMs; }
    public int abStartMs() { return abStartMs; }
    public int abEndMs() { return abEndMs; }

    // -------------------------------------------------------- Bookmarks

    public void saveBookmark() {
        Song s = current();
        if (s == null || s.path == null || s.isCue()) return;
        bookmarks.put(s.path, Math.max(0, position()));
        persistBookmarks();
        broadcast();
    }

    public void clearBookmark() {
        Song s = current();
        if (s == null || s.path == null || s.isCue()) return;
        bookmarks.remove(s.path);
        persistBookmarks();
        broadcast();
    }

    public boolean hasBookmark() {
        Song s = current();
        return s != null && s.path != null && !s.isCue() && bookmarks.containsKey(s.path);
    }

    public int bookmarkFor(String path) {
        Integer value = path == null ? null : bookmarks.get(path);
        return value == null ? -1 : value;
    }

    private void persistBookmarks() {
        try {
            JSONObject out = new JSONObject();
            for (Map.Entry<String, Integer> entry : bookmarks.entrySet()) {
                out.put(entry.getKey(), entry.getValue());
            }
            prefs.edit().putString("bookmarks", out.toString()).apply();
        } catch (Exception ignored) {}
    }

    // --------------------------------------------------------- State

    public Song current() { return index >= 0 && index < queue.size() ? queue.get(index) : null; }
    public int currentIndex() { return index; }
    public List<Song> queue() { return queue; }
    public boolean isPlaying() { try { return player != null && player.isPlaying(); } catch (Exception e) { return false; } }
    public int position() {
        if (!prepared) return 0;
        try {
            long p = player.getCurrentPosition();
            return p < 0 ? 0 : (int) p;
        } catch (Exception e) { return 0; }
    }
    public int duration() {
        if (!prepared) return 0;
        try {
            long d = player.getDuration();
            return d <= 0 ? 0 : (int) d;
        } catch (Exception e) { return 0; }
    }
    public boolean shuffle() { return shuffle; }
    public int repeat() { return repeat; }
    public float speed() { return speed; }
    public float volume() { return volume; }
    public float balance() { return balance; }
    public boolean crossfade() { return crossfadeOn; }
    public boolean replayGain() { return replayGainOn; }
    public boolean duckPrompts() { return duckPrompts; }
    public boolean resumeAfterLoss() { return resumeAfterLossPref; }

    public void setResumeAfterLoss(boolean on) {
        resumeAfterLossPref = on;
        prefs.edit().putBoolean("resume_after_loss", on).apply();
        if (!on) stopFocusMonitor();
        broadcast();
    }

    public void setDuckPrompts(boolean on) {
        duckPrompts = on;
        prefs.edit().putBoolean("duck_prompts", on).apply();
        if (!on && ducked) {
            ducked = false;
            applyVolume();
        }
        broadcast();
    }
    public boolean replayGainAlbumMode() { return replayGainAlbum; }
    public int fadeSeconds() { return fadeMs / 1000; }
    public boolean crossfading() { return crossfading; }
    public int accentColor() { return accent; }
    public long sleepRemaining() { return sleepUntil == 0 ? 0 : Math.max(0, sleepUntil - System.currentTimeMillis()); }
    public Lyrics lyrics() { lyrics = Lyrics.forSong(current()); return lyrics; }

    // ---------------------------------------------------- Session persistence

    /** Called by the Activity when it stops, in case the process is killed without onDestroy. */
    public void saveStateNow() {
        saveState();
    }

    /** Position broadcasts only matter while the library screen can receive them. */
    public void setUiVisible(boolean visible) {
        uiVisible = visible;
        if (visible) broadcast();
    }

    private void saveState() {
        if (prefs == null) return;
        lastStateSaveMs = System.currentTimeMillis();
        try {
            SharedPreferences.Editor editor = prefs.edit();
            if (queueDirty) {
                JSONArray arr = new JSONArray();
                for (Song s : queue) {
                    JSONObject o = new JSONObject();
                    o.put("id", s.id);
                    o.put("title", text(s.title));
                    o.put("artist", text(s.artist));
                    o.put("album", text(s.album));
                    o.put("album_artist", text(s.albumArtist));
                    o.put("path", text(s.path));
                    o.put("duration", s.durationMs);
                    o.put("track", s.track);
                    o.put("disc", s.disc);
                    o.put("year", s.year);
                    o.put("added", s.dateAddedMs);
                    o.put("cue_start", s.cueStartMs);
                    o.put("cue_end", s.cueEndMs);
                    o.put("cue_key", text(s.cueKey));
                    arr.put(o);
                }
                editor.putString("session_queue", arr.toString());
                queueDirty = false;
            }
            editor.putInt("session_index", index)
                    .putInt("session_position", position())
                    .putBoolean("shuffle", shuffle)
                    .putInt("repeat", repeat)
                    .putFloat("speed", speed)
                    .putLong("sleep_remaining", sleepRemaining())
                    .apply();
        } catch (Exception ignored) {
        }
    }

    private void restoreState() {
        shuffle = prefs.getBoolean("shuffle", false);
        repeat = prefs.getInt("repeat", 0) % 3;
        if (repeat < 0) repeat = 0;
        speed = prefs.getFloat("speed", 1f);
        long remaining = prefs.getLong("sleep_remaining", 0L);
        if (remaining > 0) sleepUntil = System.currentTimeMillis() + remaining;

        String raw = prefs.getString("session_queue", "");
        if (raw == null || raw.isEmpty()) return;
        try {
            JSONArray arr = new JSONArray(raw);
            List<Song> restored = new ArrayList<>();
            for (int i = 0; i < arr.length(); i++) {
                JSONObject o = arr.getJSONObject(i);
                String path = o.optString("path", "");
                if (path.isEmpty()) continue;
                String cueKey = o.optString("cue_key", "");
                restored.add(new Song(
                        o.optLong("id", -1L),
                        o.optString("title", ""),
                        o.optString("artist", "<unknown>"),
                        o.optString("album", ""),
                        o.optString("album_artist", ""),
                        path,
                        o.optLong("duration", 0L),
                        o.optInt("track", 0),
                        o.optInt("disc", 0),
                        o.optInt("year", 0),
                        o.optLong("added", 0L),
                        o.optLong("cue_start", -1L),
                        o.optLong("cue_end", -1L),
                        cueKey.isEmpty() ? null : cueKey));
            }
            if (restored.isEmpty()) return;
            final int savedIndex = Math.max(0,
                    Math.min(prefs.getInt("session_index", 0), restored.size() - 1));
            Song savedCurrent = restored.get(savedIndex);

            // Repair moved/renamed files by filename; drop anything still missing.
            List<Song> repaired = new ArrayList<>();
            Map<String, Song> byName = null;
            for (Song s : restored) {
                File file = s.path == null ? null : new File(s.path);
                if (file != null && file.isFile()) {
                    repaired.add(s);
                    continue;
                }
                if (byName == null) {
                    byName = new HashMap<>();
                    try {
                        Set<String> excluded = excludedFolders();
                        for (Song lib : Library.exclude(Library.loadBasic(this), excluded)) {
                            if (lib.fileName != null) byName.putIfAbsent(lib.fileName, lib);
                        }
                    } catch (Exception ignored) {}
                }
                Song match = s.fileName == null ? null : byName.get(s.fileName);
                if (match != null) repaired.add(match);
            }
            if (repaired.isEmpty()) return;

            int newIndex = 0;
            for (int i = 0; i < repaired.size(); i++) {
                Song s = repaired.get(i);
                if (savedCurrent.path != null && savedCurrent.path.equals(s.path)) {
                    newIndex = i;
                    break;
                }
                if (savedCurrent.fileName != null && savedCurrent.fileName.equals(s.fileName)) {
                    newIndex = i;
                }
            }
            queue.addAll(repaired);
            queueDirty = false;
            index = Math.max(0, Math.min(newIndex, queue.size() - 1));
            resetShuffleState();
            pendingSeekMs = Math.max(0, prefs.getInt("session_position", 0));
            // Prepare without starting: playback resumes only when the user presses play.
            playCurrent(false);
        } catch (Exception ignored) {
        }
    }

    private static String text(String value) {
        return value == null ? "" : value;
    }

    private void broadcast() {
        if (System.currentTimeMillis() - lastStateSaveMs > 10000) saveState();
        // Nobody listened to these while the library screen was in the background.
        if (!uiVisible) return;
        Intent i = new Intent(UPDATE).setPackage(getPackageName());
        i.putExtra("playing", isPlaying());
        i.putExtra("position", position());
        i.putExtra("duration", duration());
        i.putExtra("index", index);
        i.putExtra("shuffle", shuffle);
        i.putExtra("repeat", repeat);
        i.putExtra(EXTRA_ACCENT, accent);
        i.putExtra("crossfading", crossfading);
        sendBroadcast(i);
    }

    void notifyWidget() {
        if (!MusicWidget.hasWidgets(this)) return;
        Song s = current();
        try {
            MusicWidget.refreshAsync(this, s,
                    s == null ? "The music player" : s.title,
                    s == null ? "Nothing selected" : s.artist, isPlaying(), accent,
                    position(), duration());
        } catch (Exception ignored) {}
    }

    private PendingIntent servicePi(String action) {
        return PendingIntent.getService(this, action.hashCode(),
                new Intent(this, MusicService.class).setAction(action),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
    }

    /** Never let a refused foreground restart take playback down with it. */
    private void showForegroundNotification() {
        try {
            startForeground(NOTIFICATION_ID, notification());
        } catch (Exception e) {
            try {
                NotificationManager nm = (NotificationManager) getSystemService(NOTIFICATION_SERVICE);
                if (nm != null) nm.notify(NOTIFICATION_ID, notification());
            } catch (Exception ignored) {}
        }
    }

    private Notification notification() {
        Song s = current();
        String title = s == null ? "The music player" : s.title == null ? s.fileName : s.title;
        String sub = s == null ? "Ready to play" : s.artist == null ? "<unknown>" : s.artist;
        long sleep = sleepRemaining();
        if (sleep > 0) {
            sub = sub + " · Sleep " + Math.max(1, Math.round(sleep / 60000.0)) + "m";
        }
        Notification.Builder b = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O
                ? new Notification.Builder(this, CHANNEL)
                : new Notification.Builder(this);
        b.setContentTitle(title)
                .setContentText(sub)
                .setSmallIcon(R.drawable.ic_note)
                .setContentIntent(PendingIntent.getActivity(this, 0,
                        new Intent(this, MainActivity.class),
                        PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT))
                .setOnlyAlertOnce(true)
                .setShowWhen(false)
                .setCategory(Notification.CATEGORY_TRANSPORT)
                .setVisibility(Notification.VISIBILITY_PUBLIC)
                .setColor(accent == 0 ? 0xFF22D3EE : accent)
                .setOngoing(isPlaying());
        Bitmap art = s == null ? null : Art.get(this, s);
        if (art != null) b.setLargeIcon(art);
        if (s != null && s.album != null && !s.album.trim().isEmpty())
            b.setSubText(s.album);

        b.addAction(new Notification.Action.Builder(android.R.drawable.ic_media_previous,
                "Previous", servicePi(ACTION_PREV)).build());
        b.addAction(new Notification.Action.Builder(
                isPlaying() ? android.R.drawable.ic_media_pause : android.R.drawable.ic_media_play,
                isPlaying() ? "Pause" : "Play", servicePi(ACTION_TOGGLE)).build());
        b.addAction(new Notification.Action.Builder(android.R.drawable.ic_media_next,
                "Next", servicePi(ACTION_NEXT)).build());
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.LOLLIPOP) {
            b.setStyle(new Notification.MediaStyle()
                    .setMediaSession(session.getPlatformToken())
                    .setShowActionsInCompactView(0, 1, 2));
        }
        return b.build();
    }

    @Override public void onDestroy() {
        saveState();
        handler.removeCallbacks(tick);
        stopFocusMonitor();
        clearSilentFocus();
        unregisterPlaybackWatcher();
        unregisterAudioWatchers();
        cancelCrossfade();
        try { session.release(); } catch (Exception ignored) {}
        try { player.stop(); player.release(); } catch (Exception ignored) {}
        if (fx != null) { fx.release(); fx = null; }
        if (incomingFx != null) { incomingFx.release(); incomingFx = null; }
        if (wakeLock != null && wakeLock.isHeld()) wakeLock.release();
        abandonFocus();
        persistBookmarks();
        super.onDestroy();
    }
}
