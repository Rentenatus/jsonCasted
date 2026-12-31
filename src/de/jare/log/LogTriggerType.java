/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.log;

import de.jare.jsoncasted.model.JsonEnumTemplate;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * Type of a {@link LogTrigger}: selects the implementation and which attributes of
 * {@link de.jare.log.def.LogTriggerDef} are used.
 *
 * @author Janusch Rentenatus
 */
public enum LogTriggerType implements JsonEnumTemplate {

    /**
     * Fires at an exact click (sequence number).
     */
    CLICK(0, "CLICK", "click"),
    /**
     * Fires when a log entry matches category and minimum severity.
     */
    LEVEL(1, "LEVEL", "level"),
    /**
     * Fires on an explicit event entry ({@code Log.event(name)}).
     */
    EVENT(2, "EVENT", "event"),
    /**
     * Fires after N clicks since the measurement start.
     */
    COUNT(3, "COUNT", "count"),
    /**
     * Absolute click cap; safety net so a failing end trigger cannot overflow the measurement.
     */
    MAX_CLICK(4, "MAX_CLICK", "maxClick");

    // --- Integer values for each literal ---
    public static final int CLICK_VALUE = 0;
    public static final int LEVEL_VALUE = 1;
    public static final int EVENT_VALUE = 2;
    public static final int COUNT_VALUE = 3;
    public static final int MAX_CLICK_VALUE = 4;

    private static final LogTriggerType[] VALUES_ARRAY = new LogTriggerType[]{
        CLICK, LEVEL, EVENT, COUNT, MAX_CLICK
    };

    public static final List<LogTriggerType> VALUES
            = Collections.unmodifiableList(Arrays.asList(VALUES_ARRAY));

    public static LogTriggerType get(String literal) {
        for (LogTriggerType result : VALUES_ARRAY) {
            if (result.getLiteral().equals(literal) || result.getName().equals(literal)) {
                return result;
            }
        }
        return null;
    }

    public static LogTriggerType getByName(String name) {
        for (LogTriggerType result : VALUES_ARRAY) {
            if (result.getName().equals(name) || result.getLiteral().equals(name)) {
                return result;
            }
        }
        return null;
    }

    public static LogTriggerType get(int value) {
        switch (value) {
            case CLICK_VALUE:
                return CLICK;
            case LEVEL_VALUE:
                return LEVEL;
            case EVENT_VALUE:
                return EVENT;
            case COUNT_VALUE:
                return COUNT;
            case MAX_CLICK_VALUE:
                return MAX_CLICK;
            default:
                return null;
        }
    }

    private final int value;
    private final String name;
    private final String literal;

    private LogTriggerType(int value, String name, String literal) {
        this.value = value;
        this.name = name;
        this.literal = literal;
    }

    public int getValue() {
        return value;
    }

    @Override
    public String getName() {
        return name;
    }

    @Override
    public String getLiteral() {
        return literal;
    }

}
