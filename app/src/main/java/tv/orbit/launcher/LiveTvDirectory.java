package tv.orbit.launcher;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Color;
import android.graphics.Rect;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Build;
import android.text.TextUtils;
import android.util.LruCache;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewTreeObserver;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import java.io.IOException;
import java.io.InputStream;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Pattern;

/** Three channel cards and a separate, read-only day guide. The activity owns playback. */
final class LiveTvDirectory extends FrameLayout {
    interface OpenChannel { void accept(int index); }
    interface WebsiteAvailability { boolean canOpen(String website); }

    private static final int LIGHT = CellAppearance.CHANNEL_TEXT;
    private static final int MUTED = CellAppearance.CHANNEL_NOTE;
    private static final int MINT = CellAppearance.CHANNEL_ACCENT;
    private static final int COUNT = 3;
    private static final int PROGRAMME_HEIGHT = 60, PROGRAMME_GAP = 6, PROGRAMME_VISIBLE = 6;
    private static final Pattern TITLE_PREFIX =
        Pattern.compile("(?iu)^\\s*(?:д/с|д/ф|т/с|х/ф|м/ф)\\.?\\s+");
    private final List<LiveChannels.Channel> channels;
    private final LiveGuide guide;
    private final float scale, readable;
    private final int transparency;
    private final WebsiteAvailability websites;
    private final Runnable clearWebsiteCache;
    private final OpenChannel openChannel;
    private final List<Card> cards = new ArrayList<>();
    private final Set<String> pendingImages = new HashSet<>();
    private final LruCache<String, Bitmap> images = new LruCache<>(9);
    private final ExecutorService imageWorker = Executors.newSingleThreadExecutor();
    private final SimpleDateFormat time = new SimpleDateFormat("HH:mm", Locale.ROOT);
    private final SimpleDateFormat dayLabel = new SimpleDateFormat("d MMMM", new Locale("ru"));
    private final Rect bounds = new Rect();
    private final LinearLayout browser, schedule, scheduleRows;
    private final ScrollView scheduleScroll;
    private final Button back, programme, scheduleBack;
    private final TextView position, scheduleChannel;
    private List<LiveGuide.Programme> displayedSchedule;
    private String displayedChannel;
    private View runningRow;
    private int selected, hovered = -1;
    private boolean showingSchedule, scheduleMoved, closed, selecting;

    LiveTvDirectory(Context context, List<LiveChannels.Channel> channels, LiveGuide guide,
            float scale, float readable, int transparency, WebsiteAvailability websites,
            Runnable clearWebsiteCache, OpenChannel openChannel, Runnable exit) {
        super(context);
        this.channels = channels;
        this.guide = guide;
        this.scale = scale;
        this.readable = readable;
        this.transparency = transparency;
        this.websites = websites;
        this.clearWebsiteCache = clearWebsiteCache;
        this.openChannel = openChannel;
        setBackground(new GradientDrawable(GradientDrawable.Orientation.TL_BR,
            new int[]{CellAppearance.CHANNEL_TOP, CellAppearance.CHANNEL_CENTER, CellAppearance.CHANNEL_BOTTOM}));

        browser = panel();
        addView(browser, new LayoutParams(-1, -1));
        LinearLayout header = line();
        header.addView(heading("Телеканалы"), new LinearLayout.LayoutParams(0, -2, 1));
        programme = button("↑ Программа", this::showProgram);
        programme.setVisibility(channels.isEmpty() ? GONE : VISIBLE);
        addHeaderButton(header, programme, 144);
        back = button("← Назад", exit);
        back.setOnFocusChangeListener((view, focus) -> updateFrames());
        programme.setOnFocusChangeListener((view, focus) -> updateFrames());
        addHeaderButton(header, back, 108);
        browser.addView(header, new LinearLayout.LayoutParams(-1, px(51)));

        LinearLayout shelf = line();
        shelf.setGravity(Gravity.TOP);
        shelf.setClipChildren(false);
        LinearLayout.LayoutParams shelfBox = new LinearLayout.LayoutParams(-1, -2);
        shelfBox.topMargin = px(35);
        browser.addView(shelf, shelfBox);
        for (int i = 0; i < Math.min(COUNT, channels.size()); i++) {
            Card card = new Card();
            cards.add(card);
            LinearLayout.LayoutParams box = new LinearLayout.LayoutParams(0, -2, 1);
            box.leftMargin = i == 0 ? 0 : px(15);
            shelf.addView(card, box);
        }
        if (cards.isEmpty()) {
            TextView empty = label("Нет доступных каналов", 25, LIGHT, true);
            empty.setPadding(px(22), px(22), px(22), px(22));
            empty.setBackground(shape(CellAppearance.CHANNEL, 0xff304154, 12, 1));
            shelf.addView(empty, new LinearLayout.LayoutParams(-1, -2));
        }
        LinearLayout footer = line();
        position = label("", 17, LIGHT, true);
        footer.addView(position, new LinearLayout.LayoutParams(0, -2, 1));
        if (!channels.isEmpty()) footer.addView(label("Тематические иллюстрации", 15, MUTED, false));
        LinearLayout.LayoutParams footerBox = new LinearLayout.LayoutParams(-1, -2);
        footerBox.topMargin = px(12);
        browser.addView(footer, footerBox);

        schedule = panel();
        schedule.setVisibility(GONE);
        addView(schedule, new LayoutParams(-1, -1));
        LinearLayout scheduleHeader = line();
        scheduleHeader.addView(heading("Программа"), new LinearLayout.LayoutParams(0, -2, 1));
        scheduleBack = button("← Телеканалы", this::closeProgram);
        addHeaderButton(scheduleHeader, scheduleBack, 148);
        schedule.addView(scheduleHeader, new LinearLayout.LayoutParams(-1, px(51)));
        scheduleChannel = label("", 22, MINT, true);
        scheduleChannel.setSingleLine(true);
        scheduleChannel.setEllipsize(TextUtils.TruncateAt.END);
        schedule.addView(scheduleChannel, new LinearLayout.LayoutParams(-1, px(38)));
        scheduleScroll = new ScrollView(context);
        scheduleScroll.setFocusable(false);
        scheduleScroll.setScrollbarFadingEnabled(false);
        scheduleScroll.setScrollBarStyle(View.SCROLLBARS_INSIDE_INSET);
        scheduleScroll.setOnTouchListener((view, event) -> {
            if (event.getActionMasked() == MotionEvent.ACTION_MOVE) scheduleMoved = true;
            return false;
        });
        schedule.addView(scheduleScroll, new LinearLayout.LayoutParams(-1, programmeStep() * PROGRAMME_VISIBLE));
        scheduleRows = column();
        scheduleScroll.addView(scheduleRows, new ScrollView.LayoutParams(-1, -2));
    }

    int selected() { return selected; }
    int hovered() { return hovered; }
    boolean programIsOpen() { return showingSchedule; }
    boolean canConfirmCard() {
        return !showingSchedule && !channels.isEmpty() && !back.hasFocus() && !programme.hasFocus();
    }

    void confirmCard() {
        if (canConfirmCard()) openChannel.accept(selected);
    }

    void select(int index, boolean focus) {
        if (channels.isEmpty()) {
            if (focus) back.requestFocus();
            return;
        }
        selected = Math.max(0, Math.min(channels.size() - 1, index));
        int first = Math.max(0, Math.min(selected - 1, channels.size() - COUNT));
        selecting = true;
        try {
            for (int i = 0; i < cards.size(); i++) cards.get(i).bind(first + i);
            if (focus && !showingSchedule) cards.get(selected - first).requestFocus();
        } finally {
            selecting = false;
        }
        position.setText((selected + 1) + " из " + channels.size());
        updateProgrammeButton();
        updateFrames();
        refresh();
    }

    void shift(int amount) {
        if (channels.isEmpty()) return;
        clearHover();
        int target = Math.max(0, Math.min(channels.size() - 1, selected + amount));
        if (target == selected) return;
        select(target, true);
    }

    void hoverAt(int x, int y) {
        if (showingSchedule) return;
        int found = -1;
        for (Card card : cards) if (card.getGlobalVisibleRect(bounds) && bounds.contains(x, y)) {
            found = card.index;
            break;
        }
        if (found == hovered) return;
        hovered = found;
        updateFrames();
    }

    void clearHover() {
        if (hovered < 0) return;
        hovered = -1;
        updateFrames();
    }

    private void updateFrames() {
        boolean header = back.hasFocus() || programme.hasFocus();
        for (Card card : cards) card.outline(!header && card.index == selected, card.index == hovered);
    }

    void showProgram() {
        if (showingSchedule || channels.isEmpty()) return;
        clearHover();
        showingSchedule = true;
        browser.setVisibility(GONE);
        schedule.setVisibility(VISIBLE);
        scheduleBack.requestFocus();
        displayedChannel = null;
        refresh();
    }

    void closeProgram() {
        if (!showingSchedule) return;
        showingSchedule = false;
        schedule.setVisibility(GONE);
        browser.setVisibility(VISIBLE);
        clearWebsiteCache.run();
        select(selected, true);
    }

    void scrollProgram(int direction) {
        if (!showingSchedule) return;
        int first = Math.round(scheduleScroll.getScrollY() / (float) programmeStep());
        int oldPosition = scheduleScroll.getScrollY();
        scheduleScroll.scrollTo(0, (first + direction) * programmeStep());
        if (scheduleScroll.getScrollY() != oldPosition) scheduleMoved = true;
    }

    private int programmeStep() { return px(PROGRAMME_HEIGHT) + px(PROGRAMME_GAP); }

    void refresh() {
        if (closed) return;
        long now = System.currentTimeMillis();
        for (Card card : cards) if (card.index >= 0) {
            LiveChannels.Channel channel = channels.get(card.index);
            guide.request(channel.title);
            card.update(channel, guide.current(channel.title, now), now);
        }
        if (showingSchedule) updateSchedule(now);
    }

    void refreshWebsiteLabels() {
        for (Card card : cards) if (card.index >= 0) card.updateWebsiteLabel(channels.get(card.index));
        updateProgrammeButton();
        updateFrames();
    }

    private void updateProgrammeButton() {
        for (Card card : cards) if (card.index == selected) {
            boolean refocus = card.programmeOnly && programme.hasFocus();
            programme.setVisibility(card.programmeOnly ? GONE : VISIBLE);
            if (refocus && !showingSchedule) card.requestFocus();
            return;
        }
    }

    private String emptyScheduleText(String channel, long now) {
        return guide.loading(channel, now, time.getTimeZone()) ? "Загружаем программу…" : "Программа передач пока недоступна";
    }

    private void updateSchedule(long now) {
        String title = channels.get(selected).title;
        scheduleChannel.setText(title + "  ·  " + dayLabel.format(new Date(now)) + "  ·  время телевизора");
        guide.requestDay(title, now, time.getTimeZone());
        List<LiveGuide.Programme> entries = guide.day(title, now, time.getTimeZone());
        boolean changedChannel = !title.equals(displayedChannel);
        if (!changedChannel && entries.equals(displayedSchedule)) {
            if (entries.isEmpty()) {
                ((TextView) scheduleRows.getChildAt(0)).setText(emptyScheduleText(title, now));
                return;
            }
            updateRunning(now, entries);
            return;
        }
        if (changedChannel) scheduleMoved = false;
        long visibleStart = Long.MIN_VALUE;
        if (scheduleMoved && displayedSchedule != null && !displayedSchedule.isEmpty()) {
            int first = Math.min(scheduleScroll.getScrollY() / programmeStep(), displayedSchedule.size() - 1);
            visibleStart = displayedSchedule.get(first).startMillis;
        }
        displayedChannel = title;
        displayedSchedule = entries;
        scheduleRows.removeAllViews();
        runningRow = null;
        if (entries.isEmpty()) {
            TextView empty = label(emptyScheduleText(title, now), 23, LIGHT, false);
            empty.setPadding(px(17), px(18), 0, 0);
            scheduleRows.addView(empty);
        }
        for (LiveGuide.Programme programme : entries) {
            LinearLayout row = line();
            row.setPadding(px(16), px(3), px(16), px(3));
            TextView interval = label(interval(programme), 17, MUTED, true);
            row.addView(interval, new LinearLayout.LayoutParams(px(140), -2));
            TextView titleView = label(displayTitle(programme.title), 20, LIGHT, true);
            titleView.setMaxLines(2);
            titleView.setEllipsize(TextUtils.TruncateAt.END);
            row.addView(titleView, new LinearLayout.LayoutParams(0, -2, 1));
            TextView marker = label("Сейчас", 15, MINT, true);
            marker.setGravity(Gravity.END);
            marker.setVisibility(GONE);
            LinearLayout.LayoutParams markerBox = new LinearLayout.LayoutParams(px(74), -2);
            markerBox.leftMargin = px(12);
            row.addView(marker, markerBox);
            LinearLayout.LayoutParams box = new LinearLayout.LayoutParams(-1, px(PROGRAMME_HEIGHT));
            box.bottomMargin = px(PROGRAMME_GAP);
            scheduleRows.addView(row, box);
        }
        updateRunning(now, entries);
        View anchor = runningRow;
        if (visibleStart != Long.MIN_VALUE) {
            for (int i = 0; i < entries.size(); i++) {
                anchor = scheduleRows.getChildAt(i);
                if (entries.get(i).startMillis >= visibleStart) break;
            }
        } else if (anchor == null) {
            for (int i = 0; i < entries.size(); i++) {
                if (entries.get(i).startMillis > now) {
                    anchor = scheduleRows.getChildAt(i);
                    break;
                }
            }
        }
        restoreScheduleScroll(entries, anchor);
    }

    private void restoreScheduleScroll(List<LiveGuide.Programme> entries, View anchor) {
        scheduleScroll.getViewTreeObserver().addOnPreDrawListener(new ViewTreeObserver.OnPreDrawListener() {
            @Override public boolean onPreDraw() {
                scheduleScroll.getViewTreeObserver().removeOnPreDrawListener(this);
                if (showingSchedule && displayedSchedule == entries) {
                    scheduleScroll.scrollTo(0, anchor == null ? 0 : anchor.getTop());
                }
                return true;
            }
        });
    }

    private void updateRunning(long now, List<LiveGuide.Programme> entries) {
        View running = null;
        for (int i = 0; i < entries.size(); i++) {
            LiveGuide.Programme item = entries.get(i);
            View row = scheduleRows.getChildAt(i);
            if (item.startMillis <= now && now < item.endMillis) running = row;
            if (row.getBackground() == null) row.setBackground(shape(CellAppearance.CHANNEL, 0xff304154, 8, 1));
        }
        if (running == runningRow) return;
        if (runningRow != null) markProgramme(runningRow, false);
        if (running != null) markProgramme(running, true);
        runningRow = running;
    }

    private void markProgramme(View row, boolean now) {
        row.setBackground(now ? shape(CellAppearance.CHANNEL_FOCUS, 0xff527b80, 8, 1)
                              : shape(CellAppearance.CHANNEL, 0xff304154, 8, 1));
        ((LinearLayout) row).getChildAt(2).setVisibility(now ? VISIBLE : GONE);
    }

    void close() {
        closed = true;
        imageWorker.shutdownNow();
        images.evictAll();
    }

    private void setArtwork(Card card, LiveChannels.Channel channel) {
        String key = artwork(channel);
        if (key.equals(card.artKey)) return;
        card.artKey = key;
        Bitmap cached = images.get(key);
        card.picture.setImageBitmap(cached);
        if (cached != null || closed || !pendingImages.add(key)) return;
        imageWorker.execute(() -> {
            Bitmap result = decodeArtwork(key);
            String fallback = fallbackArtwork(channel);
            if (result == null && !key.equals(fallback)) result = decodeArtwork(fallback);
            Bitmap bitmap = result;
            post(() -> {
                pendingImages.remove(key);
                if (closed || bitmap == null) return;
                images.put(key, bitmap);
                for (Card visible : cards) if (key.equals(visible.artKey)) visible.picture.setImageBitmap(bitmap);
            });
        });
    }

    private Bitmap decodeArtwork(String key) {
        try (InputStream input = getContext().getAssets().open("wallpaper/" + key + ".jpg")) {
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inPreferredConfig = Bitmap.Config.RGB_565;
            return BitmapFactory.decodeStream(input, null, options);
        } catch (IOException unavailable) { return null; }
    }

    static String artwork(LiveChannels.Channel channel) {
        switch (channel.title) {
            case "НТВ": case "НТВ (+1)": return "tv-city";
            case "Россия 24": return "tv-news";
            default: return fallbackArtwork(channel);
        }
    }

    static String fallbackArtwork(LiveChannels.Channel channel) {
        switch (channel.title) {
            case "НТВ": case "НТВ (+1)": return "tokyo";
            case "Россия 1": case "Россия 1 (+1)": return "winter";
            case "Россия 24": return "saturn";
            case "Культура": return "venice";
            case "360°": return "garden";
            case "RT Док": return "whale";
            case "Москва Доверие": return "train";
            case "Арктика 24": return "aurora";
            case "Запад 24": return "coast";
            default:
                if (channel.category.contains("Новости")) return "tokyo";
                if (channel.category.contains("Документ")) return "falls";
                return "tuscany";
        }
    }

    private String interval(LiveGuide.Programme programme) {
        return time.format(new Date(programme.startMillis)) + "–" + time.format(new Date(programme.endMillis));
    }

    static String displayTitle(String title) {
        String cleaned = TITLE_PREFIX.matcher(title).replaceFirst("");
        return cleaned.isEmpty() ? title : cleaned;
    }

    static int[] posterShade(int transparency) {
        return new int[]{0x00101926, photoBackdrop(0x14101926, 34, transparency),
            photoBackdrop(0xae0b111b, 78, transparency), photoBackdrop(0xf309111b, 60, transparency), 0xff09111b};
    }

    private static int photoBackdrop(int base, int opacity, int transparency) {
        int baseAlpha = Color.alpha(base);
        int overlayAlpha = Color.alpha(CellAppearance.fade(opacity << 24, transparency));
        int alpha = baseAlpha + ((255 - baseAlpha) * overlayAlpha + 127) / 255;
        return (base & 0x00ffffff) | (alpha << 24);
    }

    private final class Card extends LinearLayout {
        final ImageView picture;
        final FrameLayout panel;
        final GradientDrawable neutralFrame = shape(Color.TRANSPARENT, 0xff364656, 14, 1);
        final GradientDrawable selectedFrame = shape(Color.TRANSPARENT, MINT, 14, 3);
        final GradientDrawable hoverFrame = shape(Color.TRANSPARENT, 0xff839fba, 14, 2);
        final TextView channelTitle, programmeTitle, timeLabel, nextTitle, nextTime;
        final TextView externalMark;
        final android.widget.ProgressBar progress;
        final LinearLayout nextPanel;
        int index = -1;
        String artKey;
        boolean programmeOnly;

        Card() {
            super(LiveTvDirectory.this.getContext());
            setOrientation(VERTICAL);
            setFocusable(true);
            setFocusableInTouchMode(true);
            if (Build.VERSION.SDK_INT >= 26) setDefaultFocusHighlightEnabled(false);
            setOnClickListener(v -> { if (index >= 0) openChannel.accept(index); });
            setOnFocusChangeListener((view, focus) -> {
                if (focus && !selecting && !showingSchedule && index >= 0 && index != selected) select(index, true);
            });
            setClipChildren(false);
            panel = new FrameLayout(getContext());
            panel.setBackground(shape(CellAppearance.fill(CellAppearance.CHANNEL, transparency), 0, 14, 0));
            panel.setClipToOutline(true);
            panel.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
            addView(panel, new LinearLayout.LayoutParams(-1, px(270)));
            picture = new ImageView(getContext());
            picture.setScaleType(ImageView.ScaleType.CENTER_CROP);
            panel.addView(picture, new FrameLayout.LayoutParams(-1, -1));
            View shade = new View(getContext());
            shade.setBackground(new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                posterShade(transparency)));
            panel.addView(shade, new FrameLayout.LayoutParams(-1, -1));

            externalMark = label("", 14, LIGHT, true);
            externalMark.setPadding(px(10), px(5), px(10), px(5));
            externalMark.setBackground(shape(0xf0121c28, 0x80596c7b, 7, 1));
            FrameLayout.LayoutParams chip = new FrameLayout.LayoutParams(-2, -2, Gravity.TOP | Gravity.END);
            chip.setMargins(px(14), px(14), px(14), 0);
            panel.addView(externalMark, chip);

            LinearLayout info = column();
            info.setPadding(px(17), 0, px(17), px(16));
            panel.addView(info, new FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM));
            channelTitle = label("", 24, LIGHT, true);
            channelTitle.setSingleLine(true);
            channelTitle.setEllipsize(TextUtils.TruncateAt.END);
            info.addView(channelTitle);
            programmeTitle = label("", 20, LIGHT, true);
            programmeTitle.setMaxLines(2);
            programmeTitle.setEllipsize(TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams titleBox = new LinearLayout.LayoutParams(-1, -2);
            titleBox.topMargin = px(5);
            info.addView(programmeTitle, titleBox);
            timeLabel = label("", 16, MUTED, false);
            timeLabel.setSingleLine(true);
            timeLabel.setEllipsize(TextUtils.TruncateAt.END);
            LinearLayout.LayoutParams timeBox = new LinearLayout.LayoutParams(-1, -2);
            timeBox.topMargin = px(6);
            info.addView(timeLabel, timeBox);
            progress = new android.widget.ProgressBar(getContext(), null, android.R.attr.progressBarStyleHorizontal);
            progress.setMax(1000);
            progress.setProgressTintList(android.content.res.ColorStateList.valueOf(MINT));
            progress.setProgressBackgroundTintList(android.content.res.ColorStateList.valueOf(0xff425367));
            LinearLayout.LayoutParams progressBox = new LinearLayout.LayoutParams(-1, px(5));
            progressBox.topMargin = px(9);
            info.addView(progress, progressBox);
            panel.setForeground(neutralFrame);

            nextPanel = column();
            nextPanel.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
            nextPanel.setPadding(px(13), px(9), px(13), px(9));
            nextPanel.setBackground(shape(CellAppearance.fill(CellAppearance.CHANNEL, transparency), 0, 9, 0));
            LinearLayout.LayoutParams nextBox = new LinearLayout.LayoutParams(-1, px(79));
            nextBox.topMargin = px(10);
            addView(nextPanel, nextBox);
            nextTime = label("", 14, MUTED, false);
            nextPanel.addView(nextTime);
            nextTitle = label("", 16, LIGHT, true);
            nextTitle.setMaxLines(2);
            nextTitle.setEllipsize(TextUtils.TruncateAt.END);
            nextPanel.addView(nextTitle);
        }

        void outline(boolean selected, boolean hovered) {
            GradientDrawable border = selected ? selectedFrame : hovered ? hoverFrame : neutralFrame;
            if (panel.getForeground() != border) panel.setForeground(border);
        }

        void bind(int index) {
            this.index = index;
            LiveChannels.Channel channel = channels.get(index);
            channelTitle.setText(channel.title);
            updateWebsiteLabel(channel);
            setArtwork(this, channel);
        }

        void updateWebsiteLabel(LiveChannels.Channel channel) {
            boolean hasWebsite = channel.website != null;
            programmeOnly = hasWebsite && !websites.canOpen(channel.website);
            externalMark.setText(!hasWebsite ? "Смотреть" : programmeOnly ? "Программа" : "Сайт вещателя ↗");
        }

        void update(LiveChannels.Channel channel, LiveGuide.NowNext items, long nowMillis) {
            LiveGuide.Programme now = items == null ? null : items.now;
            LiveGuide.Programme next = now == null ? null : items.next;
            programmeTitle.setVisibility(now == null ? GONE : VISIBLE);
            progress.setVisibility(now == null ? GONE : VISIBLE);
            String summary = channel.title + ", ";
            if (now == null) {
                timeLabel.setText(channel.category);
                summary += channel.category;
            } else {
                programmeTitle.setText(displayTitle(now.title));
                timeLabel.setText(interval(now));
                long duration = Math.max(1, now.endMillis - now.startMillis);
                int elapsed = (int) Math.round((nowMillis - now.startMillis) * 1000.0 / duration);
                progress.setProgress(Math.max(0, Math.min(1000, elapsed)));
                summary += displayTitle(now.title) + ", " + interval(now);
            }
            nextPanel.setVisibility(next == null ? INVISIBLE : VISIBLE);
            if (next != null) {
                nextTime.setText("Далее · " + time.format(new Date(next.startMillis)));
                nextTitle.setText(displayTitle(next.title));
                summary += ". Далее " + displayTitle(next.title);
            }
            String action = channel.website == null ? "Открыть эфир"
                : programmeOnly ? "Открыть программу передач" : "Открыть сайт вещателя";
            setContentDescription(summary + ". " + action);
        }
    }

    private LinearLayout panel() {
        LinearLayout layout = column();
        layout.setPadding(px(49), px(32), px(49), px(21));
        return layout;
    }

    private LinearLayout line() {
        LinearLayout layout = new LinearLayout(getContext());
        layout.setGravity(Gravity.CENTER_VERTICAL);
        return layout;
    }

    private LinearLayout column() {
        LinearLayout layout = new LinearLayout(getContext());
        layout.setOrientation(LinearLayout.VERTICAL);
        return layout;
    }

    private TextView heading(String text) {
        TextView view = label(text, 40, LIGHT, true);
        if (Build.VERSION.SDK_INT >= 28) view.setAccessibilityHeading(true);
        return view;
    }

    private Button button(String text, Runnable click) {
        Button button = new Button(getContext());
        button.setText(text);
        button.setTextSize(TypedValue.COMPLEX_UNIT_PX, px(16 * readable));
        button.setAllCaps(false);
        button.setSingleLine(true);
        button.setTextColor(LIGHT);
        button.setPadding(px(6), 0, px(6), 0);
        button.setMinHeight(0);
        button.setMinimumHeight(0);
        button.setStateListAnimator(null);
        button.setFocusableInTouchMode(true);
        if (Build.VERSION.SDK_INT >= 26) button.setDefaultFocusHighlightEnabled(false);
        StateListDrawable states = new StateListDrawable();
        states.addState(new int[]{android.R.attr.state_focused}, shape(0xff253b43, MINT, 8, 2));
        states.addState(new int[]{android.R.attr.state_hovered}, shape(0xff233543, 0xff839fba, 8, 1));
        states.addState(new int[]{}, shape(0xff162432, 0xff384b5c, 8, 1));
        button.setBackground(states);
        button.setOnClickListener(view -> click.run());
        return button;
    }

    private void addHeaderButton(LinearLayout header, Button button, int width) {
        LinearLayout.LayoutParams box = new LinearLayout.LayoutParams(px(width), px(43));
        box.leftMargin = px(12);
        header.addView(button, box);
    }

    private TextView label(String text, int size, int color, boolean bold) {
        TextView view = new TextView(getContext());
        view.setText(text);
        view.setTextColor(color);
        view.setTextSize(TypedValue.COMPLEX_UNIT_PX, px(size * readable));
        view.setIncludeFontPadding(false);
        view.setTypeface(Typeface.create(bold ? "sans-serif-medium" : "sans-serif", Typeface.NORMAL));
        return view;
    }

    private GradientDrawable shape(int color, int edge, int radius, int stroke) {
        GradientDrawable drawable = new GradientDrawable();
        drawable.setColor(color);
        drawable.setCornerRadius(px(radius));
        if (stroke > 0) drawable.setStroke(Math.max(1, px(stroke)), edge);
        return drawable;
    }

    private int px(float value) { return Math.round(scale * value); }
}
