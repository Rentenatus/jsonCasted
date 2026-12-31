/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.log;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * Ring buffer holding the recorded {@link LogEntry}s. This is the root object of the log JSON model
 * ({@link de.jare.log.def.JsonLogDefinition}): the whole buffer can be saved to / loaded from a JSON
 * file.
 *
 * <p>
 * Correction vs. the supply original: instead of an {@code ArrayList} with O(n) {@code remove(0)}
 * eviction, entries live in a ring array with a head index; when {@code maxEntries} is exceeded the
 * oldest entries are dropped in O(1). {@code maxEntries <= 0} means unbounded (the ring grows).
 * {@link #getEntries()} returns an ordered snapshot (the bean property used by the JSON model).
 * </p>
 *
 * @author Janusch Rentenatus
 */
public class LogBuffer {

    /**
     * Default maximum number of retained entries.
     */
    public static final int DEFAULT_MAX_ENTRIES = 10000;

    private static final int UNBOUNDED_INITIAL_CAPACITY = 16;

    private LogEntry[] ring;
    private int head;
    private int size;
    private int maxEntries = DEFAULT_MAX_ENTRIES;

    public LogBuffer() {
    }

    /**
     * Appends an entry; when {@code maxEntries} is exceeded the oldest entries are dropped.
     *
     * @param entry the entry (ignored when null)
     */
    public synchronized void add(final LogEntry entry) {
        if (entry == null) {
            return;
        }
        ensureCapacity();
        ring[(head + size) % ring.length] = entry;
        size++;
    }

    /**
     * Makes room for one more entry: evicts the oldest while at/above the cap (cap &gt; 0), otherwise
     * grows the ring (cap raised, or unbounded mode).
     */
    private void ensureCapacity() {
        if (ring == null) {
            ring = new LogEntry[maxEntries > 0 ? maxEntries : UNBOUNDED_INITIAL_CAPACITY];
            head = 0;
            size = 0;
            return;
        }
        if (maxEntries > 0) {
            while (size >= maxEntries) {
                head = (head + 1) % ring.length;
                size--;
            }
            if (size < ring.length) {
                return;
            }
            growTo(maxEntries);
            return;
        }
        if (size < ring.length) {
            return;
        }
        growTo(ring.length * 2);
    }

    /**
     * Linearizes the ring into a bigger array (head reset to 0).
     */
    private void growTo(final int newCapacity) {
        final LogEntry[] bigger = new LogEntry[newCapacity];
        for (int i = 0; i < size; i++) {
            bigger[i] = ring[(head + i) % ring.length];
        }
        ring = bigger;
        head = 0;
    }

    /**
     * @return ordered snapshot of the entries (oldest first) — the bean property used by the JSON model
     */
    public synchronized List<LogEntry> getEntries() {
        final List<LogEntry> ret = new ArrayList<>(size);
        if (ring != null) {
            for (int i = 0; i < size; i++) {
                ret.add(ring[(head + i) % ring.length]);
            }
        }
        return ret;
    }

    /**
     * Replaces the content (load from JSON); respects {@code maxEntries} (oldest dropped).
     */
    public synchronized void setEntries(final List<LogEntry> entries) {
        clear();
        if (entries != null) {
            for (final LogEntry e : entries) {
                add(e);
            }
        }
    }

    /**
     * @return unmodifiable view of an ordered snapshot of the entries
     */
    public synchronized List<LogEntry> getUnmodifiableEntries() {
        return Collections.unmodifiableList(getEntries());
    }

    public int getMaxEntries() {
        return maxEntries;
    }

    /**
     * Sets the cap; when the current content exceeds it, the oldest entries are dropped (keeps the newest).
     */
    public synchronized void setMaxEntries(final int maxEntries) {
        this.maxEntries = maxEntries;
        if (ring != null && maxEntries > 0 && size > maxEntries) {
            final int drop = size - maxEntries;
            head = (head + drop) % ring.length;
            size = maxEntries;
        }
    }

    public synchronized int size() {
        return size;
    }

    public synchronized void clear() {
        if (ring != null) {
            Arrays.fill(ring, null);
        }
        head = 0;
        size = 0;
    }

}
