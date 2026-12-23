package oneocr.tesseract;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.lang.foreign.*;
import static java.lang.foreign.ValueLayout.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import static oneocr.tesseract.TessLib.*;

/**
 * One initialised Tesseract handle for one language spec. Holding several of these keeps the
 * models resident, which is what makes per-line language probing affordable.
 * Not thread safe: use one engine per thread.
 */
public final class TessEngine implements AutoCloseable {

    final TessLib lib = TessLib.get();
    final Arena arena = Arena.ofShared();
    final MemorySegment handle;
    final String langSpec;
    boolean closed;
    private BufferedImage lastImage;
    private TessResult lastResult;
    private int lastPsm, lastDpi;

    private TessEngine(String langSpec) throws IOException {
        this.langSpec = langSpec;
        TessData.ensureAll(langSpec);
        try {
            handle = (MemorySegment) lib.create.invoke();
            if (handle == null || handle.equals(MemorySegment.NULL)) {
                throw new IllegalStateException("TessBaseAPICreate returned null");
            }
            var rc = (int) lib.init3.invoke(handle,
                arena.allocateFrom(TessData.home().toAbsolutePath().toString()),
                arena.allocateFrom(langSpec));
            if (rc != 0) {
                throw new IllegalStateException("TessBaseAPIInit3 failed (" + rc + ") for '" + langSpec + "'");
            }
        } catch (RuntimeException | IOException e) {
            throw e;
        } catch (Throwable t) {
            throw new IllegalStateException("Cannot initialise Tesseract for '" + langSpec + "'", t);
        }
    }

    public static TessEngine of(String langSpec) throws IOException {
        return new TessEngine(langSpec);
    }

    public String langSpec() {
        return langSpec;
    }

    public TessEngine variable(String name, String value) {
        try {
            lib.setVariable.invoke(handle, arena.allocateFrom(name), arena.allocateFrom(value));
        } catch (Throwable t) {
            throw new IllegalStateException("SetVariable " + name + " failed", t);
        }
        return this;
    }

    /**
     * Recognises an already-cropped region. {@code psm} is one of TessLib.PSM_*. Asked again about the picture it
     * has just read, it answers from memory: a line is first checked for its language and then read.
     */
    public TessResult recognize(BufferedImage image, int psm, int dpi) {
        if (closed) throw new IllegalStateException("engine closed");
        if (image == lastImage && psm == lastPsm && dpi == lastDpi) return lastResult;
        lastResult = read(image, psm, dpi);
        lastImage = image;
        lastPsm = psm;
        lastDpi = dpi;
        return lastResult;
    }

    private TessResult read(BufferedImage image, int psm, int dpi) {
        var w = image.getWidth();
        var h = image.getHeight();
        var gray = toGray(image);
        try (var call = Arena.ofConfined()) {
            var pixels = call.allocate(gray.length);
            MemorySegment.copy(gray, 0, pixels, JAVA_BYTE, 0, gray.length);
            lib.setPsm.invoke(handle, psm);
            lib.setImage.invoke(handle, pixels, w, h, 1, w);
            lib.setResolution.invoke(handle, dpi); // must follow SetImage, which resets it

            var textPtr = (MemorySegment) lib.getText.invoke(handle);
            var text = cString(textPtr);
            if (textPtr != null && !textPtr.equals(MemorySegment.NULL)) lib.deleteText.invoke(textPtr);

            var conf = (int) lib.meanConf.invoke(handle);
            return new TessResult(clean(text), conf, readWords(call));
        } catch (Throwable t) {
            throw new IllegalStateException("Tesseract recognition failed", t);
        }
    }

    /** Cheap path for language probing: only the aggregate confidence is needed. */
    public int meanConfidence(BufferedImage image, int psm, int dpi) {
        return recognize(image, psm, dpi).meanConfidence();
    }

    private List<TessWord> readWords(Arena call) throws Throwable {
        var out = new ArrayList<TessWord>();
        var it = (MemorySegment) lib.getIterator.invoke(handle);
        if (it == null || it.equals(MemorySegment.NULL)) return out;
        try {
            var pageIt = (MemorySegment) lib.iterPageIter.invoke(it);
            var l = call.allocate(JAVA_INT);
            var t = call.allocate(JAVA_INT);
            var r = call.allocate(JAVA_INT);
            var b = call.allocate(JAVA_INT);
            do {
                var wp = (MemorySegment) lib.iterText.invoke(it, RIL_WORD);
                var word = cString(wp);
                if (wp != null && !wp.equals(MemorySegment.NULL)) lib.deleteText.invoke(wp);
                if (word.isBlank()) continue;
                var conf = (float) lib.iterConf.invoke(it, RIL_WORD);
                var x = 0; var y = 0; var bw = 0; var bh = 0;
                if (pageIt != null && !pageIt.equals(MemorySegment.NULL)
                        && (int) lib.pageIterBox.invoke(pageIt, RIL_WORD, l, t, r, b) != 0) {
                    x = l.get(JAVA_INT, 0);
                    y = t.get(JAVA_INT, 0);
                    bw = r.get(JAVA_INT, 0) - x;
                    bh = b.get(JAVA_INT, 0) - y;
                }
                out.add(new TessWord(Anusvara.restore(word), conf / 100.0, x, y, bw, bh));
            } while ((int) lib.iterNext.invoke(it, RIL_WORD) != 0);
        } finally {
            lib.iterDelete.invoke(it);
        }
        return out;
    }

    static String clean(String s) {
        if (s == null) return "";
        return Anusvara.restore(s.replace("\f", "").replace("\r", "").strip());
    }

    static byte[] toGray(BufferedImage img) {
        var w = img.getWidth();
        var h = img.getHeight();
        var out = new byte[w * h];
        var i = 0;
        for (var y = 0; y < h; y++) {
            for (var x = 0; x < w; x++) {
                var rgb = img.getRGB(x, y);
                var lum = (299 * ((rgb >> 16) & 0xFF) + 587 * ((rgb >> 8) & 0xFF) + 114 * (rgb & 0xFF)) / 1000;
                out[i++] = (byte) lum;
            }
        }
        return out;
    }

    @Override
    public void close() {
        if (closed) return;
        closed = true;
        try {
            lib.delete.invoke(handle);
        } catch (Throwable ignored) {
        }
        arena.close();
    }
}
