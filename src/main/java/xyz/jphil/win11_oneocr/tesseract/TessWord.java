package xyz.jphil.win11_oneocr.tesseract;

/** A word as Tesseract saw it. Confidence is 0..1; box coordinates are pixels within the recognised image. */
public record TessWord(String text, double confidence, int x, int y, int w, int h) {
}
