/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.log.trigger;

import de.jare.log.Log;
import de.jare.log.LogEntry;
import de.jare.log.LogMeasureContext;
import de.jare.log.LogTrigger;

/**
 * Fires on an explicit event entry ({@code Log.event(name)} creates a message
 * {@link Log#EVENT_PREFIX}{@code <name>}).
 *
 * @author Janusch Rentenatus
 */
public class EventTrigger implements LogTrigger {

    private final String name;

    public EventTrigger(final String name) {
        this.name = name;
    }

    public String getName() {
        return name;
    }

    @Override
    public boolean matches(final long click, final LogEntry entry, final LogMeasureContext ctx) {
        return entry != null && entry.getMessage() != null
                && entry.getMessage().equals(Log.EVENT_PREFIX + name);
    }

    @Override
    public String toString() {
        return "EventTrigger(" + name + ")";
    }

}
