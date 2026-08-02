package xyz.jphil.win11_oneocr.tesseract;

import java.util.List;

/** Recognition output. {@code meanConfidence} is Tesseract's own 0..100 score for the whole region. */
public record TessResult(String text, int meanConfidence, List<TessWord> words) {

    public static final TessResult EMPTY = new TessResult("", 0, List.of());

    public boolean isBlank() {
        return text == null || text.isBlank();
    }
}
