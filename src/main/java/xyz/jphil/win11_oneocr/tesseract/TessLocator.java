package xyz.jphil.win11_oneocr.tesseract;

import java.io.File;
import java.nio.file.*;
import java.util.*;

public final class TessLocator {

    public static final String
        ENV_HOME = "TESSERACT_HOME",
        DLL = "libtesseract-5.dll";

    private TessLocator() {}

    public static Path installDir() {
        var tried = new ArrayList<Path>();
        var env = System.getenv(ENV_HOME);
        if (env != null && !env.isBlank()) tried.add(Path.of(env));
        var localAppData = System.getenv("LOCALAPPDATA");
        if (localAppData != null) tried.add(Path.of(localAppData, "Programs", "Tesseract-OCR"));
        tried.add(Path.of("C:", "Program Files", "Tesseract-OCR"));
        tried.add(Path.of("C:", "Program Files (x86)", "Tesseract-OCR"));
        tried.addAll(pathEnvCandidates());

        for (var dir : tried) {
            if (dir != null && Files.isRegularFile(dir.resolve(DLL))) return dir;
        }
        throw new IllegalStateException("Tesseract 5 not found. Install it"
            + " (winget install tesseract-ocr.tesseract) or set " + ENV_HOME
            + " to the folder containing " + DLL + ". Looked in: " + tried);
    }

    static List<Path> pathEnvCandidates() {
        var out = new ArrayList<Path>();
        var path = System.getenv("PATH");
        if (path == null) return out;
        for (var seg : path.split(File.pathSeparator)) {
            if (seg == null || seg.isBlank()) continue;
            try {
                out.add(Path.of(seg.trim()));
            } catch (Exception ignored) {
            }
        }
        return out;
    }

    public static Path dll() {
        return installDir().resolve(DLL);
    }
}
