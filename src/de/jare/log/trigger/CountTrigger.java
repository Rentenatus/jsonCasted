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
 * Fires after N clicks since the measurement start (needs the measurement context; never fires as a
 * start trigger).
 *
 * @author Janusch Rentenatus
 */
public class CountTrigger implements LogTrigger {

    private final int count;

    public CountTrigger(final int count) {
        this.count = count;
    }

    public int getCount() {
        return count;
    }

    @Override
    public boolean matches(final long click, final LogEntry entry, final LogMeasureContext ctx) {
        return ctx != null && ctx.clicksSinceStart(click) >= count;
    }

    @Override
    public String toString() {
        return "CountTrigger(" + count + ")";
    }

}
