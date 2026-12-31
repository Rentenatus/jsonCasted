/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.log;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.ToIntFunction;

/**
 * A registered level scheme for {@link Log}: the level enum class, its values and how to read the
 * numeric severity from a constant. Severity is stored scheme-independently as an int (plus the level
 * name as string in {@link LogEntry}), so swapping the scheme does not break persisted JSON.
 *
 * <p>
 * Default is {@link #defaultScheme()} ({@link LogStep}, STEP1..STEP5). A foreign enum (e.g. another
 * project's 6-level LogLevel TRACE..FATAL) is registered via
 * {@code LogLevelScheme.of(ForeignLevel.class, ForeignLevel.VALUES, ForeignLevel::getValue)} and
 * {@link Log#setLevelScheme}; the generic {@link Log#log(String, Enum, String, String)} overload
 * resolves constants through the scheme.
 * </p>
 *
 * @param <E> the level enum type
 * @author Janusch Rentenatus
 */
public final class LogLevelScheme<E extends Enum<E>> {

    private final Class<E> type;
    private final List<E> values;
    private final Map<String, E> byName = new HashMap<>();
    private final ToIntFunction<E> valueFn;
    private final int minValue;
    private final int maxValue;

    private LogLevelScheme(final Class<E> type, final List<E> values, final ToIntFunction<E> valueFn) {
        this.type = type;
        this.values = List.copyOf(values);
        this.valueFn = valueFn;
        for (final E v : this.values) {
            byName.put(v.name(), v);
            if (v instanceof LogSeverity ls) {
                byName.putIfAbsent(ls.getName(), v);
                byName.putIfAbsent(ls.getLiteral(), v);
            }
        }
        int min = Integer.MAX_VALUE;
        int max = Integer.MIN_VALUE;
        for (final E v : this.values) {
            final int val = valueFn.applyAsInt(v);
            min = Math.min(min, val);
            max = Math.max(max, val);
        }
        this.minValue = min;
        this.maxValue = max;
    }

    /**
     * Creates a scheme for an arbitrary level enum.
     *
     * @param <E> the enum type
     * @param type the enum class
     * @param values all constants (declaration order)
     * @param valueFn reads the numeric severity of a constant (e.g. {@code MyLevel::getValue})
     * @return the scheme
     */
    public static <E extends Enum<E>> LogLevelScheme<E> of(final Class<E> type, final List<E> values,
            final ToIntFunction<E> valueFn) {
        return new LogLevelScheme<>(type, values, valueFn);
    }

    /**
     * @return the default scheme ({@link LogStep}, STEP1..STEP5)
     */
    public static LogLevelScheme<LogStep> defaultScheme() {
        return of(LogStep.class, LogStep.VALUES, LogStep::getValue);
    }

    /**
     * @return the level enum class of this scheme
     */
    public Class<E> type() {
        return type;
    }

    /**
     * @return all constants (declaration order)
     */
    public List<E> values() {
        return values;
    }

    /**
     * @param name enum constant name, {@link LogSeverity#getName()} or literal
     * @return the constant, or {@code null} if unknown
     */
    public E byName(final String name) {
        return name != null ? byName.get(name) : null;
    }

    /**
     * @param level a constant of this scheme's enum
     * @return its numeric severity
     */
    public int valueOf(final E level) {
        return valueFn.applyAsInt(level);
    }

    /**
     * @param name level name (constant name, {@link LogSeverity#getName()} or literal)
     * @return numeric severity, or {@link Integer#MIN_VALUE} when the name is unknown (treated as
     * "capture/record everything")
     */
    public int valueByName(final String name) {
        final E e = byName(name);
        return e != null ? valueOf(e) : Integer.MIN_VALUE;
    }

    /**
     * @param value a severity value
     * @return the constant name for that value, or {@code null} if no constant has it
     */
    public String nameOfValue(final int value) {
        for (final E v : values) {
            if (valueFn.applyAsInt(v) == value) {
                return v.name();
            }
        }
        return null;
    }

    /**
     * @return the lowest severity value of the scheme
     */
    public int minValue() {
        return minValue;
    }

    /**
     * @return the highest severity value of the scheme
     */
    public int maxValue() {
        return maxValue;
    }

    @Override
    public String toString() {
        return "LogLevelScheme[" + type.getSimpleName() + " " + minValue + ".." + maxValue + "]";
    }

}
