/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.javaparser.lite.merge;

import de.jare.javaparser.lite.JavaLiteParserService;
import de.jare.javaparser.lite.LiteCompilationUnit;
import java.util.List;
import static org.testng.Assert.*;
import org.testng.annotations.Test;

/**
 * Tests of the two-way structural lite diff (wjj generator-as-model.md §6.2): member matching by
 * signature key, ADDED/REMOVED/MODIFIED detection, bodies compared whitespace-insensitively.
 *
 * @author Janusch Rentenatus
 */
public class LiteStructuralDiffNGTest {

    private static LiteCompilationUnit parse(String src) {
        return JavaLiteParserService.parse(src);
    }

    private static MemberDiff find(List<MemberDiff> diffs, MemberDiff.ChangeType type, String keyPart) {
        for (MemberDiff d : diffs) {
            if (d.getChangeType() == type && d.getMemberKey().contains(keyPart)) {
                return d;
            }
        }
        return null;
    }

    @Test
    public void identicalTreesProduceNoDiff() {
        final String src = """
                package de.jare.demo;
                public class A {
                    private int count;
                    public int getCount() {
                        return count;
                    }
                }
                """;
        assertTrue(LiteStructuralDiff.diff(parse(src), parse(src)).isEmpty());
    }

    @Test
    public void addedRemovedModifiedMembersAreDetectedBySignature() {
        final String a = """
                package de.jare.demo;
                public class A {
                    public int getCount() {
                        return 1;
                    }
                    public void removed() {
                    }
                    public String name(String prefix) {
                        return prefix;
                    }
                }
                """;
        final String b = """
                package de.jare.demo;
                public class A {
                    public int getCount() {
                        return 2;
                    }
                    public int name(String prefix) {
                        return  prefix;
                    }
                    public void added() {
                    }
                }
                """;
        final List<MemberDiff> diffs = LiteStructuralDiff.diff(parse(a), parse(b));
        assertNotNull(find(diffs, MemberDiff.ChangeType.ADDED, "added"), "added method detected: " + diffs);
        assertNotNull(find(diffs, MemberDiff.ChangeType.REMOVED, "removed"), "removed method detected: " + diffs);
        final MemberDiff sig = find(diffs, MemberDiff.ChangeType.MODIFIED, "name");
        assertNotNull(sig, "return-type change detected as MODIFIED: " + diffs);
        assertEquals(sig.getPart(), MemberDiff.Part.SIGNATURE,
                "return-type change is a signature change, body is whitespace-equal: " + sig);
        // an overload (param count change) is a different member key: REMOVED + ADDED, not MODIFIED
        final String c = b.replace("public int name(String prefix)", "public int name(String prefix, int times)");
        final List<MemberDiff> overload = LiteStructuralDiff.diff(parse(b), parse(c));
        assertNotNull(find(overload, MemberDiff.ChangeType.ADDED, "name(String,int,)"), "overload added: " + overload);
        assertNotNull(find(overload, MemberDiff.ChangeType.REMOVED, "name(String,)"), "overload removed: " + overload);
        final MemberDiff body = find(diffs, MemberDiff.ChangeType.MODIFIED, "getCount");
        assertNotNull(body, "body change detected: " + diffs);
        assertEquals(body.getPart(), MemberDiff.Part.BODY, "only the body changed: " + body);
    }

    @Test
    public void bodyDiffIsWhitespaceInsensitive() {
        final String a = """
                public class A {
                    public int calc(int x) {
                        return x
                            + 1;
                    }
                }
                """;
        final String b = """
                public class A {
                    public int calc(int x) {
                        return x + 1;
                    }
                }
                """;
        assertTrue(LiteStructuralDiff.diff(parse(a), parse(b)).isEmpty(),
                "same body modulo whitespace/tabs/newlines -> no diff");
    }

    @Test
    public void enumConstantsAndFieldsAreMembersToo() {
        final String a = """
                public enum Kind {
                    BASIS,
                    KOMFORT
                }
                """;
        final String b = """
                public enum Kind {
                    BASIS,
                    KOMFORT,
                    PREMIUM
                }
                """;
        final List<MemberDiff> diffs = LiteStructuralDiff.diff(parse(a), parse(b));
        assertNotNull(find(diffs, MemberDiff.ChangeType.ADDED, "PREMIUM"), "enum constant detected as member: " + diffs);
        assertEquals(diffs.size(), 1);
    }
}
