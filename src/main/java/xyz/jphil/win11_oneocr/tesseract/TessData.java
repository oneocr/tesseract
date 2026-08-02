package xyz.jphil.win11_oneocr.tesseract;

import java.io.IOException;
import java.net.URI;
import java.net.http.*;
import java.nio.file.*;
import java.time.Duration;

/**
 * Traineddata models are downloaded on first use and cached, so nothing is bundled
 * with the distribution. Cache lives at ~/xyz-jphil/win11_oneocr/tessdata.
 */
public final class TessData {

    public static final String
        REPO = "tessdata_best",
        REVISION_PROPERTY = "oneocr.tessdata.revision",
        DEFAULT_REVISION = "main";

    private static HttpClient http;

    private TessData() {}

    public static Path home() {
        var dir = Path.of(System.getProperty("user.home"), "xyz-jphil", "win11_oneocr", "tessdata");
        try {
            Files.createDirectories(dir.resolve("script"));
        } catch (IOException e) {
            throw new IllegalStateException("Cannot create tessdata cache: " + dir, e);
        }
        return dir;
    }

    public static String revision() {
        return System.getProperty(REVISION_PROPERTY, DEFAULT_REVISION);
    }

    public static boolean isCached(String lang) {
        return Files.isRegularFile(home().resolve(lang + ".traineddata"));
    }

    /** Ensures {@code <lang>.traineddata} exists locally, downloading it if needed. */
    public static Path ensure(String lang) throws IOException {
        var target = home().resolve(lang + ".traineddata");
        if (Files.isRegularFile(target) && Files.size(target) > 0) return target;

        var url = "https://github.com/tesseract-ocr/" + REPO + "/raw/" + revision() + "/" + lang + ".traineddata";
        var tmp = target.resolveSibling(target.getFileName() + ".part");
        try {
            var res = client().send(
                HttpRequest.newBuilder(URI.create(url)).timeout(Duration.ofMinutes(10)).build(),
                HttpResponse.BodyHandlers.ofFile(tmp));
            if (res.statusCode() != 200) {
                throw new IOException("Download failed (HTTP " + res.statusCode() + ") for " + lang + " from " + url);
            }
            if (Files.size(tmp) < 1024) {
                throw new IOException("Downloaded model for " + lang + " is implausibly small: " + Files.size(tmp) + " bytes");
            }
            Files.move(tmp, target, StandardCopyOption.REPLACE_EXISTING);
            return target;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Interrupted downloading " + lang, e);
        } finally {
            Files.deleteIfExists(tmp);
        }
    }

    /** Ensures every language in a '+' separated Tesseract language spec is present. */
    public static void ensureAll(String langSpec) throws IOException {
        for (var lang : langSpec.split("\\+")) {
            if (!lang.isBlank()) ensure(lang.trim());
        }
    }

    private static synchronized HttpClient client() {
        if (http == null) {
            http = HttpClient.newBuilder()
                .followRedirects(HttpClient.Redirect.ALWAYS)
                .connectTimeout(Duration.ofSeconds(30))
                .build();
        }
        return http;
    }
}
