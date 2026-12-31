/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.log;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import static org.testng.Assert.*;
import org.testng.annotations.AfterMethod;
import org.testng.annotations.Test;

/**
 * TestNG tests for the log core: ring buffer eviction, click sequence, per-category/global level
 * thresholds, console format, and the swappable level scheme.
 *
 * @author Janusch Rentenatus
 */
public class LogCoreNGTest {

    /**
     * Foreign level enum used to prove that the scheme is swappable (stands in for e.g. another
     * project's 6-level LogLevel).
     */
    public enum ForeignLevel {
        LOW(0),
        MID(3),
        HIGH(9);

        private final int value;

        ForeignLevel(final int value) {
            this.value = value;
        }

        public int getValue() {
            return value;
        }
    }

    @AfterMethod
    public void tearDown() {
        final Log log = Log.get();
        log.setLevelScheme(LogLevelScheme.defaultScheme());
        log.setConsoleEnabled(false);
        log.reset();
    }

    private static LogEntry entry(final long seq, final String cat, final int severity, final String msg) {
        return new LogEntry(seq, 1700000000000L + seq, cat, "STEP" + (severity + 1), severity, msg, null);
    }

    @Test
    public void testBufferRingEviction() {
        final LogBuffer buf = new LogBuffer();
        buf.setMaxEntries(5);
        for (int i = 0; i < 8; i++) {
            buf.add(entry(i, "GEO", 2, "m" + i));
        }
        assertEquals(buf.size(), 5);
        final List<LogEntry> entries = buf.getEntries();
        // oldest (0,1,2) evicted, order preserved
        for (int i = 0; i < 5; i++) {
            assertEquals(entries.get(i).getSequence(), 3L + i);
        }
        // shrink the cap: keep the newest
        buf.setMaxEntries(2);
        assertEquals(buf.size(), 2);
        assertEquals(buf.getEntries().get(0).getSequence(), 6L);
        assertEquals(buf.getEntries().get(1).getSequence(), 7L);
        // unbounded mode (maxEntries <= 0)
        buf.setMaxEntries(0);
        for (int i = 0; i < 40; i++) {
            buf.add(entry(100 + i, "GEO", 2, "x" + i));
        }
        assertEquals(buf.size(), 42);
        buf.clear();
        assertEquals(buf.size(), 0);
    }

    @Test
    public void testSequenceAndLevelThresholds() {
        final Log log = Log.get();
        log.reset();
        log.setConsoleEnabled(false);

        // default min = 2 (INFO-equivalent): STEP1/STEP2 dropped, STEP3+ recorded
        // (every log() call consumes a click, even below the record level)
        assertNull(log.log("GENERIC", LogStep.STEP2, "dropped"));
        assertEquals(log.getBuffer().size(), 0);
        final LogEntry e = log.log("GENERIC", LogStep.STEP3, "kept");
        assertNotNull(e);
        assertEquals(e.getSequence(), 1L); // click 0 was consumed by the dropped entry
        assertEquals(log.log("GENERIC", LogStep.STEP4, "next").getSequence(), 2L);
        assertEquals(log.getBuffer().size(), 2);

        // per-category minimum
        log.setMinLevel("GEO", LogStep.STEP1);
        assertTrue(log.isEnabled("GEO", 0));
        assertFalse(log.isEnabled("ACT", 0));
        assertNotNull(log.log("GEO", LogStep.STEP1, "geo trace"));

        // global floor
        log.setGlobalMinSeverity(Log.WARN_SEVERITY);
        assertFalse(log.isEnabled("GEO", 2));
        assertTrue(log.isEnabled("GEO", 3));
        assertNull(log.log("GEO", LogStep.STEP3, "dropped by global floor"));
        assertNotNull(log.log("GEO", LogStep.STEP5, "error kept"));
    }

    @Test
    public void testSchemeSwap() {
        final Log log = Log.get();
        log.reset();
        log.setConsoleEnabled(false);
        log.setDefaultMinSeverity(0); // record everything for this test

        final LogLevelScheme<ForeignLevel> foreign = LogLevelScheme.of(
                ForeignLevel.class, Arrays.asList(ForeignLevel.values()), ForeignLevel::getValue);
        log.setLevelScheme(foreign);
        assertEquals(log.getLevelScheme().type(), ForeignLevel.class);
        assertEquals(log.getLevelScheme().valueByName("HIGH"), 9);
        assertEquals(log.getLevelScheme().valueByName("unknown"), Integer.MIN_VALUE);

        // generic overload resolves through the scheme
        final LogEntry e = log.log("SUPPLY", ForeignLevel.HIGH, "foreign level");
        assertNotNull(e);
        assertEquals(e.getSeverity(), 9);
        assertEquals(e.getLevel(), "HIGH");

        // a LogStep constant does not match the foreign scheme -> rejected
        try {
            log.log("SUPPLY", LogStep.STEP3, "mismatch");
            fail("expected IllegalArgumentException for enum not matching the scheme");
        } catch (IllegalArgumentException expected) {
            // ok
        }

        // back to default scheme: LogStep works again, ForeignLevel is rejected
        log.setLevelScheme(LogLevelScheme.defaultScheme());
        assertNotNull(log.log("GENERIC", LogStep.STEP3, "default again"));
        try {
            log.log("SUPPLY", ForeignLevel.MID, "mismatch");
            fail("expected IllegalArgumentException for enum not matching the scheme");
        } catch (IllegalArgumentException expected) {
            // ok
        }
    }

    @Test
    public void testStaticsWorkUnderForeignScheme() {
        final Log log = Log.get();
        log.reset();
        log.setConsoleEnabled(false);
        log.setDefaultMinSeverity(0); // record everything
        log.setLevelScheme(LogLevelScheme.of(
                ForeignLevel.class, Arrays.asList(ForeignLevel.values()), ForeignLevel::getValue));
        try {
            // convenience statics must NOT throw under a swapped scheme (fixed bands 0..4)
            final LogEntry info = Log.info("X", "hello");
            assertNotNull(info);
            assertEquals(info.getSeverity(), 2);
            // no foreign constant has value 2 -> fallback name
            assertEquals(info.getLevel(), "STEP3");
            final LogEntry err = Log.error("X", "boom", new RuntimeException("x"));
            assertEquals(err.getSeverity(), 4);
            assertTrue(err.getDetail().contains("RuntimeException"));
            // event entries still carry the prefix (shutdown relies on this)
            final LogEntry ev = Log.event("app-close");
            assertEquals(ev.getMessage(), Log.EVENT_PREFIX + "app-close");
            assertEquals(ev.getSeverity(), 2);
            // typed overload still resolves foreign constants
            assertEquals(log.log("X", ForeignLevel.HIGH, "typed").getSeverity(), 9);
            // and still rejects a mismatching enum
            try {
                log.log("X", LogStep.STEP3, "mismatch");
                fail("expected IllegalArgumentException for enum not matching the scheme");
            } catch (IllegalArgumentException expected) {
                // ok
            }
        } finally {
            log.setLevelScheme(LogLevelScheme.defaultScheme());
            log.reset();
        }
    }

    @Test
    public void testSchemeSwapClearsTriggerCache() {
        final Log log = Log.get();
        log.reset();
        log.setConsoleEnabled(false);
        final de.jare.log.def.LogTriggerDef def = new de.jare.log.def.LogTriggerDef(de.jare.log.LogTriggerType.LEVEL);
        def.setCategory("GEO");
        def.setLevel("STEP2");
        log.addMeasureDefinition(new de.jare.log.def.LogMeasureDefinition("m", def, null));
        try {
            final de.jare.log.LogTrigger t1 = def.toTrigger();
            assertEquals(((de.jare.log.trigger.LevelTrigger) t1).getMinSeverity(), 1); // STEP2 under default scheme
            assertSame(def.toTrigger(), t1); // cached

            log.setLevelScheme(LogLevelScheme.of(
                    ForeignLevel.class, Arrays.asList(ForeignLevel.values()), ForeignLevel::getValue));
            final de.jare.log.LogTrigger t2 = def.toTrigger();
            assertNotSame(t2, t1); // cache was cleared by setLevelScheme
            // "STEP2" unknown under the foreign scheme -> default INFO-equivalent
            assertEquals(((de.jare.log.trigger.LevelTrigger) t2).getMinSeverity(), Log.DEFAULT_MIN_SEVERITY);
        } finally {
            log.reset();
        }
    }

    @Test
    public void testFormat() {
        assertEquals(Log.format(entry(0, "GEO", 2, "hello")), "GEO> hello");
        assertEquals(Log.format(entry(1, "ACT", 4, "failed")), "ACT STEP5> failed");
        final LogEntry withDetail = entry(2, "GEO", 4, "boom");
        withDetail.setDetail("java.lang.RuntimeException: x");
        assertEquals(Log.format(withDetail), "GEO STEP5> boom | java.lang.RuntimeException: x");
    }

    @Test
    public void testConcurrentLogging() throws Exception {
        final Log log = Log.get();
        log.reset();
        log.setConsoleEnabled(false);
        log.setDefaultMinSeverity(0); // record everything
        final int threads = 8;
        final int perThread = 500;
        final int total = threads * perThread;
        final ExecutorService pool = Executors.newFixedThreadPool(threads);
        try {
            final List<Future<?>> futures = new ArrayList<>();
            for (int t = 0; t < threads; t++) {
                final String cat = "T" + t;
                futures.add(pool.submit(() -> {
                    for (int i = 0; i < perThread; i++) {
                        Log.info(cat, "m" + i);
                    }
                }));
            }
            for (final Future<?> f : futures) {
                f.get(); // propagate assertion errors / exceptions
            }
        } finally {
            pool.shutdownNow();
        }
        final List<LogEntry> entries = log.getBuffer().getEntries();
        assertEquals(entries.size(), total, "buffer cap " + log.getBuffer().getMaxEntries() + " must exceed " + total);
        final Set<Long> seqs = new HashSet<>();
        for (final LogEntry e : entries) {
            assertTrue(seqs.add(e.getSequence()), "duplicate click sequence " + e.getSequence());
        }
        assertEquals(seqs.size(), total);
        for (long i = 0; i < total; i++) {
            assertTrue(seqs.contains(i), "missing click sequence " + i);
        }
    }

    @Test
    public void testNextSequenceOverflowGuard() {
        final java.util.concurrent.atomic.AtomicLong counter = new java.util.concurrent.atomic.AtomicLong(Long.MAX_VALUE);
        assertEquals(Log.nextSequence(counter), 0L); // overflow guard: reinit to 0 on MAX_VALUE
        assertEquals(counter.get(), 0L);
        assertEquals(Log.nextSequence(counter), 0L); // counting restarts at 0 (counter 0 -> 1)
        assertEquals(Log.nextSequence(counter), 1L);
    }

}
