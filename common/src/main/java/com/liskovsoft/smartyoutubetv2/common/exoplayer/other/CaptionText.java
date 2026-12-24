package com.liskovsoft.smartyoutubetv2.common.exoplayer.other;

import android.text.SpannableStringBuilder;
import android.text.Spanned;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.VisibleForTesting;

import com.google.android.exoplayer2.text.Cue;
import com.google.android.exoplayer2.text.Subtitle;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The leftovers of broadcast captions, taken out of the text: ">>" before each speaker becomes a line of its own, "[Music]" goes,
 * a file all in capitals is written as sentences, and a long line is broken near its middle, not with one word left over.
 */
final class CaptionText {
    // ">>", ">>>", "» "
    private static final Pattern SPEAKER = Pattern.compile("[ \\t\\u00A0\\n]*(?:>{2,}|\\u00BB)[ \\t\\u00A0:]*");
    // A swear word YouTube left out: "[ __ ]"
    private static final Pattern MASKED = Pattern.compile("\\[[\\s\\u00A0]*_+[\\s\\u00A0]*\\]");
    // "[Music]", "[♪♪♪]", "(APPLAUSE)", "(gentle music)"; never "(a) remark" in small letters
    private static final Pattern SOUND = Pattern.compile("\\[[^\\[\\]*]{1,60}\\]|\\([^()a-z]*[A-Z][^()a-z]{2,58}\\)"
            + "|\\([^()]{0,40}(?i:music|applause|laughs?|laughter|laughing|cheering|sighs?|chuckles)[^()]{0,20}\\)");
    // Notes alone: music without words
    private static final Pattern NOTES = Pattern.compile("^[\\s\\u00A0\\u266A\\u266B]+$");
    private static final Pattern NAME_LABEL = Pattern.compile("(?m)^(?:- )?([a-z][a-z.' ]{1,24}):");
    private static final Pattern INITIALS = Pattern.compile("\\b(?:[a-z]\\.){2,}");
    private static final Pattern WORD = Pattern.compile("[a-z]+");
    private static final Set<String> NAMES = new HashSet<>(Arrays.asList("i", "monday", "tuesday", "wednesday", "thursday", "friday",
            "saturday", "sunday", "january", "february", "april", "june", "july", "august", "september", "october", "november",
            "december", "mr", "mrs", "ms", "dr", "america", "american", "americans", "english", "spanish", "french", "german",
            "chinese", "japanese", "europe", "african", "asian", "christmas", "youtube", "google", "internet"));
    private static final Set<String> SHORT_NAMES = new HashSet<>(Arrays.asList("tv", "usa", "uk", "nasa", "fbi", "cia", "nfl", "nba",
            "dna", "ceo", "cnn", "bbc", "ai", "dj", "nyc"));
    // A line holds about 42 characters, two of them are read at a glance
    static final int LINE_CHARS = 42;
    private static final int CAPITALS_LETTERS = 60;
    private static volatile boolean sIsInCapitals;

    private CaptionText() {
    }

    /**
     * A whole subtitle file was decoded (see SentenceSubtitles)
     */
    static void onFileDecoded(@NonNull Subtitle subtitle) {
        int capitals = 0;
        int letters = 0;
        int count = Math.min(subtitle.getEventTimeCount(), 400);

        for (int i = 0; i < count && letters < 3_000; i++) {
            for (Cue cue : subtitle.getCues(subtitle.getEventTime(i))) {
                if (cue.text == null) {
                    continue;
                }

                String text = SOUND.matcher(cue.text).replaceAll("");

                for (int k = 0; k < text.length(); k++) {
                    char c = text.charAt(k);

                    if (Character.isUpperCase(c)) {
                        capitals++;
                        letters++;
                    } else if (Character.isLowerCase(c)) {
                        letters++;
                    }
                }
            }
        }

        // The speakers' names and signs of a normal file are in capitals too
        sIsInCapitals = letters > CAPITALS_LETTERS && capitals > letters * 9 / 10;
    }

    /**
     * @param showSounds "[Music]" stays
     */
    static List<Cue> clean(@NonNull List<Cue> cues, boolean showSounds) {
        List<Cue> result = new ArrayList<>(cues.size());

        for (Cue cue : cues) {
            if (cue.text == null) {
                result.add(cue);
                continue;
            }

            CharSequence text = clean(cue.text, showSounds, sIsInCapitals);

            if (text.length() == 0) {
                continue;
            }

            result.add(cue.line == Cue.DIMEN_UNSET ? new Cue(text)
                    : new Cue(text, cue.textAlignment, cue.line, cue.lineType, cue.lineAnchor, cue.position, cue.positionAnchor, cue.size));
        }

        return result;
    }

    @VisibleForTesting
    static CharSequence clean(@NonNull CharSequence source, boolean showSounds, boolean isInCapitals) {
        SpannableStringBuilder text = new SpannableStringBuilder(source);
        replaceAll(text, MASKED, "****");

        if (!showSounds) {
            replaceAll(text, SOUND, "");
            replaceAll(text, NOTES, "");
        }

        tidy(text);
        splitSpeakers(text);

        if (isInCapitals) {
            toSentences(text);
        }

        balance(text);

        return text;
    }

    /**
     * One speaker: the mark just goes. More than one in the cue: a line for each, with a short dash, as subtitles do.
     */
    private static void splitSpeakers(SpannableStringBuilder text) {
        List<int[]> marks = new ArrayList<>();
        Matcher matcher = SPEAKER.matcher(text.toString());

        while (matcher.find()) {
            marks.add(new int[] {matcher.start(), matcher.end()});
        }

        if (marks.isEmpty()) {
            return;
        }

        // A mark at the very end is of someone who speaks in the next cue
        int[] last = marks.get(marks.size() - 1);

        if (last[1] >= text.length()) {
            text.delete(last[0], text.length());
            marks.remove(marks.size() - 1);
        }

        boolean isFirstAtStart = !marks.isEmpty() && marks.get(0)[0] == 0;
        int speakers = marks.size() + (isFirstAtStart ? 0 : 1);

        for (int i = marks.size() - 1; i >= 0; i--) {
            int[] mark = marks.get(i);
            text.replace(mark[0], mark[1], speakers < 2 ? "" : mark[0] == 0 ? "- " : "\n- ");
        }

        if (speakers >= 2 && !isFirstAtStart) {
            text.insert(0, "- ");
        }
    }

    /**
     * What the parts taken out leave: spaces side by side, empty lines, spaces and a lone dash at the ends
     */
    private static void tidy(SpannableStringBuilder text) {
        replaceAll(text, Pattern.compile("[ \\t\\u00A0]{2,}"), " ");
        replaceAll(text, Pattern.compile("[ \\t\\u00A0]*\\n[\\s\\u00A0]*"), "\n");
        replaceAll(text, Pattern.compile("^[\\s\\u00A0]+|[\\s\\u00A0]+$"), "");
        replaceAll(text, Pattern.compile("^[-\\u2013]$"), "");
    }

    /**
     * Letter by letter, so the text keeps its length and its styles
     */
    private static void toSentences(SpannableStringBuilder text) {
        String lower = text.toString().toLowerCase(Locale.ROOT);

        if (lower.length() != text.length()) {
            return;
        }

        char[] chars = lower.toCharArray();
        boolean isStart = true;

        for (int i = 0; i < chars.length; i++) {
            char c = chars[i];

            if (Character.isLetterOrDigit(c)) {
                if (isStart) {
                    chars[i] = Character.toUpperCase(c);
                }
                isStart = false;
            } else if (c == '?' || c == '!' || (c == '.' && (i + 1 == chars.length || Character.isWhitespace(chars[i + 1]))
                    && (i < 2 || chars[i - 2] != '.'))) {
                isStart = true;
            } else if (c == '-' && i + 1 < chars.length && chars[i + 1] == ' ' && (i == 0 || chars[i - 1] == '\n')) {
                isStart = true;
            }
        }

        Matcher words = WORD.matcher(lower);

        while (words.find()) {
            String word = words.group();
            boolean isAlone = words.start() == 0 || lower.charAt(words.start() - 1) != '\'';

            if (isAlone && SHORT_NAMES.contains(word)) {
                upper(chars, words.start(), words.end());
            } else if (isAlone && NAMES.contains(word)) {
                upper(chars, words.start(), words.start() + 1);
            }
        }

        Matcher labels = NAME_LABEL.matcher(lower);

        while (labels.find()) {
            for (int i = labels.start(1); i < labels.end(1); i++) {
                if (i == labels.start(1) || chars[i - 1] == ' ') {
                    upper(chars, i, i + 1);
                }
            }
        }

        Matcher initials = INITIALS.matcher(lower);

        while (initials.find()) {
            upper(chars, initials.start(), initials.end());
        }

        for (int i = 0; i < chars.length; i++) {
            if (chars[i] != text.charAt(i)) {
                setChar(text, i, chars[i]);
            }
        }
    }

    private static void upper(char[] chars, int start, int end) {
        for (int i = start; i < end; i++) {
            chars[i] = Character.toUpperCase(chars[i]);
        }
    }

    private static void setChar(SpannableStringBuilder text, int index, char c) {
        // A replace over the edge of a span of one letter would drop the span
        Object[] spans = text.getSpans(index, index + 1, Object.class);
        int[][] places = new int[spans.length][];

        for (int i = 0; i < spans.length; i++) {
            places[i] = new int[] {text.getSpanStart(spans[i]), text.getSpanEnd(spans[i]), text.getSpanFlags(spans[i])};
        }

        text.replace(index, index + 1, String.valueOf(c));

        for (int i = 0; i < spans.length; i++) {
            if (!(spans[i] instanceof android.text.NoCopySpan)) {
                text.setSpan(spans[i], places[i][0], places[i][1], places[i][2] & ~Spanned.SPAN_COMPOSING);
            }
        }
    }

    /**
     * A line longer than a line should be is broken in two near its middle, after a comma or a full stop when one is close
     */
    private static void balance(SpannableStringBuilder text) {
        int start = 0;
        // Lines somebody broke: only one that's much too long
        int max = indexOf(text, '\n', 0) < text.length() ? LINE_CHARS + 14 : LINE_CHARS;

        while (start < text.length()) {
            int end = indexOf(text, '\n', start);

            if (end - start > max && end - start <= 2 * LINE_CHARS + 6) {
                int at = findBreak(text, start, end);

                if (at != -1) {
                    text.replace(at, at + 1, "\n");
                }
            }

            start = end + 1;
        }
    }

    private static int findBreak(CharSequence text, int start, int end) {
        int middle = (start + end) / 2;
        int best = -1;
        int bestCost = Integer.MAX_VALUE;

        for (int i = start + 1; i < end - 1; i++) {
            if (text.charAt(i) != ' ' || Math.max(i - start, end - i - 1) > LINE_CHARS + 6) {
                continue;
            }

            char before = text.charAt(i - 1);
            boolean isPause = ",.;:?!".indexOf(before) != -1;
            // The line below a little longer than the one above looks right
            int cost = Math.abs(i - middle) + (i > middle ? 2 : 0) - (isPause ? 8 : 0);

            if (cost < bestCost) {
                bestCost = cost;
                best = i;
            }
        }

        return best;
    }

    private static int indexOf(CharSequence text, char c, int from) {
        for (int i = from; i < text.length(); i++) {
            if (text.charAt(i) == c) {
                return i;
            }
        }

        return text.length();
    }

    private static void replaceAll(SpannableStringBuilder text, Pattern pattern, @Nullable String with) {
        List<int[]> found = new ArrayList<>();
        Matcher matcher = pattern.matcher(text.toString());

        while (matcher.find()) {
            found.add(new int[] {matcher.start(), matcher.end()});
        }

        for (int i = found.size() - 1; i >= 0; i--) {
            text.replace(found.get(i)[0], found.get(i)[1], with);
        }
    }
}
