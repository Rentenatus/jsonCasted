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
 * Fires at or after an exact click (sequence number).
 *
 * @author Janusch Rentenatus
 */
public class ClickTrigger implements LogTrigger {

    private final long click;

    public ClickTrigger(final long click) {
        this.click = click;
    }

    public long getClick() {
        return click;
    }

    @Override
    public boolean matches(final long click, final LogEntry entry, final LogMeasureContext ctx) {
        return click >= this.click;
    }

    @Override
    public String toString() {
        return "ClickTrigger(" + click + ")";
    }

}
