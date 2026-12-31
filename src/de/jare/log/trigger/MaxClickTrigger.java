/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.log.trigger;

import de.jare.log.LogEntry;
import de.jare.log.LogMeasureContext;
import de.jare.log.LogTrigger;

/**
 * Absolute click cap; safety net so a failing end trigger cannot overflow the measurement.
 *
 * @author Janusch Rentenatus
 */
public class MaxClickTrigger implements LogTrigger {

    private final long maxClick;

    public MaxClickTrigger(final long maxClick) {
        this.maxClick = maxClick;
    }

    public long getMaxClick() {
        return maxClick;
    }

    @Override
    public boolean matches(final long click, final LogEntry entry, final LogMeasureContext ctx) {
        return click >= maxClick;
    }

    @Override
    public String toString() {
        return "MaxClickTrigger(" + maxClick + ")";
    }

}
