package oneocr.tesseract;

import java.util.regex.Pattern;

/**
 * Tesseract writes the round sign for the nasal of Kannada and Telugu as the digit nought of the same
 * script, which looks alike. After a letter or a vowel sign, and with no digit behind it, it is the nasal.
 */
final class Anusvara {
    static final Pattern
        KANNADA = Pattern.compile("(?<=[\\u0C80-\\u0CE3])\\u0CE6(?![\\u0CE6-\\u0CEF0-9])"),
        TELUGU = Pattern.compile("(?<=[\\u0C00-\\u0C63])\\u0C66(?![\\u0C66-\\u0C6F0-9])");

    private Anusvara() {}

    static String restore(String text) {
        return TELUGU.matcher(KANNADA.matcher(text).replaceAll("\u0C82")).replaceAll("\u0C02");
    }
}
