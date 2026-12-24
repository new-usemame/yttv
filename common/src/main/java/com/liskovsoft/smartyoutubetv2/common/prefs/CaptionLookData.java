package com.liskovsoft.smartyoutubetv2.common.prefs;

import android.annotation.SuppressLint;
import android.content.Context;

import com.google.android.exoplayer2.text.CaptionStyleCompat;
import com.liskovsoft.smartyoutubetv2.common.prefs.common.DataSaverBase;

/**
 * How the subtitles look (three presets, or each part on its own), whether they come on by themselves, and what's cleaned out of
 * their text (see CaptionText). Each account has its own values.
 */
public class CaptionLookData extends DataSaverBase {
    // Storage layout. Don't change: the values are saved by index.
    private static final int TEXT_COLOR_INDEX = 0;
    private static final int BACKGROUND_INDEX = 1;
    private static final int EDGE_INDEX = 2;
    private static final int ON_BY_DEFAULT_INDEX = 3;
    private static final int SOUNDS_INDEX = 4;

    public static final int WHITE = 0xFFFFFFFF;
    public static final int GREY = 0xFFD0D0D0;
    public static final int YELLOW = 0xFFFFE45C;
    public static final int GREEN = 0xFF7DF08A;
    public static final int CYAN = 0xFF7FE9FF;
    public static final int NO_BOX = 0x00000000;
    public static final int LIGHT_BOX = 0x80080808;
    // YouTube's own: rgba(8, 8, 8, 0.75)
    public static final int DARK_BOX = 0xBF080808;
    public static final int BLACK_BOX = 0xFF000000;

    @SuppressLint("StaticFieldLeak") // the application's context
    private static CaptionLookData sInstance;
    /**
     * The video whose subtitles the user turned off: they stay off for it, and come on with the next one (see #isOnByDefault)
     */
    private String mOffVideoId;

    public enum Preset {
        BOX(WHITE, DARK_BOX, CaptionStyleCompat.EDGE_TYPE_NONE),
        SHADOW(WHITE, NO_BOX, CaptionStyleCompat.EDGE_TYPE_DROP_SHADOW),
        OUTLINE(WHITE, NO_BOX, CaptionStyleCompat.EDGE_TYPE_OUTLINE);

        public final int textColor;
        public final int background;
        public final int edge;

        Preset(int textColor, int background, int edge) {
            this.textColor = textColor;
            this.background = background;
            this.edge = edge;
        }
    }

    private CaptionLookData(Context context) {
        // Saved right away: a save still pending when the account changes is dropped
        super(context, true, true);
    }

    public static CaptionLookData instance(Context context) {
        if (sInstance == null) {
            sInstance = new CaptionLookData(context.getApplicationContext());
        }

        return sInstance;
    }

    public int getTextColor() {
        return getInt(TEXT_COLOR_INDEX, Preset.BOX.textColor);
    }

    public void setTextColor(int color) {
        setInt(TEXT_COLOR_INDEX, color);
    }

    public int getBackground() {
        return getInt(BACKGROUND_INDEX, Preset.BOX.background);
    }

    public void setBackground(int color) {
        setInt(BACKGROUND_INDEX, color);
    }

    /**
     * One of CaptionStyleCompat's edge types
     */
    public int getEdge() {
        return getInt(EDGE_INDEX, Preset.BOX.edge);
    }

    public void setEdge(int edge) {
        setInt(EDGE_INDEX, edge);
    }

    public boolean isPreset(Preset preset) {
        return getTextColor() == preset.textColor && getBackground() == preset.background && getEdge() == preset.edge;
    }

    public void setPreset(Preset preset) {
        setInt(TEXT_COLOR_INDEX, preset.textColor);
        setInt(BACKGROUND_INDEX, preset.background);
        setInt(EDGE_INDEX, preset.edge);
    }

    /**
     * Every video starts with its subtitles, in the language of the app first (see CaptionLanguages)
     */
    public boolean isOnByDefault() {
        return getBoolean(ON_BY_DEFAULT_INDEX);
    }

    public void setOnByDefault(boolean enable) {
        mOffVideoId = null;
        setBoolean(ON_BY_DEFAULT_INDEX, enable);
    }

    /**
     * "[Music]", "[Applause]" are shown
     */
    public boolean isSoundsShown() {
        return getBoolean(SOUNDS_INDEX);
    }

    public void setSoundsShown(boolean show) {
        setBoolean(SOUNDS_INDEX, show);
    }

    public void setOffFor(String videoId) {
        mOffVideoId = videoId;
    }

    public boolean isOffFor(String videoId) {
        return videoId != null && videoId.equals(mOffVideoId);
    }
}
