package oneocr.tesseract;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.util.*;
import static oneocr.tesseract.TessLib.PSM_SINGLE_LINE;

/**
 * Keeps one initialised engine per language spec so probing and recognition never pay
 * model-load cost twice. This residency is the reason the FFM binding exists: an external
 * tesseract.exe reloads its models on every invocation.
 *
 * The candidate list is supplied by the caller and is never defaulted - which scripts to
 * consider is a property of the corpus, not of this library.
 */
public final class TessPool implements AutoCloseable {

    final Map<String, TessEngine> engines = new LinkedHashMap<>();
    final List<String> candidates;
    final String base;
    final int dpi;
    /** The language the last line was recognised to be in. */
    String latest;

    public TessPool(List<String> candidates, String base, int dpi) {
        this.candidates = candidates == null ? List.of() : List.copyOf(candidates);
        this.base = base == null || base.isBlank() ? TessLangs.DEFAULT_BASE : base;
        this.dpi = dpi;
    }

    public List<String> candidates() {
        return candidates;
    }

    public String base() {
        return base;
    }

    public TessEngine engine(String langSpec) throws IOException {
        var e = engines.get(langSpec);
        if (e == null) {
            e = TessEngine.of(langSpec);
            engines.put(langSpec, e);
        }
        return e;
    }

    public TessResult recognize(BufferedImage img, String lang) throws IOException {
        return recognizeSpec(img, TessLangs.with(lang, base));
    }

    /** Recognises with a literal Tesseract language spec, e.g. "guj+eng". */
    public TessResult recognizeSpec(BufferedImage img, String langSpec) throws IOException {
        return engine(langSpec).recognize(img, PSM_SINGLE_LINE, dpi);
    }

    /** Runs every candidate over one line image and returns the winner with its margin over the base language. */
    public LangVote probe(BufferedImage lineImage) throws IOException {
        if (candidates.isEmpty()) {
            throw new IllegalStateException("No candidate languages configured; cannot probe. "
                + "Pass --tess-candidates (presets: " + TessLangs.presetNames() + ") or --tess-lang.");
        }
        var baseConf = engine(base).meanConfidence(lineImage, PSM_SINGLE_LINE, dpi);
        // the language of the line before, first: where it fits this well, no other is going to fit better
        if (latest != null) {
            var again = new LangVote(latest, engine(TessLangs.with(latest, base)).meanConfidence(lineImage, PSM_SINGLE_LINE, dpi), baseConf);
            if (again.accepted() && again.margin() >= LangVote.CLEAR_MARGIN) return again;
        }
        var bestLang = (String) null;
        var best = -1;
        for (var lang : candidates) {
            var c = engine(TessLangs.with(lang, base)).meanConfidence(lineImage, PSM_SINGLE_LINE, dpi);
            if (c > best) {
                best = c;
                bestLang = lang;
            }
        }
        if (bestLang == null) return LangVote.NONE;
        var vote = new LangVote(bestLang, best, baseConf);
        if (vote.accepted()) latest = bestLang;
        return vote;
    }

    /**
     * Confirms one already-known language on one line, at the cost of two engine runs rather than
     * the full candidate sweep. Needed before replacing anything: the confidence guard that selects
     * candidate lines also catches ordinary low-confidence English, and re-reading those with an
     * Indic model would replace good text with worse.
     */
    public LangVote verify(BufferedImage lineImage, String lang) throws IOException {
        return verifySpec(lineImage, TessLangs.with(lang, base), lang);
    }

    public LangVote verifySpec(BufferedImage lineImage, String langSpec, String label) throws IOException {
        var baseConf = engine(base).meanConfidence(lineImage, PSM_SINGLE_LINE, dpi);
        var conf = engine(langSpec).meanConfidence(lineImage, PSM_SINGLE_LINE, dpi);
        return new LangVote(label, conf, baseConf);
    }

    /**
     * Aggregates votes from a sample of lines. Only accepted votes count, which discards both
     * guard false positives (tiny margin) and unidentifiable scripts (low winner confidence).
     */
    public static List<String> tally(Collection<LangVote> votes) {
        var counts = new LinkedHashMap<String, Integer>();
        for (var v : votes) {
            if (v != null && v.accepted()) counts.merge(v.lang(), 1, Integer::sum);
        }
        var ordered = new ArrayList<>(counts.entrySet());
        ordered.sort((a, b) -> b.getValue() - a.getValue());
        return ordered.stream().map(Map.Entry::getKey).toList();
    }

    public int loadedEngines() {
        return engines.size();
    }

    @Override
    public void close() {
        for (var e : engines.values()) {
            try {
                e.close();
            } catch (Exception ignored) {
            }
        }
        engines.clear();
    }
}
