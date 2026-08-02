package xyz.jphil.win11_oneocr.tesseract;

import java.io.IOException;
import java.nio.file.*;
import java.util.*;
import java.util.stream.Stream;

/**
 * Language selection for the second pass. There is deliberately no built-in default set:
 * which scripts a document might contain is a property of the caller's corpus, not of this
 * tool, so the candidate list always comes from the command line. Presets are a convenience,
 * never an assumption.
 */
public final class TessLangs {

    public static final String
        DEFAULT_BASE = "eng",
        PRESET_INSTALLED = "installed";

    /** Named shorthands for candidate sets. Only 'indic' is calibrated; see prp/01-prp.03.design.md. */
    public static final Map<String, List<String>> PRESETS = Map.of(
        "indic", List.of("guj", "hin", "ben", "tam", "tel", "kan", "mal", "ori", "pan"));

    private TessLangs() {}

    /**
     * Resolves a candidate spec: a preset name, the literal "installed" (every model already in
     * the local cache), or a comma/plus separated list of Tesseract language codes.
     */
    public static List<String> resolve(String spec, String base) {
        if (spec == null || spec.isBlank()) return List.of();
        var key = spec.trim().toLowerCase(Locale.ROOT);
        if (PRESETS.containsKey(key)) return PRESETS.get(key);
        if (key.equals(PRESET_INSTALLED)) return installed(base);
        var out = new ArrayList<String>();
        for (var part : spec.split("[,+\\s]+")) {
            var p = part.trim();
            if (!p.isEmpty() && !p.equals(base)) out.add(p);
        }
        return List.copyOf(new LinkedHashSet<>(out));
    }

    /** Every traineddata already cached locally, excluding the base language. */
    public static List<String> installed(String base) {
        var dir = TessData.home();
        var out = new ArrayList<String>();
        try (Stream<Path> s = Files.list(dir)) {
            s.filter(p -> p.getFileName().toString().endsWith(".traineddata"))
                .map(p -> p.getFileName().toString().replace(".traineddata", ""))
                .filter(n -> !n.equals(base) && !n.equals("osd"))
                .sorted()
                .forEach(out::add);
        } catch (IOException ignored) {
        }
        return out;
    }

    public static String presetNames() {
        var names = new ArrayList<>(PRESETS.keySet());
        Collections.sort(names);
        names.add(PRESET_INSTALLED);
        return String.join(", ", names);
    }

    /** Builds a Tesseract language spec, e.g. ("guj","eng") -> "guj+eng". */
    public static String with(String lang, String base) {
        var b = base == null || base.isBlank() ? DEFAULT_BASE : base;
        return lang == null || lang.isBlank() || lang.equals(b) ? b : lang + "+" + b;
    }
}
