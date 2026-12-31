/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.log.jul;

import de.jare.log.Log;
import de.jare.log.LogEntry;
import java.util.logging.Level;
import java.util.logging.Logger;
import static org.testng.Assert.*;
import org.testng.annotations.AfterMethod;
import org.testng.annotations.Test;

/**
 * TestNG tests for the JUL bridge: JUL LogRecords land in the Log buffer with logger name as
 * category, mapped severity, scheme level name, formatted message and throwable as detail; entries
 * below the record level are dropped lazily.
 *
 * @author Janusch Rentenatus
 */
public class JulBridgeNGTest {

    private JulLogHandler handler;

    @AfterMethod
    public void tearDown() {
        JulLogHandler.uninstall(handler);
        handler = null;
        final Log log = Log.get();
        log.setConsoleEnabled(false);
        log.reset();
    }

    @Test
    public void testMapSeverity() {
        assertEquals(JulLogHandler.mapSeverity(Level.SEVERE.intValue()), 4);
        assertEquals(JulLogHandler.mapSeverity(Level.WARNING.intValue()), 3);
        assertEquals(JulLogHandler.mapSeverity(Level.INFO.intValue()), 2);
        assertEquals(JulLogHandler.mapSeverity(Level.CONFIG.intValue()), 1);
        assertEquals(JulLogHandler.mapSeverity(Level.FINE.intValue()), 1);
        assertEquals(JulLogHandler.mapSeverity(Level.FINEST.intValue()), 1);
        assertEquals(JulLogHandler.mapSeverity(Level.ALL.intValue()), 0);
    }

    @Test
    public void testJulRecordsLandInLog() {
        final Log log = Log.get();
        log.reset();
        log.setConsoleEnabled(false);
        handler = JulLogHandler.install();

        final Logger jul = Logger.getLogger("de.jare.test.Bridge");
        jul.setLevel(Level.ALL); // let JUL pass everything to the handler; Log does the filtering

        jul.log(Level.WARNING, "low {0} disk", "C:");
        jul.log(Level.SEVERE, "parse failed", new IllegalStateException("boom"));
        jul.log(Level.INFO, "just info");
        jul.log(Level.FINE, "fine detail"); // severity 1 < default min 2 -> dropped

        assertEquals(log.getBuffer().size(), 3);
        final java.util.List<LogEntry> entries = log.getBuffer().getEntries();

        final LogEntry warn = entries.get(0);
        assertEquals(warn.getCategory(), "de.jare.test.Bridge");
        assertEquals(warn.getSeverity(), 3);
        assertEquals(warn.getLevel(), "STEP4");
        assertEquals(warn.getMessage(), "low C: disk"); // MessageFormat applied

        final LogEntry severe = entries.get(1);
        assertEquals(severe.getSeverity(), 4);
        assertEquals(severe.getLevel(), "STEP5");
        assertTrue(severe.getDetail().contains("IllegalStateException: boom"));

        final LogEntry info = entries.get(2);
        assertEquals(info.getSeverity(), 2);
        assertEquals(info.getLevel(), "STEP3");
    }

    @Test
    public void testGlobalLoggerUsesDefaultCategory() {
        final Log log = Log.get();
        log.reset();
        log.setConsoleEnabled(false);
        handler = JulLogHandler.install();
        Logger.getGlobal().log(Level.INFO, "hello global");
        final LogEntry e = JulLogHandler.lastEntryOf(log);
        assertNotNull(e);
        assertEquals(e.getCategory(), Log.DEFAULT_CATEGORY);
        assertEquals(e.getMessage(), "hello global");
    }

}
