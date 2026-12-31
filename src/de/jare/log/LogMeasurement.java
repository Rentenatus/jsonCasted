/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.log;

import de.jare.log.def.LogMeasureDefinition;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * One running (or closed) measurement: a {@link LogMeasureDefinition} plus runtime state (open flag,
 * start/end click and timestamp). When closed, the collected entries are written to a JSON file in
 * the log directory.
 *
 * @author Janusch Rentenatus
 */
public class LogMeasurement {

    private final LogMeasureDefinition definition;
    private boolean open;
    private long startClick;
    private long startTimestamp;
    private long endClick = -1L;
    private long endTimestamp;
    private final List<LogEntry> captured = new ArrayList<>();

    public LogMeasurement(final LogMeasureDefinition definition) {
        this.definition = definition;
    }

    /**
     * Entries captured by this measurement while open (all entries at or above the definition's
     * capture severity, independent of the global record level).
     */
    public void addCaptured(final LogEntry entry) {
        if (entry != null) {
            captured.add(entry);
        }
    }

    public List<LogEntry> getCaptured() {
        return Collections.unmodifiableList(captured);
    }

    public LogMeasureDefinition getDefinition() {
        return definition;
    }

    public String getName() {
        return definition != null ? definition.getName() : null;
    }

    public boolean isOpen() {
        return open;
    }

    public void setOpen(final boolean open) {
        this.open = open;
    }

    public long getStartClick() {
        return startClick;
    }

    public void setStartClick(final long startClick) {
        this.startClick = startClick;
    }

    public long getStartTimestamp() {
        return startTimestamp;
    }

    public void setStartTimestamp(final long startTimestamp) {
        this.startTimestamp = startTimestamp;
    }

    public long getEndClick() {
        return endClick;
    }

    public void setEndClick(final long endClick) {
        this.endClick = endClick;
    }

    public long getEndTimestamp() {
        return endTimestamp;
    }

    public void setEndTimestamp(final long endTimestamp) {
        this.endTimestamp = endTimestamp;
    }

    /**
     * @return context for trigger evaluation
     */
    public LogMeasureContext context() {
        return new LogMeasureContext(getName(), startClick, startTimestamp);
    }

}
