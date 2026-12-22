/*
 * Copyright (c) 2026, Janusch Rentenatus. This program and the accompanying materials
 * are made available under the terms of the Eclipse Public License v2.0 which
 * accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 */
package de.jare.javaparser.lite;

import de.jare.javaparser.lite.merge.LiteNorm;
import org.testng.annotations.Test;

import static org.testng.Assert.*;

/**
 * Tests for the lite-native undo history (requirement
 * docs/requirements/2026-12-22-requirement-sstnode-undo-adapter-lite.md): member snapshots before
 * mutation, commit -> undoLastCommitted restores, open transaction -> rollback removes added members
 * and restores mutated ones; 3-way diff against a base stays with LiteThreeWayMerger (covered by
 * MergeEngineNGTest).
 */
public class LiteUndoHistoryNGTest {

    private static final String SRC = """
            package demo;

            public class C {
                private int count = 1;

                public int getCount() {
                    return count;
                }
            }
            """;

    private static LiteCompilationUnit parse() {
        return JavaLiteParserService.parse(SRC);
    }

    @Test
    public void undoRestoresMutatedField() {
        final LiteCompilationUnit unit = parse();
        final TypeDecl c = unit.getTypes().get(0);
        final LiteUndoHistory history = new LiteUndoHistory();
        final LiteUndoHistory.Transaction tx = history.begin("tx1");
        history.record(tx, "rename field", unit, c, LiteUndoHistory.MemberKind.FIELD, "F:count");
        // mutate: rename + change initializer
        final FieldDecl f = c.getFields().get(0);
        f.setName("renamed");
        f.setInitializerRaw("99");
        history.commit(tx);

        assertTrue(history.undoLastCommitted(), "committed tx is undoable");
        final FieldDecl restored = c.getFields().get(0);
        assertEquals(restored.getName(), "count");
        assertEquals(restored.getInitializerRaw(), "1");
        assertTrue(history.getCommitted().isEmpty(), "done stack drained by undo");
    }

    @Test
    public void rollbackRemovesAddedMethodAndRestoresBodyEdit() {
        final LiteCompilationUnit unit = parse();
        final TypeDecl c = unit.getTypes().get(0);
        final LiteUndoHistory history = new LiteUndoHistory();
        final LiteUndoHistory.Transaction tx = history.begin("tx2");
        // snapshot existing method before body edit
        final MethodDecl getter = c.getMethods().get(0);
        history.record(tx, "edit getter body", unit, c, LiteUndoHistory.MemberKind.METHOD,
                LiteNorm.methodKey(getter));
        // build the to-be-added method first so its merge key is known, then snapshot it as ABSENT
        final MethodDecl setter = new MethodDecl();
        setter.setName("setCount");
        setter.setReturnType("void");
        final ParamDecl p = new ParamDecl();
        p.setType("int");
        p.setName("v");
        setter.getParams().add(p);
        history.record(tx, "add setter", unit, c, LiteUndoHistory.MemberKind.METHOD,
                LiteNorm.methodKey(setter));
        // mutate: change body, add new method
        getter.setBodyRaw("return -1;");
        c.getMethods().add(setter);

        assertTrue(history.rollback(tx), "open tx rolls back");
        assertEquals(c.getMethods().size(), 1, "added method removed again");
        assertEquals(c.getMethods().get(0).getBodyRaw().trim(), "return count;", "body restored");
    }

    @Test
    public void typeLevelSnapshotRestoresRemovedType() {
        final LiteCompilationUnit unit = parse();
        final TypeDecl c = unit.getTypes().get(0);
        final LiteUndoHistory history = new LiteUndoHistory();
        final LiteUndoHistory.Transaction tx = history.begin("tx3");
        history.record(tx, "remove type", unit, c, LiteUndoHistory.MemberKind.TYPE, LiteNorm.typeKey(c));
        unit.getTypes().clear();
        assertTrue(unit.getTypes().isEmpty());
        history.commit(tx);

        assertTrue(history.undoLastCommitted());
        assertEquals(unit.getTypes().size(), 1);
        assertEquals(unit.getTypes().get(0).getName(), "C");
        assertEquals(unit.getTypes().get(0).getFields().size(), 1, "deep copy restored members too");
        assertEquals(unit.getTypes().get(0).getMethods().size(), 1);
    }

    @Test
    public void snapshotIsDeepCopyNotAliased() {
        final LiteCompilationUnit unit = parse();
        final TypeDecl c = unit.getTypes().get(0);
        final TypeDecl copy = LiteCopy.type(c);
        copy.getFields().get(0).setName("changed");
        copy.getMethods().get(0).setBodyRaw("changed");
        assertEquals(c.getFields().get(0).getName(), "count", "original field untouched");
        assertEquals(c.getMethods().get(0).getBodyRaw().trim(), "return count;", "original method untouched");
    }

    @Test
    public void unknownTransactionRollbackFails() {
        final LiteUndoHistory history = new LiteUndoHistory();
        assertTrue(history.rollback(history.begin("x")), "open tx is known and rolls back");
        assertFalse(history.undoLastCommitted(), "nothing committed yet");
        assertFalse(history.rollback(new LiteUndoHistory.Transaction("nope", java.util.List.of())),
                "unknown tx rejected");
    }
}
