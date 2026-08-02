package xyz.jphil.win11_oneocr.tesseract;

import java.lang.foreign.*;
import static java.lang.foreign.ValueLayout.*;
import java.lang.invoke.MethodHandle;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;

public final class TessLib {

    public static final int
        RIL_TEXTLINE = 2, RIL_WORD = 3,
        PSM_SINGLE_BLOCK = 6, PSM_SINGLE_LINE = 7;

    private static TessLib instance;

    final Arena arena = Arena.ofAuto();
    final MethodHandle create, delete, init3, setImage, setResolution, setPsm, setVariable,
        getText, meanConf, getIterator, iterDelete, iterText, iterConf, iterNext,
        iterPageIter, pageIterBox, deleteText, version;

    private TessLib(Path dll) {
        addDllSearchDir(dll.getParent());
        var lib = SymbolLookup.libraryLookup(dll, arena);
        create        = h(lib, "TessBaseAPICreate", FunctionDescriptor.of(ADDRESS));
        delete        = h(lib, "TessBaseAPIDelete", FunctionDescriptor.ofVoid(ADDRESS));
        init3         = h(lib, "TessBaseAPIInit3", FunctionDescriptor.of(JAVA_INT, ADDRESS, ADDRESS, ADDRESS));
        setImage      = h(lib, "TessBaseAPISetImage", FunctionDescriptor.ofVoid(ADDRESS, ADDRESS, JAVA_INT, JAVA_INT, JAVA_INT, JAVA_INT));
        setResolution = h(lib, "TessBaseAPISetSourceResolution", FunctionDescriptor.ofVoid(ADDRESS, JAVA_INT));
        setPsm        = h(lib, "TessBaseAPISetPageSegMode", FunctionDescriptor.ofVoid(ADDRESS, JAVA_INT));
        setVariable   = h(lib, "TessBaseAPISetVariable", FunctionDescriptor.of(JAVA_INT, ADDRESS, ADDRESS, ADDRESS));
        getText       = h(lib, "TessBaseAPIGetUTF8Text", FunctionDescriptor.of(ADDRESS, ADDRESS));
        meanConf      = h(lib, "TessBaseAPIMeanTextConf", FunctionDescriptor.of(JAVA_INT, ADDRESS));
        getIterator   = h(lib, "TessBaseAPIGetIterator", FunctionDescriptor.of(ADDRESS, ADDRESS));
        iterDelete    = h(lib, "TessResultIteratorDelete", FunctionDescriptor.ofVoid(ADDRESS));
        iterText      = h(lib, "TessResultIteratorGetUTF8Text", FunctionDescriptor.of(ADDRESS, ADDRESS, JAVA_INT));
        iterConf      = h(lib, "TessResultIteratorConfidence", FunctionDescriptor.of(JAVA_FLOAT, ADDRESS, JAVA_INT));
        iterNext      = h(lib, "TessResultIteratorNext", FunctionDescriptor.of(JAVA_INT, ADDRESS, JAVA_INT));
        iterPageIter  = h(lib, "TessResultIteratorGetPageIterator", FunctionDescriptor.of(ADDRESS, ADDRESS));
        pageIterBox   = h(lib, "TessPageIteratorBoundingBox", FunctionDescriptor.of(JAVA_INT, ADDRESS, JAVA_INT, ADDRESS, ADDRESS, ADDRESS, ADDRESS));
        deleteText    = h(lib, "TessDeleteText", FunctionDescriptor.ofVoid(ADDRESS));
        version       = h(lib, "TessVersion", FunctionDescriptor.of(ADDRESS));
    }

    public static synchronized TessLib get() {
        if (instance == null) instance = new TessLib(TessLocator.dll());
        return instance;
    }

    private static MethodHandle h(SymbolLookup lib, String name, FunctionDescriptor fd) {
        var sym = lib.find(name).orElseThrow(
            () -> new IllegalStateException("Symbol not found in " + TessLocator.DLL + ": " + name));
        return Linker.nativeLinker().downcallHandle(sym, fd);
    }

    /** Windows resolves libtesseract's own dependencies (leptonica, libgcc, ...) from this folder. */
    private void addDllSearchDir(Path dir) {
        if (dir == null || !System.getProperty("os.name", "").toLowerCase().contains("win")) return;
        try {
            var k32 = SymbolLookup.libraryLookup("kernel32.dll", arena);
            var sym = k32.find("SetDllDirectoryW").orElse(null);
            if (sym == null) return;
            var fn = Linker.nativeLinker().downcallHandle(sym, FunctionDescriptor.of(JAVA_INT, ADDRESS));
            fn.invoke(arena.allocateFrom(dir.toAbsolutePath() + "\0", StandardCharsets.UTF_16LE));
        } catch (Throwable ignored) {
        }
    }

    public String version() {
        try {
            return cString((MemorySegment) version.invoke());
        } catch (Throwable t) {
            return "unknown";
        }
    }

    /** Reads a NUL-terminated UTF-8 string from a pointer the native side owns. */
    static String cString(MemorySegment p) {
        if (p == null || p.equals(MemorySegment.NULL)) return "";
        return p.reinterpret(Long.MAX_VALUE).getString(0, StandardCharsets.UTF_8);
    }
}
