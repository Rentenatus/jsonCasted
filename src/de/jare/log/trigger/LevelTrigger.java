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
 * Fires when a log entry matches the category (free string, null = any) and has at least the minimum
 * severity (scheme-independent int, resolved from the level name at build time).
 *
 * @author Janusch Rentenatus
 */
public class LevelTrigger implements LogTrigger {

    private final String category;
    private final int minSeverity;

    public LevelTrigger(final String category, final int minSeverity) {
        this.category = category;
        this.minSeverity = minSeverity;
    }

    public String getCategory() {
        return category;
    }

    public int getMinSeverity() {
        return minSeverity;
    }

    @Override
    public boolean matches(final long click, final LogEntry entry, final LogMeasureContext ctx) {
        return entry != null
                && (category == null || category.equals(entry.getCategory()))
                && entry.getSeverity() >= minSeverity;
    }

    @Override
    public String toString() {
        return "LevelTrigger(" + category + ">=" + minSeverity + ")";
    }

}
