/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.log;

/**
 * Predicate for measurement start/end triggers. Triggers are stateless; the running measurement's
 * state (start click etc.) is passed via {@link LogMeasureContext}.
 *
 * <p>
 * Implementations (in {@code de.jare.log.trigger}): {@code ClickTrigger}, {@code LevelTrigger},
 * {@code EventTrigger}, {@code CountTrigger}, {@code MaxClickTrigger}. The same trigger types can be
 * used for start and end of a measurement.
 * </p>
 *
 * @author Janusch Rentenatus
 */
public interface LogTrigger {

    /**
     * @param click the sequence number ("click") of the current log entry
     * @param entry the current log entry (may be null for explicit begin/end calls)
     * @param ctx   the running measurement's context, or {@code null} when evaluating a START trigger
     *              (start triggers must not depend on a context)
     * @return true if this trigger fires
     */
    boolean matches(long click, LogEntry entry, LogMeasureContext ctx);

}
