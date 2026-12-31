/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.log;

import de.jare.jsoncasted.model.JsonEnumTemplate;

/**
 * Severity enum contract for {@link Log}: a {@link JsonEnumTemplate} enum with a numeric
 * {@link #getValue()} used for threshold comparisons ({@link #isAtLeast}).
 *
 * <p>
 * The default scheme is {@link LogStep} (STEP1..STEP5, values 0..4). Any other enum with a
 * {@code getValue()}-style ordering can be swapped in via {@link LogLevelScheme} and
 * {@link Log#setLevelScheme} — thresholds are value-based, so e.g. a 6-level enum
 * (TRACE..FATAL) is a compatible superset of the 5 steps.
 * </p>
 *
 * @author Janusch Rentenatus
 */
public interface LogSeverity extends JsonEnumTemplate {

    /**
     * @return integer severity value (higher = more severe); used for threshold comparisons
     */
    public int getValue();

    /**
     * @param other the threshold level
     * @return true if this level is at least as severe as {@code other}
     */
    default boolean isAtLeast(final LogSeverity other) {
        return other == null || getValue() >= other.getValue();
    }

}
