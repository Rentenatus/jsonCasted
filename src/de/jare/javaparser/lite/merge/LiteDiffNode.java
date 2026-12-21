/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.javaparser.lite.merge;

import de.jare.javaparser.lite.FieldDecl;
import de.jare.javaparser.lite.LiteCompilationUnit;
import de.jare.javaparser.lite.MethodDecl;
import de.jare.javaparser.lite.TypeDecl;
import de.jare.jsoncasted.diff.DifferableNode;
import de.jare.jsoncasted.diff.MerkleHasher;
import de.jare.jsoncasted.diff.NodeKind;

import java.util.ArrayList;
import java.util.List;

/**
 * {@link DifferableNode} adapter over the lite parse tree (open item in jc
 * {@code docs/concepts/lite-parse-model.md} §9): lets the existing jc diff/merge machinery
 * ({@code TreeDiffer}, {@code ThreeWayDiffer}) and — through the JSON projection — the wjj diff view work on
 * Java lite trees. Mapping: unit → OBJECT root; type → OBJECT with member key {@code T:KIND:Name} plus a
 * {@code signature} VALUE child; method → OBJECT with key {@code M:name(params)} plus {@code signature}/{@code body}
 * VALUE children; field/enum constant → OBJECT with key {@code F:name} plus {@code signature}/{@code init}.
 * Signature and body values are whitespace-normalized ({@link LiteNorm#normWs}), so the Merkle hash and the
 * VALUE comparison are whitespace-insensitive — exactly the merge semantics of {@link LiteThreeWayMerger}.
 *
 * @author Janusch Rentenatus
 */
public final class LiteDiffNode implements DifferableNode {

    private final NodeKind kind;
    private final String memberKey;
    private final String castName;
    private final String value;
    private final List<DifferableNode> children;
    private Long hash;

    private LiteDiffNode(NodeKind kind, String memberKey, String castName, String value, List<DifferableNode> children) {
        this.kind = kind;
        this.memberKey = memberKey;
        this.castName = castName;
        this.value = value;
        this.children = children;
    }

    /** wraps a whole compilation unit as the OBJECT root. */
    public static LiteDiffNode wrapUnit(LiteCompilationUnit unit) {
        final List<DifferableNode> types = new ArrayList<>();
        if (unit.getTypes() != null) {
            for (TypeDecl t : unit.getTypes()) {
                if (t != null) {
                    types.add(wrapType(t));
                }
            }
        }
        return new LiteDiffNode(NodeKind.OBJECT, null, "LiteCompilationUnit", null, types);
    }

    private static LiteDiffNode wrapType(TypeDecl t) {
        final List<DifferableNode> children = new ArrayList<>();
        children.add(value("signature", LiteNorm.normWs(LiteNorm.typeSig(t))));
        if (t.getFields() != null) {
            for (FieldDecl f : t.getFields()) {
                if (f != null) {
                    children.add(wrapField(f));
                }
            }
        }
        if (t.getMethods() != null) {
            for (MethodDecl m : t.getMethods()) {
                if (m != null) {
                    children.add(wrapMethod(m));
                }
            }
        }
        if (t.getNestedTypes() != null) {
            for (TypeDecl n : t.getNestedTypes()) {
                if (n != null) {
                    children.add(wrapType(n));
                }
            }
        }
        return new LiteDiffNode(NodeKind.OBJECT, LiteNorm.typeKey(t), "TypeDecl:" + t.getKind(), null, children);
    }

    private static LiteDiffNode wrapMethod(MethodDecl m) {
        final List<DifferableNode> children = new ArrayList<>();
        children.add(value("signature", LiteNorm.normWs(LiteNorm.methodSig(m))));
        children.add(value("body", LiteNorm.normWs(LiteNorm.methodBody(m))));
        return new LiteDiffNode(NodeKind.OBJECT, LiteNorm.methodKey(m), "MethodDecl", null, children);
    }

    private static LiteDiffNode wrapField(FieldDecl f) {
        final List<DifferableNode> children = new ArrayList<>();
        children.add(value("signature", LiteNorm.normWs(LiteNorm.fieldSig(f))));
        children.add(value("init", LiteNorm.normWs(LiteNorm.fieldInit(f))));
        return new LiteDiffNode(NodeKind.OBJECT, LiteNorm.fieldKey(f), "FieldDecl", null, children);
    }

    private static LiteDiffNode value(String memberKey, String text) {
        return new LiteDiffNode(NodeKind.VALUE, memberKey, null, text == null ? "" : text, List.of());
    }

    @Override
    public NodeKind getKind() {
        return kind;
    }

    @Override
    public String getObjektId() {
        return null;
    }

    @Override
    public String getLinkTarget() {
        return null;
    }

    @Override
    public String getMemberKey() {
        return memberKey;
    }

    @Override
    public String getName() {
        return null; // parse-layer semantics: the member key is the position
    }

    @Override
    public String getValue() {
        return value;
    }

    @Override
    public String getValueTag() {
        return kind == NodeKind.VALUE ? "string" : null;
    }

    @Override
    public String getCastName() {
        return castName;
    }

    @Override
    public long getMerkleHash() {
        if (hash == null) {
            hash = MerkleHasher.nodeHash(this);
        }
        return hash;
    }

    @Override
    public List<DifferableNode> children() {
        return children;
    }
}
