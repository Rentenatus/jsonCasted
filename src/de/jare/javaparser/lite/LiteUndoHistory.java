/* <copyright>
 * Copyright (c) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.javaparser.lite;

import de.jare.javaparser.lite.merge.LiteNorm;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;

/**
 * Lite-native undo history with member snapshots (requirement
 * docs/requirements/2026-12-22-requirement-sstnode-undo-adapter-lite.md): rewisp runs transactions
 * (begin/commit/rollback) over the lite edit layer — this is the undo-capable counterpart of the
 * diff side ({@code LiteDiffTrees}/{@code LiteThreeWayMerger} already provide 3-way diffs against a
 * base on the lite level; no SstNode embedding needed, jc stays free of jce).
 *
 * <p>Usage: {@link #begin(String)} opens a transaction; before every structural mutation the caller
 * records the affected member via {@link #record(Transaction, String, LiteCompilationUnit, TypeDecl,
 * MemberKind, String)} — the snapshot is a deep copy ({@link LiteCopy}) of the member at its current
 * index, or a null-marker when the member does not exist yet (added by the edit). {@link #commit}
 * moves the transaction to the done stack; {@link #rollback(Transaction)} or {@link #undoLastCommitted()}
 * restores the snapshots in reverse order: a null-marker removes the member again, a copy puts the
 * member back at its recorded index.</p>
 *
 * <p>Member identity uses the merge key scheme ({@link LiteNorm#methodKey}/{@link LiteNorm#fieldKey}/
 * {@link LiteNorm#typeKey}), so snapshots survive renames of unrelated members.</p>
 */
public final class LiteUndoHistory {

    /** Which member list of the owner type is snapshotted. */
    public enum MemberKind {
        FIELD, METHOD, NESTED_TYPE, TYPE
    }

    /**
     * Snapshot of one affected member: {@code copy} is the deep-copied member (null when the member
     * was absent before the edit), {@code index} its position in the owner's list.
     */
    public record MemberSnapshot(String ownerTypeKey, MemberKind kind, String memberKey, int index,
            Object copy) {
    }

    /** One recorded edit inside a transaction. */
    public record Edit(String description, LiteCompilationUnit unit, List<MemberSnapshot> members) {
    }

    /** A transaction: open until {@link #commit}, then undoable via rollback. */
    public record Transaction(String id, List<Edit> edits) {
    }

    private final Deque<Transaction> open = new ArrayDeque<>();
    private final Deque<Transaction> done = new ArrayDeque<>();

    /** Opens a transaction and returns it. */
    public Transaction begin(String id) {
        final Transaction tx = new Transaction(id, new ArrayList<>());
        open.push(tx);
        return tx;
    }

    /**
     * Snapshots the current state of the given member BEFORE the caller mutates it. For
     * {@link MemberKind#TYPE} the owner type itself is snapshotted (unit-level add/remove of types).
     *
     * @return the created edit, added to the transaction
     */
    public Edit record(Transaction tx, String description, LiteCompilationUnit unit, TypeDecl owner,
            MemberKind kind, String memberKey) {
        final String ownerKey = owner == null ? null : LiteNorm.typeKey(owner);
        final MemberSnapshot snap = switch (kind) {
            case FIELD -> snapshotMember(unit, owner, MemberKind.FIELD, memberKey, LiteNorm::fieldKey,
                    f -> LiteCopy.field(f));
            case METHOD -> snapshotMember(unit, owner, MemberKind.METHOD, memberKey, LiteNorm::methodKey,
                    LiteCopy::method);
            case NESTED_TYPE -> snapshotMember(unit, owner, MemberKind.NESTED_TYPE, memberKey,
                    LiteNorm::typeKey, LiteCopy::type);
            case TYPE -> new MemberSnapshot(ownerKey, MemberKind.TYPE, memberKey,
                    indexOf(unit.getTypes(), t -> LiteNorm.typeKey(t).equals(memberKey)),
                    owner == null ? null : LiteCopy.type(owner));
        };
        final Edit edit = new Edit(description, unit, new ArrayList<>(List.of(snap)));
        tx.edits().add(edit);
        return edit;
    }

    /** Commits the transaction: it moves to the done stack and becomes undoable. */
    public void commit(Transaction tx) {
        if (open.remove(tx)) {
            done.push(tx);
        }
    }

    /**
     * Rolls back a transaction (open or committed): removes it from the stacks and restores every
     * recorded member snapshot in reverse edit order. Returns false when the transaction is unknown.
     */
    public boolean rollback(Transaction tx) {
        if (!open.remove(tx) && !done.remove(tx)) {
            return false;
        }
        restoreAll(tx);
        return true;
    }

    /** Undoes the last committed transaction. Returns false when none. */
    public boolean undoLastCommitted() {
        final Transaction tx = done.poll();
        if (tx == null) {
            return false;
        }
        restoreAll(tx);
        return true;
    }

    private static void restoreAll(Transaction tx) {
        final List<Edit> edits = new ArrayList<>(tx.edits());
        for (int i = edits.size() - 1; i >= 0; i--) {
            restore(edits.get(i));
        }
    }

    public List<Transaction> getOpen() {
        return List.copyOf(open);
    }

    public List<Transaction> getCommitted() {
        return List.copyOf(done);
    }

    // ------------------------------------------------------------------

    private interface KeyOf<T> {
        String key(T t);
    }

    private interface CopyOf<T> {
        T copy(T t);
    }

    private static <T> MemberSnapshot snapshotMember(LiteCompilationUnit unit, TypeDecl owner,
            MemberKind kind, String memberKey, KeyOf<T> keyOf, CopyOf<T> copyOf) {
        final List<T> list = memberList(owner, kind);
        final int index = indexOf(list, t -> keyOf.key(t).equals(memberKey));
        final T current = index >= 0 ? list.get(index) : null;
        return new MemberSnapshot(owner == null ? null : LiteNorm.typeKey(owner), kind, memberKey, index,
                current == null ? null : copyOf.copy(current));
    }

    @SuppressWarnings("unchecked")
    private static <T> List<T> memberList(TypeDecl owner, MemberKind kind) {
        if (owner == null) {
            return new ArrayList<>();
        }
        return switch (kind) {
            case FIELD -> (List<T>) owner.getFields();
            case METHOD -> (List<T>) owner.getMethods();
            case NESTED_TYPE -> (List<T>) owner.getNestedTypes();
            case TYPE -> new ArrayList<>(); // handled separately
        };
    }

    private static <T> int indexOf(List<T> list, java.util.function.Predicate<T> pred) {
        for (int i = 0; i < list.size(); i++) {
            if (pred.test(list.get(i))) {
                return i;
            }
        }
        return -1;
    }

    private static void restore(Edit edit) {
        for (int i = edit.members().size() - 1; i >= 0; i--) {
            restore(edit.unit(), edit.members().get(i));
        }
    }

    private static void restore(LiteCompilationUnit unit, MemberSnapshot snap) {
        if (unit == null || snap == null) {
            return;
        }
        if (snap.kind() == MemberKind.TYPE) {
            final int index = indexOf(unit.getTypes(), t -> LiteNorm.typeKey(t).equals(snap.memberKey()));
            if (snap.copy() == null) {
                if (index >= 0) {
                    unit.getTypes().remove(index);
                }
            } else {
                final TypeDecl restored = (TypeDecl) snap.copy();
                if (index >= 0) {
                    unit.getTypes().set(index, restored);
                } else {
                    unit.getTypes().add(Math.min(Math.max(snap.index(), 0), unit.getTypes().size()), restored);
                }
            }
            return;
        }
        final TypeDecl owner = findType(unit, snap.ownerTypeKey());
        if (owner == null) {
            return;
        }
        switch (snap.kind()) {
            case FIELD -> restoreList(owner.getFields(), snap, LiteNorm::fieldKey, f -> (FieldDecl) snap.copy());
            case METHOD -> restoreList(owner.getMethods(), snap, LiteNorm::methodKey, m -> (MethodDecl) snap.copy());
            case NESTED_TYPE -> restoreList(owner.getNestedTypes(), snap, LiteNorm::typeKey, t -> (TypeDecl) snap.copy());
            default -> {
            }
        }
    }

    private static <T> void restoreList(List<T> list, MemberSnapshot snap, KeyOf<T> keyOf,
            java.util.function.Function<T, T> copier) {
        final int index = indexOf(list, t -> keyOf.key(t).equals(snap.memberKey()));
        if (snap.copy() == null) {
            if (index >= 0) {
                list.remove(index);
            }
            return;
        }
        @SuppressWarnings("unchecked")
        final T restored = (T) snap.copy();
        if (index >= 0) {
            list.set(index, restored);
        } else {
            list.add(Math.min(Math.max(snap.index(), 0), list.size()), restored);
        }
    }

    private static TypeDecl findType(LiteCompilationUnit unit, String typeKey) {
        if (unit == null || typeKey == null) {
            return null;
        }
        return findTypeIn(unit.getTypes(), typeKey);
    }

    private static TypeDecl findTypeIn(List<TypeDecl> types, String typeKey) {
        for (TypeDecl t : types) {
            if (LiteNorm.typeKey(t).equals(typeKey)) {
                return t;
            }
            final TypeDecl hit = findTypeIn(t.getNestedTypes(), typeKey);
            if (hit != null) {
                return hit;
            }
        }
        return null;
    }
}
