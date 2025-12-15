package com.exortions.database.utils;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.experimental.UtilityClass;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

@UtilityClass
public final class Logger {

    public final boolean DEBUG = true;
    private static final boolean USE_COLOR = true;

    private final List<Consumer<LogPayload>> logCallbacks = new ArrayList<>();

    @Getter
    @AllArgsConstructor
    public enum Level {
        INFO(AnsiColor.GRAY),
        WARN(AnsiColor.YELLOW),
        ERROR(AnsiColor.RED),
        DEBUG(AnsiColor.BLUE);

        private final AnsiColor color;
    }

    @Getter
    @AllArgsConstructor
    @RequiredArgsConstructor
    public class LogPayload {
        private final Level level;
        private final String source;
        private final String message;
        private Throwable throwable = null;
    }

    public synchronized void log(Level level, String source, String message) {
        if (level == Level.DEBUG && !DEBUG) return;

        String line = format(level, source, message);
        print(level, line);
    }

    public synchronized void log(Level level, String source, String message, Throwable throwable) {
        if (level == Level.DEBUG && !DEBUG) return;

        String prefix = formatPrefix(level, source);
        String body = message == null ? "" : message;

        print(level, prefix + body);

        if (throwable == null) return;

        print(level, prefix + formatThrowableHeader(throwable));
        printStacktrace(prefix, throwable);

        Throwable cause = throwable.getCause();
        while (cause != null) {
            print(level, prefix + formatCauseHeader(cause));
            printStacktrace(prefix, cause);
            cause = cause.getCause();
        }
    }

    private static String format(Level level, String source, String message) {
        return formatPrefix(level, source) + message;
    }

    private static String formatPrefix(Level level, String source) {
        return color(level.getColor()) +
                "[" + level.name() + "/" + source + "] " +
                reset();
    }

    private static String formatThrowableHeader(Throwable t) {
        return AnsiColor.RED +
                t.getClass().getName() +
                (t.getMessage() != null ? ": " + t.getMessage() : "") +
                reset();
    }

    private static String formatCauseHeader(Throwable t) {
        return AnsiColor.YELLOW +
                "Caused by: " +
                AnsiColor.RED +
                t.getClass().getName() +
                (t.getMessage() != null ? ": " + t.getMessage() : "") +
                reset();
    }

    private static void printStacktrace(String prefix, Throwable t) {
        for (StackTraceElement ste : t.getStackTrace()) {
            System.err.println(prefix +
                    AnsiColor.DARK_GRAY +
                    "    at " +
                    AnsiColor.GRAY +
                    ste +
                    reset());
        }
    }

    private static void print(Level level, String msg) {
        if (level == Level.ERROR) {
            System.err.println(msg);
        } else {
            System.out.println(msg);
        }
    }

    public void info(String src, String msg)  { log(Level.INFO, src, msg); }
    public void warn(String src, String msg)  { log(Level.WARN, src, msg); }
    public void debug(String src, String msg) { log(Level.DEBUG, src, msg); }

    public void error(String src, String msg) {
        log(Level.ERROR, src, msg);
    }

    public void error(String src, String msg, Throwable t) {
        log(Level.ERROR, src, msg, t);
    }

    private static String color(AnsiColor c) {
        return USE_COLOR ? c.code : "";
    }

    private static String reset() {
        return USE_COLOR ? AnsiColor.RESET.code : "";
    }

    @AllArgsConstructor
    public enum AnsiColor {
        RESET("\u001B[0m"),
        RED("\u001B[31m"),
        YELLOW("\u001B[33m"),
        BLUE("\u001B[34m"),
        GRAY("\u001B[37m"),
        DARK_GRAY("\u001B[90m");

        private final String code;
    }
}