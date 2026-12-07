package org.familymusic.client;

import android.text.SpannableString;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;
import android.text.style.StyleSpan;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Formats explicit version suffixes without changing stored names or guessing soundtrack metadata. */
final class TrackTitle {
    private static final Pattern SUFFIX = Pattern.compile("^(.*?)\\s*(?:\\(([^()]*)\\)|\\[([^\\[\\]]*)\\]|\\s[-–—]\\s(.+))\\s*$");
    private static final Pattern VERSION = Pattern.compile("\\b(remix|mix|edit|version|live|acoustic|instrumental|remaster(ed)?|ost|soundtrack)\\b|ремикс|версия|из\\s+(фильма|сериала|мультфильма|к/ф)", Pattern.CASE_INSENSITIVE | Pattern.UNICODE_CASE);
    private TrackTitle() {}
    static CharSequence format(CharSequence value, int muted) {
        String title = value == null ? "" : value.toString();
        Matcher match = SUFFIX.matcher(title);
        if (!match.matches() || match.group(1).trim().isEmpty()) return title;
        String version = match.group(2) != null ? match.group(2) : match.group(3) != null ? match.group(3) : match.group(4);
        if (!VERSION.matcher(version).find()) return title;
        String base = match.group(1).trim();
        SpannableString result = new SpannableString(base + " " + version.trim());
        result.setSpan(new ForegroundColorSpan(muted), base.length()+1, result.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        result.setSpan(new StyleSpan(android.graphics.Typeface.NORMAL), base.length()+1, result.length(), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
        return result;
    }
}
