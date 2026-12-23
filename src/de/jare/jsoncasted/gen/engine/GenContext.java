/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.jsoncasted.gen.engine;

import java.lang.reflect.Method;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Interpretation context of the generator engine (generator-as-model.md §5): a stack of scopes
 * (`model`, `modelName`, `bundle`, `type`, `kind`, `packagePath`, `simpleName`, `fqn`, `packageDecl` plus the
 * inner-loop variable of each ForEach). Dot-paths resolve through the stack, outer variables stay
 * visible in inner loops; bean properties of context values resolve via their getters.
 *
 * @author Janusch Rentenatus
 */
public class GenContext {

    private final Deque<Map<String, Object>> scopes = new ArrayDeque<>();

    public GenContext() {
        scopes.push(new HashMap<>());
    }

    public void push() {
        scopes.push(new HashMap<>());
    }

    public void pop() {
        if (scopes.size() <= 1) {
            throw new GenException("context underflow: cannot pop the root scope");
        }
        scopes.pop();
    }

    public void set(String name, Object value) {
        scopes.peek().put(name, value);
    }

    /**
     * Resolves a dot-path (e.g. {@code field.typeName}) against the context stack. The first
     * segment is looked up in the scopes from innermost to outermost; later segments resolve as
     * map keys or bean properties (getX/isX) of the current value.
     *
     * @param path the dot-path
     * @return the resolved value, or null when the first segment is unknown
     * @throws GenException when an intermediate segment does not resolve
     */
    public Object resolve(String path) {
        if (path == null || path.isBlank()) {
            return null;
        }
        final String[] parts = path.split("\\.");
        Object current = null;
        boolean found = false;
        for (Map<String, Object> scope : scopes) {
            if (scope.containsKey(parts[0])) {
                current = scope.get(parts[0]);
                found = true;
                break;
            }
        }
        if (!found) {
            return null;
        }
        for (int i = 1; i < parts.length; i++) {
            if (current == null) {
                throw new GenException("cannot resolve '" + path + "': '" + parts[i - 1] + "' is null");
            }
            current = property(current, parts[i]);
        }
        return current;
    }

    /**
     * Resolves a path and fails loudly when it is unknown (templates must not silently emit empty
     * code).
     *
     * @param path the dot-path
     * @return the resolved value, never null
     */
    public Object resolveRequired(String path) {
        final Object value = resolve(path);
        if (value == null) {
            throw new GenException("unresolved context path '${" + path + "}'");
        }
        return value;
    }

    /**
     * Resolves a bean property (map key or getX/isX) of a context value — also used by calculators.
     *
     * @param bean the context value
     * @param name the property name
     * @return the property value
     */
    public static Object propertyOf(Object bean, String name) {
        return property(bean, name);
    }

    private static Object property(Object bean, String name) {
        if (bean instanceof Map<?, ?> map) {
            return map.get(name);
        }
        if (bean instanceof List<?> list) {
            try {
                return list.get(Integer.parseInt(name));
            } catch (NumberFormatException | IndexOutOfBoundsException e) {
                throw new GenException("cannot index list with '" + name + "'");
            }
        }
        final String suffix = Character.toUpperCase(name.charAt(0)) + name.substring(1);
        for (String prefix : new String[]{"get", "is"}) {
            try {
                final Method m = bean.getClass().getMethod(prefix + suffix);
                return m.invoke(bean);
            } catch (NoSuchMethodException ignored) {
                // try next prefix
            } catch (ReflectiveOperationException e) {
                throw new GenException("cannot read property '" + name + "' of " + bean.getClass().getName(), e);
            }
        }
        throw new GenException("no property '" + name + "' on " + bean.getClass().getName());
    }
}
