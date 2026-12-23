/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.jsoncasted.gen.engine;

import de.jare.javaparser.lite.merge.MergeConflict;
import de.jare.jsoncasted.gen.OverwriteMode;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import static org.testng.Assert.*;
import org.testng.annotations.Test;

/**
 * Tests of the phase-2 agent hook (wjj generator-as-model.md §6.4 a/b): with
 * {@code agentMerge = true} all non-CRASH_REGION conflicts are marked
 * {@link MergeConflict.Resolution#OPEN} and handed to the {@link MergeAgent} as a
 * {@link MergeAgentRequest}; a parseable agent result is written with status
 * {@link GenRunReport.Status#OK_AGENT} and the sidecar moves to the new ours; null, exceptions and
 * unparseable agent results fall back to the deterministic KEEP_USER merge. Crash regions
 * (CRASH_REGION) are never sent to the agent.
 *
 * @author Janusch Rentenatus
 */
public class MergeAgentNGTest {

    private static final String REL = "de/jare/demo/Calc.java";

    private static final String BASE = """
            package de.jare.demo;
            public class Calc {
                public int basis() {
                    return 1;
                }
            }
            """;

    /** gen changed the body of basis -> BOTH_CHANGED conflict with the user's body. */
    private static final String OURS = """
            package de.jare.demo;
            public class Calc {
                public int basis() {
                    return 99;
                }
            }
            """;

    private static final String THEIRS = """
            package de.jare.demo;
            public class Calc {
                public int basis() {
                    return 7; // user edit
                }
            }
            """;

    /** parseable COMBINE result of the mock agent. */
    private static final String AGENT_TEXT = """
            package de.jare.demo;
            public class Calc {
                public int basis() {
                    return 99; // gen value, user comment kept
                }
            }
            """;

    /** user file with a type-level crash region (Broken) next to a clean conflict-free Calc. */
    private static final String THEIRS_BROKEN = """
            package de.jare.demo;
            public class Calc {
                public int basis() {
                    return 1;
                }
            }
            class Broken {
                public int broken( {
                    return 5;
                }
            }
            """;

    private static final String OURS_BROKEN = """
            package de.jare.demo;
            public class Calc {
                public int basis() {
                    return 1;
                }
                public int premium() {
                    return 2;
                }
            }
            class Broken {
                public int broken() {
                    return 5;
                }
            }
            """;

    private static final String BASE_BROKEN = OURS_BROKEN;

    static class MockAgent implements MergeAgent {
        int calls;
        MergeAgentRequest last;
        String result;
        GenException error;

        @Override
        public String resolveOpenConflicts(MergeAgentRequest request) throws GenException {
            calls++;
            last = request;
            if (error != null) {
                throw error;
            }
            return result;
        }
    }

    private static Path[] dirs(Path tmp) throws Exception {
        final Path root = Files.createDirectories(tmp.resolve("src-gen"));
        final Path sidecar = Files.createDirectories(tmp.resolve(".gen"));
        return new Path[]{root, sidecar};
    }

    private static void write(Path p, String content) throws Exception {
        Files.createDirectories(p.getParent());
        Files.writeString(p, content, StandardCharsets.UTF_8);
    }

    private static GenArtifact mergeArtifact(String content) {
        return new GenArtifact(REL, content, OverwriteMode.MERGE);
    }

    private static GenRunReport.FileReport onlyReport(GenRunReport report) {
        assertEquals(report.getFiles().size(), 1);
        return report.getFiles().get(0);
    }

    @Test
    public void agentMergeFalse_agentNotCalled_deterministicKeepUser() throws Exception {
        final Path tmp = Files.createTempDirectory("mergeagent1");
        final Path[] d = dirs(tmp);
        write(d[0].resolve(REL), THEIRS);
        write(d[1].resolve(REL + MergeEngine.BASE_SUFFIX), BASE);
        final MockAgent agent = new MockAgent();
        agent.result = AGENT_TEXT;

        final GenRunReport report = MergeEngine.merge(List.of(mergeArtifact(OURS)), d[0].toFile(), d[1].toFile(),
                StandardCharsets.UTF_8, false, agent);

        assertEquals(agent.calls, 0, "agentMerge=false must never call the agent");
        final GenRunReport.FileReport f = onlyReport(report);
        assertEquals(f.getStatus(), GenRunReport.Status.OK);
        assertFalse(f.getConflicts().isEmpty(), "the BOTH_CHANGED conflict is reported");
        final String written = Files.readString(d[0].resolve(REL), StandardCharsets.UTF_8);
        assertTrue(written.contains("return 7"), "deterministic KEEP_USER keeps the user body: " + written);
        assertEquals(Files.readString(d[1].resolve(REL + MergeEngine.BASE_SUFFIX), StandardCharsets.UTF_8), OURS,
                "sidecar moves to the new ours");
    }

    @Test
    public void agentMergeTrue_parseableAgentResultWrittenAsOkAgent() throws Exception {
        final Path tmp = Files.createTempDirectory("mergeagent2");
        final Path[] d = dirs(tmp);
        write(d[0].resolve(REL), THEIRS);
        write(d[1].resolve(REL + MergeEngine.BASE_SUFFIX), BASE);
        final MockAgent agent = new MockAgent();
        agent.result = AGENT_TEXT;

        final GenRunReport report = MergeEngine.merge(List.of(mergeArtifact(OURS)), d[0].toFile(), d[1].toFile(),
                StandardCharsets.UTF_8, true, agent);

        assertEquals(agent.calls, 1, "exactly one agent call per file with OPEN conflicts");
        assertEquals(agent.last.relativePath(), REL);
        assertEquals(agent.last.baseText(), BASE);
        assertEquals(agent.last.oursText(), OURS);
        assertEquals(agent.last.theirsText(), THEIRS);
        assertFalse(agent.last.openConflicts().isEmpty());
        for (MergeConflict c : agent.last.openConflicts()) {
            assertEquals(c.getResolution(), MergeConflict.Resolution.OPEN);
            assertNotEquals(c.getRule(), MergeConflict.Rule.CRASH_REGION, "crash regions are never agent-decided");
        }
        final GenRunReport.FileReport f = onlyReport(report);
        assertEquals(f.getStatus(), GenRunReport.Status.OK_AGENT);
        assertTrue(f.getNote().contains("merge agent"), "note records the agent: " + f.getNote());
        assertEquals(Files.readString(d[0].resolve(REL), StandardCharsets.UTF_8), AGENT_TEXT,
                "the verified agent result is written verbatim");
        assertEquals(Files.readString(d[1].resolve(REL + MergeEngine.BASE_SUFFIX), StandardCharsets.UTF_8), OURS,
                "sidecar updated to the new ours only after the successful write");
    }

    @Test
    public void unparseableAgentResult_fallsBackToDeterministic() throws Exception {
        final Path tmp = Files.createTempDirectory("mergeagent3");
        final Path[] d = dirs(tmp);
        write(d[0].resolve(REL), THEIRS);
        write(d[1].resolve(REL + MergeEngine.BASE_SUFFIX), BASE);
        final MockAgent agent = new MockAgent();
        agent.result = "class {"; // unparseable at unit level

        final GenRunReport report = MergeEngine.merge(List.of(mergeArtifact(OURS)), d[0].toFile(), d[1].toFile(),
                StandardCharsets.UTF_8, true, agent);

        assertEquals(agent.calls, 1);
        final GenRunReport.FileReport f = onlyReport(report);
        assertEquals(f.getStatus(), GenRunReport.Status.OK, "unparseable agent result must not be written");
        assertTrue(f.getNote().contains("unparseable"), f.getNote());
        assertTrue(Files.readString(d[0].resolve(REL), StandardCharsets.UTF_8).contains("return 7"),
                "deterministic KEEP_USER result stays");
    }

    @Test
    public void decliningOrFailingAgent_fallsBackToDeterministic() throws Exception {
        // null result = decline
        Path tmp = Files.createTempDirectory("mergeagent4");
        Path[] d = dirs(tmp);
        write(d[0].resolve(REL), THEIRS);
        write(d[1].resolve(REL + MergeEngine.BASE_SUFFIX), BASE);
        MockAgent agent = new MockAgent();
        agent.result = null;
        GenRunReport report = MergeEngine.merge(List.of(mergeArtifact(OURS)), d[0].toFile(), d[1].toFile(),
                StandardCharsets.UTF_8, true, agent);
        assertEquals(agent.calls, 1);
        assertEquals(onlyReport(report).getStatus(), GenRunReport.Status.OK);
        assertTrue(onlyReport(report).getNote().contains("declined"), onlyReport(report).getNote());
        assertTrue(Files.readString(d[0].resolve(REL), StandardCharsets.UTF_8).contains("return 7"));

        // exception = fail
        tmp = Files.createTempDirectory("mergeagent5");
        d = dirs(tmp);
        write(d[0].resolve(REL), THEIRS);
        write(d[1].resolve(REL + MergeEngine.BASE_SUFFIX), BASE);
        agent = new MockAgent();
        agent.error = new GenException("boom");
        report = MergeEngine.merge(List.of(mergeArtifact(OURS)), d[0].toFile(), d[1].toFile(),
                StandardCharsets.UTF_8, true, agent);
        assertEquals(agent.calls, 1);
        assertEquals(onlyReport(report).getStatus(), GenRunReport.Status.OK);
        assertTrue(onlyReport(report).getNote().contains("failed"), onlyReport(report).getNote());
        assertTrue(Files.readString(d[0].resolve(REL), StandardCharsets.UTF_8).contains("return 7"));
    }

    @Test
    public void crashRegionConflictsAreNeverSentToAgent() throws Exception {
        final Path tmp = Files.createTempDirectory("mergeagent6");
        final Path[] d = dirs(tmp);
        write(d[0].resolve(REL), THEIRS_BROKEN);
        write(d[1].resolve(REL + MergeEngine.BASE_SUFFIX), BASE_BROKEN);
        final MockAgent agent = new MockAgent();
        agent.result = AGENT_TEXT;

        final GenRunReport report = MergeEngine.merge(List.of(mergeArtifact(OURS_BROKEN)), d[0].toFile(), d[1].toFile(),
                StandardCharsets.UTF_8, true, agent);

        final GenRunReport.FileReport f = onlyReport(report);
        assertFalse(f.getConflicts().isEmpty(), "the crash region is reported");
        assertTrue(f.getConflicts().stream().allMatch(s -> s.contains("CRASH_REGION")),
                "only CRASH_REGION conflicts here: " + f.getConflicts());
        assertEquals(agent.calls, 0, "with only CRASH_REGION conflicts the agent is not called");
        assertEquals(f.getStatus(), GenRunReport.Status.OK);
    }

    @Test
    public void registeredDefaultAgentIsUsedWhenNoExplicitAgentPassed() throws Exception {
        final Path tmp = Files.createTempDirectory("mergeagent7");
        final Path[] d = dirs(tmp);
        write(d[0].resolve(REL), THEIRS);
        write(d[1].resolve(REL + MergeEngine.BASE_SUFFIX), BASE);
        final MockAgent agent = new MockAgent();
        agent.result = AGENT_TEXT;
        MergeEngine.setMergeAgent(agent);
        try {
            final GenRunReport report = MergeEngine.merge(List.of(mergeArtifact(OURS)), d[0].toFile(), d[1].toFile(),
                    StandardCharsets.UTF_8, true, null);
            assertEquals(agent.calls, 1, "the registered default agent is used");
            assertEquals(onlyReport(report).getStatus(), GenRunReport.Status.OK_AGENT);
        } finally {
            MergeEngine.setMergeAgent(null);
        }
    }
}
