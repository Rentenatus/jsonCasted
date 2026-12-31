/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.log.jul;

import de.jare.log.Log;
import de.jare.log.LogEntry;
import de.jare.log.LogLevelScheme;
import java.util.logging.Formatter;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;
import java.util.logging.SimpleFormatter;

/**
 * Bridges {@code java.util.logging} into {@link Log}: a JUL {@link Handler} that routes every
 * {@link LogRecord} into the Log buffer (and console), so all existing JUL call sites (jc's
 * {@code de.jare.debug.JsonDebugLevel}, wjj's services, …) become per-category filterable,
 * JSON-saveable and measurable — without changing a single call site.
 *
 * <p>
 * Mapping: the record's logger name becomes the log category (empty/global logger →
 * {@link Log#DEFAULT_CATEGORY}), the JUL level int is mapped onto the severity range of the active
 * {@link LogLevelScheme} (see {@link #mapSeverity(int)}), the level name is taken from the scheme when
 * a constant has that value (fallback: the JUL level name), the message is formatted lazily
 * (MessageFormat with parameters) only when the entry is enabled, and a thrown exception becomes the
 * detail. JDK-only — no extra dependency.
 * </p>
 *
 * <p>
 * Install e.g. in the application main via {@link #install()} (root logger).
 * </p>
 *
 * @author Janusch Rentenatus
 */
public class JulLogHandler extends Handler {

    private final Formatter formatter = new SimpleFormatter();

    /**
     * Maps a JUL {@link Level#intValue()} onto the severity range 0..4 (the default scheme's range;
     * higher schemes simply have more headroom above):
     * SEVERE→4, WARNING→3, INFO→2, CONFIG/FINE/FINER/FINEST→1, ALL/below→0.
     */
    public static int mapSeverity(final int julIntValue) {
        if (julIntValue >= Level.SEVERE.intValue()) {
            return 4;
        }
        if (julIntValue >= Level.WARNING.intValue()) {
            return 3;
        }
        if (julIntValue >= Level.INFO.intValue()) {
            return 2;
        }
        if (julIntValue >= Level.FINEST.intValue()) {
            return 1;
        }
        return 0;
    }

    @Override
    public void publish(final LogRecord record) {
        if (record == null) {
            return;
        }
        final Log log = Log.get();
        final Level jl = record.getLevel();
        final int severity = mapSeverity(jl != null ? jl.intValue() : Level.INFO.intValue());
        final String loggerName = record.getLoggerName();
        // the JUL global logger is named "global" — map it (and the unnamed root) to the default category
        final String category = loggerName == null || loggerName.isEmpty() || loggerName.equals("global")
                ? Log.DEFAULT_CATEGORY : loggerName;
        if (!log.isEnabled(category, severity)) {
            return; // lazy: do not even format the message when disabled
        }
        final LogLevelScheme<? extends Enum<?>> scheme = log.getLevelScheme();
        String levelName = scheme.nameOfValue(severity);
        if (levelName == null) {
            levelName = jl != null ? jl.getName() : Level.INFO.getName();
        }
        final Throwable thrown = record.getThrown();
        log.logRaw(category, severity, levelName, formatMessage(record),
                thrown != null ? String.valueOf(thrown) : null);
    }

    /**
     * MessageFormat-aware message rendering (JUL semantics: parameters replace {0}, {1}, …).
     */
    protected String formatMessage(final LogRecord record) {
        return formatter.formatMessage(record);
    }

    /**
     * Installs this handler on the JUL root logger, so records of all named loggers (and of
     * {@link Logger#getGlobal()}, which propagates to the root) are captured. Existing root handlers
     * (the default ConsoleHandler) are removed to avoid double console output — {@link Log} prints
     * itself. Install e.g. in the application main.
     *
     * @return the installed handler (keep it to {@link #uninstall(JulLogHandler)} later)
     */
    public static JulLogHandler install() {
        final JulLogHandler handler = new JulLogHandler();
        final Logger root = rootLogger();
        for (final Handler old : root.getHandlers()) {
            root.removeHandler(old);
        }
        root.addHandler(handler);
        return handler;
    }

    /**
     * Removes a previously installed handler from the JUL root logger.
     */
    public static void uninstall(final JulLogHandler handler) {
        if (handler != null) {
            rootLogger().removeHandler(handler);
        }
    }

    private static Logger rootLogger() {
        Logger root = java.util.logging.LogManager.getLogManager().getLogger("");
        if (root == null) {
            root = Logger.getLogger("");
        }
        return root;
    }

    @Override
    public void flush() {
        // nothing to flush (Log prints synchronously)
    }

    @Override
    public void close() {
        // nothing to close
    }

    // for tests: last published entry is visible through Log, this is just a typed accessor
    static LogEntry lastEntryOf(final Log log) {
        final java.util.List<LogEntry> entries = log.getBuffer().getEntries();
        return entries.isEmpty() ? null : entries.get(entries.size() - 1);
    }

}
