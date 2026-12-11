package com.themusicplayer.app;

import android.Manifest;
import android.animation.ArgbEvaluator;
import android.animation.ValueAnimator;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.BroadcastReceiver;
import android.content.ComponentName;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.IntentFilter;
import android.content.ServiceConnection;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.content.res.ColorStateList;
import android.content.res.Configuration;
import android.database.ContentObserver;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.RenderEffect;
import android.graphics.Shader;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.ColorDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.LayerDrawable;
import android.app.PendingIntent;
import android.appwidget.AppWidgetManager;
import android.content.ContentValues;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.provider.MediaStore;
import android.provider.OpenableColumns;
import android.text.Editable;
import android.text.SpannableString;
import android.text.Spanned;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.text.format.DateUtils;
import android.text.style.ForegroundColorSpan;
import android.view.Gravity;
import android.view.Menu;
import android.view.SubMenu;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.WindowManager;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.BaseAdapter;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.GridView;
import android.widget.HorizontalScrollView;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.PopupMenu;
import android.widget.ScrollView;
import android.widget.SeekBar;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;
import android.window.OnBackInvokedCallback;
import android.window.OnBackInvokedDispatcher;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Translucent, animated music player UI. */
public class MainActivity extends Activity {

    private static final int REQ_PERMISSIONS = 7;
    private static final int REQ_EXPORT = 11;
    private static final int REQ_IMPORT = 12;
    private static final int REQ_EXPORT_M3U = 13;
    private static final int REQ_IMPORT_M3U = 14;
    private static final int REQ_ART_TREE = 15;
    private static final int REQ_AUTOEQ = 17;
    private static final String[] SORT_NAMES = {"Title", "Artist", "Album", "Duration", "Folder"};
    private static final String[] TABS = {"Songs", "Albums", "Artists", "Genres", "Folders",
            "Playlists", "Queue", "Favorites", "Recent", "Top", "Smart", "Lyrics", "History"};
    private static final String[] SMART_MODES = {"Never played", "Added this month", "Top 100"};

    private MusicService service;
    private final List<Song> allSongs = new ArrayList<>();
    private final List<Song> viewSongs = new ArrayList<>();
    private SongListAdapter listAdapter;
    private AlbumGridAdapter gridAdapter;

    private AmbientBackground ambient;
    private VisualizerView visualizer;
    private LinearLayout content, miniPlayer;
    private FrameLayout browseArea, playerOverlay, settingsOverlay;
    private ScrollView settingsScroll;
    private LinearLayout settingsContent;
    private int settingsScrollY;
    private ListView list;
    private GridView grid;
    private TextView emptyView;
    private HorizontalScrollView tabScroller;
    private TextView lyricsPane, miniTitle, miniSub;
    private ScrollView lyricsScroll;
    private EditText searchBox;
    private TextView playlistPicker, genrePicker, folderPicker, smartPicker, gridToggle, playButton, miniPlay;
    private TextView trackCountLabel;
    private TextView sortButton, shuffleButton, repeatButton, crossfadeButton, visualizerButton;
    private TextView fullTitle, fullArtist, fullElapsed, fullTotal, fullLyrics;
    private SeekBar fullSeek;
    private ImageView miniArt, fullArt, blurredArt, backdropArt;
    private View miniProgress;
    private View crtOverlay;
    private final List<TextView> tabChips = new ArrayList<>();
    private String artPathKey = "";
    private ValueAnimator accentAnimator;
    private boolean visualizerOn = false;
    private int sortIndex = 0;
    private int currentAccent = Theme.baseAccent();

    private Playlists playlists;
    private History history;
    private Favorites favorites;
    private SmartPlaylists smartPlaylists;
    private EqProfiles eqProfiles;
    private SharedPreferences settings;
    private String tab = "Songs";
    private String smartMode = "Never played";
    private boolean gridMode = false;
    private boolean userSeeking = false;
    private long lastLrcIndex = -2;
    private long highlightedId = -2;
    private int highlightedAccent = 0;
    private boolean animateItems = true;
    private boolean rebuilding = false;
    private boolean uiRestored = false;
    private int dragFrom = -1;
    private int dragStartY = 0;
    private LinearLayout paramEditorBox;
    private AlertDialog paramEditorDialog;

    private boolean selecting = false;
    private final Set<Long> selectedIds = new LinkedHashSet<>();
    private LinearLayout selectionBar;
    private TextView selectionCount, selectionRemove, favoriteButton, selectionFavoriteButton;
    private List<Song> pendingExportSongs;
    private Object backCallback;

    private final Map<String, Integer> playCounts = new HashMap<>();
    private final Map<String, Long> lastPlayedMs = new HashMap<>();

    private final Handler searchHandler = new Handler(Looper.getMainLooper());
    private final Runnable applySearch = this::rebuild;
    private final Map<String, Integer> albumTrackCounts = new HashMap<>();
    private final Map<String, Integer> artistTrackCounts = new HashMap<>();
    private final Map<String, Integer> artistAlbumCounts = new HashMap<>();
    private final Set<Integer> animatedRows = new HashSet<>();
    private Drawable placeholderArt;
    private int placeholderTheme = -1;

    private final ExecutorService artLoader = Executors.newFixedThreadPool(2);
    private final ExecutorService libraryLoader = Executors.newSingleThreadExecutor();
    private boolean libraryLoading;
    private boolean libraryReloadQueued;
    private final Handler refreshHandler = new Handler(Looper.getMainLooper());
    private final Runnable refreshRunnable = this::loadLibrary;
    private ContentObserver libraryObserver;
    private final Map<String, List<ImageView>> pendingArtViews = new HashMap<>();
    private List<String> cachedGenres = new ArrayList<>();
    private final List<History.Entry> historyEntries = new ArrayList<>();
    private final Map<String, History.Entry> historyByPath = new HashMap<>();
    private long historyVersion = -1;

    private final ServiceConnection connection = new ServiceConnection() {
        @Override public void onServiceConnected(ComponentName name, IBinder binder) {
            service = ((MusicService.LocalBinder) binder).getService();
            service.setUiVisible(true);
            refresh();
        }
        @Override public void onServiceDisconnected(ComponentName name) { service = null; }
    };

    private final BroadcastReceiver updateReceiver = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) {
            int accent = Theme.accent(intent.getIntExtra(
                    MusicService.EXTRA_ACCENT, currentAccent));
            if (accent != currentAccent) animateAccent(accent);
            refresh();
            if ("Lyrics".equals(tab)) refreshLyrics();
        }
    };

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        playlists = new Playlists(this);
        history = new History(this);
        favorites = new Favorites(this);
        smartPlaylists = new SmartPlaylists(this);
        eqProfiles = new EqProfiles(this);
        settings = getSharedPreferences("tmp_settings", MODE_PRIVATE);
        String savedArtTree = settings.getString("art_tree_uri", "");
        if (savedArtTree != null && !savedArtTree.isEmpty()) {
            try { Art.setTreeUri(Uri.parse(savedArtTree)); } catch (Exception ignored) {}
        }
        Theme.set(settings.getInt("theme", Theme.OBSIDIAN));
        Theme.loadFonts(this);
        currentAccent = Theme.baseAccent();
        visualizerOn = settings.getBoolean("visualizer_on", false);
        applyWindowChrome();
        buildUi();
        restoreUiState();
        requestPermissionsIfNeeded();
        registerBackCallback();
        // Keep playback alive even when this Activity is recreated or unbound.
        startService(new Intent(this, MusicService.class));
        bindService(new Intent(this, MusicService.class), connection, BIND_AUTO_CREATE);
        handleIntent(getIntent());
    }

    /** Draw behind the status/navigation bars and use matching icon contrast. */
    private void applyWindowChrome() {
        if (Build.VERSION.SDK_INT >= 30) getWindow().setDecorFitsSystemWindows(false);
        else getWindow().addFlags(WindowManager.LayoutParams.FLAG_TRANSLUCENT_STATUS);
        getWindow().setStatusBarColor(Color.TRANSPARENT);
        getWindow().setNavigationBarColor(Color.TRANSPARENT);
        int flags = View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION;
        if (Theme.isLight()) {
            flags |= View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR;
            flags |= View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR;
        }
        getWindow().getDecorView().setSystemUiVisibility(flags);
    }

    private void registerBackCallback() {
        if (Build.VERSION.SDK_INT < 33) return;
        backCallback = (OnBackInvokedCallback) this::handleBack;
        try {
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                    OnBackInvokedDispatcher.PRIORITY_DEFAULT, (OnBackInvokedCallback) backCallback);
        } catch (Exception ignored) {}
    }

    private void unregisterBackCallback() {
        if (Build.VERSION.SDK_INT < 33 || backCallback == null) return;
        try {
            getOnBackInvokedDispatcher().unregisterOnBackInvokedCallback(
                    (OnBackInvokedCallback) backCallback);
        } catch (Exception ignored) {}
        backCallback = null;
    }

    private void handleBack() {
        if (settingsOverlay != null && settingsOverlay.getVisibility() == View.VISIBLE) {
            closeSettings();
            return;
        }
        if (playerOverlay != null && playerOverlay.getVisibility() == View.VISIBLE) {
            closePlayer();
            return;
        }
        if (selecting) {
            exitSelection();
            return;
        }
        finish();
    }

    @Override public void onBackPressed() { handleBack(); }

    // ------------------------------------------------------------ UI kit

    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }

    private LinearLayout row(int orientation) {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(orientation);
        r.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        return r;
    }

    private TextView label(String text, float size, int color) {
        TextView tv = new TextView(this);
        tv.setText(text);
        tv.setTextColor(color);
        tv.setTextSize(size);
        return tv;
    }

    private TextView section(String text) {
        boolean techno = Theme.techno();
        TextView tv = label(techno ? text + " //" : text, 10, Theme.section());
        tv.setLetterSpacing(techno ? 0.3f : 0.2f);
        if (techno) tv.setTypeface(Theme.display());
        return tv;
    }

    /** Minimal reference count beside the library title. */
    private void updateTrackCount() {
        if (trackCountLabel == null) return;
        int count = allSongs.size();
        trackCountLabel.setText(count == 1 ? "1 TRACK" : count + " TRACKS");
    }

    /** Modern rounded chip; no default Android button chrome. */
    private TextView chip(String text, boolean selected, View.OnClickListener click) {
        TextView tv = label(text, 12, Theme.chipText(selected));
        if (Theme.isTron()) tv.setTypeface(Theme.display());
        tv.setTag(selected);
        tv.setBackground(Glass.chip(selected, currentAccent));
        tv.setGravity(Gravity.CENTER);
        tv.setSingleLine(true);
        tv.setEllipsize(TextUtils.TruncateAt.END);
        tv.setPadding(dp(16), dp(9), dp(16), dp(9));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        p.setMargins(dp(3), dp(3), dp(3), dp(3));
        tv.setLayoutParams(p);
        tv.setOnClickListener(v -> { animatePop(v); click.onClick(v); });
        return tv;
    }

    private void setChipSelected(TextView chip, boolean selected) {
        if (chip == null) return;
        if (Boolean.TRUE.equals(chip.getTag()) == selected) return;
        chip.setTag(selected);
        chip.setBackground(Glass.chip(selected, currentAccent));
        chip.setTextColor(Theme.chipText(selected));
    }

    /** Circular icon button built from a TextView, so it never looks like a stock Button. */
    private TextView iconButton(String glyph, float size, boolean filled, View.OnClickListener click) {
        TextView tv = label(glyph, size, filled ? Theme.onAccent() : Theme.textPrimary());
        tv.setGravity(Gravity.CENTER);
        tv.setBackground(Glass.circle(filled, currentAccent));
        int d = dp(Math.round(size * 2.5f));
        tv.setMinimumWidth(d);
        tv.setMinimumHeight(d);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(d, d);
        p.setMargins(dp(5), dp(4), dp(5), dp(4));
        tv.setLayoutParams(p);
        tv.setOnClickListener(v -> { animatePop(v); click.onClick(v); });
        return tv;
    }

    private SeekBar styledSeek() {
        SeekBar bar = new SeekBar(this);
        styleSeek(bar);
        return bar;
    }

    private void styleSeek(SeekBar bar) {
        if (Theme.isTron()) {
            // Neon meter with a glowing disc thumb.
            bar.setProgressTintList(null);
            bar.setThumbTintList(null);
            bar.setBackground(Glass.band(Glass.sliderTrack(currentAccent, dp(2)), dp(8)));
            bar.setProgressDrawable(
                    Glass.band(Glass.sliderProgress(currentAccent, dp(2)), dp(14)));
            bar.setThumb(Glass.sliderThumb(currentAccent, dp(26)));
            bar.setSplitTrack(false);
            return;
        }
        if (Theme.mode() == Theme.BLADE) {
            // Slim amber fader with a square thumb instead of the stock round knob.
            bar.setProgressTintList(null);
            bar.setThumbTintList(null);
            bar.setBackground(Glass.band(Glass.sliderTrack(currentAccent, dp(2)), dp(7)));
            bar.setProgressDrawable(
                    Glass.band(Glass.sliderProgress(currentAccent, dp(2)), dp(7)));
            bar.setThumb(Glass.sliderThumb(currentAccent, dp(24)));
            bar.setSplitTrack(false);
            return;
        }
        bar.setProgressTintList(ColorStateList.valueOf(currentAccent));
        bar.setThumbTintList(ColorStateList.valueOf(currentAccent));
    }

    private void updateTabs() {
        for (TextView chip : tabChips) {
            boolean on = chip.getText().toString().equals(tab);
            setChipSelected(chip, on);
            if (on && tabScroller != null) {
                tabScroller.post(() -> {
                    int x = chip.getLeft() - (tabScroller.getWidth() - chip.getWidth()) / 2;
                    tabScroller.smoothScrollTo(Math.max(0, x), 0);
                });
            }
        }
    }

    private String[] sortNames() {
        if ("Albums".equals(tab))
            return new String[]{"Album", "Artist", "Duration", "Folder"};
        if ("Artists".equals(tab))
            return new String[]{"Artist", "Album", "Duration", "Folder"};
        if ("Playlists".equals(tab))
            return new String[]{"Order", "Title", "Artist", "Album", "Duration", "Folder"};
        if ("Recent".equals(tab))
            return new String[]{"Recently added", "Title", "Artist", "Album"};
        if ("Top".equals(tab))
            return new String[]{"Most played", "Title", "Artist", "Album"};
        if ("Smart".equals(tab))
            return new String[]{"Smart order", "Title", "Artist", "Album"};
        return SORT_NAMES;
    }

    private Library.Sort[] sortModes() {
        if ("Albums".equals(tab))
            return new Library.Sort[]{Library.Sort.ALBUM, Library.Sort.ARTIST,
                    Library.Sort.DURATION, Library.Sort.FOLDER};
        if ("Artists".equals(tab))
            return new Library.Sort[]{Library.Sort.ARTIST, Library.Sort.ALBUM,
                    Library.Sort.DURATION, Library.Sort.FOLDER};
        if ("Playlists".equals(tab))
            return new Library.Sort[]{null, Library.Sort.TITLE, Library.Sort.ARTIST,
                    Library.Sort.ALBUM, Library.Sort.DURATION, Library.Sort.FOLDER};
        if ("Recent".equals(tab))
            return new Library.Sort[]{Library.Sort.ADDED, Library.Sort.TITLE,
                    Library.Sort.ARTIST, Library.Sort.ALBUM};
        if ("Top".equals(tab))
            return new Library.Sort[]{null, Library.Sort.TITLE,
                    Library.Sort.ARTIST, Library.Sort.ALBUM};
        if ("Smart".equals(tab))
            return new Library.Sort[]{null, Library.Sort.TITLE,
                    Library.Sort.ARTIST, Library.Sort.ALBUM};
        return new Library.Sort[]{Library.Sort.TITLE, Library.Sort.ARTIST,
                Library.Sort.ALBUM, Library.Sort.DURATION, Library.Sort.FOLDER};
    }

    private int sortPosition() {
        int max = sortNames().length - 1;
        if (sortIndex < 0) sortIndex = 0;
        if (sortIndex > max) sortIndex = max;
        return sortIndex;
    }

    private void updateSortLabel() {
        if (sortButton == null) return;
        sortButton.setText("Sort: " + sortNames()[sortPosition()]);
    }

    private void applyVisualizerState() {
        if (visualizerButton != null) {
            visualizerButton.setText(visualizerOn ? "Visualizer ✓" : "Visualizer");
            setChipSelected(visualizerButton, visualizerOn);
        }
        if (visualizer != null)
            visualizer.setVisibility(visualizerOn ? View.VISIBLE : View.GONE);
    }

    private void toggleVisualizer() {
        visualizerOn = !visualizerOn;
        settings.edit().putBoolean("visualizer_on", visualizerOn).apply();
        applyVisualizerState();
        if (service != null) refresh();
        toast(visualizerOn ? "Visualizer on" : "Visualizer off");
    }

    private void chooseTheme() {
        final String[] names = Theme.names();
        LinearLayout list = row(LinearLayout.VERTICAL);
        list.setPadding(dp(4), dp(4), dp(4), dp(4));
        ScrollView scroll = new ScrollView(this);
        scroll.addView(list);
        final AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Theme")
                .setView(scroll)
                .setNegativeButton("Cancel", null)
                .create();
        for (int i = 0; i < names.length; i++) {
            final int which = i;
            list.addView(themeRow(which, names[i], () -> {
                dialog.dismiss();
                applyTheme(which);
            }));
        }
        dialog.show();
    }

    private View themeRow(int index, String name, Runnable pick) {
        boolean selected = Theme.mode() == index;
        LinearLayout r = row(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(dp(12), dp(10), dp(12), dp(10));
        r.setBackground(selected ? Glass.activeCard(currentAccent, 10) : Glass.card(10));

        int[] palette = Theme.preview(index);
        r.addView(swatch(palette[1]));
        r.addView(swatch(palette[2]));

        LinearLayout texts = row(LinearLayout.VERTICAL);
        texts.setLayoutParams(new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        texts.setPadding(dp(8), 0, dp(8), 0);
        TextView title = label(name, 15, Theme.textPrimary());
        if (index == Theme.BLADE || index == Theme.TRON || index == Theme.TRON_CLU)
            title.setTypeface(Theme.display());
        title.setLetterSpacing(index == Theme.BLADE || index == Theme.TRON
                || index == Theme.TRON_CLU ? 0.08f : 0f);
        texts.addView(title);
        texts.addView(label(themeHint(index), 11, Theme.sub()));
        r.addView(texts);
        r.addView(label(selected ? "✓" : "", 15, Theme.section()));
        r.setOnClickListener(v -> pick.run());
        return r;
    }

    private View swatch(int color) {
        View v = new View(this);
        GradientDrawable d = new GradientDrawable();
        d.setShape(GradientDrawable.OVAL);
        d.setColor(color);
        d.setStroke(1, 0x55FFFFFF);
        v.setBackground(d);
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(dp(15), dp(15));
        p.setMargins(0, 0, dp(6), 0);
        v.setLayoutParams(p);
        return v;
    }

    /** Recolours the crest into the theme's ink and accent, keying out its black poster background. */
    private Drawable themedCrest(int accent) {
        Bitmap src = BitmapFactory.decodeResource(getResources(), R.drawable.logo);
        if (src == null) return getResources().getDrawable(R.drawable.logo);
        int w = src.getWidth(), h = src.getHeight();
        int[] px = new int[w * h];
        src.getPixels(px, 0, w, 0, 0, w, h);
        int fg = Theme.textPrimary();
        int fr = Color.red(fg), fgc = Color.green(fg), fb = Color.blue(fg);
        int ar = Color.red(accent), ag = Color.green(accent), ab = Color.blue(accent);
        int[] out = new int[px.length];
        for (int i = 0; i < px.length; i++) {
            int c = px[i];
            int r = Color.red(c), g = Color.green(c), b = Color.blue(c);
            int max = Math.max(r, Math.max(g, b));
            if (max < 22) {
                out[i] = 0;
                continue;
            }
            boolean blue = b > r + 35 && b > g + 15;
            out[i] = blue ? Color.argb(255, ar, ag, ab)
                    : Color.argb(max, fr, fgc, fb);
        }
        Bitmap tinted = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888);
        tinted.setPixels(out, 0, w, 0, 0, w, h);
        src.recycle();
        return new BitmapDrawable(getResources(), tinted);
    }

    private String themeHint(int index) {
        switch (index) {
            case Theme.IVORY: return "Warm paper and brass";
            case Theme.AURORA: return "Northern mint over dark teal";
            case Theme.PORCELAIN: return "Crisp light blue";
            case Theme.GLASS: return "Frosted iOS-style panels";
            case Theme.BLADE: return "Neon rain, amber horizon, monospace";
            case Theme.TRON: return "Cyan circuits on the Grid";
            case Theme.TRON_CLU: return "Clu's orange circuits";
            case Theme.TRON_LEGACY: return "Cyan and orange with CRT scanlines";
            default: return "Deep blue-black with a cool accent";
        }
    }

    private void applyTheme(int which) {
        if (which == Theme.mode()) return;
        boolean playerWasOpen = playerOverlay != null
                && playerOverlay.getVisibility() == View.VISIBLE;
        String query = searchBox == null ? "" : searchBox.getText().toString();
        settings.edit().putInt("theme", which).apply();
        Theme.set(which);
        applyWindowChrome();
        currentAccent = service == null || service.current() == null
                ? Theme.baseAccent() : Theme.accent(service.accentColor());
        if (accentAnimator != null) accentAnimator.cancel();
        if (visualizer != null) visualizer.setPlaying(false);
        if (playerOverlay != null) playerOverlay.animate().cancel();
        // Placeholder covers are theme-specific, so drop the artwork caches.
        Art.clearAll();
        artPathKey = "";
        buildUi();
        setQuery(query);
        if (playerWasOpen) openPlayer();
        if (service != null) service.notifyWidget();
        toast(Theme.name() + " theme");
    }

    private void buildUi() {
        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(Theme.root());

        // Immersive, blurred artwork behind the whole library.
        backdropArt = new ImageView(this);
        backdropArt.setScaleType(ImageView.ScaleType.CENTER_CROP);
        if (Build.VERSION.SDK_INT >= 31)
            backdropArt.setRenderEffect(RenderEffect.createBlurEffect(64f, 64f, Shader.TileMode.CLAMP));
        backdropArt.setAlpha(Theme.backdropAlpha());
        root.addView(backdropArt, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        ambient = new AmbientBackground(this);
        root.addView(ambient, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        content = row(LinearLayout.VERTICAL);
        content.setPadding(dp(18), dp(18), dp(18), dp(14));
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            int top, bottom;
            if (Build.VERSION.SDK_INT >= 30) {
                android.graphics.Insets bars = insets.getInsets(WindowInsets.Type.systemBars());
                top = bars.top;
                bottom = bars.bottom;
            } else {
                top = insets.getSystemWindowInsetTop();
                bottom = insets.getSystemWindowInsetBottom();
            }
            content.setPadding(dp(18), dp(18) + top, dp(18), dp(14) + bottom);
            if (playerOverlay != null) playerOverlay.setPadding(0, 0, 0, bottom);
            return insets;
        });

        // Header
        LinearLayout header = row(LinearLayout.HORIZONTAL);
        header.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout titles = row(LinearLayout.VERTICAL);
        titles.setLayoutParams(new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        LinearLayout titleRow = row(LinearLayout.HORIZONTAL);
        titleRow.setGravity(Gravity.CENTER_VERTICAL);
        titleRow.addView(section("YOUR LIBRARY"));
        trackCountLabel = label("…", 9, Theme.section());
        trackCountLabel.setAlpha(0.65f);
        trackCountLabel.setLetterSpacing(0.15f);
        LinearLayout.LayoutParams countParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        countParams.leftMargin = dp(8);
        titleRow.addView(trackCountLabel, countParams);
        titles.addView(titleRow);
        LinearLayout badge = row(LinearLayout.HORIZONTAL);
        badge.setGravity(Gravity.CENTER);
        int crestAccent = Theme.baseAccent();
        int badgeAccent = Theme.isLegacy() ? 0xFFFF9E00 : crestAccent;
        badge.setBackground(Theme.techno()
                ? Glass.card(badgeAccent, dp(18))
                : Glass.card(dp(18)));
        badge.setPadding(dp(9), dp(9), dp(9), dp(9));
        LinearLayout.LayoutParams badgeParams = new LinearLayout.LayoutParams(dp(82), dp(82));
        badgeParams.topMargin = dp(4);
        badge.setLayoutParams(badgeParams);
        ImageView logo = new ImageView(this);
        logo.setImageDrawable(themedCrest(crestAccent));
        logo.setScaleType(ImageView.ScaleType.FIT_CENTER);
        logo.setContentDescription("JDK crest");
        badge.addView(logo, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        titles.addView(badge);
        header.addView(titles);
        gridToggle = iconButton(gridMode ? "☰" : "▦", 17, false, v -> {
            gridMode = !gridMode;
            gridToggle.setText(gridMode ? "☰" : "▦");
            rebuild();
        });
        header.addView(gridToggle);
        header.addView(iconButton("⋯", 19, false, v -> showMainMenu(v)));
        content.addView(header);

        // A fine rule is the signature of the light themes, Glass and the neon themes.
        if (Theme.isLight() || Theme.mode() == Theme.GLASS || Theme.techno()) {
            View rule = new View(this);
            rule.setBackgroundColor(Theme.rule());
            LinearLayout.LayoutParams ruleParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, dp(1));
            ruleParams.setMargins(0, dp(8), 0, 0);
            rule.setLayoutParams(ruleParams);
            content.addView(rule);
        }

        // Search field
        LinearLayout searchBar = row(LinearLayout.HORIZONTAL);
        searchBar.setBackground(Glass.card(20));
        searchBar.setPadding(dp(14), dp(2), dp(14), dp(2));
        searchBar.setGravity(Gravity.CENTER_VERTICAL);
        searchBar.addView(label("⌕", 18, Theme.icon()));
        searchBox = new EditText(this);
        String searchHint;
        if (Theme.isClu()) searchHint = "SEARCH // CLU NETWORK";
        else if (Theme.isLegacy()) searchHint = "SEARCH // LEGACY GRID";
        else if (Theme.isTron()) searchHint = "SEARCH // THE GRID";
        else if (Theme.mode() == Theme.BLADE) searchHint = "SEARCH // SONGS, ARTISTS, ALBUMS";
        else searchHint = "Search songs, artists, albums, folders";
        searchBox.setHint(searchHint);
        searchBox.setTextColor(Theme.textPrimary());
        searchBox.setHintTextColor(Theme.hint());
        searchBox.setBackground(null);
        searchBox.setSingleLine(true);
        if (Theme.isTron()) searchBox.setTypeface(Theme.display());
        searchBox.setPadding(dp(10), dp(10), dp(4), dp(10));
        searchBox.setLayoutParams(new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        searchBox.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
            public void onTextChanged(CharSequence s, int a, int b, int c) { scheduleSearch(); }
            public void afterTextChanged(Editable s) {}
        });
        searchBar.addView(searchBox);
        content.addView(searchBar);

        // Filter chips
        LinearLayout filterRow = row(LinearLayout.HORIZONTAL);
        sortButton = chip("Sort: " + sortNames()[sortPosition()], false, v -> {
            sortIndex = (sortIndex + 1) % sortNames().length;
            updateSortLabel();
            rebuild();
        });
        filterRow.addView(sortButton);
        playlistPicker = chip("Playlist: —", false,
                v -> cycleName(playlists.names(), playlistPicker, "Playlist: "));
        playlistPicker.setVisibility(View.GONE);
        filterRow.addView(playlistPicker);
        genrePicker = chip("Genre: —", false,
                v -> cycleName(cachedGenres, genrePicker, "Genre: "));
        genrePicker.setVisibility(View.GONE);
        filterRow.addView(genrePicker);
        folderPicker = chip("Folder: —", false,
                v -> cycleName(Library.folders(allSongs), folderPicker, "Folder: "));
        LinearLayout.LayoutParams folderParams =
                (LinearLayout.LayoutParams) folderPicker.getLayoutParams();
        folderParams.width = 0;
        folderParams.weight = 1f;
        folderPicker.setLayoutParams(folderParams);
        folderPicker.setVisibility(View.GONE);
        filterRow.addView(folderPicker);
        smartPicker = chip("Smart: " + smartMode, false, v -> showSmartChooser());
        LinearLayout.LayoutParams smartParams =
                (LinearLayout.LayoutParams) smartPicker.getLayoutParams();
        smartParams.width = 0;
        smartParams.weight = 1f;
        smartPicker.setLayoutParams(smartParams);
        smartPicker.setVisibility(View.GONE);
        filterRow.addView(smartPicker);
        content.addView(filterRow);

        // Navigation chips
        LinearLayout tabRow = row(LinearLayout.HORIZONTAL);
        for (final String t : TABS) {
            TextView c = chip(t, t.equals(tab), v -> {
                selecting = false;
                selectedIds.clear();
                tab = t;
                setQuery("");
                sortIndex = 0;
                updateSortLabel();
                updateTabs();
                rebuild();
            });
            tabChips.add(c);
            tabRow.addView(c);
        }
        HorizontalScrollView tabScroller = new HorizontalScrollView(this);
        tabScroller.setHorizontalScrollBarEnabled(false);
        // A MATCH_PARENT child would be measured to the viewport width and clipped,
        // leaving no horizontal scroll range for the off-screen tabs.
        tabRow.setLayoutParams(new HorizontalScrollView.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        tabScroller.addView(tabRow);
        this.tabScroller = tabScroller;
        content.addView(tabScroller);

        // Browse area
        browseArea = new FrameLayout(this);
        browseArea.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        list = new ListView(this);
        list.setDivider(null);
        list.setBackgroundColor(Color.TRANSPARENT);
        list.setClipToPadding(false);
        list.setPadding(0, dp(6), 0, dp(6));
        list.setFastScrollEnabled(true);
        list.setFastScrollAlwaysVisible(false);
        listAdapter = new SongListAdapter();
        list.setAdapter(listAdapter);
        list.setOnItemClickListener((p, v, pos, id) -> onItemClick(pos));
        list.setOnItemLongClickListener((p, v, pos, id) -> {
            if (selecting) {
                if (pos >= 0 && pos < viewSongs.size()) toggleSelection(viewSongs.get(pos));
                return true;
            }
            showItemMenu(v, pos);
            return true;
        });
        list.setOnTouchListener((v, event) -> handleQueueDrag(event));
        browseArea.addView(list, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        grid = new GridView(this);
        grid.setNumColumns(2);
        grid.setHorizontalSpacing(dp(10));
        grid.setVerticalSpacing(dp(10));
        grid.setBackgroundColor(Color.TRANSPARENT);
        gridAdapter = new AlbumGridAdapter();
        grid.setAdapter(gridAdapter);
        grid.setOnItemClickListener((p, v, pos, id) -> onItemClick(pos));
        browseArea.addView(grid, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        emptyView = label("", 14, Theme.sub());
        emptyView.setGravity(Gravity.CENTER);
        emptyView.setLineSpacing(dp(4), 1f);
        emptyView.setPadding(dp(28), dp(28), dp(28), dp(28));
        emptyView.setVisibility(View.GONE);
        browseArea.addView(emptyView, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        lyricsScroll = new ScrollView(this);
        lyricsScroll.setVisibility(View.GONE);
        lyricsPane = label("", 14, Theme.lyrics());
        lyricsPane.setLineSpacing(dp(6), 1f);
        lyricsPane.setPadding(dp(8), dp(8), dp(8), dp(8));
        lyricsScroll.addView(lyricsPane);
        browseArea.addView(lyricsScroll, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        content.addView(browseArea);

        // Multi-select action bar, shown above the mini player while selecting.
        selectionBar = row(LinearLayout.HORIZONTAL);
        selectionBar.setBackground(Glass.card(20));
        selectionBar.setElevation(dp(8));
        selectionBar.setPadding(dp(12), dp(8), dp(12), dp(8));
        selectionBar.setGravity(Gravity.CENTER_VERTICAL);
        selectionBar.setVisibility(View.GONE);
        selectionCount = label("0 selected", 13, Theme.textPrimary());
        selectionCount.setPadding(0, 0, dp(8), 0);
        selectionBar.addView(selectionCount);
        LinearLayout selectionActions = row(LinearLayout.HORIZONTAL);
        selectionActions.setGravity(Gravity.CENTER_VERTICAL);
        selectionActions.addView(chip("All", false, v -> selectionSelectAll()));
        selectionActions.addView(chip("Queue", false, v -> selectionAddToQueue()));
        selectionActions.addView(chip("Playlist", false, v -> selectionAddToPlaylist()));
        selectionActions.addView(chip("Tags", false, v -> batchEditTags()));
        selectionFavoriteButton = chip("\u2665\uFE0E", false, v -> selectionFavorite());
        selectionFavoriteButton.setTextColor(currentAccent);
        selectionActions.addView(selectionFavoriteButton);
        selectionRemove = chip("Remove", false, v -> selectionRemove());
        selectionActions.addView(selectionRemove);
        selectionActions.addView(chip("✕", false, v -> exitSelection()));
        HorizontalScrollView actionScroll = new HorizontalScrollView(this);
        actionScroll.setHorizontalScrollBarEnabled(false);
        actionScroll.addView(selectionActions);
        selectionBar.addView(actionScroll, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        content.addView(selectionBar);

        // Floating mini player
        miniPlayer = row(LinearLayout.HORIZONTAL);
        miniPlayer.setBackground(Glass.card(22));
        miniPlayer.setElevation(dp(10));
        miniPlayer.setPadding(dp(8), dp(8), dp(8), dp(8));
        miniPlayer.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout.LayoutParams miniParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        miniParams.setMargins(0, dp(8), 0, 0);
        miniPlayer.setLayoutParams(miniParams);
        miniArt = new ImageView(this);
        miniArt.setLayoutParams(new LinearLayout.LayoutParams(dp(52), dp(52)));
        miniArt.setScaleType(ImageView.ScaleType.CENTER_CROP);
        miniPlayer.addView(miniArt);
        LinearLayout meta = row(LinearLayout.VERTICAL);
        meta.setLayoutParams(new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        meta.setPadding(dp(12), 0, dp(6), 0);
        miniTitle = label("Nothing selected", 15, Theme.textPrimary());
        miniTitle.setMaxLines(1);
        miniTitle.setTypeface(Theme.display());
        miniSub = label("Tap to open player", 12, Theme.sub());
        miniSub.setMaxLines(1);
        meta.addView(miniTitle);
        meta.addView(miniSub);
        miniProgress = new View(this);
        miniProgress.setBackgroundColor(currentAccent);
        miniProgress.setPivotX(0f);
        LinearLayout.LayoutParams progressParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(2));
        progressParams.setMargins(0, dp(6), 0, 0);
        miniProgress.setLayoutParams(progressParams);
        meta.addView(miniProgress);
        miniPlayer.addView(meta);
        miniPlay = iconButton("▶", 15, true, v -> {
            if (service != null) service.toggle();
        });
        miniPlayer.addView(miniPlay);
        miniPlayer.setOnClickListener(v -> openPlayer());
        content.addView(miniPlayer);

        root.addView(content, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        buildPlayerOverlay(root);
        buildSettingsOverlay(root);
        if (Theme.isLegacy()) {
            crtOverlay = new CrtOverlay(this);
            root.addView(crtOverlay, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        } else {
            crtOverlay = null;
        }
        setContentView(root);
        updateTabs();
        applyVisualizerState();
        rebuild();
    }

    private void restoreUiState() {
        String savedTab = settings.getString("ui_tab", "Songs");
        tab = Arrays.asList(TABS).contains(savedTab) ? savedTab : "Songs";
        sortIndex = settings.getInt("ui_sort_index", 0);
        gridMode = settings.getBoolean("ui_grid", false);
        restorePicker(playlistPicker, "ui_playlist", "Playlist: —");
        restorePicker(genrePicker, "ui_genre", "Genre: —");
        restorePicker(folderPicker, "ui_folder", "Folder: —");
        smartMode = settings.getString("ui_smart", "Never played");
        if (!Arrays.asList(SMART_MODES).contains(smartMode)
                && !smartPlaylists.names().contains(smartMode)) {
            smartMode = "Never played";
        }
        if (smartPicker != null) smartPicker.setText("Smart: " + smartMode);
        String query = settings.getString("ui_query", "");
        if (query != null && !query.isEmpty()) setQuery(query);
        updateTabs();
        uiRestored = true;
        rebuild();
    }

    private void restorePicker(TextView picker, String key, String fallback) {
        String value = settings.getString(key, "");
        picker.setText(value == null || value.isEmpty() ? fallback : value);
    }

    private void saveUiState() {
        // The first rebuild happens before restoreUiState; don't overwrite the
        // saved tab, sort and filter state with defaults.
        if (settings == null || !uiRestored) return;
        settings.edit()
                .putString("ui_tab", tab)
                .putInt("ui_sort_index", sortIndex)
                .putBoolean("ui_grid", gridMode)
                .putString("ui_query", searchBox == null ? "" : searchBox.getText().toString())
                .putString("ui_playlist", playlistPicker == null ? "" : playlistPicker.getText().toString())
                .putString("ui_genre", genrePicker == null ? "" : genrePicker.getText().toString())
                .putString("ui_folder", folderPicker == null ? "" : folderPicker.getText().toString())
                .putString("ui_smart", smartMode)
                .apply();
    }

    private void buildPlayerOverlay(FrameLayout root) {
        playerOverlay = new FrameLayout(this);
        playerOverlay.setBackgroundColor(Theme.overlay());
        playerOverlay.setVisibility(View.GONE);
        playerOverlay.setAlpha(0f);

        blurredArt = new ImageView(this);
        blurredArt.setScaleType(ImageView.ScaleType.CENTER_CROP);
        if (Build.VERSION.SDK_INT >= 31)
            blurredArt.setRenderEffect(RenderEffect.createBlurEffect(60f, 60f, Shader.TileMode.CLAMP));
        blurredArt.setAlpha(Theme.blurAlpha());
        playerOverlay.addView(blurredArt, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));

        // Bottom sheet with rounded top, handle and scrollable content.
        LinearLayout sheet = row(LinearLayout.VERTICAL);
        sheet.setBackground(Glass.sheet(dp(28)));
        sheet.setElevation(dp(24));
        FrameLayout.LayoutParams sheetParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        sheetParams.topMargin = dp(44);
        sheet.setLayoutParams(sheetParams);

        LinearLayout handleRow = row(LinearLayout.HORIZONTAL);
        handleRow.setGravity(Gravity.CENTER_HORIZONTAL);
        handleRow.setPadding(0, dp(10), 0, dp(6));
        View handle = new View(this);
        handle.setBackground(Glass.handle());
        handle.setLayoutParams(new LinearLayout.LayoutParams(dp(42), dp(4)));
        handleRow.addView(handle);
        sheet.addView(handleRow);

        LinearLayout head = row(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(dp(22), dp(2), dp(16), dp(6));
        head.addView(section("NOW PLAYING"));
        View spacer = new View(this);
        spacer.setLayoutParams(new LinearLayout.LayoutParams(0, 1, 1f));
        head.addView(spacer);
        head.addView(iconButton("✕", 15, false, v -> closePlayer()));
        sheet.addView(head);

        LinearLayout artWrap = row(LinearLayout.HORIZONTAL);
        artWrap.setGravity(Gravity.CENTER_HORIZONTAL);
        artWrap.setPadding(dp(24), dp(4), dp(24), dp(4));
        fullArt = new ImageView(this);
        fullArt.setLayoutParams(new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(244)));
        fullArt.setScaleType(ImageView.ScaleType.CENTER_CROP);
        fullArt.setBackground(Glass.card(dp(24)));
        artWrap.addView(fullArt);
        sheet.addView(artWrap);

        visualizer = new VisualizerView(this);
        LinearLayout.LayoutParams vizParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(36));
        vizParams.setMargins(0, dp(2), 0, dp(2));
        visualizer.setLayoutParams(vizParams);
        visualizer.setAccent(currentAccent);
        sheet.addView(visualizer);

        fullTitle = label("Nothing selected", 22, Theme.textPrimary());
        fullTitle.setGravity(Gravity.CENTER);
        fullTitle.setTypeface(Theme.display());
        fullTitle.setPadding(dp(24), dp(4), dp(24), 0);
        sheet.addView(fullTitle);
        fullArtist = label("", 14, Theme.sub());
        fullArtist.setGravity(Gravity.CENTER);
        fullArtist.setPadding(dp(24), dp(2), dp(24), dp(8));
        sheet.addView(fullArtist);

        fullSeek = styledSeek();
        LinearLayout.LayoutParams seekParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        seekParams.setMargins(dp(22), dp(4), dp(22), 0);
        fullSeek.setLayoutParams(seekParams);
        fullSeek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar s, int p, boolean fromUser) {
                if (fromUser) fullElapsed.setText(Library.duration(p));
            }
            public void onStartTrackingTouch(SeekBar s) { userSeeking = true; }
            public void onStopTrackingTouch(SeekBar s) {
                userSeeking = false;
                if (service != null) service.seek(s.getProgress());
            }
        });
        sheet.addView(fullSeek);
        LinearLayout times = row(LinearLayout.HORIZONTAL);
        times.setPadding(dp(22), 0, dp(22), 0);
        fullElapsed = label("0:00", 11, Theme.muted());
        fullTotal = label("0:00", 11, Theme.muted());
        fullElapsed.setLayoutParams(new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        fullTotal.setLayoutParams(new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        fullTotal.setGravity(Gravity.RIGHT);
        times.addView(fullElapsed);
        times.addView(fullTotal);
        sheet.addView(times);

        LinearLayout transport = row(LinearLayout.HORIZONTAL);
        transport.setGravity(Gravity.CENTER);
        transport.setPadding(0, dp(10), 0, dp(2));
        shuffleButton = iconButton("⇄", 16, false, v -> {
            if (service != null) {
                service.setShuffle(!service.shuffle());
                toast(service.shuffle() ? "Shuffle on" : "Shuffle off");
                refresh();
            }
        });
        shuffleButton.setContentDescription("Shuffle");
        transport.addView(shuffleButton);
        transport.addView(iconButton("❮❮", 19, false, v -> {
            if (service != null) service.prev();
        }));
        playButton = iconButton("▶", 26, true, v -> {
            if (service != null) service.toggle();
        });
        transport.addView(playButton);
        transport.addView(iconButton("❯❯", 19, false, v -> {
            if (service != null) service.next(true);
        }));
        repeatButton = iconButton("↻", 15, false, v -> {
            if (service != null) { service.cycleRepeat(); refresh(); }
        });
        transport.addView(repeatButton);
        sheet.addView(transport);

        LinearLayout switches = row(LinearLayout.HORIZONTAL);
        switches.setGravity(Gravity.CENTER_HORIZONTAL);
        switches.setPadding(dp(14), dp(8), dp(14), dp(2));
        crossfadeButton = chip("Crossfade", false, v -> {
            if (service != null) { service.setCrossfade(!service.crossfade()); refresh(); }
        });
        switches.addView(crossfadeButton);
        visualizerButton = chip(visualizerOn ? "Visualizer ✓" : "Visualizer", visualizerOn,
                v -> toggleVisualizer());
        switches.addView(visualizerButton);
        favoriteButton = chip("\u2665\uFE0E Favorite", false, v -> toggleFavoriteCurrent());
        switches.addView(favoriteButton);
        HorizontalScrollView switchScroll = new HorizontalScrollView(this);
        switchScroll.setHorizontalScrollBarEnabled(false);
        switches.setLayoutParams(new HorizontalScrollView.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        switchScroll.addView(switches);
        sheet.addView(switchScroll);

        LinearLayout tools = row(LinearLayout.HORIZONTAL);
        tools.setGravity(Gravity.CENTER_HORIZONTAL);
        tools.setPadding(dp(14), dp(2), dp(14), dp(4));
        tools.addView(chip("Sound", false, v -> showSound()));
        tools.addView(chip("Speed", false, v -> askSpeed()));
        tools.addView(chip("Sleep", false, v -> askSleepTimer()));
        tools.addView(chip("Album", false, v -> goToAlbum(service == null ? null : service.current())));
        tools.addView(chip("Artist", false, v -> goToArtist(service == null ? null : service.current())));
        HorizontalScrollView toolsScroll = new HorizontalScrollView(this);
        toolsScroll.setHorizontalScrollBarEnabled(false);
        tools.setLayoutParams(new HorizontalScrollView.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        toolsScroll.addView(tools);
        sheet.addView(toolsScroll);

        fullLyrics = label("Lyrics appear here when a matching .lrc file is found.", 12, Theme.lyrics());
        fullLyrics.setMaxLines(3);
        fullLyrics.setPadding(dp(22), dp(8), dp(22), dp(22));
        sheet.addView(fullLyrics);

        ScrollView scroller = new ScrollView(this);
        scroller.setBackgroundColor(Color.TRANSPARENT);
        scroller.addView(sheet);
        playerOverlay.addView(scroller, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        root.addView(playerOverlay, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
    }

    private void animatePop(View v) {
        v.animate().scaleX(1.08f).scaleY(1.08f).setDuration(110)
                .setInterpolator(new OvershootInterpolator(2f))
                .withEndAction(() -> v.animate().scaleX(1f).scaleY(1f).setDuration(140).start())
                .start();
    }

    private void openPlayer() {
        if (playerOverlay.getVisibility() == View.VISIBLE) return;
        playerOverlay.setVisibility(View.VISIBLE);
        playerOverlay.setTranslationY(dp(180));
        playerOverlay.animate().alpha(1f).translationY(0f).setDuration(420)
                .setInterpolator(new DecelerateInterpolator()).start();
        refresh();
    }

    private void closePlayer() {
        playerOverlay.animate().alpha(0f).translationY(dp(180)).setDuration(280)
                .withEndAction(() -> {
                    playerOverlay.setVisibility(View.GONE);
                    if (visualizer != null) visualizer.setPlaying(false);
                }).start();
    }

    // ---------------------------------------------------------- Settings

    private void buildSettingsOverlay(FrameLayout root) {
        settingsOverlay = new FrameLayout(this);
        settingsOverlay.setBackgroundColor(Theme.overlay());
        settingsOverlay.setVisibility(View.GONE);
        settingsOverlay.setAlpha(0f);

        LinearLayout sheet = row(LinearLayout.VERTICAL);
        sheet.setBackground(Glass.sheet(dp(28)));
        sheet.setElevation(dp(24));
        FrameLayout.LayoutParams sheetParams = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT);
        sheetParams.topMargin = dp(44);
        sheet.setLayoutParams(sheetParams);

        LinearLayout head = row(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        head.setPadding(dp(22), dp(14), dp(16), dp(6));
        head.addView(section("SETTINGS"));
        View spacer = new View(this);
        spacer.setLayoutParams(new LinearLayout.LayoutParams(0, 1, 1f));
        head.addView(spacer);
        head.addView(iconButton("✕", 15, false, v -> closeSettings()));
        sheet.addView(head);

        settingsScroll = new ScrollView(this);
        settingsScroll.setVerticalFadingEdgeEnabled(true);
        settingsScroll.setClipToPadding(false);
        settingsContent = row(LinearLayout.VERTICAL);
        settingsContent.setPadding(dp(18), 0, dp(18), dp(32));
        settingsScroll.addView(settingsContent, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        sheet.addView(settingsScroll, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        settingsOverlay.addView(sheet);
        root.addView(settingsOverlay, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT));
        refreshSettings();
    }

    private void openSettings() {
        if (settingsOverlay == null || settingsOverlay.getVisibility() == View.VISIBLE) return;
        refreshSettings();
        settingsOverlay.setVisibility(View.VISIBLE);
        settingsOverlay.setAlpha(0f);
        settingsOverlay.setTranslationY(dp(70));
        settingsOverlay.animate().alpha(1f).translationY(0f).setDuration(300)
                .setInterpolator(new DecelerateInterpolator()).start();
    }

    private void closeSettings() {
        if (settingsOverlay == null || settingsOverlay.getVisibility() != View.VISIBLE) return;
        settingsOverlay.animate().alpha(0f).translationY(dp(70)).setDuration(220)
                .withEndAction(() -> settingsOverlay.setVisibility(View.GONE)).start();
    }

    private TextView settingsHeader(String title) {
        TextView tv = section(title);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(18);
        lp.bottomMargin = dp(6);
        lp.leftMargin = dp(4);
        tv.setLayoutParams(lp);
        return tv;
    }

    private LinearLayout settingsCard() {
        LinearLayout card = row(LinearLayout.VERTICAL);
        card.setBackground(Glass.card(dp(18)));
        card.setPadding(0, dp(2), 0, dp(2));
        return card;
    }

    private void addCardRow(LinearLayout card, View rowView) {
        if (card.getChildCount() > 0) {
            View line = new View(this);
            line.setBackgroundColor(Theme.rule());
            LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, 1);
            lp.leftMargin = dp(16);
            lp.rightMargin = dp(16);
            card.addView(line, lp);
        }
        card.addView(rowView);
    }

    private View settingsRow(String title, String value, boolean chevron, Runnable action) {
        LinearLayout r = row(LinearLayout.HORIZONTAL);
        r.setGravity(Gravity.CENTER_VERTICAL);
        r.setPadding(dp(16), dp(14), dp(14), dp(14));
        r.setClickable(action != null);
        r.addView(label(title, 14, Theme.textPrimary()),
                new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        if (value != null && !value.isEmpty()) {
            TextView valueView = label(value, 12, Theme.textPrimary());
            valueView.setAlpha(0.72f);
            r.addView(valueView);
        }
        if (chevron) {
            TextView arrow = label("›", 17, Theme.textPrimary());
            arrow.setAlpha(0.45f);
            LinearLayout.LayoutParams cp = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
            cp.leftMargin = dp(8);
            r.addView(arrow, cp);
        }
        if (action != null) {
            r.setOnClickListener(v -> {
                animatePop(v);
                action.run();
            });
        }
        return r;
    }

    private void addSettingsRow(LinearLayout card, String title, String value,
                                boolean chevron, Runnable action) {
        addCardRow(card, settingsRow(title, value, chevron, action));
    }

    private void addSettingsToggle(LinearLayout card, String title, boolean on, Runnable toggle) {
        addCardRow(card, settingsRow(title, on ? "ON" : "OFF", false, () -> {
            toggle.run();
            refresh();
            refreshSettings();
        }));
    }

    private void refreshSettings() {
        if (settingsContent == null) return;
        if (settingsScroll != null) settingsScrollY = settingsScroll.getScrollY();
        settingsContent.removeAllViews();
        boolean ready = service != null;

        settingsContent.addView(settingsHeader("Playback"));
        LinearLayout playback = settingsCard();
        addSettingsToggle(playback, "Crossfade", ready && service.crossfade(), () -> {
            if (service != null) service.setCrossfade(!service.crossfade());
        });
        addSettingsRow(playback, "Fade length",
                ready ? service.fadeSeconds() + " s" : "—", true, this::askFade);
        addSettingsRow(playback, "Playback speed",
                ready ? speedLabel(service.speed()) : "—", true, this::askSpeed);
        addSettingsToggle(playback, "ReplayGain", ready && service.replayGain(), () -> {
            if (service != null) service.setReplayGain(!service.replayGain());
        });
        addSettingsRow(playback, "ReplayGain mode",
                ready ? (service.replayGainAlbumMode() ? "Album" : "Track") : "—", true,
                () -> {
                    if (service == null) return;
                    service.setReplayGainAlbumMode(!service.replayGainAlbumMode());
                    refreshSettings();
                });
        addSettingsToggle(playback, "Resume after other audio",
                ready && service.resumeAfterLoss(), () -> {
                    if (service != null) service.setResumeAfterLoss(!service.resumeAfterLoss());
                });
        addSettingsToggle(playback, "Duck short prompts",
                ready && service.duckPrompts(), () -> {
                    if (service != null) service.setDuckPrompts(!service.duckPrompts());
                });
        settingsContent.addView(playback);

        settingsContent.addView(settingsHeader("Audio"));
        LinearLayout audio = settingsCard();
        addSettingsRow(audio, "Sound / equalizer", null, true, this::showSound);
        addSettingsRow(audio, "Volume",
                ready ? Math.round(service.volume() * 100) + "%" : "—", true, this::askVolume);
        addSettingsRow(audio, "Balance",
                ready ? balanceLabel(service.balance()) : "—", true, this::askBalance);
        settingsContent.addView(audio);

        settingsContent.addView(settingsHeader("Library"));
        LinearLayout library = settingsCard();
        addSettingsRow(library, "Tracks", String.valueOf(allSongs.size()), false, null);
        int hidden = excludedFolders().size();
        addSettingsRow(library, "Excluded folders",
                hidden == 0 ? "None" : hidden + " hidden", true, this::chooseExcluded);
        String tree = settings.getString("art_tree_uri", "");
        addSettingsRow(library, "Music folder (art + CUE)",
                tree == null || tree.isEmpty() ? "Not set" : "Set", true, this::chooseArtTree);
        addSettingsRow(library, "Rescan library", null, true, () -> {
            loadLibrary();
            toast("Scanning library…");
        });
        addSettingsRow(library, "Find duplicates", null, true, this::findDuplicates);
        addSettingsRow(library, "Clear history", null, true, () -> {
            history.clear();
            historyVersion = history.version();
            rebuild();
            toast("Play history cleared");
        });
        settingsContent.addView(library);

        settingsContent.addView(settingsHeader("Appearance"));
        LinearLayout appearance = settingsCard();
        addSettingsRow(appearance, "Theme", Theme.name(), true, this::chooseTheme);
        addSettingsToggle(appearance, "Visualizer", visualizerOn, this::toggleVisualizer);
        addSettingsRow(appearance, "Add home-screen widget", null, true, this::pinWidget);
        settingsContent.addView(appearance);

        settingsContent.addView(settingsHeader("Tools"));
        LinearLayout tools = settingsCard();
        addSettingsRow(tools, "Sleep timer", ready ? sleepLabel() : "—", true, this::askSleepTimer);
        addSettingsRow(tools, "A–B repeat", ready ? abLabel() : "—", true, this::askABRepeat);
        addSettingsRow(tools, "Save bookmark", null, true, () -> {
            if (service == null) return;
            if (service.current() != null && service.current().isCue()) {
                toast("Bookmarks aren't available for CUE tracks");
                return;
            }
            service.saveBookmark();
            toast("Bookmark saved at " + Library.duration(service.position()));
        });
        addSettingsRow(tools, "Clear bookmark", null, true, () -> {
            if (service == null) return;
            if (service.current() != null && service.current().isCue()) {
                toast("Bookmarks aren't available for CUE tracks");
                return;
            }
            service.clearBookmark();
            toast("Bookmark cleared");
        });
        settingsContent.addView(tools);

        settingsContent.addView(settingsHeader("Data"));
        LinearLayout data = settingsCard();
        addSettingsRow(data, "Backup to file", null, true, this::backupToFile);
        addSettingsRow(data, "Restore from file", null, true, this::restoreFromFile);
        addSettingsRow(data, "Export playlist (M3U)", null, true, this::showExportM3u);
        addSettingsRow(data, "Import playlist (M3U)", null, true, this::importM3u);
        settingsContent.addView(data);

        settingsContent.addView(settingsHeader("About"));
        LinearLayout about = settingsCard();
        addSettingsRow(about, "The music player", "v" + BuildConfig.VERSION_NAME, true, this::about);
        settingsContent.addView(about);

        if (settingsScroll != null) {
            final int target = settingsScrollY;
            settingsScroll.post(() -> settingsScroll.scrollTo(0, target));
        }
    }

    private static String speedLabel(float speed) {
        String text = speed == Math.rint(speed) ? String.valueOf((int) speed) : String.valueOf(speed);
        return text + "×";
    }

    private static String balanceLabel(float balance) {
        if (Math.abs(balance - 0.5f) < 0.01f) return "Center";
        return (balance < 0.5f ? "L " : "R ") + Math.round(Math.abs(balance - 0.5f) * 200);
    }

    private void pinWidget() {
        if (Build.VERSION.SDK_INT < 26) {
            toast("Add the widget from your launcher's widget menu");
            return;
        }
        AppWidgetManager manager = AppWidgetManager.getInstance(this);
        if (!manager.isRequestPinAppWidgetSupported()) {
            toast("Add the widget from your launcher's widget menu");
            return;
        }
        ComponentName provider = new ComponentName(this, MusicWidget.class);
        PendingIntent success = PendingIntent.getActivity(this, 7,
                new Intent(this, MainActivity.class),
                PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
        boolean requested = manager.requestPinAppWidget(provider, null, success);
        toast(requested ? "Confirm the widget on your home screen"
                : "Add the widget from your launcher's widget menu");
    }

    private String sleepLabel() {
        if (service == null) return "Off";
        if (service.sleepAtTrackEnd()) return "Track end";
        long remaining = service.sleepRemaining();
        if (remaining <= 0) return "Off";
        return Math.max(1, Math.round(remaining / 60000.0)) + " min";
    }

    private String abLabel() {
        if (service == null) return "Off";
        if (service.abActive())
            return Library.duration(service.abStartMs()) + "–" + Library.duration(service.abEndMs());
        return service.abStartMs() >= 0 ? "A set" : "Off";
    }

    private void animateAccent(int accent) {
        if (accentAnimator != null) accentAnimator.cancel();
        int from = currentAccent;
        currentAccent = accent;
        accentAnimator = ValueAnimator.ofObject(new ArgbEvaluator(), from, accent);
        accentAnimator.setDuration(900);
        accentAnimator.addUpdateListener(a -> applyAccent((int) a.getAnimatedValue()));
        accentAnimator.start();
    }

    /** Heart follows the active theme/accent; the word keeps normal contrast. */
    private void applyFavoriteButton(boolean fav, int accent) {
        if (favoriteButton == null) return;
        favoriteButton.setTag(fav);
        favoriteButton.setBackground(Glass.chip(fav, accent));
        SpannableString text = new SpannableString(
                "\u2665\uFE0E" + (fav ? " Saved" : " Favorite"));
        text.setSpan(new ForegroundColorSpan(fav ? Theme.chipText(true) : accent),
                0, 2, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        favoriteButton.setText(text);
        favoriteButton.setTextColor(fav ? Theme.chipText(true) : Theme.textPrimary());
    }

    private void applyAccent(int c) {
        ambient.setAccent(c);
        miniProgress.setBackgroundColor(c);
        gridToggle.setBackground(Glass.circle(false, c));
        miniPlay.setBackground(Glass.circle(true, c));
        playButton.setBackground(Glass.circle(true, c));

        boolean shuffleOn = service != null && service.shuffle();
        shuffleButton.setBackground(Glass.circle(shuffleOn, c));
        shuffleButton.setTextColor(shuffleOn ? Theme.onAccent() : Theme.textPrimary());
        boolean repeatOn = service != null && service.repeat() != 0;
        repeatButton.setBackground(Glass.circle(repeatOn, c));
        repeatButton.setTextColor(repeatOn ? Theme.onAccent() : Theme.textPrimary());

        boolean crossOn = service != null && service.crossfade();
        crossfadeButton.setBackground(Glass.chip(crossOn, c));
        crossfadeButton.setTextColor(Theme.chipText(crossOn));
        visualizerButton.setBackground(Glass.chip(visualizerOn, c));
        visualizerButton.setTextColor(Theme.chipText(visualizerOn));
        if (favoriteButton != null) {
            boolean fav = Boolean.TRUE.equals(favoriteButton.getTag());
            applyFavoriteButton(fav, c);
        }
        if (selectionFavoriteButton != null) selectionFavoriteButton.setTextColor(c);
        if (visualizer != null) visualizer.setAccent(c);

        sortButton.setBackground(Glass.chip(false, c));
        playlistPicker.setBackground(Glass.chip(false, c));
        genrePicker.setBackground(Glass.chip(false, c));
        styleSeek(fullSeek);
        updateTabs();
    }

    // ------------------------------------------------------------ Library

    private void requestPermissionsIfNeeded() {
        List<String> needed = new ArrayList<>();
        if (Build.VERSION.SDK_INT >= 33) {
            if (checkSelfPermission(Manifest.permission.READ_MEDIA_AUDIO)
                    != PackageManager.PERMISSION_GRANTED)
                needed.add(Manifest.permission.READ_MEDIA_AUDIO);
            if (checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                    != PackageManager.PERMISSION_GRANTED)
                needed.add(Manifest.permission.POST_NOTIFICATIONS);
        } else if (checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE)
                != PackageManager.PERMISSION_GRANTED) {
            needed.add(Manifest.permission.READ_EXTERNAL_STORAGE);
        }
        if (!needed.isEmpty()) requestPermissions(needed.toArray(new String[0]), REQ_PERMISSIONS);
        else loadLibrary();
    }

    @Override public void onRequestPermissionsResult(int req, String[] perms, int[] grants) {
        super.onRequestPermissionsResult(req, perms, grants);
        if (req == REQ_PERMISSIONS) loadLibrary();
    }

    private Set<String> excludedFolders() {
        Set<String> out = new LinkedHashSet<>();
        String raw = settings.getString("excluded_folders", "");
        for (String s : raw.split("\n")) if (!s.isEmpty()) out.add(s);
        return out;
    }

    private void scheduleSearch() {
        searchHandler.removeCallbacks(applySearch);
        searchHandler.postDelayed(applySearch, 120);
    }

    private void setQuery(String value) {
        if (searchBox == null) return;
        searchHandler.removeCallbacks(applySearch);
        searchBox.setText(value);
        searchHandler.removeCallbacks(applySearch);
    }

    private void buildGroupCounts() {
        albumTrackCounts.clear();
        artistTrackCounts.clear();
        artistAlbumCounts.clear();
        Map<String, Set<String>> albumsByArtist = new HashMap<>();
        for (Song s : allSongs) {
            String album = Library.albumKey(s);
            String artist = Library.artistKey(s);
            Integer tracks = albumTrackCounts.get(album);
            albumTrackCounts.put(album, tracks == null ? 1 : tracks + 1);
            Integer artistTracks = artistTrackCounts.get(artist);
            artistTrackCounts.put(artist, artistTracks == null ? 1 : artistTracks + 1);
            Set<String> albums = albumsByArtist.get(artist);
            if (albums == null) { albums = new HashSet<>(); albumsByArtist.put(artist, albums); }
            albums.add(album);
        }
        for (Map.Entry<String, Set<String>> e : albumsByArtist.entrySet())
            artistAlbumCounts.put(e.getKey(), e.getValue().size());
    }

    private void loadLibrary() {
        if (libraryLoading) { libraryReloadQueued = true; return; }
        libraryLoading = true;
        libraryLoader.execute(() -> {
            List<Song> songs;
            List<String> genres;
            try {
                songs = Library.exclude(Library.load(this), excludedFolders());
                String tree = settings.getString("art_tree_uri", "");
                if (tree != null && !tree.isEmpty()) {
                    try {
                        songs = CueLibrary.expand(this, Uri.parse(tree), songs);
                    } catch (Exception ignored) {}
                }
                genres = Library.genres(this, songs);
            } catch (Exception e) {
                songs = new ArrayList<>();
                genres = new ArrayList<>();
            }
            final List<Song> loaded = songs;
            final List<String> loadedGenres = genres;
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed()) return;
                libraryLoading = false;
                allSongs.clear();
                allSongs.addAll(loaded);
                cachedGenres = loadedGenres;
                buildGroupCounts();
                updateTrackCount();
                if (settingsOverlay != null && settingsOverlay.getVisibility() == View.VISIBLE)
                    refreshSettings();
                if (allSongs.isEmpty())
                    toast("No music found. Add audio files or check excluded folders.");
                animateItems = true;
                Art.clearFolderCache();
                rebuild();
                if (service != null) service.refreshLibraryCache();
                if (libraryReloadQueued) {
                    libraryReloadQueued = false;
                    loadLibrary();
                }
            });
        });
    }

    /** Keeps the library current when MediaStore changes (new/removed/edited files). */
    private void registerLibraryObserver() {
        if (libraryObserver != null) return;
        libraryObserver = new ContentObserver(new Handler(Looper.getMainLooper())) {
            @Override public void onChange(boolean selfChange) {
                refreshHandler.removeCallbacks(refreshRunnable);
                refreshHandler.postDelayed(refreshRunnable, 1500);
            }
        };
        try {
            getContentResolver().registerContentObserver(
                    MediaStore.Audio.Media.EXTERNAL_CONTENT_URI, true, libraryObserver);
        } catch (Exception ignored) {}
    }

    private void unregisterLibraryObserver() {
        if (libraryObserver == null) return;
        try { getContentResolver().unregisterContentObserver(libraryObserver); }
        catch (Exception ignored) {}
        libraryObserver = null;
        refreshHandler.removeCallbacks(refreshRunnable);
    }

    private String currentPlaylist() { return pickedName(playlists.names(), playlistPicker, "Playlist: "); }
    private String currentGenre() { return pickedName(cachedGenres, genrePicker, "Genre: "); }
    private String currentFolder() { return pickedName(Library.folders(allSongs), folderPicker, "Folder: "); }

    private List<Song> songsForPlaylist(String name) {
        List<Song> out = new ArrayList<>();
        if (name == null) return out;
        for (Long id : playlists.ids(name))
            for (Song s : allSongs) if (s.id == id) { out.add(s); break; }
        return out;
    }

    private String pickedName(List<String> names, TextView picker, String prefix) {
        if (names.isEmpty()) return null;
        String label = picker == null ? "" : picker.getText().toString();
        String selected = label.startsWith(prefix) ? label.substring(prefix.length()) : names.get(0);
        return names.contains(selected) ? selected : names.get(0);
    }

    private void cycleName(List<String> names, TextView picker, String prefix) {
        if (names.isEmpty()) {
            if ("Playlist: ".equals(prefix)) toast("No playlists yet");
            else if ("Genre: ".equals(prefix)) toast("No genres found");
            else toast("No folders found");
            return;
        }
        String current = pickedName(names, picker, prefix);
        String next = names.get((names.indexOf(current) + 1) % names.size());
        picker.setText(prefix + next);
        animatePop(picker);
        rebuild();
    }

    private void rebuild() {
        // refresh() asks for a rebuild when the queue length changes; guard against
        // rebuild -> refresh -> rebuild recursion (e.g. while a queue filter is active).
        if (rebuilding) return;
        rebuilding = true;
        try {
            doRebuild();
        } finally {
            rebuilding = false;
        }
    }

    private void doRebuild() {
        viewSongs.clear();
        animatedRows.clear();
        history.refresh();
        historyVersion = history.version();
        updateSortLabel();
        String q = searchBox == null ? "" : searchBox.getText().toString();

        if (playlistPicker != null)
            playlistPicker.setVisibility("Playlists".equals(tab) ? View.VISIBLE : View.GONE);
        if (genrePicker != null)
            genrePicker.setVisibility("Genres".equals(tab) ? View.VISIBLE : View.GONE);
        if (folderPicker != null)
            folderPicker.setVisibility("Folders".equals(tab) ? View.VISIBLE : View.GONE);
        if (smartPicker != null)
            smartPicker.setVisibility("Smart".equals(tab) ? View.VISIBLE : View.GONE);
        if ("Playlists".equals(tab)) {
            String name = currentPlaylist();
            if (name != null) playlistPicker.setText("Playlist: " + name);
        }
        if ("Genres".equals(tab)) {
            String name = currentGenre();
            if (name != null) genrePicker.setText("Genre: " + name);
        }
        if ("Folders".equals(tab)) {
            String name = currentFolder();
            if (name != null) folderPicker.setText("Folder: " + name);
        }

        if ("Queue".equals(tab)) {
            if (service != null) {
                String qq = q.trim().toLowerCase(Locale.ROOT);
                for (Song s : service.queue())
                    if (qq.isEmpty() || s.searchKey.contains(qq)) viewSongs.add(s);
            }
        } else if ("Playlists".equals(tab)) {
            String name = currentPlaylist();
            if (name != null) {
                Set<Long> ids = new HashSet<>(playlists.ids(name));
                for (Song s : Library.filter(allSongs, q)) if (ids.contains(s.id)) viewSongs.add(s);
            }
        } else if ("Favorites".equals(tab)) {
            for (Song s : Library.filter(allSongs, q))
                if (favorites.contains(s.path)) viewSongs.add(s);
        } else if ("Recent".equals(tab)) {
            viewSongs.addAll(Library.filter(allSongs, q));
        } else if ("Top".equals(tab)) {
            buildPlayStats();
            for (Song s : Library.filter(allSongs, q))
                if (playCount(s) > 0) viewSongs.add(s);
        } else if ("Smart".equals(tab)) {
            buildPlayStats();
            List<Song> base = Library.filter(allSongs, q);
            if ("Never played".equals(smartMode)) {
                for (Song s : base) if (playCount(s) == 0) viewSongs.add(s);
                Collections.sort(viewSongs, (a, b) ->
                        String.valueOf(a.title).compareToIgnoreCase(String.valueOf(b.title)));
            } else if ("Added this month".equals(smartMode)) {
                long cutoff = System.currentTimeMillis() - 30L * 24 * 60 * 60 * 1000;
                for (Song s : base) if (s.dateAddedMs >= cutoff) viewSongs.add(s);
                Collections.sort(viewSongs, (a, b) -> Long.compare(b.dateAddedMs, a.dateAddedMs));
            } else if ("Top 100".equals(smartMode)) {
                for (Song s : base) if (playCount(s) > 0) viewSongs.add(s);
                Collections.sort(viewSongs, (a, b) -> {
                    int ca = playCount(a), cb = playCount(b);
                    if (ca != cb) return Integer.compare(cb, ca);
                    long la = lastPlayed(a), lb = lastPlayed(b);
                    if (la != lb) return Long.compare(lb, la);
                    return String.valueOf(a.title).compareToIgnoreCase(String.valueOf(b.title));
                });
                if (viewSongs.size() > 100)
                    viewSongs.subList(100, viewSongs.size()).clear();
            } else {
                List<SmartPlaylists.Rule> rules = smartPlaylists.rules(smartMode);
                for (Song s : base) {
                    if (SmartPlaylists.matches(s, rules, favorites.contains(s.path),
                            playCount(s), lastPlayed(s))) {
                        viewSongs.add(s);
                    }
                }
                Collections.sort(viewSongs, (a, b) ->
                        String.valueOf(a.title).compareToIgnoreCase(String.valueOf(b.title)));
            }
        } else if ("Genres".equals(tab)) {
            String genre = currentGenre();
            List<Song> inGenre = genre == null ? new ArrayList<>()
                    : Library.inGenre(this, allSongs, genre);
            viewSongs.addAll(Library.filter(inGenre, q));
        } else if ("Folders".equals(tab)) {
            String folder = currentFolder();
            for (Song s : Library.filter(allSongs, q))
                if (folder == null || folder.equals(s.folder)) viewSongs.add(s);
        } else if ("History".equals(tab)) {
            historyEntries.clear();
            historyByPath.clear();
            historyEntries.addAll(history.all());
            for (History.Entry entry : historyEntries) {
                historyByPath.put(entry.song.path, entry);
                viewSongs.add(entry.song);
            }
            historyVersion = history.version();
        } else {
            List<Song> base = Library.filter(allSongs, q);
            if ("Albums".equals(tab)) base = Library.groupByAlbum(base);
            else if ("Artists".equals(tab)) base = Library.groupByArtist(base);
            viewSongs.addAll(base);
        }

        if (!"Queue".equals(tab) && !"Lyrics".equals(tab) && !"History".equals(tab)
                && !("Smart".equals(tab) && sortIndex == 0)) {
            Library.Sort sort = sortModes()[sortPosition()];
            if ("Recent".equals(tab) && sortIndex == 0) {
                Collections.sort(viewSongs, (a, b) -> Long.compare(b.dateAddedMs, a.dateAddedMs));
            } else if ("Top".equals(tab) && sortIndex == 0) {
                Collections.sort(viewSongs, (a, b) -> {
                    int ca = playCount(a), cb = playCount(b);
                    if (ca != cb) return Integer.compare(cb, ca);
                    long la = lastPlayed(a), lb = lastPlayed(b);
                    if (la != lb) return Long.compare(lb, la);
                    return String.valueOf(a.title).compareToIgnoreCase(String.valueOf(b.title));
                });
            } else if (sort != null) {
                Library.sort(viewSongs, sort, true);
            }
        }

        boolean gridOn = gridMode && ("Albums".equals(tab) || "Artists".equals(tab));
        boolean lyricsOn = "Lyrics".equals(tab);
        boolean emptyOn = !gridOn && !lyricsOn && viewSongs.isEmpty();
        list.setVisibility(gridOn || lyricsOn ? View.GONE : View.VISIBLE);
        grid.setVisibility(gridOn ? View.VISIBLE : View.GONE);
        lyricsScroll.setVisibility(lyricsOn ? View.VISIBLE : View.GONE);
        emptyView.setVisibility(emptyOn ? View.VISIBLE : View.GONE);
        if (emptyOn) emptyView.setText(emptyHint());
        listAdapter.notifyDataSetChanged();
        gridAdapter.notifyDataSetChanged();
        updateSelectionBar();
        if (lyricsOn) refreshLyrics();
        refresh();
        animateItems = false;
        saveUiState();
    }

    private String emptyHint() {
        String q = searchBox == null ? "" : searchBox.getText().toString().trim();
        if (!q.isEmpty())
            return "No matches for \"" + q + "\"\nTry another search or clear the filter.";
        if ("Favorites".equals(tab))
            return "No favourites yet\nTap \u2665\uFE0E on a song, or use its \u22EF menu.";
        if ("Top".equals(tab))
            return "Nothing played yet\nTracks you play will appear here.";
        if ("Recent".equals(tab))
            return "No recent tracks\nNewly added music appears here.";
        if ("Smart".equals(tab)) {
            if ("Never played".equals(smartMode))
                return "Everything has been played\nAdd some new music to see it here.";
            if ("Added this month".equals(smartMode))
                return "Nothing added this month\nNew imports will appear here.";
            if (!Arrays.asList(SMART_MODES).contains(smartMode))
                return "No tracks match \"" + smartMode
                        + "\"\nEdit its conditions or choose another list.";
            return "Nothing played yet\nPlay a few tracks to build your Top 100.";
        }
        if ("Playlists".equals(tab)) {
            if (playlists.names().isEmpty())
                return "No playlists yet\nCreate one from the ⋯ menu.";
            return "This playlist is empty\nAdd songs from a song's ⋯ menu.";
        }
        if ("History".equals(tab))
            return "No play history yet\nPlay a track to start your history.";
        if ("Queue".equals(tab))
            return "The queue is empty\nPick a song to start listening.";
        if ("Genres".equals(tab))
            return "No genres found\nYour music may not have genre tags.";
        if ("Folders".equals(tab))
            return "No folders found\nCheck that your music is in the library.";
        return "No songs found\nTry another search or rescan your library.";
    }

    private void buildPlayStats() {
        playCounts.clear();
        lastPlayedMs.clear();
        for (History.Entry entry : history.all()) {
            playCounts.put(entry.song.path, entry.count);
            lastPlayedMs.put(entry.song.path, entry.lastPlayedMs);
        }
    }

    private int playCount(Song song) {
        if (song == null || song.path == null) return 0;
        Integer n = playCounts.get(song.path);
        return n == null ? 0 : n;
    }

    private long lastPlayed(Song song) {
        if (song == null || song.path == null) return 0L;
        Long n = lastPlayedMs.get(song.path);
        return n == null ? 0L : n;
    }

    private void onItemClick(int pos) {
        if (pos < 0 || pos >= viewSongs.size()) return;
        Song picked = viewSongs.get(pos);
        if (selecting) { toggleSelection(picked); return; }
        if (service == null) { toast("Player starting…"); return; }

        if ("Queue".equals(tab)) {
            int at = queueIndexOf(picked);
            if (at >= 0) service.playSongAt(at);
            return;
        }
        if ("History".equals(tab)) {
            List<Song> songs = new ArrayList<>();
            for (History.Entry entry : historyEntries) songs.add(entry.song);
            int at = -1;
            for (int i = 0; i < songs.size(); i++)
                if (songs.get(i).path != null && songs.get(i).path.equals(picked.path)) { at = i; break; }
            service.playQueue(songs, Math.max(0, at));
            return;
        }
        if ("Playlists".equals(tab)) {
            String name = currentPlaylist();
            if (name == null) return;
            List<Song> ordered = songsForPlaylist(name);
            int at = -1;
            for (int i = 0; i < ordered.size(); i++)
                if (ordered.get(i).id == picked.id) { at = i; break; }
            service.playQueue(ordered, Math.max(0, at));
            return;
        }
        if ("Albums".equals(tab)) { service.playQueue(Library.ofAlbum(allSongs, picked), 0); return; }
        if ("Artists".equals(tab)) { service.playQueue(Library.ofArtist(allSongs, picked), 0); return; }
        service.playQueue(new ArrayList<>(viewSongs), pos);
    }

    // ------------------------------------------------------- Multi-select

    private void enterSelection(Song seed) {
        if ("Lyrics".equals(tab)) {
            tab = "Songs";
            updateTabs();
        }
        if (gridMode) {
            gridMode = false;
            if (gridToggle != null) gridToggle.setText("▦");
        }
        selecting = true;
        selectedIds.clear();
        if (seed != null && seed.id > 0) selectedIds.add(seed.id);
        rebuild();
        toast("Select songs, then choose an action");
    }

    private void exitSelection() {
        if (!selecting && selectedIds.isEmpty()) return;
        selecting = false;
        selectedIds.clear();
        rebuild();
    }

    /** Selects every visible song, or clears the selection when all are already picked. */
    private void selectionSelectAll() {
        if (viewSongs.isEmpty()) return;
        boolean all = true;
        for (Song s : viewSongs) {
            if (s.id > 0 && !selectedIds.contains(s.id)) { all = false; break; }
        }
        selectedIds.clear();
        if (!all) for (Song s : viewSongs) if (s.id > 0) selectedIds.add(s.id);
        if (listAdapter != null) listAdapter.notifyDataSetChanged();
        updateSelectionBar();
    }

    private void toggleSelection(Song song) {
        if (song == null) return;
        if (song.id > 0) {
            if (!selectedIds.add(song.id)) selectedIds.remove(song.id);
        }
        if (listAdapter != null) listAdapter.notifyDataSetChanged();
        updateSelectionBar();
    }

    private void updateSelectionBar() {
        if (selectionBar == null) return;
        selectionBar.setVisibility(selecting ? View.VISIBLE : View.GONE);
        if (!selecting) return;
        selectionCount.setText(selectedIds.size() + " selected");
        boolean canRemove = "Queue".equals(tab) || "Playlists".equals(tab)
                || "Favorites".equals(tab);
        selectionRemove.setVisibility(canRemove ? View.VISIBLE : View.GONE);
        selectionRemove.setText("Favorites".equals(tab) ? "Unfavorite" : "Remove");
    }

    private List<Song> selectedSongs() {
        List<Song> out = new ArrayList<>();
        for (Song s : viewSongs) if (selectedIds.contains(s.id)) out.add(s);
        return out;
    }

    private List<Long> idsOf(List<Song> songs) {
        List<Long> ids = new ArrayList<>();
        for (Song s : songs) ids.add(s.id);
        return ids;
    }

    private void selectionAddToQueue() {
        List<Song> songs = selectedSongs();
        if (songs.isEmpty() || service == null) { toast("Select some songs"); return; }
        service.addToQueue(songs);
        toast("Added " + songs.size() + " to queue");
        exitSelection();
    }

    private void selectionAddToPlaylist() {
        final List<Song> songs = selectedSongs();
        if (songs.isEmpty()) { toast("Select some songs"); return; }
        final List<String> names = playlists.names();
        String[] options = new String[names.size() + 1];
        for (int i = 0; i < names.size(); i++) options[i] = names.get(i);
        options[names.size()] = "New playlist…";
        new AlertDialog.Builder(this).setTitle("Add " + songs.size() + " songs")
                .setItems(options, (d, w) -> {
                    if (w == names.size()) {
                        askNewPlaylistFor(idsOf(songs));
                        return;
                    }
                    String name = names.get(w);
                    List<Long> ids = playlists.ids(name);
                    for (Long id : idsOf(songs)) if (!ids.contains(id)) ids.add(id);
                    playlists.save(name, ids);
                    toast("Added " + songs.size() + " to " + name);
                    exitSelection();
                }).show();
    }

    private void selectionFavorite() {
        List<Song> songs = selectedSongs();
        if (songs.isEmpty()) { toast("Select some songs"); return; }
        List<String> paths = new ArrayList<>();
        for (Song s : songs) if (s.path != null) paths.add(s.path);
        favorites.addAll(paths);
        toast("Added " + paths.size() + " to favorites");
        exitSelection();
    }

    private void selectionRemove() {
        List<Song> songs = selectedSongs();
        if (songs.isEmpty()) { toast("Select some songs"); return; }
        if ("Queue".equals(tab) && service != null) {
            service.removeIds(selectedIds);
            toast("Removed from queue");
        } else if ("Playlists".equals(tab)) {
            String name = currentPlaylist();
            if (name != null) {
                List<Long> ids = playlists.ids(name);
                ids.removeAll(selectedIds);
                playlists.save(name, ids);
                toast("Removed from playlist");
            }
        } else if ("Favorites".equals(tab)) {
            for (Song s : songs) favorites.remove(s.path);
            toast("Removed from favorites");
        }
        exitSelection();
    }

    private void toggleFavoriteCurrent() {
        Song s = service == null ? null : service.current();
        if (s == null || s.path == null) { toast("Nothing playing"); return; }
        favorites.toggle(s.path);
        toast(favorites.contains(s.path) ? "Added to favorites" : "Removed from favorites");
        if ("Favorites".equals(tab)) rebuild(); else refresh();
    }

    private boolean handleQueueDrag(android.view.MotionEvent event) {
        if (!"Queue".equals(tab) || service == null) return false;
        // While the queue is filtered, row positions no longer match queue indices.
        if (searchBox != null && !searchBox.getText().toString().trim().isEmpty()) return false;
        int x = (int) event.getX(), y = (int) event.getY();
        int pos = list.pointToPosition(x, y);
        switch (event.getAction()) {
            case android.view.MotionEvent.ACTION_DOWN:
                dragFrom = pos;
                dragStartY = (int) event.getY();
                return false;
            case android.view.MotionEvent.ACTION_MOVE:
                if (dragFrom >= 0 && pos >= 0 && pos != dragFrom
                        && Math.abs((int) event.getY() - dragStartY) > dp(12)) {
                    service.reorder(dragFrom, pos);
                    dragFrom = pos;
                    dragStartY = (int) event.getY();
                    return true;
                }
                return false;
            default:
                dragFrom = -1;
                return false;
        }
    }

    // --------------------------------------------------------- Adapters

    private String nonEmpty(String value, String fallback) {
        return value == null || value.trim().isEmpty() ? fallback : value.trim();
    }

    private String count(int n, String noun) {
        return n + " " + noun + (n == 1 ? "" : "s");
    }

    private String folderLeaf(String folder) {
        String f = folder == null ? "" : folder;
        int slash = Math.max(f.lastIndexOf('/'), f.lastIndexOf('\\'));
        return slash >= 0 && slash + 1 < f.length() ? f.substring(slash + 1) : f;
    }

    private String rowTitle(Song s) {
        if (s == null) return "";
        if ("Albums".equals(tab)) return nonEmpty(s.album, "<unknown album>");
        if ("Artists".equals(tab)) return nonEmpty(s.artist, "<unknown artist>");
        if ("Folders".equals(tab)) return nonEmpty(folderLeaf(s.folder), "<root>");
        return nonEmpty(s.title, s.fileName);
    }

    private String rowSubtitle(Song s) {
        if (s == null) return "";
        String artist = nonEmpty(s.artist, "<unknown>");
        if ("Albums".equals(tab)) {
            String key = Library.albumKey(s);
            Integer tracks = albumTrackCounts.get(key);
            if (tracks == null) tracks = Library.albumTracks(allSongs, s);
            String owner = nonEmpty(s.albumArtistLabel(), artist);
            return owner + "  ·  " + count(tracks, "track")
                    + (s.year > 0 ? "  ·  " + s.year : "");
        }
        if ("Artists".equals(tab)) {
            String key = Library.artistKey(s);
            Integer albums = artistAlbumCounts.get(key);
            Integer tracks = artistTrackCounts.get(key);
            if (albums == null) albums = Library.artistAlbums(allSongs, s);
            if (tracks == null) tracks = Library.artistTracks(allSongs, s);
            return count(albums, "album") + "  ·  " + count(tracks, "track");
        }
        if ("History".equals(tab)) {
            History.Entry entry = historyByPath.get(s.path);
            int plays = entry == null ? 1 : entry.count;
            long last = entry == null ? 0 : entry.lastPlayedMs;
            String when = last == 0 ? ""
                    : DateUtils.getRelativeTimeSpanString(last).toString();
            return count(plays, "play") + (when.isEmpty() ? "" : "  ·  " + when);
        }
        if ("Favorites".equals(tab)) {
            return artist + "  ·  " + Library.duration(s.durationMs);
        }
        if ("Recent".equals(tab)) {
            String when = s.dateAddedMs <= 0 ? ""
                    : DateUtils.getRelativeTimeSpanString(s.dateAddedMs).toString();
            return artist + (when.isEmpty() ? "" : "  ·  added " + when);
        }
        if ("Top".equals(tab)) {
            return count(playCount(s), "play") + "  ·  " + artist;
        }
        return artist + "  ·  " + Library.duration(s.durationMs);
    }

    private boolean rowActive(Song s) {
        Song current = service == null ? null : service.current();
        if (s == null || current == null) return false;
        if (s.id == current.id) return true;
        if ("Albums".equals(tab)) return Library.sameAlbum(s, current);
        if ("Artists".equals(tab)) return Library.sameArtist(s, current);
        if ("Folders".equals(tab)) return s.folder != null && s.folder.equals(current.folder);
        return false;
    }

    private static class RowViews {
        ImageView art;
        TextView title;
        TextView sub;
        TextView chevron;
        View rule;
        boolean active;
        int accent;
    }

    private class SongListAdapter extends BaseAdapter {
        @Override public int getCount() { return viewSongs.size(); }
        @Override public Song getItem(int pos) { return viewSongs.get(pos); }
        @Override public long getItemId(int pos) { return pos; }

        @Override public View getView(int pos, View convertView, ViewGroup parent) {
            LinearLayout v = (LinearLayout) convertView;
            RowViews h;
            if (v == null) {
                v = row(LinearLayout.HORIZONTAL);
                v.setPadding(dp(8), dp(7), dp(10), dp(7));
                h = new RowViews();
                h.art = new ImageView(MainActivity.this);
                h.art.setLayoutParams(new LinearLayout.LayoutParams(dp(54), dp(54)));
                h.art.setScaleType(ImageView.ScaleType.CENTER_CROP);
                v.addView(h.art);
                LinearLayout texts = row(LinearLayout.VERTICAL);
                texts.setLayoutParams(new LinearLayout.LayoutParams(0,
                        ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
                texts.setPadding(dp(12), dp(2), dp(4), dp(2));
                h.title = label("", 15, Theme.textPrimary());
                h.title.setMaxLines(1);
                h.title.setTypeface(Theme.display());
                h.sub = label("", 12, Theme.sub());
                h.sub.setMaxLines(1);
                texts.addView(h.title);
                texts.addView(h.sub);
                h.rule = new View(MainActivity.this);
                h.rule.setBackgroundColor(Theme.rule());
                LinearLayout.LayoutParams ruleParams = new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, dp(1));
                ruleParams.topMargin = dp(5);
                h.rule.setLayoutParams(ruleParams);
                texts.addView(h.rule);
                v.addView(texts);
                h.chevron = label("›", 18, Theme.muted());
                h.chevron.setGravity(Gravity.CENTER);
                v.addView(h.chevron);
                v.setTag(h);
            } else {
                h = (RowViews) v.getTag();
            }
            Song s = getItem(pos);
            boolean selected = selecting && selectedIds.contains(s.id);
            boolean active = selected || rowActive(s);
            if (h.active != active || h.accent != currentAccent) {
                h.active = active;
                h.accent = currentAccent;
                v.setBackground(active ? Glass.activeCard(currentAccent, 16) : Glass.card(16));
            }
            if (h.rule != null)
                h.rule.setVisibility(Theme.mode() == Theme.PORCELAIN
                    || Theme.mode() == Theme.GLASS ? View.VISIBLE : View.GONE);
            setArtwork(h.art, s, dp(12));
            h.title.setText(rowTitle(s));
            h.title.setTextColor(active ? Theme.activeText() : Theme.textPrimary());
            h.chevron.setText(selecting ? (selected ? "✓" : "○") : "›");
            h.chevron.setTextColor(active ? Theme.activeText() : Theme.muted());
            h.sub.setText(rowSubtitle(s));
            if (animateItems && pos < 12 && animatedRows.add(pos)) {
                v.setAlpha(0f);
                v.setTranslationX(dp(24));
                v.animate().alpha(1f).translationX(0f)
                        .setDuration(320).setStartDelay(pos * 26L)
                        .setInterpolator(new DecelerateInterpolator()).start();
            }
            return v;
        }
    }

    private class AlbumGridAdapter extends BaseAdapter {
        @Override public int getCount() { return viewSongs.size(); }
        @Override public Song getItem(int pos) { return viewSongs.get(pos); }
        @Override public long getItemId(int pos) { return pos; }

        @Override public View getView(int pos, View convertView, ViewGroup parent) {
            LinearLayout v = (LinearLayout) convertView;
            RowViews h;
            if (v == null) {
                v = row(LinearLayout.VERTICAL);
                v.setPadding(dp(7), dp(7), dp(7), dp(10));
                h = new RowViews();
                h.art = new ImageView(MainActivity.this);
                h.art.setLayoutParams(new LinearLayout.LayoutParams(
                        ViewGroup.LayoutParams.MATCH_PARENT, dp(150)));
                h.art.setScaleType(ImageView.ScaleType.CENTER_CROP);
                v.addView(h.art);
                h.title = label("", 13, Theme.textPrimary());
                h.title.setGravity(Gravity.CENTER);
                h.title.setMaxLines(1);
                h.title.setPadding(dp(4), dp(8), dp(4), 0);
                h.title.setTypeface(Theme.display());
                v.addView(h.title);
                v.setTag(h);
            } else {
                h = (RowViews) v.getTag();
            }
            Song s = getItem(pos);
            boolean active = rowActive(s);
            if (h.active != active || h.accent != currentAccent) {
                h.active = active;
                h.accent = currentAccent;
                v.setBackground(active ? Glass.activeCard(currentAccent, 20) : Glass.card(20));
            }
            setArtwork(h.art, s, dp(12));
            h.title.setText(rowTitle(s));
            h.title.setTextColor(active ? Theme.activeText() : Theme.textPrimary());
            return v;
        }
    }

    private Drawable placeholderCard(int radius) {
        if (placeholderArt == null || placeholderTheme != Theme.mode()) {
            placeholderArt = Glass.card(radius);
            placeholderTheme = Theme.mode();
        }
        return placeholderArt;
    }

    /** Binds artwork without doing MediaMetadataRetriever work on the main thread. */
    private void setArtwork(ImageView view, Song song, float radius) {
        final String key = song == null || song.path == null ? "" : song.path;
        view.setTag(key);
        Drawable cached = Art.peekRounded(key, radius);
        if (cached != null) {
            view.setImageDrawable(cached);
            return;
        }
        view.setImageDrawable(placeholderCard(dp(12)));
        if (key.isEmpty()) return;

        List<ImageView> waiting = pendingArtViews.get(key);
        if (waiting != null) {
            waiting.add(view);
            return;
        }
        waiting = new ArrayList<>();
        waiting.add(view);
        pendingArtViews.put(key, waiting);
        artLoader.execute(() -> {
            Bitmap bitmap = null;
            try { bitmap = Art.get(MainActivity.this, song); } catch (Exception ignored) {}
            final Drawable result = bitmap == null ? null : Art.roundedCached(bitmap, radius, key);
            runOnUiThread(() -> {
                List<ImageView> views = pendingArtViews.remove(key);
                if (views == null) return;
                for (ImageView iv : views) {
                    if (key.equals(iv.getTag()))
                        iv.setImageDrawable(result == null ? placeholderCard(dp(12)) : result);
                }
            });
        });
    }

    /** History rows may not exist in the current library; prefer the library Song for IDs. */
    private Song resolveSong(Song song) {
        if (song == null) return null;
        for (Song candidate : allSongs)
            if (candidate.path != null && candidate.path.equals(song.path)) return candidate;
        return song;
    }

    // ---------------------------------------------------------- Menus

    private void showItemMenu(View anchor, int pos) {
        if (pos < 0 || pos >= viewSongs.size()) return;
        final Song song = resolveSong(viewSongs.get(pos));
        PopupMenu menu = new PopupMenu(this, anchor);
        Menu m = menu.getMenu();
        m.add("Play now");
        m.add("Play next");
        m.add("Add to queue");
        final boolean isFavorite = favorites.contains(song.path);
        m.add(isFavorite ? "Remove favorite" : "Favorite").setOnMenuItemClickListener(item -> {
            favorites.toggle(song.path);
            toast(favorites.contains(song.path) ? "Added to favorites" : "Removed from favorites");
            if ("Favorites".equals(tab)) rebuild(); else refresh();
            return true;
        });
        m.add("Select multiple").setOnMenuItemClickListener(item -> {
            enterSelection(song);
            return true;
        });
        SubMenu pl = m.addSubMenu("Add to playlist");
        for (final String name : playlists.names()) {
            pl.add(name).setOnMenuItemClickListener(item -> {
                List<Long> ids = playlists.ids(name);
                if (!ids.contains(song.id)) { ids.add(song.id); playlists.save(name, ids); toast("Added"); }
                return true;
            });
        }
        pl.add("New playlist…").setOnMenuItemClickListener(item -> { askNewPlaylist(song); return true; });
        if ("Queue".equals(tab)) {
            final int qpos = queueIndexOf(song);
            if (qpos >= 0) {
                m.add("Move up").setOnMenuItemClickListener(item -> { moveQueue(qpos, -1); return true; });
                m.add("Move down").setOnMenuItemClickListener(item -> { moveQueue(qpos, 1); return true; });
                m.add("Remove from queue").setOnMenuItemClickListener(item -> {
                    service.removeAt(qpos); rebuild(); return true;
                });
            }
        }
        if ("Playlists".equals(tab))
            m.add("Remove from playlist").setOnMenuItemClickListener(item -> {
                String name = currentPlaylist();
                if (name == null) return true;
                List<Long> ids = playlists.ids(name);
                ids.remove(song.id);
                playlists.save(name, ids);
                rebuild();
                return true;
            });
        if ("History".equals(tab))
            m.add("Remove from history").setOnMenuItemClickListener(item -> {
                history.remove(song.path);
                rebuild();
                return true;
            });
        if (!song.isCue())
            m.add("Edit tags").setOnMenuItemClickListener(item -> {
                editTags(song);
                return true;
            });
        menu.setOnMenuItemClickListener(item -> {
            String title = item.getTitle().toString();
            if (service == null) return true;
            if ("Play now".equals(title)) onItemClick(pos);
            else if ("Play next".equals(title)) { service.insertNext(song); toast("Playing next"); }
            else if ("Add to queue".equals(title)) {
                List<Song> one = new ArrayList<>(); one.add(song);
                service.addToQueue(one);
                toast("Added to queue");
            }
            return true;
        });
        menu.show();
    }

    private void moveQueue(int pos, int delta) {
        if (service == null) return;
        int to = pos + delta;
        if (to < 0 || to >= service.queue().size()) return;
        service.reorder(pos, to);
        rebuild();
    }

    private void showMainMenu(View anchor) {
        PopupMenu menu = new PopupMenu(this, anchor);
        Menu m = menu.getMenu();
        m.add("New playlist");
        m.add("Save queue as playlist");
        m.add("Manage playlists");
        m.add("Select songs");
        m.add("Sleep timer");
        m.add("Settings");
        m.add("About");
        menu.setOnMenuItemClickListener(item -> {
            switch (item.getTitle().toString()) {
                case "New playlist": askNewPlaylist(null); break;
                case "Save queue as playlist": saveQueueAsPlaylist(); break;
                case "Manage playlists": managePlaylists(); break;
                case "Select songs": enterSelection(null); break;
                case "Sleep timer": askSleepTimer(); break;
                case "Settings": openSettings(); break;
                case "About": about(); break;
            }
            return true;
        });
        menu.show();
    }

    // -------------------------------------------------- Smart playlists

    private void showSmartChooser() {
        final List<String> saved = smartPlaylists.names();
        final List<String> options = new ArrayList<>(Arrays.asList(SMART_MODES));
        options.addAll(saved);
        options.add("Manage smart playlists…");
        new AlertDialog.Builder(this).setTitle("Smart playlist")
                .setItems(options.toArray(new String[0]), (d, w) -> {
                    if (w < SMART_MODES.length) {
                        selectSmartMode(SMART_MODES[w]);
                    } else if (w == options.size() - 1) {
                        manageSmartLists();
                    } else {
                        selectSmartMode(saved.get(w - SMART_MODES.length));
                    }
                }).show();
    }

    private void selectSmartMode(String mode) {
        smartMode = mode;
        settings.edit().putString("ui_smart", mode).apply();
        if (smartPicker != null) smartPicker.setText("Smart: " + mode);
        rebuild();
    }

    private void manageSmartLists() {
        final List<String> names = smartPlaylists.names();
        final List<String> options = new ArrayList<>(names);
        options.add("New smart playlist…");
        new AlertDialog.Builder(this).setTitle("Smart playlists")
                .setItems(options.toArray(new String[0]), (d, w) -> {
                    if (w == names.size()) {
                        askSmartName();
                    } else {
                        String name = names.get(w);
                        showSmartEditor(name, smartPlaylists.rules(name), false);
                    }
                }).show();
    }

    private void askSmartName() {
        final EditText input = new EditText(this);
        input.setHint("Smart playlist name");
        input.setTextColor(Theme.textPrimary());
        new AlertDialog.Builder(this).setTitle("New smart playlist").setView(input)
                .setPositiveButton("Create", (d, w) -> {
                    String name = input.getText().toString().trim();
                    if (name.isEmpty()) { toast("Enter a name"); return; }
                    if (Arrays.asList(SMART_MODES).contains(name)) {
                        toast("That name is reserved");
                        return;
                    }
                    if (smartPlaylists.names().contains(name)) {
                        showSmartEditor(name, smartPlaylists.rules(name), false);
                    } else {
                        showSmartEditor(name, new ArrayList<>(), true);
                    }
                }).setNegativeButton("Cancel", null).show();
    }

    private void showSmartEditor(final String name, final List<SmartPlaylists.Rule> draft,
                                 final boolean isNew) {
        final LinearLayout box = row(LinearLayout.VERTICAL);
        box.setPadding(dp(18), dp(4), dp(18), dp(4));
        ScrollView scroll = new ScrollView(this);
        scroll.addView(box);
        final AlertDialog dialog = new AlertDialog.Builder(this)
                .setTitle("Smart: " + name)
                .setView(scroll)
                .setPositiveButton("Save", (d, w) -> {
                    if (draft.isEmpty()) {
                        toast("Add at least one condition");
                        showSmartEditor(name, draft, isNew);
                        return;
                    }
                    smartPlaylists.save(name, draft);
                    selectSmartMode(name);
                    toast("Smart playlist saved");
                })
                .setNegativeButton("Cancel", null)
                .setNeutralButton(isNew ? null : "Delete",
                        (d, w) -> confirmDeleteSmart(name))
                .create();
        renderSmartRules(box, name, draft, isNew, dialog);
        dialog.show();
    }

    private void renderSmartRules(final LinearLayout box, final String name,
                                  final List<SmartPlaylists.Rule> draft,
                                  final boolean isNew, final AlertDialog dialog) {
        box.removeAllViews();
        if (draft.isEmpty()) {
            TextView hint = label("No conditions yet. Add at least one.", 12, Theme.sub());
            hint.setPadding(0, dp(8), 0, dp(8));
            box.addView(hint);
        }
        for (int i = 0; i < draft.size(); i++) {
            final int index = i;
            LinearLayout row = row(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, dp(8), 0, dp(8));
            TextView text = label("• " + draft.get(i).describe(), 13, Theme.textPrimary());
            text.setLayoutParams(new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            row.addView(text);
            TextView remove = label("✕", 15, Theme.textPrimary());
            remove.setAlpha(0.6f);
            remove.setPadding(dp(10), 0, dp(4), 0);
            remove.setOnClickListener(v -> {
                draft.remove(index);
                renderSmartRules(box, name, draft, isNew, dialog);
            });
            row.addView(remove);
            box.addView(row);
        }
        TextView add = chip("＋ Add condition", true,
                v -> askSmartField(name, draft, isNew, dialog, box));
        LinearLayout.LayoutParams addParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        addParams.topMargin = dp(12);
        add.setLayoutParams(addParams);
        box.addView(add);
    }

    private void askSmartField(final String name, final List<SmartPlaylists.Rule> draft,
                               final boolean isNew, final AlertDialog dialog,
                               final LinearLayout box) {
        final String[] fields = {"Title", "Artist", "Album", "Folder", "Album artist",
                "Year", "Duration", "Play count", "Date added", "Last played",
                "Format", "Bitrate", "Sample rate", "Favourite", "Played"};
        new AlertDialog.Builder(this).setTitle("Add condition")
                .setItems(fields, (d, w) -> {
                    String field = fields[w];
                    switch (field) {
                        case "Title":
                            askSmartOperator("title", false, name, draft, isNew, dialog, box);
                            break;
                        case "Artist":
                            askSmartOperator("artist", false, name, draft, isNew, dialog, box);
                            break;
                        case "Album":
                            askSmartOperator("album", false, name, draft, isNew, dialog, box);
                            break;
                        case "Folder":
                            askSmartOperator("folder", false, name, draft, isNew, dialog, box);
                            break;
                        case "Album artist":
                            askSmartOperator("albumArtist", false,
                                    name, draft, isNew, dialog, box);
                            break;
                        case "Format":
                            askSmartOperator("format", false, name, draft, isNew, dialog, box);
                            break;
                        case "Year":
                            askSmartOperator("year", true, name, draft, isNew, dialog, box);
                            break;
                        case "Duration":
                            askSmartOperator("duration", true, name, draft, isNew, dialog, box);
                            break;
                        case "Play count":
                            askSmartOperator("playCount", true,
                                    name, draft, isNew, dialog, box);
                            break;
                        case "Bitrate":
                            askSmartOperator("bitrate", true, name, draft, isNew, dialog, box);
                            break;
                        case "Sample rate":
                            askSmartOperator("sampleRate", true,
                                    name, draft, isNew, dialog, box);
                            break;
                        case "Date added":
                            askSmartValue("added", "within", name, draft, isNew, dialog, box);
                            break;
                        case "Last played":
                            new AlertDialog.Builder(this).setTitle("Last played")
                                    .setItems(new String[]{
                                            "Played in the last N days",
                                            "Not played in the last N days"}, (d2, w2) -> {
                                        askSmartValue("lastPlayed",
                                                w2 == 0 ? "within" : "notWithin",
                                                name, draft, isNew, dialog, box);
                                    }).show();
                            break;
                        case "Favourite":
                            draft.add(new SmartPlaylists.Rule("favorite", "is", "true"));
                            renderSmartRules(box, name, draft, isNew, dialog);
                            break;
                        case "Played":
                            new AlertDialog.Builder(this).setTitle("Played")
                                    .setItems(new String[]{"Played", "Never played"}, (d2, w2) -> {
                                        draft.add(new SmartPlaylists.Rule("played",
                                                w2 == 0 ? "is" : "isNot", "true"));
                                        renderSmartRules(box, name, draft, isNew, dialog);
                                    }).show();
                            break;
                        default:
                            break;
                    }
                }).show();
    }

    private void askSmartOperator(final String field, final boolean numeric,
                                  final String name, final List<SmartPlaylists.Rule> draft,
                                  final boolean isNew, final AlertDialog dialog,
                                  final LinearLayout box) {
        final String[] ops = numeric
                ? new String[]{"atLeast", "atMost", "equals"}
                : new String[]{"contains", "equals"};
        String[] labels = numeric
                ? new String[]{"at least", "at most", "equals"}
                : new String[]{"contains", "is exactly"};
        new AlertDialog.Builder(this).setTitle("Condition")
                .setItems(labels, (d, w) -> askSmartValue(field, ops[w],
                        name, draft, isNew, dialog, box)).show();
    }

    private void askSmartValue(final String field, final String op, final String name,
                               final List<SmartPlaylists.Rule> draft, final boolean isNew,
                               final AlertDialog dialog, final LinearLayout box) {
        final boolean decimal = "sampleRate".equals(field);
        final boolean numeric = decimal || "year".equals(field) || "duration".equals(field)
                || "playCount".equals(field) || "bitrate".equals(field)
                || "added".equals(field) || "lastPlayed".equals(field);
        final EditText input = new EditText(this);
        input.setTextColor(Theme.textPrimary());
        input.setHint("year".equals(field) ? "Year"
                : "duration".equals(field) ? "Minutes"
                : "playCount".equals(field) ? "Times played"
                : "added".equals(field) || "lastPlayed".equals(field) ? "Days"
                : "bitrate".equals(field) ? "kbps"
                : "sampleRate".equals(field) ? "kHz"
                : "format".equals(field) ? "FLAC, MP3…" : "Text");
        if (numeric) {
            input.setInputType(android.text.InputType.TYPE_CLASS_NUMBER
                    | (decimal ? android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL : 0));
        }
        new AlertDialog.Builder(this).setTitle("Value").setView(input)
                .setPositiveButton("Add", (d, w) -> {
                    String value = input.getText().toString().trim();
                    if (value.isEmpty()) { toast("Enter a value"); return; }
                    if (numeric) {
                        try {
                            if (decimal) Float.parseFloat(value);
                            else Integer.parseInt(value);
                        } catch (NumberFormatException e) {
                            toast("Enter a number");
                            return;
                        }
                    }
                    draft.add(new SmartPlaylists.Rule(field, op, value));
                    renderSmartRules(box, name, draft, isNew, dialog);
                }).setNegativeButton("Cancel", null).show();
    }

    private void confirmDeleteSmart(final String name) {
        new AlertDialog.Builder(this).setTitle("Delete smart playlist")
                .setMessage("Delete \"" + name + "\"?")
                .setPositiveButton("Delete", (d, w) -> {
                    smartPlaylists.delete(name);
                    if (name.equals(smartMode)) {
                        smartMode = "Never played";
                        settings.edit().putString("ui_smart", smartMode).apply();
                        if (smartPicker != null)
                            smartPicker.setText("Smart: " + smartMode);
                    }
                    rebuild();
                    toast("Smart playlist deleted");
                })
                .setNegativeButton("Cancel", null).show();
    }

    // --------------------------------------------------------- Dialogs

    private void askNewPlaylist(final Song first) {
        List<Long> seed = new ArrayList<>();
        if (first != null) seed.add(first.id);
        askNewPlaylistFor(seed);
    }

    private void askNewPlaylistFor(final List<Long> seed) {
        final EditText input = new EditText(this);
        input.setHint("Playlist name");
        input.setTextColor(Theme.textPrimary());
        new AlertDialog.Builder(this).setTitle("New playlist").setView(input)
                .setPositiveButton("Create", (d, w) -> {
                    String name = input.getText().toString().trim();
                    if (name.isEmpty()) { toast("Enter a name"); return; }
                    List<Long> ids = new ArrayList<>();
                    if (seed != null) ids.addAll(seed);
                    playlists.save(name, ids);
                    selecting = false;
                    selectedIds.clear();
                    tab = "Playlists";
                    playlistPicker.setText("Playlist: " + name);
                    rebuild();
                })
                .setNegativeButton("Cancel", null).show();
    }

    private void saveQueueAsPlaylist() {
        if (service == null || service.queue().isEmpty()) { toast("Queue is empty"); return; }
        final EditText input = new EditText(this);
        input.setHint("Playlist name");
        input.setTextColor(Theme.textPrimary());
        new AlertDialog.Builder(this).setTitle("Save queue").setView(input)
                .setPositiveButton("Save", (d, w) -> {
                    String name = input.getText().toString().trim();
                    if (name.isEmpty()) return;
                    List<Long> ids = new ArrayList<>();
                    for (Song s : service.queue()) ids.add(s.id);
                    playlists.save(name, ids);
                    toast("Saved " + ids.size() + " songs");
                }).setNegativeButton("Cancel", null).show();
    }

    private void managePlaylists() {
        final List<String> names = playlists.names();
        if (names.isEmpty()) { toast("No playlists yet"); return; }
        new AlertDialog.Builder(this).setTitle("Playlists")
                .setItems(names.toArray(new String[0]), (d, which) -> {
                    final String name = names.get(which);
                    new AlertDialog.Builder(this).setTitle(name)
                            .setItems(new String[]{"Play", "Rename", "Delete", "Copy text"}, (d2, w2) -> {
                                if (w2 == 0) {
                                    List<Song> songs = songsForPlaylist(name);
                                    if (service != null) service.playQueue(songs, 0);
                                    tab = "Queue";
                                    rebuild();
                                } else if (w2 == 1) {
                                    final EditText input = new EditText(this);
                                    input.setText(name);
                                    new AlertDialog.Builder(this).setTitle("Rename").setView(input)
                                            .setPositiveButton("OK", (d3, w3) -> {
                                                String nn = input.getText().toString().trim();
                                                if (!nn.isEmpty()) { playlists.rename(name, nn); rebuild(); }
                                            }).setNegativeButton("Cancel", null).show();
                                } else if (w2 == 2) {
                                    new AlertDialog.Builder(this).setMessage("Delete \"" + name + "\"?")
                                            .setPositiveButton("Delete", (d3, w3) -> { playlists.delete(name); rebuild(); })
                                            .setNegativeButton("Cancel", null).show();
                                } else {
                                    android.content.ClipboardManager cb = (android.content.ClipboardManager)
                                            getSystemService(CLIPBOARD_SERVICE);
                                    cb.setPrimaryClip(android.content.ClipData.newPlainText(
                                            "playlists", playlists.exportAll()));
                                    toast("Copied");
                                }
                            }).show();
                }).show();
    }

    private void askABRepeat() {
        if (service == null) { toast("Playback unavailable"); return; }
        boolean canClear = service.abActive() || service.abStartMs() >= 0;
        String title = service.abActive()
                ? "A–B: " + Library.duration(service.abStartMs())
                        + " – " + Library.duration(service.abEndMs())
                : "A–B repeat";
        new AlertDialog.Builder(this).setTitle(title)
                .setItems(new String[]{"Set A here", "Set B here and loop",
                        canClear ? "Clear A–B" : "Close"}, (d, w) -> {
                    if (w == 0) {
                        service.setABStart();
                        toast("A at " + Library.duration(service.abStartMs()));
                    } else if (w == 1) {
                        service.setABEndAndLoop();
                        toast(service.abActive()
                                ? "Looping " + Library.duration(service.abStartMs())
                                        + " – " + Library.duration(service.abEndMs())
                                : "Set A earlier in the track first");
                    } else {
                        service.clearAB();
                        if (canClear) toast("A–B cleared");
                    }
                }).show();
    }

    private void askSleepTimer() {
        final String[] mins = {"Off", "End of track", "5 min", "10 min", "15 min",
                "30 min", "45 min", "60 min"};
        new AlertDialog.Builder(this).setTitle("Sleep timer")
                .setItems(mins, (d, w) -> {
                    if (service == null) return;
                    if (w == 1) {
                        service.setSleepAtTrackEnd(true);
                        toast("Sleep at end of track");
                    } else if (w == 0) {
                        service.setSleepTimer(0);
                        toast("Sleep timer off");
                    } else {
                        service.setSleepTimer(Integer.parseInt(mins[w].split(" ")[0]));
                        toast("Sleep timer: " + mins[w]);
                    }
                }).show();
    }

    private void askSpeed() {
        final String[] speeds = {"0.5x", "0.75x", "1x", "1.25x", "1.5x", "2x"};
        new AlertDialog.Builder(this).setTitle("Playback speed")
                .setItems(speeds, (d, w) -> {
                    if (service != null) service.setSpeed(Float.parseFloat(speeds[w].replace("x", "")));
                    refresh();
                }).show();
    }

    private void askVolume() {
        SeekBar sb = new SeekBar(this);
        sb.setMax(100);
        sb.setProgress(service == null ? 100 : Math.round(service.volume() * 100));
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar s, int p, boolean fromUser) {
                if (fromUser && service != null) service.setVolume(p / 100f);
            }
            public void onStartTrackingTouch(SeekBar s) {}
            public void onStopTrackingTouch(SeekBar s) {}
        });
        new AlertDialog.Builder(this).setTitle("Playback volume").setView(sb)
                .setPositiveButton("Done", null).show();
    }

    private void askBalance() {
        SeekBar sb = new SeekBar(this);
        sb.setMax(100);
        sb.setProgress(service == null ? 50 : Math.round(service.balance() * 100));
        final TextView value = label(balanceLabel(sb.getProgress()), 13, Theme.sub());
        value.setGravity(Gravity.CENTER);
        LinearLayout box = row(LinearLayout.VERTICAL);
        box.setPadding(dp(18), dp(8), dp(18), dp(4));
        box.addView(value);
        box.addView(sb);
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar s, int p, boolean fromUser) {
                value.setText(balanceLabel(p));
                if (fromUser && service != null) service.setBalance(p / 100f);
            }
            public void onStartTrackingTouch(SeekBar s) {}
            public void onStopTrackingTouch(SeekBar s) {}
        });
        new AlertDialog.Builder(this).setTitle("Stereo balance").setView(box)
                .setPositiveButton("Done", null).show();
    }

    private String balanceLabel(int p) {
        if (p == 50) return "Centre";
        return p < 50 ? "Left " + (50 - p) * 2 + "%" : "Right " + (p - 50) * 2 + "%";
    }

    private void goToAlbum(Song song) {
        if (song == null || song.album == null || song.album.trim().isEmpty()) {
            toast("No album tag");
            return;
        }
        closePlayer();
        tab = "Songs";
        gridMode = false;
        if (gridToggle != null) gridToggle.setText("▦");
        setQuery(song.album);
        updateTabs();
        rebuild();
    }

    private void goToArtist(Song song) {
        if (song == null || song.artist == null || song.artist.trim().isEmpty()) {
            toast("No artist tag");
            return;
        }
        closePlayer();
        tab = "Songs";
        gridMode = false;
        if (gridToggle != null) gridToggle.setText("▦");
        setQuery(song.artist);
        updateTabs();
        rebuild();
    }

    private interface FloatConsumer { void accept(float value); }

    private void showParametricBands() {
        if (service == null) { toast("Sound settings unavailable"); return; }
        paramEditorBox = row(LinearLayout.VERTICAL);
        paramEditorBox.setPadding(dp(18), dp(8), dp(18), dp(8));
        ScrollView scroll = new ScrollView(this);
        scroll.addView(paramEditorBox);
        paramEditorDialog = new AlertDialog.Builder(this)
                .setTitle("Parametric bands")
                .setView(scroll)
                .setNegativeButton("Close", null)
                .create();
        renderParametricBands();
        paramEditorDialog.show();
    }

    private void renderParametricBands() {
        if (paramEditorBox == null || service == null) return;
        paramEditorBox.removeAllViews();
        List<ParametricEq.Band> bands = service.eqBands();
        if (bands.isEmpty()) {
            TextView hint = label("No bands yet. Add one or load an AutoEQ profile.",
                    12, Theme.sub());
            hint.setPadding(0, dp(6), 0, dp(10));
            paramEditorBox.addView(hint);
        }
        for (int i = 0; i < bands.size(); i++) {
            final int index = i;
            final ParametricEq.Band band = bands.get(i);
            LinearLayout row = row(LinearLayout.HORIZONTAL);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(0, dp(9), 0, dp(9));
            TextView text = label(band.describe(), 13, Theme.textPrimary());
            text.setLayoutParams(new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            text.setOnClickListener(v -> askBandType(index));
            row.addView(text);
            TextView remove = label("✕", 15, Theme.textPrimary());
            remove.setAlpha(0.6f);
            remove.setPadding(dp(10), 0, dp(4), 0);
            remove.setOnClickListener(v -> {
                List<ParametricEq.Band> copy = new ArrayList<>(service.eqBands());
                if (index < copy.size()) copy.remove(index);
                service.setEqBands(copy);
                service.setEqProfileName(null);
                renderParametricBands();
            });
            row.addView(remove);
            paramEditorBox.addView(row);
            View line = new View(this);
            line.setBackgroundColor(Theme.rule());
            LinearLayout.LayoutParams lineParams = new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, 1);
            lineParams.leftMargin = dp(4);
            lineParams.rightMargin = dp(4);
            line.setLayoutParams(lineParams);
            paramEditorBox.addView(line);
        }
        LinearLayout actions = row(LinearLayout.HORIZONTAL);
        actions.setPadding(0, dp(10), 0, 0);
        actions.addView(chip("＋ Add band", false, v -> askBandType(-1)));
        actions.addView(chip("Load AutoEQ…", false, v -> {
            if (paramEditorDialog != null) paramEditorDialog.dismiss();
            importAutoEq();
        }));
        paramEditorBox.addView(actions);
    }

    private void askBandType(final int index) {
        if (service == null) return;
        final List<ParametricEq.Band> current = service.eqBands();
        final ParametricEq.Band existing = index >= 0 && index < current.size()
                ? current.get(index) : null;
        final String[] labels = {"Peaking", "Low shelf", "High shelf"};
        new AlertDialog.Builder(this).setTitle("Filter type")
                .setItems(labels, (d, w) -> {
                    final String type = w == 1 ? ParametricEq.LOW_SHELF
                            : w == 2 ? ParametricEq.HIGH_SHELF : ParametricEq.PEAKING;
                    final float freq = existing == null ? 1000f : existing.freq;
                    final float gain = existing == null ? 0f : existing.gainDb;
                    final float q = existing == null ? 1f : existing.q;
                    askBandNumber("Frequency", "Hz", freq, 20f, 20000f, f ->
                            askBandNumber("Gain", "dB", gain, -24f, 24f, g ->
                                    askBandNumber("Q", "Q factor", q, 0.1f, 10f, qv -> {
                                        List<ParametricEq.Band> bands =
                                                new ArrayList<>(service.eqBands());
                                        ParametricEq.Band band =
                                                new ParametricEq.Band(type, f, g, qv);
                                        if (index >= 0 && index < bands.size()) {
                                            bands.set(index, band);
                                        } else {
                                            if (bands.size() >= ParametricEq.MAX_BANDS) {
                                                toast("Maximum 16 bands");
                                                return;
                                            }
                                            bands.add(band);
                                        }
                                        service.setEqBands(bands);
                                        service.setEqProfileName(null);
                                        service.setEqParametric(true);
                                        service.setEqEnabled(true);
                                        renderParametricBands();
                                        toast("Band saved");
                                    })));
                }).show();
    }

    private void askBandNumber(String title, String hint, float current,
                               float min, float max, final FloatConsumer onValue) {
        final EditText input = new EditText(this);
        input.setTextColor(Theme.textPrimary());
        input.setHint(hint);
        input.setSelectAllOnFocus(true);
        input.setInputType(android.text.InputType.TYPE_CLASS_NUMBER
                | android.text.InputType.TYPE_NUMBER_FLAG_DECIMAL
                | android.text.InputType.TYPE_NUMBER_FLAG_SIGNED);
        String shown = current == Math.rint(current)
                ? String.valueOf((int) current)
                : String.format(java.util.Locale.US, "%.2f", current);
        input.setText(shown);
        new AlertDialog.Builder(this).setTitle(title)
                .setMessage("Range " + trimmed(min) + " to " + trimmed(max))
                .setView(input)
                .setPositiveButton("OK", (d, w) -> {
                    try {
                        float value = Float.parseFloat(input.getText().toString().trim());
                        if (value < min || value > max) {
                            toast("Out of range");
                            return;
                        }
                        onValue.accept(value);
                    } catch (NumberFormatException e) {
                        toast("Enter a number");
                    }
                })
                .setNegativeButton("Cancel", null).show();
    }

    private static String trimmed(float value) {
        return value == Math.rint(value) ? String.valueOf((int) value)
                : String.format(java.util.Locale.US, "%.1f", value);
    }

    private void importAutoEq() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        // AutoEQ exports plain text; this keeps the picker on documents instead
        // of remembering the last Audio filter.
        intent.setType("text/plain");
        intent.addCategory(Intent.CATEGORY_OPENABLE);
        startActivityForResult(intent, REQ_AUTOEQ);
    }

    private void showEqProfiles() {
        if (service == null) return;
        final List<String> names = eqProfiles.names();
        if (names.isEmpty()) {
            toast("No saved EQ profiles");
            return;
        }
        final List<String> options = new ArrayList<>(names);
        options.add("Delete a profile…");
        new AlertDialog.Builder(this).setTitle("EQ profiles")
                .setItems(options.toArray(new String[0]), (d, w) -> {
                    if (w == names.size()) {
                        deleteEqProfile(names);
                        return;
                    }
                    String name = names.get(w);
                    EqProfiles.Profile profile = eqProfiles.load(name);
                    if (profile == null) return;
                    service.setEqBands(profile.bands);
                    service.setPreamp(profile.preampDb);
                    service.setEqParametric(true);
                    service.setEqEnabled(true);
                    service.setEqProfileName(name);
                    toast("Loaded " + name);
                }).show();
    }

    private void deleteEqProfile(final List<String> names) {
        new AlertDialog.Builder(this).setTitle("Delete profile")
                .setItems(names.toArray(new String[0]), (d, w) -> {
                    final String name = names.get(w);
                    new AlertDialog.Builder(this)
                            .setMessage("Delete \"" + name + "\"?")
                            .setPositiveButton("Delete", (d2, w2) -> {
                                eqProfiles.delete(name);
                                if (name.equals(service.eqProfileName()))
                                    service.setEqProfileName(null);
                                toast("Profile deleted");
                            })
                            .setNegativeButton("Cancel", null).show();
                })
                .setNegativeButton("Cancel", null).show();
    }

    private void askSaveEqProfile() {
        if (service == null) return;
        if (service.eqBands().isEmpty()) {
            toast("Add or import bands first");
            return;
        }
        final EditText input = new EditText(this);
        input.setTextColor(Theme.textPrimary());
        input.setHint("Profile name");
        if (service.eqProfileName() != null) input.setText(service.eqProfileName());
        new AlertDialog.Builder(this).setTitle("Save EQ profile").setView(input)
                .setPositiveButton("Save", (d, w) -> {
                    String name = input.getText().toString().trim();
                    if (name.isEmpty()) { toast("Enter a name"); return; }
                    eqProfiles.save(name, service.eqBands(), service.preampDb());
                    service.setEqProfileName(name);
                    toast("Saved " + name);
                })
                .setNegativeButton("Cancel", null).show();
    }

    private void findDuplicates() {
        Map<String, List<Song>> groups = new HashMap<>();
        for (Song s : allSongs) {
            String title = s.title == null ? "" : s.title.trim().toLowerCase(Locale.ROOT);
            if (title.isEmpty()) continue;
            String artist = s.artist == null ? "" : s.artist.trim().toLowerCase(Locale.ROOT);
            String key = title + "|" + artist;
            List<Song> list = groups.get(key);
            if (list == null) {
                list = new ArrayList<>();
                groups.put(key, list);
            }
            list.add(s);
        }
        final List<List<Song>> dupes = new ArrayList<>();
        for (List<Song> group : groups.values()) if (group.size() > 1) dupes.add(group);
        if (dupes.isEmpty()) {
            toast("No duplicates found");
            return;
        }
        Collections.sort(dupes, (a, b) ->
                String.valueOf(a.get(0).title).compareToIgnoreCase(String.valueOf(b.get(0).title)));
        String[] items = new String[dupes.size()];
        for (int i = 0; i < dupes.size(); i++) {
            Song s = dupes.get(i).get(0);
            items[i] = s.label() + "  (" + dupes.get(i).size() + " copies)";
        }
        new AlertDialog.Builder(this).setTitle("Duplicate tracks")
                .setItems(items, (d, w) -> showDuplicateGroup(dupes.get(w)))
                .setNegativeButton("Close", null)
                .show();
    }

    private void showDuplicateGroup(List<Song> group) {
        String[] rows = new String[group.size()];
        for (int i = 0; i < group.size(); i++) {
            Song s = group.get(i);
            rows[i] = Library.duration(s.durationMs) + "  ·  " + s.path;
        }
        new AlertDialog.Builder(this).setTitle(group.get(0).label())
                .setItems(rows, (d, w) -> {
                    if (service == null) return;
                    List<Song> one = new ArrayList<>();
                    one.add(group.get(w));
                    service.playQueue(one, 0);
                })
                .setNegativeButton("Close", null)
                .show();
    }

    /** Maps a row in the possibly-filtered Queue view back to its real queue position. */
    private int queueIndexOf(Song song) {
        if (service == null || song == null) return -1;
        List<Song> q = service.queue();
        for (int i = 0; i < q.size(); i++) {
            Song s = q.get(i);
            if (s == song) return i;
            if (s.id > 0 && s.id == song.id) return i;
            if (s.path != null && s.path.equals(song.path)) return i;
        }
        return -1;
    }

    private void askFade() {
        final String[] values = {"2 s", "4 s", "5 s", "8 s", "10 s", "15 s"};
        new AlertDialog.Builder(this).setTitle("Crossfade length")
                .setItems(values, (d, w) -> {
                    if (service != null) service.setFadeSeconds(Integer.parseInt(values[w].split(" ")[0]));
                }).show();
    }

    private void chooseExcluded() {
        final List<String> folders = Library.folders(allSongs);
        if (folders.isEmpty()) { toast("No folders found"); return; }
        final Set<String> excluded = excludedFolders();
        boolean[] checked = new boolean[folders.size()];
        for (int i = 0; i < folders.size(); i++) checked[i] = excluded.contains(folders.get(i));
        new AlertDialog.Builder(this).setTitle("Folders to hide")
                .setMultiChoiceItems(folders.toArray(new String[0]), checked,
                        (DialogInterface d, int w, boolean on) -> {
                            if (on) excluded.add(folders.get(w)); else excluded.remove(folders.get(w));
                        })
                .setPositiveButton("Apply", (d, w) -> {
                    StringBuilder sb = new StringBuilder();
                    for (String f : excluded) sb.append(f).append('\n');
                    settings.edit().putString("excluded_folders", sb.toString()).apply();
                    loadLibrary();
                    toast("Library updated");
                })
                .setNegativeButton("Cancel", null).show();
    }

    private TextView soundSection(String text) {
        TextView t = section(text);
        t.setPadding(0, dp(12), 0, dp(4));
        return t;
    }

    private SeekBar soundSlider(int max, int progress) {
        SeekBar sb = new SeekBar(this);
        sb.setMax(max);
        sb.setProgress(progress);
        int radius = dp(5);
        LayerDrawable layers = new LayerDrawable(new Drawable[]{
                Glass.sliderTrack(currentAccent, radius),
                Glass.sliderProgress(currentAccent, radius),
                new ColorDrawable(Color.TRANSPARENT)});
        layers.setId(0, android.R.id.background);
        layers.setId(1, android.R.id.progress);
        layers.setId(2, android.R.id.secondaryProgress);
        layers.setLayerInset(1, 0, dp(4), 0, dp(4));
        sb.setProgressDrawable(layers);
        sb.setThumb(Glass.sliderThumb(currentAccent, dp(26)));
        return sb;
    }

    private void showSound() {
        if (service == null) { toast("Sound settings unavailable"); return; }
        boolean bassOk = service.bassBoostAvailable();
        boolean loudOk = service.loudnessAvailable();

        ScrollView scroll = new ScrollView(this);
        scroll.setVerticalFadingEdgeEnabled(true);
        AlertDialog dialog = new AlertDialog.Builder(this).create();
        dialog.setView(scroll);
        dialog.setCanceledOnTouchOutside(true);

        LinearLayout outer = row(LinearLayout.VERTICAL);
        outer.setBackground(Glass.panel(26));
        outer.setPadding(dp(20), dp(18), dp(20), dp(18));
        LinearLayout box = row(LinearLayout.VERTICAL);
        box.addView(section("EQUALIZER"));

        LinearLayout enableRow = row(LinearLayout.HORIZONTAL);
        enableRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView enableLabel = label("Enable 10-band equalizer", 14, Theme.textPrimary());
        enableLabel.setLayoutParams(new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        CheckBox enable = new CheckBox(this);
        enable.setButtonTintList(ColorStateList.valueOf(currentAccent));
        enable.setChecked(service.eqEnabled());
        enable.setOnCheckedChangeListener((b, on) -> service.setEqEnabled(on));
        enableRow.addView(enableLabel);
        enableRow.addView(enable);
        box.addView(enableRow);

        final String[] presetNames = {"Flat", "Rock", "Pop", "Jazz", "Classical", "Bass", "Treble", "Vocal", "Dance"};
        final float[][] presetGains = {
                {0, 0, 0, 0, 0, 0, 0, 0, 0, 0},
                {5, 4, 3, 1, -1, -1, 1, 2, 3, 4},
                {-1, 0, 2, 4, 4, 2, 0, -1, -1, -1},
                {3, 2, 1, 2, -1, -1, 0, 1, 2, 3},
                {4, 3, 2, 0, -1, -1, 0, 2, 3, 4},
                {6, 5, 4, 2, 0, 0, 0, 0, 0, 0},
                {0, 0, 0, 0, 0, 0, 2, 4, 5, 6},
                {-2, -1, 0, 2, 4, 4, 3, 1, 0, -1},
                {4, 3, 1, 0, 0, -1, 1, 3, 4, 4}
        };
        final List<SeekBar> bandBars = new ArrayList<>();
        final List<TextView> bandValues = new ArrayList<>();

        box.addView(soundSection("PRESETS"));
        final List<TextView> presetChips = new ArrayList<>();
        HorizontalScrollView presetsScroll = new HorizontalScrollView(this);
        presetsScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout presets = row(LinearLayout.HORIZONTAL);
        for (int p = 0; p < presetNames.length; p++) {
            final float[] gains = presetGains[p];
            TextView c = chip(presetNames[p], false, v -> {
                service.setEqGains(gains);
                for (TextView other : presetChips) setChipSelected(other, other == v);
                for (int b = 0; b < bandBars.size(); b++) {
                    bandBars.get(b).setProgress(Math.round(gains[b] * 10) + 120);
                    bandValues.get(b).setText(String.format(java.util.Locale.US, "%.1f dB", gains[b]));
                }
            });
            presetChips.add(c);
            presets.addView(c);
        }
        presetsScroll.addView(presets);
        box.addView(presetsScroll);

        box.addView(soundSection("BANDS"));
        float[] currentGains = service.eqGains();
        for (int i = 0; i < EqProcessor.FREQS.length; i++) {
            final int band = i;
            LinearLayout meta = row(LinearLayout.HORIZONTAL);
            TextView freq = label(EqProcessor.FREQS[i] >= 1000
                            ? String.format(java.util.Locale.US, "%.0f kHz", EqProcessor.FREQS[i] / 1000f)
                            : String.format(java.util.Locale.US, "%.0f Hz", EqProcessor.FREQS[i]),
                    12, Theme.sub());
            freq.setLayoutParams(new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            TextView value = label(String.format(java.util.Locale.US, "%.1f dB", currentGains[i]),
                    11, Theme.section());
            meta.addView(freq);
            meta.addView(value);
            box.addView(meta);
            SeekBar sb = soundSlider(240, Math.round(currentGains[i] * 10) + 120);
            sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                public void onProgressChanged(SeekBar s, int p, boolean fromUser) {
                    if (!fromUser) return;
                    float db = (p - 120) / 10f;
                    service.setEqBand(band, db);
                    for (TextView preset : presetChips) setChipSelected(preset, false);
                    value.setText(String.format(java.util.Locale.US, "%.1f dB", db));
                }
                public void onStartTrackingTouch(SeekBar s) {}
                public void onStopTrackingTouch(SeekBar s) {}
            });
            box.addView(sb);
            bandBars.add(sb);
            bandValues.add(value);
        }

        box.addView(soundSection("PARAMETRIC EQ"));
        LinearLayout parametricRow = row(LinearLayout.HORIZONTAL);
        parametricRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView parametricLabel = label("Use parametric profile", 14, Theme.textPrimary());
        parametricLabel.setLayoutParams(new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        CheckBox parametric = new CheckBox(this);
        parametric.setButtonTintList(ColorStateList.valueOf(currentAccent));
        parametric.setChecked(service.eqParametric());
        parametricRow.addView(parametricLabel);
        parametricRow.addView(parametric);
        box.addView(parametricRow);

        final TextView parametricSummary = label("", 11, Theme.sub());
        parametricSummary.setPadding(0, dp(2), 0, dp(8));
        box.addView(parametricSummary);

        final Runnable syncEqMode = () -> {
            boolean graphicOn = !service.eqParametric();
            for (SeekBar sb : bandBars) {
                sb.setEnabled(graphicOn);
                sb.setAlpha(graphicOn ? 1f : 0.35f);
            }
            for (TextView preset : presetChips) {
                preset.setEnabled(graphicOn);
                preset.setAlpha(graphicOn ? 1f : 0.35f);
            }
            int count = service.eqBands().size();
            String profile = service.eqProfileName();
            if (count == 0) {
                parametricSummary.setText("No bands yet — edit or import an AutoEQ profile");
            } else if (profile != null) {
                parametricSummary.setText(profile + " · " + count
                        + (count == 1 ? " band" : " bands"));
            } else {
                parametricSummary.setText("Custom · " + count
                        + (count == 1 ? " band" : " bands")
                        + " · replaces the graphic bands");
            }
        };
        final Runnable syncMode = syncEqMode;
        parametric.setOnCheckedChangeListener((b, on) -> {
            service.setEqParametric(on);
            syncMode.run();
        });
        syncMode.run();

        HorizontalScrollView eqTools = new HorizontalScrollView(this);
        eqTools.setHorizontalScrollBarEnabled(false);
        LinearLayout eqToolRow = row(LinearLayout.HORIZONTAL);
        eqToolRow.addView(chip("Edit bands", false, v -> {
            dialog.dismiss();
            showParametricBands();
        }));
        eqToolRow.addView(chip("Import AutoEQ .txt", false, v -> {
            dialog.dismiss();
            importAutoEq();
        }));
        eqToolRow.addView(chip("Profiles", false, v -> {
            dialog.dismiss();
            showEqProfiles();
        }));
        eqToolRow.addView(chip("Save profile", false, v -> {
            dialog.dismiss();
            askSaveEqProfile();
        }));
        eqToolRow.addView(chip("Clear bands", false, v -> {
            service.setEqBands(new ArrayList<>());
            service.setEqProfileName(null);
            parametric.setChecked(false);
            syncMode.run();
            toast("Parametric bands cleared");
        }));
        eqTools.addView(eqToolRow);
        box.addView(eqTools);

        box.addView(soundSection("PREAMP & LIMITER"));
        LinearLayout preampMeta = row(LinearLayout.HORIZONTAL);
        TextView preampName = label("Preamp", 12, Theme.textPrimary());
        preampName.setLayoutParams(new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView preampValue = label(String.format(java.util.Locale.US, "%+.1f dB", service.preampDb()),
                11, Theme.section());
        preampMeta.addView(preampName);
        preampMeta.addView(preampValue);
        box.addView(preampMeta);
        SeekBar preamp = soundSlider(480, Math.round(service.preampDb() * 10) + 240);
        preamp.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar s, int p, boolean fromUser) {
                if (!fromUser) return;
                float db = (p - 240) / 10f;
                service.setPreamp(db);
                preampValue.setText(String.format(java.util.Locale.US, "%+.1f dB", db));
            }
            public void onStartTrackingTouch(SeekBar s) {}
            public void onStopTrackingTouch(SeekBar s) {}
        });
        box.addView(preamp);

        LinearLayout limiterRow = row(LinearLayout.HORIZONTAL);
        limiterRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView limiterLabel = label("Soft limiter", 14, Theme.textPrimary());
        limiterLabel.setLayoutParams(new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        CheckBox limiter = new CheckBox(this);
        limiter.setButtonTintList(ColorStateList.valueOf(currentAccent));
        limiter.setChecked(service.limiter());
        limiter.setOnCheckedChangeListener((b, on) -> service.setLimiter(on));
        limiterRow.addView(limiterLabel);
        limiterRow.addView(limiter);
        box.addView(limiterRow);

        box.addView(soundSection("CHANNELS"));
        LinearLayout crossMeta = row(LinearLayout.HORIZONTAL);
        TextView crossName = label("Headphone crossfeed", 12, Theme.textPrimary());
        crossName.setLayoutParams(new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        TextView crossValue = label(Math.round(service.crossfeed() * 100) + "%", 11, Theme.section());
        crossMeta.addView(crossName);
        crossMeta.addView(crossValue);
        box.addView(crossMeta);
        SeekBar cross = soundSlider(30, Math.round(service.crossfeed() * 100));
        cross.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            public void onProgressChanged(SeekBar s, int p, boolean fromUser) {
                if (!fromUser) return;
                service.setCrossfeed(p / 100f);
                crossValue.setText(p + "%");
            }
            public void onStartTrackingTouch(SeekBar s) {}
            public void onStopTrackingTouch(SeekBar s) {}
        });
        box.addView(cross);

        LinearLayout monoRow = row(LinearLayout.HORIZONTAL);
        monoRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView monoLabel = label("Mono downmix", 14, Theme.textPrimary());
        monoLabel.setLayoutParams(new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        CheckBox mono = new CheckBox(this);
        mono.setButtonTintList(ColorStateList.valueOf(currentAccent));
        mono.setChecked(service.mono());
        mono.setOnCheckedChangeListener((b, on) -> service.setMono(on));
        monoRow.addView(monoLabel);
        monoRow.addView(mono);
        box.addView(monoRow);

        LinearLayout swapRow = row(LinearLayout.HORIZONTAL);
        swapRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView swapLabel = label("Swap left / right", 14, Theme.textPrimary());
        swapLabel.setLayoutParams(new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        CheckBox swap = new CheckBox(this);
        swap.setButtonTintList(ColorStateList.valueOf(currentAccent));
        swap.setChecked(service.channelSwap());
        swap.setOnCheckedChangeListener((b, on) -> service.setChannelSwap(on));
        swapRow.addView(swapLabel);
        swapRow.addView(swap);
        box.addView(swapRow);

        box.addView(soundSection("PLAYBACK"));
        LinearLayout silenceRow = row(LinearLayout.HORIZONTAL);
        silenceRow.setGravity(Gravity.CENTER_VERTICAL);
        TextView silenceLabel = label("Skip silence", 14, Theme.textPrimary());
        silenceLabel.setLayoutParams(new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        CheckBox silence = new CheckBox(this);
        silence.setButtonTintList(ColorStateList.valueOf(currentAccent));
        silence.setChecked(service.skipSilence());
        silence.setOnCheckedChangeListener((b, on) -> service.setSkipSilence(on));
        silenceRow.addView(silenceLabel);
        silenceRow.addView(silence);
        box.addView(silenceRow);

        if (bassOk) {
            box.addView(soundSection("BASS BOOST"));
            LinearLayout meta = row(LinearLayout.HORIZONTAL);
            TextView name = label("Low-end presence", 12, Theme.textPrimary());
            name.setLayoutParams(new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            TextView value = label(String.valueOf(service.bassStrength()), 11, Theme.section());
            meta.addView(name);
            meta.addView(value);
            box.addView(meta);
            SeekBar sb = soundSlider(1000, service.bassStrength());
            sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                public void onProgressChanged(SeekBar s, int p, boolean fromUser) {
                    if (!fromUser) return;
                    service.setBassStrength(p);
                    value.setText(String.valueOf(p));
                }
                public void onStartTrackingTouch(SeekBar s) {}
                public void onStopTrackingTouch(SeekBar s) {}
            });
            box.addView(sb);
        }

        if (loudOk) {
            box.addView(soundSection("LOUDNESS"));
            LinearLayout meta = row(LinearLayout.HORIZONTAL);
            TextView name = label("Perceived loudness", 12, Theme.textPrimary());
            name.setLayoutParams(new LinearLayout.LayoutParams(0,
                    ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
            TextView value = label(String.format(java.util.Locale.US, "%.2f dB",
                    service.loudnessBoost() / 100f), 11, Theme.section());
            meta.addView(name);
            meta.addView(value);
            box.addView(meta);
            SeekBar sb = soundSlider(1200, service.loudnessBoost());
            sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
                public void onProgressChanged(SeekBar s, int p, boolean fromUser) {
                    if (!fromUser) return;
                    service.setLoudnessBoost(p);
                    value.setText(String.format(java.util.Locale.US, "%.2f dB", p / 100f));
                }
                public void onStartTrackingTouch(SeekBar s) {}
                public void onStopTrackingTouch(SeekBar s) {}
            });
            box.addView(sb);
        }

        TextView note = label("ReplayGain/R128 boost is applied automatically when a positive, "
                + "peak-safe tag is present.", 11, Theme.sub());
        note.setBackground(Glass.panel(14));
        note.setPadding(dp(12), dp(10), dp(12), dp(10));
        LinearLayout.LayoutParams noteParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        noteParams.setMargins(0, dp(12), 0, 0);
        note.setLayoutParams(noteParams);
        box.addView(note);

        TextView done = chip("Done", true, v -> dialog.dismiss());
        LinearLayout.LayoutParams doneParams = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        doneParams.setMargins(0, dp(14), 0, 0);
        done.setLayoutParams(doneParams);

        outer.addView(box);
        outer.addView(done);
        scroll.addView(outer);

        dialog.show();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            dialog.getWindow().setDimAmount(0.66f);
        }
    }

    private void chooseArtTree() {
        String saved = settings.getString("art_tree_uri", "");
        if (saved != null && !saved.isEmpty()) {
            new AlertDialog.Builder(this).setTitle("Music folder")
                    .setMessage("Used for folder artwork and .cue album sheets.")
                    .setItems(new String[]{"Choose folder", "Clear"}, (d, w) -> {
                        if (w == 0) {
                            startArtTreePicker();
                        } else {
                            settings.edit().remove("art_tree_uri").apply();
                            Art.setTreeUri(null);
                            loadLibrary();
                            toast("Music folder cleared");
                        }
                    }).show();
        } else {
            startArtTreePicker();
        }
    }

    private void startArtTreePicker() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION
                | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        startActivityForResult(intent, REQ_ART_TREE);
    }

    private void restartAfterRestore() {
        try { stopService(new Intent(this, MusicService.class)); } catch (Exception ignored) {}
        Intent restart = new Intent(this, MainActivity.class);
        restart.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TASK | Intent.FLAG_ACTIVITY_NEW_TASK);
        finishAffinity();
        startActivity(restart);
    }

    private void editTags(final Song song) {
        List<Song> songs = new ArrayList<>();
        songs.add(song);
        editTagsFor(songs);
    }

    private void batchEditTags() {
        List<Song> songs = selectedSongs();
        if (songs.isEmpty()) { toast("Select songs first"); return; }
        editTagsFor(songs);
    }

    /** Shared tag editor for one track or a multi-selection; blank fields keep their value. */
    private void editTagsFor(final List<Song> songs) {
        if (songs == null || songs.isEmpty()) return;
        for (Song song : songs) {
            if (song.isCue()) {
                toast("CUE tracks are edited in the .cue sheet");
                return;
            }
        }
        final boolean batch = songs.size() > 1;
        final boolean modern = Build.VERSION.SDK_INT >= 30;

        LinearLayout box = row(LinearLayout.VERTICAL);
        box.setPadding(dp(18), 0, dp(18), 0);
        final EditText title = batch ? null
                : tagField(box, "Title", sharedText(songs, s -> s.title), "Title");
        String artistValue = sharedText(songs, s -> s.artist);
        final EditText artist = tagField(box, "Artist", artistValue,
                artistValue == null ? "Mixed — blank keeps" : "Artist");
        String albumValue = sharedText(songs, s -> s.album);
        final EditText album = tagField(box, "Album", albumValue,
                albumValue == null ? "Mixed — blank keeps" : "Album");
        EditText albumArtist = null, genre = null;
        if (modern) {
            String albumArtistValue = sharedText(songs, s -> s.albumArtist);
            albumArtist = tagField(box, "Album artist", albumArtistValue,
                    albumArtistValue == null ? "Mixed — blank keeps" : "Album artist");
            genre = tagField(box, "Genre", "", "Genre");
        }
        String yearValue = sharedInt(songs, s -> s.year);
        final EditText year = tagField(box, "Year", yearValue,
                yearValue == null ? "Mixed — blank keeps" : "Year");
        year.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        String trackValue = sharedInt(songs, s -> s.track);
        final EditText track = tagField(box, "Track number", trackValue,
                trackValue == null ? "Mixed — blank keeps" : "Track number");
        track.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);
        String discValue = sharedInt(songs, s -> s.disc);
        final EditText disc = tagField(box, "Disc number", discValue,
                discValue == null ? "Mixed — blank keeps" : "Disc number");
        disc.setInputType(android.text.InputType.TYPE_CLASS_NUMBER);

        ScrollView scroll = new ScrollView(this);
        scroll.addView(box);
        final EditText albumArtistField = albumArtist, genreField = genre;

        new AlertDialog.Builder(this)
                .setTitle(batch ? "Edit " + songs.size() + " tracks" : "Edit tags")
                .setMessage((batch ? "Blank fields keep each track's current value. "
                        : songs.get(0).fileName + "\n\n")
                        + "Stored in the app library; Android blocks direct tag writes.")
                .setView(scroll)
                .setPositiveButton("Save", (d, w) -> {
                    ContentValues values = new ContentValues();
                    putTag(values, MediaStore.Audio.Media.TITLE, title);
                    putTag(values, MediaStore.Audio.Media.ARTIST, artist);
                    putTag(values, MediaStore.Audio.Media.ALBUM, album);
                    if (modern) {
                        putTag(values, MediaStore.Audio.Media.ALBUM_ARTIST, albumArtistField);
                        putTag(values, MediaStore.Audio.Media.GENRE, genreField);
                    }
                    if (!putIntTag(values, MediaStore.Audio.Media.YEAR, year, "Year")) return;
                    if (!putIntTag(values, MediaStore.Audio.Media.TRACK, track, "Track")) return;
                    if (!putIntTag(values, MediaStore.Audio.Media.DISC_NUMBER, disc, "Disc")) return;
                    if (values.size() == 0) { toast("Nothing to change"); return; }
                    saveTagEdits(songs, values);
                })
                .setNegativeButton("Cancel", null).show();
    }

    private interface TextTag { String of(Song song); }
    private interface IntTag { int of(Song song); }

    /** Null means the selection has mixed values. */
    private static String sharedText(List<Song> songs, TextTag tag) {
        String first = tag.of(songs.get(0));
        for (int i = 1; i < songs.size(); i++) {
            String next = tag.of(songs.get(i));
            if (first == null ? next != null : !first.equals(next)) return null;
        }
        return first == null ? "" : first;
    }

    private static String sharedInt(List<Song> songs, IntTag tag) {
        int first = tag.of(songs.get(0));
        for (int i = 1; i < songs.size(); i++) if (tag.of(songs.get(i)) != first) return null;
        return first > 0 ? String.valueOf(first) : "";
    }

    private EditText tagField(LinearLayout parent, String labelText, String value, String hint) {
        TextView lbl = label(labelText.toUpperCase(java.util.Locale.US), 9, Theme.section());
        lbl.setLetterSpacing(0.18f);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(10);
        lbl.setLayoutParams(lp);
        parent.addView(lbl);
        EditText input = new EditText(this);
        input.setHint(hint);
        input.setSingleLine(true);
        input.setSelectAllOnFocus(true);
        input.setText(value == null ? "" : value);
        input.setTextColor(Theme.textPrimary());
        input.setHintTextColor(Theme.muted());
        parent.addView(input);
        return input;
    }

    private void putTag(ContentValues values, String column, EditText input) {
        if (input == null) return;
        String text = input.getText().toString().trim();
        if (!text.isEmpty()) values.put(column, text);
    }

    private boolean putIntTag(ContentValues values, String column, EditText input, String name) {
        if (input == null) return true;
        String text = input.getText().toString().trim();
        if (text.isEmpty()) return true;
        try {
            values.put(column, Integer.parseInt(text));
            return true;
        } catch (NumberFormatException e) {
            toast(name + " must be a number");
            return false;
        }
    }

    private void saveTagEdits(List<Song> songs, ContentValues values) {
        List<String> paths = new ArrayList<>();
        for (Song song : songs) paths.add(song.path);
        TagEdits.save(this, paths, values);
        for (Song song : songs) Art.clear(song.path);
        toast(songs.size() == 1 ? "Saved to app library"
                : songs.size() + " tracks updated");
        exitSelection();
        loadLibrary();
    }

    private void backupToFile() {
        Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
        i.setType("application/json");
        i.putExtra(Intent.EXTRA_TITLE, "themusicplayer-backup.json");
        startActivityForResult(i, REQ_EXPORT);
    }

    private void restoreFromFile() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.setType("*/*");
        i.addCategory(Intent.CATEGORY_OPENABLE);
        startActivityForResult(i, REQ_IMPORT);
    }

    private void showExportM3u() {
        final List<String> names = playlists.names();
        final List<String> options = new ArrayList<>();
        options.add("Current queue");
        options.add("All songs");
        options.addAll(names);
        new AlertDialog.Builder(this).setTitle("Export M3U")
                .setItems(options.toArray(new String[0]), (d, w) -> {
                    List<Song> songs;
                    String title;
                    if (w == 0) {
                        songs = service == null ? new ArrayList<>() : new ArrayList<>(service.queue());
                        title = "Queue";
                    } else if (w == 1) {
                        songs = new ArrayList<>(allSongs);
                        title = "Library";
                    } else {
                        title = names.get(w - 2);
                        songs = songsForPlaylist(title);
                    }
                    if (songs.isEmpty()) { toast("Nothing to export"); return; }
                    pendingExportSongs = songs;
                    Intent i = new Intent(Intent.ACTION_CREATE_DOCUMENT);
                    i.setType("audio/x-mpegurl");
                    i.putExtra(Intent.EXTRA_TITLE, safeFileName(title) + ".m3u8");
                    startActivityForResult(i, REQ_EXPORT_M3U);
                }).show();
    }

    private void importM3u() {
        Intent i = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        i.setType("*/*");
        i.addCategory(Intent.CATEGORY_OPENABLE);
        startActivityForResult(i, REQ_IMPORT_M3U);
    }

    private String safeFileName(String name) {
        String n = name == null ? "playlist" : name.trim();
        if (n.isEmpty()) n = "playlist";
        return n.replaceAll("[\\\\/:*?\"<>|]", "_");
    }

    private String readText(Uri uri) throws Exception {
        try (InputStream is = getContentResolver().openInputStream(uri)) {
            if (is == null) return "";
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            byte[] buf = new byte[4096];
            int n;
            while ((n = is.read(buf)) > 0) bos.write(buf, 0, n);
            return decodeText(bos.toByteArray());
        }
    }

    /** Handles UTF-8/UTF-16 text files and strips byte-order marks. */
    private static String decodeText(byte[] bytes) {
        if (bytes == null || bytes.length == 0) return "";
        if (bytes.length >= 3 && (bytes[0] & 0xFF) == 0xEF
                && (bytes[1] & 0xFF) == 0xBB && (bytes[2] & 0xFF) == 0xBF) {
            return new String(bytes, 3, bytes.length - 3, StandardCharsets.UTF_8);
        }
        if (bytes.length >= 2 && (bytes[0] & 0xFF) == 0xFF && (bytes[1] & 0xFF) == 0xFE) {
            return new String(bytes, 2, bytes.length - 2, StandardCharsets.UTF_16LE);
        }
        if (bytes.length >= 2 && (bytes[0] & 0xFF) == 0xFE && (bytes[1] & 0xFF) == 0xFF) {
            return new String(bytes, 2, bytes.length - 2, StandardCharsets.UTF_16BE);
        }
        int zeros = 0;
        for (int i = 1; i < bytes.length; i += 2) if (bytes[i] == 0) zeros++;
        if (bytes.length > 20 && zeros > bytes.length / 8) {
            return new String(bytes, StandardCharsets.UTF_16LE);
        }
        String text = new String(bytes, StandardCharsets.UTF_8);
        if (text.indexOf('\uFFFD') >= 0) {
            text = new String(bytes, StandardCharsets.ISO_8859_1);
        }
        if (!text.isEmpty() && text.charAt(0) == '\uFEFF') text = text.substring(1);
        return text;
    }

    private String displayName(Uri uri) {
        try (Cursor c = getContentResolver().query(uri,
                new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (c != null && c.moveToFirst()) return c.getString(0);
        } catch (Exception ignored) {}
        return uri.getLastPathSegment();
    }

    private String stripExtension(String name) {
        if (name == null) return "Imported playlist";
        String n = name.trim();
        String lower = n.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".m3u8")) return n.substring(0, n.length() - 5);
        if (lower.endsWith(".m3u") || lower.endsWith(".pls")) return n.substring(0, n.length() - 4);
        return n.isEmpty() ? "Imported playlist" : n;
    }

    @Override protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        if (res != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        try {
            if (req == REQ_EXPORT) {
                try (OutputStream os = getContentResolver().openOutputStream(uri)) {
                    if (os != null) os.write(Backup.export(this).getBytes(StandardCharsets.UTF_8));
                    toast("Backup saved");
                }
            } else if (req == REQ_IMPORT) {
                final String text = readText(uri);
                final String summary;
                try {
                    summary = Backup.describe(text);
                } catch (Exception e) {
                    toast("Not a valid The Music Player backup");
                    return;
                }
                new AlertDialog.Builder(this).setTitle("Restore backup")
                        .setMessage("Backup: " + summary
                                + "\n\nThis replaces settings, EQ, playlists, favourites, history, "
                                + "bookmarks and library tag edits. The app will restart to apply "
                                + "everything.")
                        .setPositiveButton("Restore", (d, w) -> {
                            try {
                                Backup.restore(this, text);
                                toast("Backup restored");
                                restartAfterRestore();
                            } catch (Exception e) {
                                toast("Could not restore this backup");
                            }
                        })
                        .setNegativeButton("Cancel", null).show();
            } else if (req == REQ_ART_TREE) {
                try {
                    getContentResolver().takePersistableUriPermission(uri,
                            Intent.FLAG_GRANT_READ_URI_PERMISSION);
                } catch (Exception ignored) {}
                settings.edit().putString("art_tree_uri", uri.toString()).apply();
                Art.setTreeUri(uri);
                loadLibrary();
                toast("Artwork and CUE sheets enabled");
            } else if (req == REQ_AUTOEQ) {
                if (service == null) { toast("Playback unavailable"); return; }
                ParametricEq.Profile profile = ParametricEq.parseAutoEq(readText(uri));
                if (profile.bands.isEmpty()) {
                    toast("No filters found — use AutoEQ ParametricEQ.txt or GraphicEQ.txt");
                    return;
                }
                service.setEqBands(profile.bands);
                if (profile.hasPreamp) service.setPreamp(profile.preampDb);
                service.setEqParametric(true);
                service.setEqEnabled(true);
                String profileName = stripExtension(displayName(uri)).trim();
                if (!profileName.isEmpty()) {
                    eqProfiles.save(profileName, profile.bands, profile.preampDb);
                    service.setEqProfileName(profileName);
                }
                toast("Imported " + profile.bands.size() + " bands"
                        + (profile.hasPreamp
                        ? String.format(java.util.Locale.US, " · preamp %+.1f dB",
                        profile.preampDb)
                        : "")
                        + (profileName.isEmpty() ? "" : " · saved as " + profileName));
            } else if (req == REQ_EXPORT_M3U) {
                if (pendingExportSongs == null) return;
                try (OutputStream os = getContentResolver().openOutputStream(uri)) {
                    if (os != null) os.write(M3u.write(pendingExportSongs)
                            .getBytes(StandardCharsets.UTF_8));
                    toast("Exported " + pendingExportSongs.size() + " songs");
                } finally {
                    pendingExportSongs = null;
                }
            } else if (req == REQ_IMPORT_M3U) {
                List<Song> songs = M3u.parse(readText(uri), allSongs);
                if (songs.isEmpty()) { toast("No matching songs found"); return; }
                String base = stripExtension(displayName(uri));
                String name = base;
                int n = 2;
                while (playlists.names().contains(name)) name = base + " " + n++;
                List<Long> ids = new ArrayList<>();
                for (Song s : songs) ids.add(s.id);
                playlists.save(name, ids);
                tab = "Playlists";
                playlistPicker.setText("Playlist: " + name);
                rebuild();
                toast("Imported " + songs.size() + " songs");
            }
        } catch (Exception e) { toast("Could not read/write file"); }
    }

    private void about() {
        new AlertDialog.Builder(this).setTitle("The music player")
                .setMessage("Version " + BuildConfig.VERSION_NAME + " (" + BuildConfig.VERSION_CODE + ")\n\n"
                        + "An original, offline music player.\n\n"
                        + "High-end translucent UI with Obsidian, Ivory, Aurora, Porcelain, Glass, Blade Runner, Tron, Tron: Clu and Tron: Legacy themes, "
                        + "optional spectrum visualizer, animated ambient backgrounds, "
                        + "album art, crossfade, ReplayGain, EQ, bass, loudness, playlists with M3U/PLS "
                        + "import and M3U export, favourites, recently added and most played views, "
                        + "multi-select actions, queue, lyrics, a fading sleep timer, widgets and media controls.\n\n"
                        + "No internet permission. No ads. No tracking.")
                .setPositiveButton("OK", null).show();
    }

    private void toast(String text) { Toast.makeText(this, text, Toast.LENGTH_SHORT).show(); }

    // ------------------------------------------------------ Lifecycle

    @Override protected void onStart() {
        super.onStart();
        if (service != null) service.setUiVisible(true);
        registerLibraryObserver();
        IntentFilter filter = new IntentFilter(MusicService.UPDATE);
        if (Build.VERSION.SDK_INT >= 33)
            registerReceiver(updateReceiver, filter, Context.RECEIVER_NOT_EXPORTED);
        else
            registerReceiver(updateReceiver, filter);
    }

    @Override protected void onStop() {
        saveUiState();
        if (service != null) {
            service.setUiVisible(false);
            service.saveStateNow();
        }
        unregisterLibraryObserver();
        unregisterReceiver(updateReceiver);
        super.onStop();
    }

    @Override protected void onDestroy() {
        saveUiState();
        if (service != null) service.saveStateNow();
        unregisterBackCallback();
        artLoader.shutdownNow();
        libraryLoader.shutdownNow();
        try { unbindService(connection); } catch (Exception ignored) {}
        super.onDestroy();
    }

    // Rotation is handled without recreating the Activity, so the open player,
    // scroll positions and Service binding all survive a tilt.
    @Override public void onConfigurationChanged(Configuration newConfig) {
        super.onConfigurationChanged(newConfig);
        if (ambient != null) ambient.invalidate();
        refresh();
    }

    @Override protected void onNewIntent(Intent intent) { super.onNewIntent(intent); handleIntent(intent); }

    private void handleIntent(Intent intent) {
        if (intent == null || !Intent.ACTION_VIEW.equals(intent.getAction())) return;
        Uri uri = intent.getData();
        if (uri == null) return;
        String path = null;
        if ("file".equals(uri.getScheme())) path = uri.getPath();
        else {
            try (Cursor c = getContentResolver().query(uri,
                    new String[]{MediaStore.Audio.Media.DATA}, null, null, null)) {
                if (c != null && c.moveToFirst()) path = c.getString(0);
            } catch (Exception ignored) {}
        }
        if (path == null) { toast("Cannot open this file"); return; }
        Song song = new Song(-1, null, "<unknown>", null, path, 0);
        List<Song> one = new ArrayList<>();
        one.add(song);
        if (service != null) service.playQueue(one, 0);
        else toast("Player starting…");
    }

    private void refreshLyrics() {
        if (service == null) return;
        Lyrics l = service.lyrics();
        String text = l.isEmpty() ? "No .lrc / .txt lyrics file found next to this song."
                : l.textAt(service.position());
        if (!text.equals(fullLyrics.getText().toString())) fullLyrics.setText(text);
        long idx = l.indexAt(service.position());
        if (idx == lastLrcIndex) return;
        lastLrcIndex = idx;
        if (l.isEmpty()) { lyricsPane.setText(text); return; }
        StringBuilder sb = new StringBuilder();
        for (Lyrics.Line line : l.lines()) {
            String rowText = Library.duration(line.timeMs) + "  " + line.text;
            sb.append(line.timeMs == l.lines().get((int) Math.max(0, idx)).timeMs
                    ? "▶ " : "  ").append(rowText).append('\n');
        }
        lyricsPane.setText(sb.toString());
    }

    private void refresh() {
        if (service == null) return;
        if (history.refresh()) {
            historyVersion = history.version();
            if ("History".equals(tab) || "Top".equals(tab)) rebuild();
        }
        Song s = service.current();
        boolean playing = service.isPlaying();

        String title = s == null ? "Nothing selected" : s.title == null ? s.fileName : s.title;
        String artist = s == null ? "Tap a song to play" :
                s.artist == null || s.artist.trim().isEmpty() ? "<unknown artist>" : s.artist;
        miniTitle.setText(title);
        miniSub.setText(artist);
        fullTitle.setText(title);
        fullArtist.setText(artist);
        playButton.setText(playing ? "❚❚" : "▶");
        miniPlay.setText(playing ? "❚❚" : "▶");

        boolean shuffleOn = service.shuffle();
        shuffleButton.setBackground(Glass.circle(shuffleOn, currentAccent));
        shuffleButton.setTextColor(shuffleOn ? Theme.onAccent() : Theme.textPrimary());
        boolean repeatOn = service.repeat() != 0;
        repeatButton.setBackground(Glass.circle(repeatOn, currentAccent));
        repeatButton.setTextColor(repeatOn ? Theme.onAccent() : Theme.textPrimary());
        boolean crossOn = service.crossfade();
        crossfadeButton.setText(crossOn ? "Crossfade ●" : "Crossfade");
        crossfadeButton.setBackground(Glass.chip(crossOn, currentAccent));
        crossfadeButton.setTextColor(Theme.chipText(crossOn));

        applyVisualizerState();
        if (favoriteButton != null) {
            boolean fav = s != null && favorites.contains(s.path);
            applyFavoriteButton(fav, currentAccent);
        }
        if (visualizer != null) visualizer.setPlaying(visualizerOn && playing
                && playerOverlay.getVisibility() == View.VISIBLE);

        String key = s == null || s.path == null ? "" : s.path;
        if (!key.equals(artPathKey)) {
            artPathKey = key;
            Bitmap art = Art.get(this, s);
            if (art != null) {
                miniArt.setImageDrawable(Art.roundedCached(art, dp(14), key));
                fullArt.setImageDrawable(Art.roundedCached(art, dp(24), key));
                blurredArt.setImageBitmap(art);
                backdropArt.setImageBitmap(art);
            } else {
                miniArt.setImageDrawable(Glass.card(dp(14)));
                fullArt.setImageDrawable(Glass.card(dp(24)));
                blurredArt.setImageDrawable(null);
                backdropArt.setImageDrawable(null);
            }
        }

        int dur = service.duration(), pos = service.position();
        fullSeek.setMax(Math.max(1, dur));
        if (!userSeeking) fullSeek.setProgress(pos);
        fullElapsed.setText(Library.duration(pos));
        fullTotal.setText(Library.duration(dur));
        miniProgress.setScaleX(dur > 0 ? pos / (float) dur : 0f);

        int desiredAccent = s == null ? Theme.baseAccent() : Theme.accent(service.accentColor());
        long activeId = s == null ? -1L : s.id;
        if (activeId != highlightedId || desiredAccent != highlightedAccent) {
            highlightedId = activeId;
            highlightedAccent = desiredAccent;
            // Visible rows are only rebound on notifyDataSetChanged; otherwise the
            // active track would not tint until its view was recycled by scrolling.
            if (listAdapter != null) listAdapter.notifyDataSetChanged();
        }
        if (desiredAccent != currentAccent) animateAccent(desiredAccent);
        if ("Queue".equals(tab) && !rebuilding) {
            // Only auto-rebuild when the queue view is unfiltered; a filtered view
            // is meant to have fewer rows than the queue.
            String q = searchBox == null ? "" : searchBox.getText().toString().trim();
            if (q.isEmpty() && service.queue().size() != viewSongs.size()) rebuild();
        }
    }
}
