/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.log;

import java.io.File;
import java.nio.file.Files;
import static org.testng.Assert.*;
import org.testng.annotations.AfterMethod;
import org.testng.annotations.Test;

/**
 * TestNG tests for the JSON persistence of the log buffer (JsonLogDefinition): string and file
 * round-trips preserve all entry fields (incl. severity/level) and the buffer cap.
 *
 * @author Janusch Rentenatus
 */
public class LogJsonNGTest {

    @AfterMethod
    public void tearDown() {
        final Log log = Log.get();
        log.setConsoleEnabled(false);
        log.reset();
    }

    private LogBuffer filledBuffer() {
        final Log log = Log.get();
        log.reset();
        log.setConsoleEnabled(false);
        log.setDefaultMinSeverity(0); // record everything
        log.info("GEO", "start render area 0,0");
        log.warn("ACT", "picked up", "item=42");
        log.error("GEO", "runner FAILED area 1,1", new RuntimeException("boom"));
        return log.getBuffer();
    }

    @Test
    public void testJsonStringRoundTrip() throws Exception {
        final LogBuffer buf = filledBuffer();
        buf.setMaxEntries(5000);
        final String json = Log.toJsonString(buf);
        assertTrue(json.contains("\"severity\""), "severity persisted: " + json);
        assertTrue(json.contains("\"level\": \"STEP3\"") || json.contains("\"level\":\"STEP3\""), "level name persisted");

        final LogBuffer back = Log.loadJsonString(json);
        assertEquals(back.getMaxEntries(), 5000);
        assertEquals(back.getEntries(), buf.getEntries()); // LogEntry.equals compares all fields
        assertTrue(back.getEntries().get(2).getDetail().contains("RuntimeException: boom"));
    }

    @Test
    public void testJsonFileRoundTrip() throws Exception {
        final LogBuffer buf = filledBuffer();
        final File dir = Files.createTempDirectory("jclog").toFile();
        final File file = new File(dir, "session.json");
        Log.get().saveJson(file);
        assertTrue(file.exists());

        final LogBuffer back = Log.loadJson(file);
        assertEquals(back.getEntries(), buf.getEntries());
        assertEquals(back.size(), 3);
        // entry fields survived
        final LogEntry err = back.getEntries().get(2);
        assertEquals(err.getCategory(), "GEO");
        assertEquals(err.getLevel(), "STEP5");
        assertEquals(err.getSeverity(), 4);
        assertTrue(err.getDetail().contains("RuntimeException"));
    }

}
