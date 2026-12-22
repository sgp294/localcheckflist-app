package com.checkflist.ui;

import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.SymbolLookup;
import java.lang.foreign.ValueLayout;
import java.lang.invoke.MethodHandle;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

import javafx.scene.paint.Color;
import javafx.stage.Stage;

/**
 * Adapta la barra de título nativa de Windows (modo oscuro/claro y colores de
 * cabecera en Windows 11) al tema activo mediante la API estándar
 * {@code java.lang.foreign} del JDK, sin dependencias externas.
 *
 * <p>En sistemas distintos de Windows o si alguna API nativa no está
 * disponible, no realiza ninguna acción.</p>
 */
final class WindowTitleBarTheme {

    private static final int DWMWA_USE_IMMERSIVE_DARK_MODE_BEFORE_20H1 = 19;
    private static final int DWMWA_USE_IMMERSIVE_DARK_MODE = 20;
    private static final int DWMWA_CAPTION_COLOR = 35;
    private static final int DWMWA_TEXT_COLOR = 36;

    private static final int SWP_NOSIZE = 0x0001;
    private static final int SWP_NOMOVE = 0x0002;
    private static final int SWP_NOZORDER = 0x0004;
    private static final int SWP_FRAMECHANGED = 0x0020;
    private static final int SWP_FLAGS = SWP_NOMOVE | SWP_NOSIZE | SWP_NOZORDER | SWP_FRAMECHANGED;

    private static final boolean IS_WINDOWS =
            System.getProperty("os.name", "").toLowerCase(Locale.ROOT).contains("win");

    private static final MethodHandle FIND_WINDOW_EX_W;
    private static final MethodHandle GET_WINDOW_THREAD_PROCESS_ID;
    private static final MethodHandle SET_WINDOW_POS;
    private static final MethodHandle DWM_SET_WINDOW_ATTRIBUTE;
    private static final boolean NATIVE_AVAILABLE;

    static {
        MethodHandle findWindow = null;
        MethodHandle getPid = null;
        MethodHandle setWindowPos = null;
        MethodHandle dwmSetAttr = null;
        boolean ok = false;

        if (IS_WINDOWS) {
            try {
                Linker linker = Linker.nativeLinker();
                Arena global = Arena.global();
                SymbolLookup user32 = SymbolLookup.libraryLookup("user32.dll", global);
                SymbolLookup dwmapi = SymbolLookup.libraryLookup("dwmapi.dll", global);

                findWindow = linker.downcallHandle(
                        user32.find("FindWindowExW").orElseThrow(),
                        FunctionDescriptor.of(
                                ValueLayout.ADDRESS,
                                ValueLayout.ADDRESS,
                                ValueLayout.ADDRESS,
                                ValueLayout.ADDRESS,
                                ValueLayout.ADDRESS));

                getPid = linker.downcallHandle(
                        user32.find("GetWindowThreadProcessId").orElseThrow(),
                        FunctionDescriptor.of(
                                ValueLayout.JAVA_INT,
                                ValueLayout.ADDRESS,
                                ValueLayout.ADDRESS));

                setWindowPos = linker.downcallHandle(
                        user32.find("SetWindowPos").orElseThrow(),
                        FunctionDescriptor.of(
                                ValueLayout.JAVA_INT,
                                ValueLayout.ADDRESS,
                                ValueLayout.ADDRESS,
                                ValueLayout.JAVA_INT,
                                ValueLayout.JAVA_INT,
                                ValueLayout.JAVA_INT,
                                ValueLayout.JAVA_INT,
                                ValueLayout.JAVA_INT));

                dwmSetAttr = linker.downcallHandle(
                        dwmapi.find("DwmSetWindowAttribute").orElseThrow(),
                        FunctionDescriptor.of(
                                ValueLayout.JAVA_INT,
                                ValueLayout.ADDRESS,
                                ValueLayout.JAVA_INT,
                                ValueLayout.ADDRESS,
                                ValueLayout.JAVA_INT));

                ok = true;
            } catch (Throwable ignored) {
                ok = false;
            }
        }

        FIND_WINDOW_EX_W = findWindow;
        GET_WINDOW_THREAD_PROCESS_ID = getPid;
        SET_WINDOW_POS = setWindowPos;
        DWM_SET_WINDOW_ATTRIBUTE = dwmSetAttr;
        NATIVE_AVAILABLE = ok;
    }

    private WindowTitleBarTheme() {
    }

    /**
     * Actualiza la barra de título nativa de la ventana indicada para que
     * coincida con el modo oscuro/claro y colores activos de la interfaz.
     */
    static void apply(Stage stage, boolean darkMode, Color captionColor, Color textColor) {
        if (!NATIVE_AVAILABLE || stage == null || !stage.isShowing()) {
            return;
        }
        String title = stage.getTitle();
        if (title == null || title.isBlank()) {
            return;
        }

        long currentPid = ProcessHandle.current().pid();
        try (Arena arena = Arena.ofConfined()) {
            MemorySegment hwnd = findProcessWindow(arena, title, currentPid);
            if (isNull(hwnd)) {
                return;
            }

            int hr = setDwmInt(arena, hwnd, DWMWA_USE_IMMERSIVE_DARK_MODE, darkMode ? 1 : 0);
            if (hr != 0) {
                setDwmInt(arena, hwnd, DWMWA_USE_IMMERSIVE_DARK_MODE_BEFORE_20H1, darkMode ? 1 : 0);
            }

            if (captionColor != null) {
                setDwmInt(arena, hwnd, DWMWA_CAPTION_COLOR, toColorRef(captionColor));
            }
            if (textColor != null) {
                setDwmInt(arena, hwnd, DWMWA_TEXT_COLOR, toColorRef(textColor));
            }

            int ignoredPos = (int) SET_WINDOW_POS.invokeExact(hwnd, MemorySegment.NULL, 0, 0, 0, 0, SWP_FLAGS);
        } catch (Throwable ignored) {
            // Degradar silenciosamente si la versión de Windows no admite el atributo.
        }
    }

    private static MemorySegment findProcessWindow(Arena arena, String title, long targetPid) throws Throwable {
        MemorySegment titleSeg = arena.allocateFrom(title, StandardCharsets.UTF_16LE);
        MemorySegment pidOut = arena.allocate(ValueLayout.JAVA_INT);
        MemorySegment current = MemorySegment.NULL;

        for (int i = 0; i < 64; i++) {
            MemorySegment found = (MemorySegment) FIND_WINDOW_EX_W.invokeExact(
                    MemorySegment.NULL, current, MemorySegment.NULL, titleSeg);
            if (isNull(found)) {
                return MemorySegment.NULL;
            }
            pidOut.set(ValueLayout.JAVA_INT, 0, 0);
            int ignoredThread = (int) GET_WINDOW_THREAD_PROCESS_ID.invokeExact(found, pidOut);
            int windowPid = pidOut.get(ValueLayout.JAVA_INT, 0);
            if (ignoredThread != 0 && Integer.toUnsignedLong(windowPid) == targetPid) {
                return found;
            }
            current = found;
        }
        return MemorySegment.NULL;
    }

    private static int setDwmInt(Arena arena, MemorySegment hwnd, int attribute, int value) throws Throwable {
        MemorySegment valueSeg = arena.allocate(ValueLayout.JAVA_INT);
        valueSeg.set(ValueLayout.JAVA_INT, 0, value);
        return (int) DWM_SET_WINDOW_ATTRIBUTE.invokeExact(
                hwnd, attribute, valueSeg, (int) ValueLayout.JAVA_INT.byteSize());
    }

    private static int toColorRef(Color color) {
        int r = toByte(color.getRed());
        int g = toByte(color.getGreen());
        int b = toByte(color.getBlue());
        return (b << 16) | (g << 8) | r;
    }

    private static int toByte(double component) {
        return (int) Math.round(Math.max(0.0, Math.min(1.0, component)) * 255.0);
    }

    private static boolean isNull(MemorySegment segment) {
        return segment == null || segment.address() == 0;
    }
}
