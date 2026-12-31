/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.log;

import java.util.Objects;

/**
 * One log record: timestamp, monotonically increasing sequence number ("click"), category (logger
 * name, free string), level name + numeric severity (scheme-independent, see {@link LogLevelScheme}),
 * the message and an optional detail (e.g. exception text). Serializable to JSON via
 * {@link de.jare.log.def.JsonLogDefinition}.
 *
 * @author Janusch Rentenatus
 */
public class LogEntry {

    private long sequence;
    private long timestamp;
    private String category;
    private String level;
    private int severity;
    private String message;
    private String detail;

    /**
     * No-arg constructor for jsoncasted reflection building.
     */
    public LogEntry() {
    }

    public LogEntry(final long sequence, final long timestamp, final String category, final String level,
            final int severity, final String message, final String detail) {
        this.sequence = sequence;
        this.timestamp = timestamp;
        this.category = category;
        this.level = level;
        this.severity = severity;
        this.message = message;
        this.detail = detail;
    }

    /**
     * @return monotonically increasing sequence number ("click") assigned by {@link Log}
     */
    public long getSequence() {
        return sequence;
    }

    public void setSequence(final long sequence) {
        this.sequence = sequence;
    }

    public long getTimestamp() {
        return timestamp;
    }

    public void setTimestamp(final long timestamp) {
        this.timestamp = timestamp;
    }

    /**
     * @return category (logger name), never null after {@link Log} assigned it
     */
    public String getCategory() {
        return category;
    }

    public void setCategory(final String category) {
        this.category = category;
    }

    /**
     * @return level name (enum constant name of the active scheme), e.g. "STEP3"
     */
    public String getLevel() {
        return level;
    }

    public void setLevel(final String level) {
        this.level = level;
    }

    /**
     * @return numeric severity (higher = more severe); scheme-independent threshold comparisons
     */
    public int getSeverity() {
        return severity;
    }

    public void setSeverity(final int severity) {
        this.severity = severity;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(final String message) {
        this.message = message;
    }

    public String getDetail() {
        return detail;
    }

    public void setDetail(final String detail) {
        this.detail = detail;
    }

    @Override
    public String toString() {
        final StringBuilder sb = new StringBuilder();
        sb.append('[').append(category != null ? category : "?").append(' ');
        sb.append(level != null ? level : "?").append("] ");
        sb.append(message);
        if (detail != null && !detail.isEmpty()) {
            sb.append(" (").append(detail).append(')');
        }
        return sb.toString();
    }

    @Override
    public boolean equals(final Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof LogEntry)) {
            return false;
        }
        final LogEntry other = (LogEntry) o;
        return sequence == other.sequence
                && timestamp == other.timestamp
                && severity == other.severity
                && Objects.equals(category, other.category)
                && Objects.equals(level, other.level)
                && Objects.equals(message, other.message)
                && Objects.equals(detail, other.detail);
    }

    @Override
    public int hashCode() {
        return Objects.hash(sequence, timestamp, category, level, severity, message, detail);
    }

}
