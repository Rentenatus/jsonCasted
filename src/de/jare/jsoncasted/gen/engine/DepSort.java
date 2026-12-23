/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.jsoncasted.gen.engine;

import de.jare.jsoncasted.gen.DepTraversal;
import de.jare.jsoncasted.gen.OnCycle;
import de.jare.jsoncasted.gen.SetDefNode;
import de.jare.jsoncasted.gen.SortMode;

import java.lang.reflect.Array;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * DEPSORT set op (generator-as-model.md §5): orders a source set by a dependency relation.
 * <p>
 * Each element gets a name — the {@code searchGetter} path resolved on the element (nested bean
 * path, optional {@code [n]} / {@code [-1]} index suffix, must resolve unambiguously, no implicit
 * collection iteration), or the element itself when {@code searchGetter} is blank. Each entry of
 * {@code dependencies} (e.g. {@code fields.typeName}, {@code constructorParams.typeName}) is
 * resolved the same way but intermediate collections/arrays are <em>iterated</em>; every resolved
 * value naming another element of the same set becomes a dependency edge (entries are additive).
 * Resolved names outside the set (EXTERNAL/primitive types) are dropped — the input set is also
 * the search set, so external hits cannot exist.
 * <p>
 * {@code depth(x) = 0} when x has no in-set dependencies, else {@code 1 + max(depth(deps))}.
 * The output order is a DFS over the dependency graph: roots are visited in input order, children
 * are sorted by depth according to {@code sortMode} (ASC: depth 0 / independent first, DESC: deepest
 * first, input order as tie-break); {@code traversal} POST (default) emits a node after its
 * dependencies, PRE before them. {@code onCycle} ERROR (default) throws a GenException naming
 * the cycle, IGNORE cuts the closing edge and adds a warning.
 *
 * @author Janusch Rentenatus
 */
public final class DepSort {

    private DepSort() {
    }

    /** segment with optional index suffix: {@code name}, {@code name[0]}, {@code name[-1]}. */
    private static final Pattern SEGMENT = Pattern.compile("([A-Za-z_]\\w*)\\[(-?\\d+)]");

    /**
     * Sorts {@code items} per the DEPSORT definition.
     *
     * @param items     source set items (input order is the stable tie-break)
     * @param def       the set definition (op DEPSORT)
     * @param warnings  out-param: warnings collected while sorting (IGNORE cycle cuts)
     * @return the items in dependency order
     */
    public static List<Object> apply(List<?> items, SetDefNode def, List<String> warnings) {
        final String setName = def.getName() == null ? "?" : def.getName();
        final Map<String, Object> byName = new LinkedHashMap<>();
        final List<String> inputOrder = new ArrayList<>();
        for (Object item : items) {
            final String name = keyOf(item, def.getSearchGetter(), setName);
            if (byName.putIfAbsent(name, item) != null) {
                throw new GenException("set '" + setName + "': duplicate element name '" + name
                        + "' (searchGetter '" + def.getSearchGetter() + "')");
            }
            inputOrder.add(name);
        }
        final Map<String, Set<String>> deps = new HashMap<>();
        for (Object item : items) {
            final String name = keyOf(item, def.getSearchGetter(), setName);
            final Set<String> d = new LinkedHashSet<>();
            if (def.getDependencies() != null) {
                for (String depPath : def.getDependencies()) {
                    if (depPath == null || depPath.isBlank()) {
                        continue;
                    }
                    for (Object v : resolveMulti(item, depPath)) {
                        if (v == null) {
                            continue;
                        }
                        final String dn = String.valueOf(v);
                        if (byName.containsKey(dn)) {
                            d.add(dn); // names outside the set are dropped (no external hits possible)
                        }
                    }
                }
            }
            deps.put(name, d);
        }
        final Map<String, Integer> depth = new HashMap<>();
        final Map<String, Integer> state = new HashMap<>(); // 1 = on stack (gray), 2 = done (black)
        for (String name : inputOrder) {
            depthOf(name, deps, depth, state, def, setName, warnings, new ArrayList<>());
        }
        // emission DFS: roots in input order, children by depth per sortMode (tie: input index)
        final Map<String, Integer> inputIndex = new HashMap<>();
        for (int i = 0; i < inputOrder.size(); i++) {
            inputIndex.put(inputOrder.get(i), i);
        }
        final boolean asc = def.getSortMode() != SortMode.DESC;
        final List<Object> out = new ArrayList<>(items.size());
        final Set<String> emitted = new HashSet<>();
        final Set<String> onStack = new HashSet<>();
        for (String root : inputOrder) {
            emit(root, deps, depth, inputIndex, asc, def.getTraversal() == DepTraversal.PRE,
                    byName, emitted, onStack, out, setName, def.getOnCycle() == OnCycle.IGNORE, warnings);
        }
        return out;
    }

    private static String keyOf(Object item, String searchGetter, String setName) {
        if (searchGetter == null || searchGetter.isBlank()) {
            return String.valueOf(item);
        }
        return String.valueOf(resolveStrict(item, searchGetter, "searchGetter '" + searchGetter + "' of set '" + setName + "'"));
    }

    private static int depthOf(String name, Map<String, Set<String>> deps, Map<String, Integer> depth,
                               Map<String, Integer> state, SetDefNode def, String setName,
                               List<String> warnings, List<String> stack) {
        final Integer s = state.get(name);
        if (s != null && s == 2) {
            return depth.get(name);
        }
        if (s != null && s == 1) {
            // cycle
            final String cycle = String.join(" -> ", stack) + " -> " + name;
            if (def.getOnCycle() == OnCycle.IGNORE) {
                warnings.add("set '" + setName + "': dependency cycle cut (onCycle=IGNORE): " + cycle);
                return 0; // treat the back-edge as absent
            }
            throw new GenException("set '" + setName + "': dependency cycle: " + cycle);
        }
        state.put(name, 1);
        stack.add(name);
        int max = -1;
        for (String d : deps.getOrDefault(name, Set.of())) {
            if (d.equals(name)) {
                continue; // self-edge: same handling as a cycle, but cheap to skip
            }
            max = Math.max(max, depthOf(d, deps, depth, state, def, setName, warnings, stack));
        }
        stack.remove(stack.size() - 1);
        state.put(name, 2);
        final int result = max + 1;
        depth.put(name, result);
        return result;
    }

    private static void emit(String name, Map<String, Set<String>> deps, Map<String, Integer> depth,
                             Map<String, Integer> inputIndex, boolean asc, boolean pre,
                             Map<String, Object> byName, Set<String> emitted, Set<String> onStack,
                             List<Object> out, String setName, boolean ignoreCycles, List<String> warnings) {
        if (emitted.contains(name) || onStack.contains(name)) {
            return; // already emitted, or cycle back-edge under onCycle=IGNORE
        }
        onStack.add(name);
        if (pre) {
            emitted.add(name);
            out.add(byName.get(name));
        }
        final List<String> children = new ArrayList<>(deps.getOrDefault(name, Set.of()));
        // by subtree depth per sortMode, stable tie-break on input order
        children.sort((a, b) -> {
            final int cmp = Integer.compare(depth.getOrDefault(a, 0), depth.getOrDefault(b, 0));
            final int depthCmp = asc ? cmp : -cmp;
            if (depthCmp != 0) {
                return depthCmp;
            }
            return Integer.compare(inputIndex.getOrDefault(a, 0), inputIndex.getOrDefault(b, 0));
        });
        for (String c : children) {
            emit(c, deps, depth, inputIndex, asc, pre, byName, emitted, onStack, out, setName, ignoreCycles, warnings);
        }
        if (!pre) {
            emitted.add(name);
            out.add(byName.get(name));
        }
        onStack.remove(name);
    }

    /**
     * Strict path resolution for searchGetter: dot-separated bean/map segments, each optionally
     * with an index suffix ({@code [0]}, {@code [-1]} = last). No implicit collection iteration —
     * the path must resolve to exactly one value.
     */
    static Object resolveStrict(Object bean, String path, String what) {
        Object current = bean;
        for (String seg : path.split("\\.")) {
            current = resolveSegment(current, seg, what, false);
        }
        return current;
    }

    /**
     * Multi path resolution for dependencies: like {@link #resolveStrict}, but when a segment
     * resolves to a collection/array and path segments remain, the rest of the path is resolved
     * on every element (flat-mapped). A trailing collection yields all its elements.
     */
    static List<Object> resolveMulti(Object bean, String path) {
        return resolveMulti(bean, path.split("\\."), 0);
    }

    private static List<Object> resolveMulti(Object bean, String[] segs, int from) {
        if (from >= segs.length) {
            return List.of(bean);
        }
        final Object value = resolveSegment(bean, segs[from], "dependency path", true);
        if (from == segs.length - 1) {
            if (value instanceof Iterable<?> it) {
                final List<Object> out = new ArrayList<>();
                it.forEach(out::add);
                return out;
            }
            if (value != null && value.getClass().isArray()) {
                final int n = Array.getLength(value);
                final List<Object> out = new ArrayList<>(n);
                for (int i = 0; i < n; i++) {
                    out.add(Array.get(value, i));
                }
                return out;
            }
            return List.of(value);
        }
        final List<Object> out = new ArrayList<>();
        if (value instanceof Iterable<?> it) {
            for (Object e : it) {
                out.addAll(resolveMulti(e, segs, from + 1));
            }
        } else if (value != null && value.getClass().isArray()) {
            final int n = Array.getLength(value);
            for (int i = 0; i < n; i++) {
                out.addAll(resolveMulti(Array.get(value, i), segs, from + 1));
            }
        } else if (value != null) {
            out.addAll(resolveMulti(value, segs, from + 1));
        }
        return out;
    }

    /** Resolves one path segment (bean property/map key, optional [index]) on {@code bean}. */
    private static Object resolveSegment(Object bean, String seg, String what, boolean multiAllowed) {
        if (bean == null) {
            throw new GenException("cannot resolve '" + seg + "' of " + what + ": current value is null");
        }
        String name = seg;
        Integer index = null;
        final Matcher m = SEGMENT.matcher(seg);
        if (m.matches()) {
            name = m.group(1);
            index = Integer.valueOf(m.group(2));
        }
        Object value = GenContext.propertyOf(bean, name);
        if (index != null) {
            value = applyIndex(value, index, seg, what);
        } else if (!multiAllowed && (value instanceof Iterable<?> || (value != null && value.getClass().isArray()))) {
            throw new GenException("cannot resolve '" + seg + "' of " + what
                    + ": resolves to a collection — use an index suffix [n] or [-1] for an unambiguous value");
        }
        return value;
    }

    private static Object applyIndex(Object value, int index, String seg, String what) {
        if (value instanceof List<?> list) {
            final int i = index < 0 ? list.size() + index : index;
            try {
                return list.get(i);
            } catch (IndexOutOfBoundsException e) {
                throw new GenException("index '" + seg + "' out of bounds for " + what + " (size " + list.size() + ")");
            }
        }
        if (value != null && value.getClass().isArray()) {
            final int n = Array.getLength(value);
            final int i = index < 0 ? n + index : index;
            if (i < 0 || i >= n) {
                throw new GenException("index '" + seg + "' out of bounds for " + what + " (length " + n + ")");
            }
            return Array.get(value, i);
        }
        throw new GenException("cannot apply index '" + seg + "' of " + what + ": value is not a list/array");
    }
}
