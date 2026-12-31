/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.log;

import de.jare.debug.JsonDebugLevel;
import de.jare.jsoncasted.io.JsonObjectWriter;
import de.jare.jsoncasted.io.JsonParser;
import de.jare.jsoncasted.io.convertservice.WoodResolution;
import de.jare.jsoncasted.item.builder.JsonBuilder;
import de.jare.log.def.JsonLogDefinition;
import java.io.File;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Central logger of the jsonCasted ecosystem. Usage:
 *
 * <pre>
 * Log.info("GEO", "runner pass for area " + x + "," + y);
 * Log.debug("ACT", "auto-collect scanned tile " + gx, detail);
 * </pre>
 *
 * Each category (a free string, typically the logger name) has its own minimum severity (default
 * {@link #DEFAULT_MIN_SEVERITY} = INFO-equivalent), so debug/trace spam can be enabled per
 * subsystem, e.g. {@code Log.get().setMinLevel("GEO", LogStep.STEP2)}. Additionally a global floor
 * {@link #setGlobalMinSeverity(Integer)} can restrict recording (e.g. 4 = only errors).
 *
 * <p>
 * Enabled entries are kept in a {@link LogBuffer} (ring buffer) and printed to the console
 * ({@code CAT&gt; msg}, from {@link #WARN_SEVERITY} up with the level name: {@code CAT STEP5&gt; msg}).
 * Every {@code log()} call consumes a "click" (atomic sequence number) — see {@link LogEntry#getSequence()}.
 * </p>
 *
 * <p>
 * The level enum is swappable: the default scheme is {@link LogStep} (STEP1..STEP5), any other severity
 * enum is registered via {@link #setLevelScheme(LogLevelScheme)} and used through the generic
 * {@link #log(String, Enum, String, String)} overload. Entries store the severity as a plain int (plus
 * the level name), so JSON output stays stable across schemes.
 * </p>
 *
 * <p>
 * Thread-safety: the whole record path (sequence, buffer, console) is synchronized on one lock, so
 * worker threads may log concurrently.
 * </p>
 *
 * @author Janusch Rentenatus
 */
public final class Log {

    /**
     * Message prefix of event entries created by {@link #event(String)}; matched by event triggers.
     */
    public static final String EVENT_PREFIX = "event:";

    /**
     * Category used when none is given (and for {@link #event(String)} entries).
     */
    public static final String DEFAULT_CATEGORY = "GENERIC";

    /**
     * Default minimum severity: 2 = INFO-equivalent (LogStep.STEP3 / classic INFO).
     */
    public static final int DEFAULT_MIN_SEVERITY = 2;

    /**
     * Severity from which the console format carries the level name (WARN-equivalent).
     */
    public static final int WARN_SEVERITY = 3;

    private static final Log INSTANCE = new Log();

    public static Log get() {
        return INSTANCE;
    }

    private final LogBuffer buffer = new LogBuffer();
    private final Map<String, Integer> minSeverityByCategory = new HashMap<>();
    private final AtomicLong sequenceCounter = new AtomicLong(0L);
    private final Object lock = new Object();

    private int defaultMinSeverity = DEFAULT_MIN_SEVERITY;
    private Integer globalMinSeverity; // null = no extra floor
    private boolean consoleEnabled = true;
    private volatile LogLevelScheme<? extends Enum<?>> scheme = LogLevelScheme.defaultScheme();
    private File logDir = new File("logs");

    private Log() {
    }

    // --- level scheme ---

    /**
     * @return the registered level scheme (default: {@link LogStep} STEP1..STEP5)
     */
    public LogLevelScheme<? extends Enum<?>> getLevelScheme() {
        return scheme;
    }

    /**
     * Swaps the level scheme, e.g. {@code Log.get().setLevelScheme(LogLevelScheme.of(
     * ForeignLevel.class, ForeignLevel.VALUES, ForeignLevel::getValue))}. Persisted JSON is
     * unaffected (entries store severity int + level name).
     */
    public void setLevelScheme(final LogLevelScheme<? extends Enum<?>> newScheme) {
        if (newScheme != null) {
            this.scheme = newScheme;
        }
    }

    // --- levels ---

    public void setMinLevel(final String category, final LogSeverity level) {
        if (level != null) {
            setMinSeverity(category, level.getValue());
        }
    }

    public void setMinSeverity(final String category, final int severity) {
        if (category != null) {
            minSeverityByCategory.put(category, severity);
        }
    }

    /**
     * @return minimum severity for the category, or the default minimum when unset
     */
    public int getMinSeverity(final String category) {
        final Integer v = category != null ? minSeverityByCategory.get(category) : null;
        return v != null ? v : defaultMinSeverity;
    }

    public int getDefaultMinSeverity() {
        return defaultMinSeverity;
    }

    public void setDefaultMinSeverity(final int defaultMinSeverity) {
        this.defaultMinSeverity = defaultMinSeverity;
    }

    /**
     * Global record floor (e.g. WARN to record/print only warnings and errors), combined with the
     * per-category minimum.
     */
    public void setGlobalMinLevel(final LogSeverity level) {
        setGlobalMinSeverity(level != null ? level.getValue() : null);
    }

    public void setGlobalMinSeverity(final Integer globalMinSeverity) {
        this.globalMinSeverity = globalMinSeverity;
    }

    public Integer getGlobalMinSeverity() {
        return globalMinSeverity;
    }

    /**
     * Resets every category minimum level to the default minimum and clears the global floor.
     */
    public final void resetLevels() {
        synchronized (lock) {
            minSeverityByCategory.clear();
            defaultMinSeverity = DEFAULT_MIN_SEVERITY;
            globalMinSeverity = null;
        }
    }

    /**
     * Resets levels, clears the buffer and reinitializes the sequence counter.
     */
    public void reset() {
        synchronized (lock) {
            resetLevels();
            buffer.clear();
            sequenceCounter.set(0L);
        }
    }

    /**
     * @return true if an entry of the given category/severity would be recorded (buffered + printed)
     */
    public boolean isEnabled(final String category, final int severity) {
        return severity >= getMinSeverity(category)
                && (globalMinSeverity == null || severity >= globalMinSeverity);
    }

    public boolean isEnabled(final String category, final LogSeverity level) {
        return level != null && isEnabled(category, level.getValue());
    }

    // --- logging ---

    /**
     * Logs one entry with a level constant of the registered scheme (default scheme: {@link LogStep}).
     *
     * @param <E> the level enum type
     */
    public <E extends Enum<E>> LogEntry log(final String category, final E level, final String message) {
        return log(category, level, message, null);
    }

    /**
     * Logs one entry with a level constant of the registered scheme. With a swapped scheme
     * (e.g. another project's level enum after {@link #setLevelScheme}) the constant is resolved
     * through that scheme.
     *
     * @param <E> the level enum type
     * @param category the category (logger name), null = {@link #DEFAULT_CATEGORY}
     * @param level a constant of the scheme's enum
     * @param message the message
     * @param detail optional detail (e.g. exception text)
     * @return the created entry when recorded, or {@code null} when below the record level
     */
    @SuppressWarnings("unchecked")
    public <E extends Enum<E>> LogEntry log(final String category, final E level, final String message,
            final String detail) {
        if (level == null) {
            return null;
        }
        final LogLevelScheme<E> s = (LogLevelScheme<E>) scheme;
        if (!s.type().isInstance(level)) {
            throw new IllegalArgumentException("level enum " + level.getDeclaringClass().getName()
                    + " does not match the registered scheme " + s.type().getName()
                    + " - register it via Log.setLevelScheme(...) first");
        }
        return logResolved(category, s.valueOf(level), level.name(), message, detail);
    }

    /**
     * Logs one entry. Every call consumes a click (sequence number). Only entries passing
     * {@link #isEnabled} are buffered and printed.
     *
     * @return the created entry when recorded, or {@code null} when below the record level
     */
    private LogEntry logResolved(final String category, final int severity, final String levelName,
            final String message, final String detail) {
        synchronized (lock) {
            final LogEntry entry = new LogEntry(nextSequence(sequenceCounter), System.currentTimeMillis(),
                    category != null ? category : DEFAULT_CATEGORY, levelName, severity, message, detail);
            if (!isEnabled(entry.getCategory(), severity)) {
                return null;
            }
            buffer.add(entry);
            if (consoleEnabled) {
                System.out.println(format(entry));
            }
            return entry;
        }
    }

    /**
     * Console format, compatible with the historic prefixes: {@code GEO> message}, warnings and
     * errors carry the level: {@code ACT STEP5> picked up ...}.
     */
    public static String format(final LogEntry entry) {
        final StringBuilder sb = new StringBuilder();
        sb.append(entry.getCategory() != null ? entry.getCategory() : DEFAULT_CATEGORY);
        if (entry.getSeverity() >= WARN_SEVERITY && entry.getLevel() != null) {
            sb.append(' ').append(entry.getLevel());
        }
        sb.append("> ").append(entry.getMessage());
        if (entry.getDetail() != null && !entry.getDetail().isEmpty()) {
            sb.append(" | ").append(entry.getDetail());
        }
        return sb.toString();
    }

    /**
     * Returns the next sequence number ("click") from the given counter. Overflow guard (extremely
     * unlikely): when the counter reaches {@link Long#MAX_VALUE} it is reinitialized to 0.
     *
     * @param counter the atomic counter
     * @return the sequence number to use
     */
    static long nextSequence(final AtomicLong counter) {
        while (true) {
            final long current = counter.get();
            if (current < 0L || current >= Long.MAX_VALUE) {
                if (counter.compareAndSet(current, 0L)) {
                    return 0L;
                }
            } else if (counter.compareAndSet(current, current + 1L)) {
                return current;
            }
        }
    }

    // --- convenience level methods (default scheme LogStep) ---

    public static LogEntry trace(final String category, final String message) {
        return get().log(category, LogStep.STEP1, message, null);
    }

    public static LogEntry debug(final String category, final String message) {
        return get().log(category, LogStep.STEP2, message, null);
    }

    public static LogEntry debug(final String category, final String message, final String detail) {
        return get().log(category, LogStep.STEP2, message, detail);
    }

    public static LogEntry info(final String category, final String message) {
        return get().log(category, LogStep.STEP3, message, null);
    }

    public static LogEntry warn(final String category, final String message) {
        return get().log(category, LogStep.STEP4, message, null);
    }

    public static LogEntry warn(final String category, final String message, final String detail) {
        return get().log(category, LogStep.STEP4, message, detail);
    }

    public static LogEntry error(final String category, final String message) {
        return get().log(category, LogStep.STEP5, message, null);
    }

    public static LogEntry error(final String category, final String message, final Throwable t) {
        return get().log(category, LogStep.STEP5, message, t != null ? String.valueOf(t) : null);
    }

    /**
     * Logs an explicit event entry ({@code event:<name>}); matched by event triggers.
     */
    public static LogEntry event(final String name) {
        return get().log(DEFAULT_CATEGORY, LogStep.STEP3, EVENT_PREFIX + name, null);
    }

    // --- buffer / console / log dir ---

    public LogBuffer getBuffer() {
        return buffer;
    }

    public boolean isConsoleEnabled() {
        return consoleEnabled;
    }

    public void setConsoleEnabled(final boolean consoleEnabled) {
        this.consoleEnabled = consoleEnabled;
    }

    public File getLogDir() {
        return logDir;
    }

    public void setLogDir(final File logDir) {
        if (logDir != null) {
            this.logDir = logDir;
        }
    }

    // --- JSON persistence (model: JsonLogDefinition) ---

    /**
     * Serializes the current buffer to a JSON string.
     */
    public String saveJsonString() throws Exception {
        return toJsonString(buffer);
    }

    /**
     * Serializes any buffer to a JSON string.
     */
    public static String toJsonString(final LogBuffer buffer) throws Exception {
        return JsonObjectWriter.writeToString(buffer, JsonLogDefinition.INSTANCE);
    }

    /**
     * Saves the current buffer to a JSON file.
     */
    public void saveJson(final File file) throws Exception {
        JsonObjectWriter.write(buffer, file, JsonLogDefinition.INSTANCE);
    }

    /**
     * Loads a JSON file into a fresh {@link LogBuffer} (the current buffer is not touched).
     */
    public static LogBuffer loadJson(final File file) throws Exception {
        final WoodResolution reso = JsonParser.parse(file,
                JsonLogDefinition.INSTANCE.getDescriptor(),
                JsonLogDefinition.INSTANCE.getRootClass().getcName(),
                JsonDebugLevel.SIMPLE);
        if (reso.hasExceptions() || reso.getAnswer() == null) {
            throw new IllegalStateException("Log JSON parse failed: " + reso.getUnmodifiableExceptions());
        }
        return (LogBuffer) JsonBuilder.buildInstance(JsonLogDefinition.INSTANCE.getModel(), true, reso.getAnswer());
    }

    /**
     * Parses a JSON string into a fresh {@link LogBuffer}.
     */
    public static LogBuffer loadJsonString(final String json) throws Exception {
        final WoodResolution reso = JsonParser.parse(json,
                JsonLogDefinition.INSTANCE.getDescriptor(),
                JsonLogDefinition.INSTANCE.getRootClass().getcName(),
                JsonDebugLevel.SIMPLE);
        if (reso.hasExceptions() || reso.getAnswer() == null) {
            throw new IllegalStateException("Log JSON parse failed: " + reso.getUnmodifiableExceptions());
        }
        return (LogBuffer) JsonBuilder.buildInstance(JsonLogDefinition.INSTANCE.getModel(), true, reso.getAnswer());
    }

}
