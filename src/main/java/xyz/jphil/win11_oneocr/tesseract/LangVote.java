package xyz.jphil.win11_oneocr.tesseract;

/**
 * One probed region's opinion about which script it is written in.
 * Thresholds are calibrated in prp/01-prp.03.design.md: genuine foreign-script lines score a
 * winner of 86..96 with a margin of 30..70, guard false positives score margins of 0..4, and
 * scripts the probe cannot identify score winners of 51..63 — hence both tests.
 */
public record LangVote(String lang, int winnerConfidence, int baseConfidence) {

    public static final int MIN_WINNER_CONFIDENCE = 85, MIN_MARGIN = 10;

    public static final LangVote NONE = new LangVote(null, 0, 0);

    public int margin() {
        return winnerConfidence - baseConfidence;
    }

    public boolean accepted() {
        return lang != null && winnerConfidence >= MIN_WINNER_CONFIDENCE && margin() >= MIN_MARGIN;
    }

    @Override
    public String toString() {
        return lang == null ? "none"
            : lang + "(conf=" + winnerConfidence + ",margin=" + margin() + (accepted() ? ",accepted)" : ",rejected)");
    }
}
