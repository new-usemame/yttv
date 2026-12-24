package com.liskovsoft.smartyoutubetv2.common.utils;

import android.content.Context;

import com.google.android.exoplayer2.text.CaptionStyleCompat;
import com.liskovsoft.sharedutils.helpers.Helpers;
import com.liskovsoft.smartyoutubetv2.common.R;
import com.liskovsoft.smartyoutubetv2.common.app.models.data.SettingsRows;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.OptionItem;
import com.liskovsoft.smartyoutubetv2.common.app.models.playback.ui.UiOptionItem;
import com.liskovsoft.smartyoutubetv2.common.prefs.CaptionLookData;
import com.liskovsoft.smartyoutubetv2.common.prefs.CaptionLookData.Preset;
import com.liskovsoft.smartyoutubetv2.common.prefs.PlayerData;

import java.util.ArrayList;
import java.util.List;

/**
 * The rows about subtitles, the same in the player's CC menu and in the settings. A change shows at once on the player, on the
 * subtitle there or on a sample line (see SubtitleManager#onLookChange).
 */
public final class CaptionOptions {
    private static final float[] SIZES = {0.6f, 0.8f, 1.0f, 1.2f, 1.4f, 1.7f, 2.0f};
    private static final float[] HEIGHTS = {0.02f, 0.05f, 0.1f, 0.15f, 0.2f, 0.3f, 0.75f};

    private interface Setter {
        void set(int value);
    }

    private CaptionOptions() {
    }

    public static void appendOnByDefault(Context context, SettingsRows rows, Runnable onChange) {
        CaptionLookData look = CaptionLookData.instance(context);
        rows.appendSingleSwitch(UiOptionItem.from(context.getString(R.string.caption_on_by_default),
                context.getString(R.string.caption_on_by_default_desc), option -> {
                    look.setOnByDefault(option.isSelected());
                    onChange.run();
                }, look.isOnByDefault()));
    }

    public static void appendLook(Context context, SettingsRows rows) {
        CaptionLookData look = CaptionLookData.instance(context);
        PlayerData player = PlayerData.instance(context);

        List<OptionItem> presets = new ArrayList<>();
        addPreset(context, presets, Preset.BOX, R.string.caption_preset_box, R.string.caption_preset_box_desc);
        addPreset(context, presets, Preset.SHADOW, R.string.caption_preset_shadow, R.string.caption_preset_shadow_desc);
        addPreset(context, presets, Preset.OUTLINE, R.string.caption_preset_outline, R.string.caption_preset_outline_desc);
        rows.appendRadioCategory(context.getString(R.string.caption_look), presets);

        List<OptionItem> sizes = new ArrayList<>();
        for (float size : SIZES) {
            sizes.add(UiOptionItem.from(Math.round(size * 100) + "%", option -> {
                player.setSubtitleScale(size);
                look.onDataChange();
                Utils.showPlayerControls(context, false);
            }, Helpers.floatEquals(size, player.getSubtitleScale())));
        }
        rows.appendRadioCategory(context.getString(R.string.caption_size), sizes);

        rows.appendRadioCategory(context.getString(R.string.caption_text_color), values(context, look.getTextColor(), look::setTextColor,
                new int[] {R.string.caption_color_white, R.string.caption_color_grey, R.string.caption_color_yellow,
                        R.string.caption_color_green, R.string.caption_color_cyan},
                new int[] {CaptionLookData.WHITE, CaptionLookData.GREY, CaptionLookData.YELLOW, CaptionLookData.GREEN, CaptionLookData.CYAN}));
        rows.appendRadioCategory(context.getString(R.string.caption_background), values(context, look.getBackground(), look::setBackground,
                new int[] {R.string.caption_none, R.string.caption_box_light, R.string.caption_box_dark, R.string.caption_box_black},
                new int[] {CaptionLookData.NO_BOX, CaptionLookData.LIGHT_BOX, CaptionLookData.DARK_BOX, CaptionLookData.BLACK_BOX}));
        rows.appendRadioCategory(context.getString(R.string.caption_edge), values(context, look.getEdge(), look::setEdge,
                new int[] {R.string.caption_none, R.string.caption_edge_shadow, R.string.caption_edge_outline},
                new int[] {CaptionStyleCompat.EDGE_TYPE_NONE, CaptionStyleCompat.EDGE_TYPE_DROP_SHADOW, CaptionStyleCompat.EDGE_TYPE_OUTLINE}));

        List<OptionItem> heights = new ArrayList<>();
        for (float height : HEIGHTS) {
            heights.add(UiOptionItem.from(Math.round(height * 100) + "%", option -> {
                player.setSubtitlePosition(height);
                look.onDataChange();
                Utils.showPlayerControls(context, false);
            }, Helpers.floatEquals(height, player.getSubtitlePosition())));
        }
        rows.appendRadioCategory(context.getString(R.string.caption_height), heights);
    }

    public static void appendText(Context context, SettingsRows rows) {
        CaptionLookData look = CaptionLookData.instance(context);
        rows.appendSingleSwitch(AppDialogUtil.createSentenceSubtitlesOption(context));
        rows.appendSingleSwitch(UiOptionItem.from(context.getString(R.string.caption_sounds), context.getString(R.string.caption_sounds_desc),
                option -> look.setSoundsShown(option.isSelected()), look.isSoundsShown()));
    }

    private static void addPreset(Context context, List<OptionItem> options, Preset preset, int name, int description) {
        CaptionLookData look = CaptionLookData.instance(context);
        options.add(UiOptionItem.from(context.getString(name), context.getString(description), option -> {
            look.setPreset(preset);
            Utils.showPlayerControls(context, false);
        }, look.isPreset(preset)));
    }

    private static List<OptionItem> values(Context context, int current, Setter setter, int[] names, int[] values) {
        List<OptionItem> options = new ArrayList<>();

        for (int i = 0; i < names.length; i++) {
            int value = values[i];
            options.add(UiOptionItem.from(context.getString(names[i]), option -> {
                setter.set(value);
                Utils.showPlayerControls(context, false);
            }, value == current));
        }

        return options;
    }
}
