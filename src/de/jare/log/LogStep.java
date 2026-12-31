/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.log;

import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * Default level scheme of {@link Log}: five steps STEP1..STEP5 (values 0..4), mapping 1:1 onto the
 * classic TRACE/DEBUG/INFO/WARN/ERROR levels. Swappable against any other severity enum via
 * {@link LogLevelScheme} (see {@link Log#setLevelScheme}).
 *
 * @author Janusch Rentenatus
 */
public enum LogStep implements LogSeverity {

    /**
     * Very fine-grained tracing, off by default.
     */
    STEP1(0, "STEP1", "step1"),
    /**
     * Debug output, off by default.
     */
    STEP2(1, "STEP2", "step2"),
    /**
     * Normal informational message, default minimum.
     */
    STEP3(2, "STEP3", "step3"),
    /**
     * Warning: something unexpected but not fatal.
     */
    STEP4(3, "STEP4", "step4"),
    /**
     * Error: an operation failed (highest step of the default scheme).
     */
    STEP5(4, "STEP5", "step5");

    // --- Integer values for each literal ---
    public static final int STEP1_VALUE = 0;
    public static final int STEP2_VALUE = 1;
    public static final int STEP3_VALUE = 2;
    public static final int STEP4_VALUE = 3;
    public static final int STEP5_VALUE = 4;

    /**
     * Internal array of all enumerators.
     */
    private static final LogStep[] VALUES_ARRAY = new LogStep[]{
        STEP1, STEP2, STEP3, STEP4, STEP5
    };

    /**
     * Public unmodifiable list of all enumerators.
     */
    public static final List<LogStep> VALUES
            = Collections.unmodifiableList(Arrays.asList(VALUES_ARRAY));

    /**
     * Returns the enumerator with the specified literal string.
     *
     * @param literal the literal string
     * @return matching enumerator, or {@code null} if none found
     */
    public static LogStep get(String literal) {
        for (LogStep result : VALUES_ARRAY) {
            if (result.getLiteral().equals(literal) || result.getName().equals(literal)) {
                return result;
            }
        }
        return null;
    }

    /**
     * Returns the enumerator with the specified name.
     *
     * Used by JsonEnumByNameBuilder.
     *
     * @param name the name
     * @return matching enumerator, or {@code null} if none found
     */
    public static LogStep getByName(String name) {
        for (LogStep result : VALUES_ARRAY) {
            if (result.getName().equals(name) || result.getLiteral().equals(name)) {
                return result;
            }
        }
        return null;
    }

    /**
     * Returns the enumerator with the specified integer value.
     *
     * @param value the integer value
     * @return matching enumerator, or {@code null} if none found
     */
    public static LogStep get(int value) {
        switch (value) {
            case STEP1_VALUE:
                return STEP1;
            case STEP2_VALUE:
                return STEP2;
            case STEP3_VALUE:
                return STEP3;
            case STEP4_VALUE:
                return STEP4;
            case STEP5_VALUE:
                return STEP5;
            default:
                return null;
        }
    }

    // --- Internal fields ---
    private final int value;
    private final String name;
    private final String literal;

    /**
     * Private constructor for enum constants.
     *
     * @param value the integer value (severity order)
     * @param name the name of the enumerator
     * @param literal the literal string used in JSON
     */
    private LogStep(int value, String name, String literal) {
        this.value = value;
        this.name = name;
        this.literal = literal;
    }

    /**
     * @return integer value of the enumerator (severity order)
     */
    @Override
    public int getValue() {
        return value;
    }

    /**
     * @return name of the enumerator
     */
    @Override
    public String getName() {
        return name;
    }

    /**
     * @return literal string of the enumerator
     */
    @Override
    public String getLiteral() {
        return literal;
    }

}
