package com.liskovsoft.smartyoutubetv2.common.utils;

import android.content.Context;
import android.content.res.Resources;
import android.os.Build.VERSION;
import android.os.LocaleList;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.liskovsoft.sharedutils.locale.LocaleUtility;
import com.liskovsoft.smartyoutubetv2.common.exoplayer.selector.FormatItem;
import com.liskovsoft.smartyoutubetv2.common.exoplayer.selector.track.MediaTrack;
import com.liskovsoft.smartyoutubetv2.common.exoplayer.selector.track.SubtitleTrack;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * The order of the subtitles' languages: the app's own first, then the others of the device, then those spoken in its country, then
 * the rest by name. A track only has the name of its language, in the language of the app.
 */
public final class CaptionLanguages {
    // The most spoken first. A country with one language isn't here: the device knows it.
    private static final Map<String, String> COUNTRY = new HashMap<>();

    static {
        COUNTRY.put("US", "en es zh tl vi");
        COUNTRY.put("CA", "en fr");
        COUNTRY.put("GB", "en cy");
        COUNTRY.put("IE", "en ga");
        COUNTRY.put("CH", "de fr it");
        COUNTRY.put("BE", "nl fr de");
        COUNTRY.put("LU", "fr de");
        COUNTRY.put("IN", "hi en bn te mr ta");
        COUNTRY.put("PK", "ur en");
        COUNTRY.put("ZA", "en af zu xh");
        COUNTRY.put("NG", "en ha yo ig");
        COUNTRY.put("KE", "sw en");
        COUNTRY.put("PH", "tl en");
        COUNTRY.put("SG", "en zh ms ta");
        COUNTRY.put("MY", "ms en zh ta");
        COUNTRY.put("HK", "zh en");
        COUNTRY.put("ES", "es ca gl eu");
        COUNTRY.put("FI", "fi sv");
        COUNTRY.put("IL", "iw ar en");
        COUNTRY.put("MA", "ar fr");
        COUNTRY.put("UA", "uk ru");
        COUNTRY.put("KZ", "kk ru");
        COUNTRY.put("NZ", "en mi");
    }

    private CaptionLanguages() {
    }

    /**
     * Names of the languages in the order they're wanted, the language of the app first
     *
     * @param isCountryIncluded those of the country too: near the top of a list, but nobody said they can read them
     */
    private static List<String> getNames(@NonNull Context context, boolean isCountryIncluded) {
        Locale app = LocaleUtility.getCurrentLocale(context);
        Set<String> codes = new LinkedHashSet<>();
        codes.add(app.getLanguage());
        String country = app.getCountry();

        if (VERSION.SDK_INT >= 24) {
            LocaleList locales = Resources.getSystem().getConfiguration().getLocales();

            for (int i = 0; i < locales.size(); i++) {
                codes.add(locales.get(i).getLanguage());
            }

            if (locales.size() > 0 && !locales.get(0).getCountry().isEmpty()) {
                country = locales.get(0).getCountry();
            }
        } else {
            codes.add(Locale.getDefault().getLanguage());
        }

        String spoken = COUNTRY.get(country);

        if (isCountryIncluded && spoken != null) {
            Collections.addAll(codes, spoken.split(" "));
        }

        List<String> names = new ArrayList<>();

        for (String code : codes) {
            String name = new Locale(code).getDisplayLanguage(app);

            if (!name.isEmpty()) {
                names.add(name.toLowerCase(app));
            }
        }

        return names;
    }

    private static int getRank(@Nullable String trackName, @NonNull List<String> names) {
        if (trackName == null) {
            return names.size();
        }

        String name = trackName.toLowerCase(Locale.getDefault());

        for (int i = 0; i < names.size(); i++) {
            if (name.startsWith(names.get(i))) {
                return i;
            }
        }

        return names.size();
    }

    /**
     * "Subtitles off" first, then as the languages are wanted, a language's uploaded subtitles before its automatic ones
     */
    public static void sort(@NonNull Context context, @NonNull List<FormatItem> formats) {
        List<String> names = getNames(context, true);
        Map<FormatItem, Integer> ranks = new java.util.IdentityHashMap<>();

        for (FormatItem format : formats) {
            ranks.put(format, format.isDefault() ? -1 : 2 * getRank(format.getLanguage(), names) + (isAutomatic(format) ? 1 : 0));
        }

        // Stable: the rest stay by name
        Collections.sort(formats, (a, b) -> Integer.compare(ranks.get(a), ranks.get(b)));
    }

    /**
     * Not translated by YouTube: uploaded, or its transcript of what's said
     */
    public static boolean isOwn(@NonNull FormatItem format) {
        MediaTrack track = format.getTrack();

        return format.isDefault() || !SubtitleTrack.isAuto(format.getLanguage())
                || (track != null && (SubtitleTrack.isOriginalAuto(track.format) || SubtitleTrack.isAutoDub(track.format)));
    }

    private static boolean isAutomatic(@NonNull FormatItem format) {
        return SubtitleTrack.isAuto(format.getLanguage());
    }

    /**
     * The subtitles in a language of the device: uploaded, else the transcript, else YouTube's translation. Null for none.
     */
    @Nullable
    public static FormatItem findBest(@NonNull Context context, @Nullable List<FormatItem> formats) {
        if (formats == null) {
            return null;
        }

        for (String name : getNames(context, false)) {
            FormatItem best = null;
            int bestKind = Integer.MAX_VALUE;

            for (FormatItem format : formats) {
                if (format.isDefault() || format.getLanguage() == null
                        || !format.getLanguage().toLowerCase(Locale.getDefault()).startsWith(name)) {
                    continue;
                }

                int kind = !isAutomatic(format) ? 0 : isOwn(format) ? 1 : 2;

                if (kind < bestKind) {
                    best = format;
                    bestKind = kind;
                }
            }

            if (best != null) {
                return best;
            }
        }

        return null;
    }

    /**
     * The subtitles a video starts with: in the language picked last when it has them, else the best (see #findBest). Before its
     * tracks are known, the language alone: the player takes the track that fits.
     */
    @NonNull
    public static FormatItem pick(@NonNull Context context, @Nullable List<FormatItem> last, @Nullable List<FormatItem> formats) {
        if (formats == null || formats.size() <= 1) {
            return last != null && !last.isEmpty() && last.get(0) != null ? last.get(0) : getWanted(context);
        }

        if (last != null) {
            for (FormatItem format : last) {
                if (format != null && !format.isDefault() && formats.contains(format)) {
                    return format;
                }
            }
        }

        FormatItem best = findBest(context, formats);

        return best != null ? best : FormatItem.SUBTITLE_NONE;
    }

    /**
     * Of the first language wanted, for a video whose subtitles aren't known yet: the player takes the track that fits
     */
    @NonNull
    public static FormatItem getWanted(@NonNull Context context) {
        List<String> names = getNames(context, false);

        return FormatItem.fromLanguage(names.isEmpty() ? null : names.get(0));
    }
}
