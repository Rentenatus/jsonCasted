/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.log.def;

import de.jare.log.Log;
import java.util.ArrayList;
import java.util.List;

/**
 * Definition of one ordered measurement ("Beobachtung"): a name (used for the log file), a single
 * start trigger and a list of end triggers (first match closes the measurement; a MAX_CLICK entry
 * should always be included as safety net so a failing end trigger cannot overflow it).
 *
 * <p>
 * {@code captureLevel} is a level name of the active {@link de.jare.log.LogLevelScheme}; the measurement's
 * own intake threshold — open measurements capture all entries at or above it, independent of the
 * global record level. {@code null}/unknown = capture everything (like the classic TRACE default).
 * </p>
 *
 * @author Janusch Rentenatus
 */
public class LogMeasureDefinition {

    private String name;
    private boolean enabled = true;
    private String captureLevel;
    private LogTriggerDef start;
    private List<LogTriggerDef> end = new ArrayList<>();

    public LogMeasureDefinition() {
    }

    public LogMeasureDefinition(final String name, final LogTriggerDef start, final List<LogTriggerDef> end) {
        this.name = name;
        this.start = start;
        if (end != null) {
            this.end = end;
        }
    }

    /**
     * @return the capture threshold as severity int (resolved through the active level scheme);
     * {@link Integer#MIN_VALUE} (= capture everything) when unset/unknown
     */
    public int getCaptureSeverity() {
        return Log.get().getLevelScheme().valueByName(captureLevel);
    }

    /**
     * Drops cached triggers (called when the level scheme is swapped).
     */
    public void clearTriggerCache() {
        if (start != null) {
            start.clearCache();
        }
        if (end != null) {
            for (final LogTriggerDef d : end) {
                if (d != null) {
                    d.clearCache();
                }
            }
        }
    }

    public String getName() {
        return name;
    }

    public void setName(final String name) {
        this.name = name;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(final boolean enabled) {
        this.enabled = enabled;
    }

    public String getCaptureLevel() {
        return captureLevel;
    }

    public void setCaptureLevel(final String captureLevel) {
        this.captureLevel = captureLevel;
    }

    public LogTriggerDef getStart() {
        return start;
    }

    public void setStart(final LogTriggerDef start) {
        this.start = start;
    }

    public List<LogTriggerDef> getEnd() {
        return end;
    }

    public void setEnd(final List<LogTriggerDef> end) {
        this.end = end != null ? end : new ArrayList<>();
    }

}
