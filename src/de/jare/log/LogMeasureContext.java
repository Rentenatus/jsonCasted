/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.log;

/**
 * Context of a running measurement, passed to {@link LogTrigger#matches(long, LogEntry, LogMeasureContext)}.
 * Carries the start click so that relative triggers (count since start, absolute max click) work
 * clock-independently.
 *
 * @author Janusch Rentenatus
 */
public class LogMeasureContext {

    private final String name;
    private final long startClick;
    private final long startTimestamp;

    public LogMeasureContext(final String name, final long startClick, final long startTimestamp) {
        this.name = name;
        this.startClick = startClick;
        this.startTimestamp = startTimestamp;
    }

    public String getName() {
        return name;
    }

    public long getStartClick() {
        return startClick;
    }

    public long getStartTimestamp() {
        return startTimestamp;
    }

    /**
     * @param click current click
     * @return number of clicks since the measurement started
     */
    public long clicksSinceStart(final long click) {
        return click - startClick;
    }

}
