/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.log;

import de.jare.debug.JsonDebugLevel;
import de.jare.jsoncasted.io.JsonObjectWriter;
import de.jare.jsoncasted.io.JsonParser;
import de.jare.jsoncasted.io.convertservice.WoodResolution;
import de.jare.jsoncasted.item.builder.JsonBuilder;
import de.jare.log.def.JsonLogConfigDefinition;
import de.jare.log.def.LogDebugConfig;
import de.jare.log.def.LogMeasureDefinition;
import de.jare.log.def.LogTriggerDef;
import de.jare.log.trigger.ClickTrigger;
import de.jare.log.trigger.CountTrigger;
import de.jare.log.trigger.EventTrigger;
import de.jare.log.trigger.LevelTrigger;
import de.jare.log.trigger.MaxClickTrigger;
import java.io.File;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.Collections;
import static org.testng.Assert.*;
import org.testng.annotations.AfterMethod;
import org.testng.annotations.Test;

/**
 * TestNG tests for measurements: trigger implementations, the measurement lifecycle (start trigger,
 * end by count, end by maxClick safety net), file output with timestamp prefix, capture below the
 * global record level, shutdown not-save, and the debug config JSON round-trip.
 *
 * @author Janusch Rentenatus
 */
public class LogMeasureNGTest {

    private static LogEntry entry(final long seq, final String cat, final int severity, final String msg) {
        return new LogEntry(seq, 1700000000000L + seq, cat, "STEP" + (severity + 1), severity, msg, null);
    }

    @AfterMethod
    public void tearDown() {
        final Log log = Log.get();
        log.setConsoleEnabled(false);
        log.reset();
    }

    @Test
    public void testTriggerImplementations() {
        assertTrue(new ClickTrigger(5).matches(5, null, null));
        assertTrue(new ClickTrigger(5).matches(6, null, null));
        assertFalse(new ClickTrigger(5).matches(4, null, null));

        final LevelTrigger lt = new LevelTrigger("GEO", 1);
        assertTrue(lt.matches(0, entry(0, "GEO", 1, "x"), null));
        assertTrue(lt.matches(0, entry(0, "GEO", 4, "x"), null));
        assertFalse(lt.matches(0, entry(0, "GEO", 0, "x"), null));
        assertFalse(lt.matches(0, entry(0, "ACT", 1, "x"), null));
        assertFalse(lt.matches(0, null, null));

        final EventTrigger et = new EventTrigger("go");
        assertTrue(et.matches(0, entry(0, Log.DEFAULT_CATEGORY, 2, Log.EVENT_PREFIX + "go"), null));
        assertFalse(et.matches(0, entry(0, Log.DEFAULT_CATEGORY, 2, "other"), null));

        final LogMeasureContext ctx = new LogMeasureContext("m", 10L, 0L);
        assertFalse(new CountTrigger(3).matches(12L, null, ctx)); // 2 since start
        assertTrue(new CountTrigger(3).matches(13L, null, ctx));  // 3 since start
        assertFalse(new CountTrigger(3).matches(99L, null, null));  // no ctx -> never (start-safe)

        assertTrue(new MaxClickTrigger(100).matches(100, null, null));
        assertTrue(new MaxClickTrigger(100).matches(101, null, ctx));
        assertFalse(new MaxClickTrigger(100).matches(99, null, ctx));
    }

    @Test
    public void testMeasureLifecycleEndByCount() throws Exception {
        final Log log = Log.get();
        log.reset();
        log.setConsoleEnabled(false);
        final File dir = Files.createTempDirectory("logmeas").toFile();
        log.setLogDir(dir);
        try {
            log.setMinLevel("GEO", LogStep.STEP2);
            final LogTriggerDef start = new LogTriggerDef(LogTriggerType.LEVEL);
            start.setCategory("GEO");
            start.setLevel("STEP2");
            final LogTriggerDef endCount = new LogTriggerDef(LogTriggerType.COUNT);
            endCount.setCount(3);
            final LogTriggerDef endMax = new LogTriggerDef(LogTriggerType.MAX_CLICK);
            endMax.setMaxClick(1000L);
            log.addMeasureDefinition(new LogMeasureDefinition("runner",
                    start, Arrays.asList(endCount, endMax)));

            assertEquals(log.getMeasurements().size(), 0);
            Log.debug("GEO", "first");   // starts the measurement at click 0
            assertEquals(log.getMeasurements().size(), 1);
            final LogMeasurement m = log.getMeasurements().get(0);
            assertTrue(m.isOpen());
            assertEquals(m.getStartClick(), 0L);
            Log.debug("GEO", "second");  // click 1
            assertTrue(m.isOpen());
            Log.debug("GEO", "third");   // click 2
            Log.debug("GEO", "fourth");  // click 3 -> count 3 since start -> closed
            assertFalse(m.isOpen());
            assertEquals(m.getEndClick(), 3L);

            // file written with timestamp prefix + name
            final File[] files = dir.listFiles((d, n) -> n.endsWith("_runner.json"));
            assertNotNull(files);
            assertEquals(files.length, 1);
            assertTrue(files[0].getName().matches("\\d{8}-\\d{6}_runner\\.json"), files[0].getName());
            // file contains the slice (start..end click) as JSON, loadable via Log.loadJson
            final LogBuffer slice = Log.loadJson(files[0]);
            assertEquals(slice.size(), 4); // clicks 0..3
            assertEquals(slice.getEntries().get(0).getMessage(), "first");
        } finally {
            log.reset();
        }
    }

    @Test
    public void testMeasureMaxClickSafetyNet() throws Exception {
        final Log log = Log.get();
        log.reset();
        log.setConsoleEnabled(false);
        final File dir = Files.createTempDirectory("logmeas2").toFile();
        log.setLogDir(dir);
        try {
            log.setMinLevel("GEO", LogStep.STEP2);
            final LogTriggerDef start = new LogTriggerDef(LogTriggerType.LEVEL);
            start.setCategory("GEO");
            start.setLevel("STEP2");
            // end trigger that never fires (category NOPE is never logged), only the maxClick net
            final LogTriggerDef endNever = new LogTriggerDef(LogTriggerType.LEVEL);
            endNever.setCategory("NOPE");
            endNever.setLevel("STEP1");
            final LogTriggerDef endMax = new LogTriggerDef(LogTriggerType.MAX_CLICK);
            endMax.setMaxClick(2L);
            log.addMeasureDefinition(new LogMeasureDefinition("capped", start,
                    Arrays.asList(endNever, endMax)));

            Log.debug("GEO", "a"); // click 0 -> start
            final LogMeasurement m = log.getMeasurements().get(0);
            assertTrue(m.isOpen());
            Log.debug("GEO", "b"); // click 1
            assertTrue(m.isOpen());
            Log.debug("GEO", "c"); // click 2 -> maxClick reached -> closed despite failing end trigger
            assertFalse(m.isOpen());
            assertEquals(m.getEndClick(), 2L);
            assertEquals(dir.listFiles((d, n) -> n.endsWith("_capped.json")).length, 1);
        } finally {
            log.reset();
        }
    }

    @Test
    public void testEventAndExplicitBeginEnd() throws Exception {
        final Log log = Log.get();
        log.reset();
        log.setConsoleEnabled(false);
        final File dir = Files.createTempDirectory("logmeas3").toFile();
        log.setLogDir(dir);
        try {
            final LogTriggerDef start = new LogTriggerDef(LogTriggerType.EVENT);
            start.setName("go");
            final LogTriggerDef end = new LogTriggerDef(LogTriggerType.EVENT);
            end.setName("stop");
            log.addMeasureDefinition(new LogMeasureDefinition("manual", start,
                    Collections.singletonList(end)));

            Log.event("go");   // click 0 -> start
            assertEquals(log.getMeasurements().size(), 1);
            assertTrue(log.getMeasurements().get(0).isOpen());
            Log.info(Log.DEFAULT_CATEGORY, "noise"); // inside the measurement
            Log.event("stop"); // click 2 -> close
            final LogMeasurement m = log.getMeasurements().get(0);
            assertFalse(m.isOpen());
            assertEquals(m.getStartClick(), 0L);
            assertEquals(m.getEndClick(), 2L);

            // explicit API on a second definition
            final LogTriggerDef start2 = new LogTriggerDef(LogTriggerType.EVENT);
            start2.setName("never-fires");
            log.addMeasureDefinition(new LogMeasureDefinition("explicit", start2, Collections.emptyList()));
            assertNotNull(log.beginMeasure("explicit"));
            assertTrue(log.endMeasure("explicit"));
        } finally {
            log.reset();
        }
    }

    @Test
    public void testGlobalLevelErrorButMeasurementCapturesAll() throws Exception {
        final Log log = Log.get();
        log.reset();
        log.setConsoleEnabled(false);
        final File dir = Files.createTempDirectory("logmeas4").toFile();
        log.setLogDir(dir);
        try {
            log.setGlobalMinSeverity(4); // globally only STEP5 (errors) are recorded
            final LogTriggerDef start = new LogTriggerDef(LogTriggerType.LEVEL);
            start.setCategory("GEO");
            start.setLevel("STEP2"); // starts on a STEP2 entry (below global level!)
            final LogTriggerDef end = new LogTriggerDef(LogTriggerType.COUNT);
            end.setCount(3);
            final LogMeasureDefinition def = new LogMeasureDefinition("all", start, Collections.singletonList(end));
            // captureLevel unset -> capture everything
            log.addMeasureDefinition(def);

            assertNull(Log.debug("GEO", "d1")); // click 0: not recorded (global floor), but starts measurement
            assertNull(Log.info("GEO", "i1"));  // click 1: not recorded
            assertNull(Log.trace("GEO", "t1")); // click 2: not recorded
            assertNull(Log.debug("GEO", "d2")); // click 3: count 3 since start -> close

            assertEquals(log.getBuffer().size(), 0); // global floor: nothing recorded
            final LogMeasurement m = log.getMeasurements().get(0);
            assertFalse(m.isOpen());
            assertEquals(m.getCaptured().size(), 4); // measurement captured ALL entries incl. filtered ones
            assertEquals(m.getCaptured().get(0).getLevel(), "STEP2");
            assertEquals(m.getCaptured().get(2).getLevel(), "STEP1");

            final File[] files = dir.listFiles((d, n) -> n.endsWith("_all.json"));
            assertEquals(files.length, 1);
            assertEquals(Log.loadJson(files[0]).size(), 4);

            // captureLevel respected: new measurement capturing only STEP4+
            log.reset();
            log.setConsoleEnabled(false);
            log.setGlobalMinSeverity(4);
            log.setLogDir(dir);
            final LogMeasureDefinition def2 = new LogMeasureDefinition("warnonly", start,
                    Collections.singletonList(end));
            def2.setCaptureLevel("STEP4");
            log.addMeasureDefinition(def2);
            Log.debug("GEO", "x"); // click 0 -> start, captured? STEP2 < STEP4 -> no
            Log.warn("GEO", "w");  // click 1 -> captured
            Log.error("GEO", "e");  // click 2
            Log.debug("GEO", "y");  // click 3 -> count 3 -> close
            final LogMeasurement m2 = log.getMeasurements().get(0);
            assertEquals(m2.getCaptured().size(), 2); // only warn + error
            assertEquals(m2.getCaptured().get(0).getLevel(), "STEP4");
        } finally {
            log.reset();
        }
    }

    @Test
    public void testShutdownNotSaveClosesOpenMeasurements() throws Exception {
        final Log log = Log.get();
        log.reset();
        log.setConsoleEnabled(false);
        final File dir = Files.createTempDirectory("logmeas5").toFile();
        log.setLogDir(dir);
        try {
            log.setMinLevel("GEO", LogStep.STEP2);
            // measurement whose end event never fires — only the shutdown not-save may close it
            final LogTriggerDef start = new LogTriggerDef(LogTriggerType.LEVEL);
            start.setCategory("GEO");
            start.setLevel("STEP2");
            final LogTriggerDef end = new LogTriggerDef(LogTriggerType.EVENT);
            end.setName("never");
            log.addMeasureDefinition(new LogMeasureDefinition("open-at-close", start,
                    Collections.singletonList(end)));

            Log.debug("GEO", "work"); // click 0 -> measurement starts, stays open
            final LogMeasurement m = log.getMeasurements().get(0);
            assertTrue(m.isOpen());
            assertEquals(dir.listFiles().length, 0);

            log.shutdown(); // not-save: app-close event + force-close + session buffer

            assertFalse(m.isOpen());
            final File[] files = dir.listFiles();
            assertNotNull(files);
            boolean hasMeasureFile = false;
            boolean hasSessionFile = false;
            for (final File f : files) {
                if (f.getName().endsWith("_open-at-close.json")) {
                    hasMeasureFile = true;
                }
                if (f.getName().endsWith("_session.json")) {
                    hasSessionFile = true;
                }
            }
            assertTrue(hasMeasureFile, "measurement file written on shutdown");
            assertTrue(hasSessionFile, "session buffer saved on shutdown");
        } finally {
            log.reset();
        }
    }

    @Test
    public void testConfigJsonRoundTrip() throws Exception {
        final LogTriggerDef start = new LogTriggerDef(LogTriggerType.LEVEL);
        start.setCategory("GEO");
        start.setLevel("STEP2");
        final LogTriggerDef end = new LogTriggerDef(LogTriggerType.COUNT);
        end.setCount(50);
        final LogTriggerDef max = new LogTriggerDef(LogTriggerType.MAX_CLICK);
        max.setMaxClick(5000L);
        final LogMeasureDefinition def = new LogMeasureDefinition("runner-item-area", start, Arrays.asList(end, max));
        def.setCaptureLevel("STEP1");

        final LogDebugConfig cfg = new LogDebugConfig();
        cfg.setLogDir("logs");
        cfg.setMeasures(Collections.singletonList(def));

        final String json = JsonObjectWriter.writeToString(cfg, JsonLogConfigDefinition.INSTANCE);
        assertTrue(json.contains("runner-item-area"), json);
        assertTrue(json.contains("MAX_CLICK") || json.contains("maxClick"), json);

        final WoodResolution reso = JsonParser.parse(json,
                JsonLogConfigDefinition.INSTANCE.getDescriptor(),
                JsonLogConfigDefinition.INSTANCE.getRootClass().getcName(),
                JsonDebugLevel.SIMPLE);
        assertFalse(reso.hasExceptions(), String.valueOf(reso.getUnmodifiableExceptions()));
        final LogDebugConfig back = (LogDebugConfig) JsonBuilder.buildInstance(
                JsonLogConfigDefinition.INSTANCE.getModel(), true, reso.getAnswer());

        assertEquals(back.getLogDir(), "logs");
        assertEquals(back.getMeasures().size(), 1);
        final LogMeasureDefinition m = back.getMeasures().get(0);
        assertEquals(m.getName(), "runner-item-area");
        assertTrue(m.isEnabled());
        assertEquals(m.getCaptureLevel(), "STEP1");
        assertEquals(m.getStart().getType(), LogTriggerType.LEVEL);
        assertEquals(m.getStart().getCategory(), "GEO");
        assertEquals(m.getStart().getLevel(), "STEP2");
        assertEquals(m.getEnd().size(), 2);
        assertEquals(m.getEnd().get(0).getType(), LogTriggerType.COUNT);
        assertEquals(m.getEnd().get(0).getCount(), Integer.valueOf(50));
        assertEquals(m.getEnd().get(1).getType(), LogTriggerType.MAX_CLICK);
        assertEquals(m.getEnd().get(1).getMaxClick(), Long.valueOf(5000L));
        // and the defs build working triggers (cached)
        assertNotNull(m.getStart().toTrigger());
        assertSame(m.getStart().toTrigger(), m.getStart().toTrigger()); // cached, not re-allocated
        assertNotNull(m.getEnd().get(1).toTrigger());
    }

}
