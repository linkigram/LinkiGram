package tw.nekomimi.nekogram.helpers;

import android.text.SpannableStringBuilder;
import android.text.Spanned;
import android.text.style.ForegroundColorSpan;

import org.telegram.messenger.LocaleController;

import java.util.Locale;
import java.util.regex.Pattern;

public class SettingsSearchResult {
    public String searchTitle;
    public Runnable openRunnable;
    public String path1;
    public String path2;
    public int iconResId;
    public int guid;

    private final String normalizedTitle;
    private final String keywords;
    private volatile String transliteratedKeywords;

    public SettingsSearchResult(int guid, String searchTitle, String path1, String path2, int iconResId, Runnable open) {
        this(guid, searchTitle, path1, path2, iconResId, open, "", "");
    }

    public SettingsSearchResult(int guid, String searchTitle, String path1, String path2, int iconResId,
                                Runnable open, String english, String russian) {
        this.guid = guid;
        this.searchTitle = searchTitle;
        this.path1 = path1;
        this.path2 = path2;
        this.iconResId = iconResId;
        this.openRunnable = open;
        normalizedTitle = normalize(searchTitle);
        keywords = normalizedTitle + " " + normalize(english) + " " + normalize(russian);
    }

    private static String normalize(String text) {
        return text == null ? "" : text.toLowerCase(Locale.ROOT).replace('ё', 'е');
    }

    private static String transliterate(String text) {
        return normalize(LocaleController.getInstance().getTranslitString(text));
    }

    private String getTransliteratedKeywords() {
        String value = transliteratedKeywords;
        if (value == null) {
            value = transliterate(keywords);
            transliteratedKeywords = value;
        }
        return value;
    }

    public static final class Query {
        private static final Pattern SEPARATOR = Pattern.compile("\\s+");
        private final String normalized;
        private final String[] tokens;
        private final String[] transliteratedTokens;

        public Query(CharSequence input) {
            normalized = normalize(input == null ? null : input.toString()).trim();
            tokens = normalized.isEmpty() ? new String[0] : SEPARATOR.split(normalized);
            transliteratedTokens = new String[tokens.length];
            for (int index = 0; index < tokens.length; index++) {
                transliteratedTokens[index] = transliterate(tokens[index]);
            }
        }

        public boolean isEmpty() {
            return tokens.length == 0;
        }

        public int length() {
            return normalized.length();
        }

        public boolean matches(SettingsSearchResult result) {
            for (int index = 0; index < tokens.length; index++) {
                String latin = transliteratedTokens[index];
                if (!result.keywords.contains(tokens[index])
                        && (latin.isEmpty() || !result.getTransliteratedKeywords().contains(latin))) {
                    return false;
                }
            }
            return true;
        }

        public CharSequence highlight(SettingsSearchResult result, int color) {
            String title = result.searchTitle;
            if (title == null) {
                return "";
            }
            SpannableStringBuilder highlighted = null;
            for (String token : tokens) {
                int start = result.normalizedTitle.indexOf(token);
                int end = start + token.length();
                if (start >= 0 && end <= title.length()) {
                    if (highlighted == null) {
                        highlighted = new SpannableStringBuilder(title);
                    }
                    highlighted.setSpan(new ForegroundColorSpan(color), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
                }
            }
            return highlighted != null ? highlighted : title;
        }
    }
}
