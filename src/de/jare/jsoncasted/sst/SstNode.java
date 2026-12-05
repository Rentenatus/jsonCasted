/* <copyright>
 * Copyright (c) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.jsoncasted.sst;

import de.jare.jsoncasted.diff.DifferableNode;
import de.jare.jsoncasted.lang.JsonNodeType;

/**
 * Common query view ("SST") over both node layers (sstnode-konzept.md): it extends the existing shared read-only
 * projection {@link DifferableNode} (already implemented by {@code JsonNode} on the parse layer in jc and by
 * {@code EditNodeAbstract} on the edit layer in jce), so the tree-walk contract - {@code children()},
 * {@code getMemberKey()}, {@code getLinkTarget()}, {@code getValue()} - is inherited, not duplicated. On top of it
 * this interface adds the typed scalar accessors, the unified {@link JsonNodeType}, and the resolution guards.
 *
 * <p>Both hierarchies implement it directly - no adapter, no second DOM: {@code JsonNode implements SstNode} (jc)
 * and {@code EditNode extends SstNode} (jce, sealed - the compiler forces every node class to answer the
 * contract). Comparators written against {@code SstNode} therefore run on parse nodes and edit nodes alike.</p>
 *
 * <p>Typed scalar accessors pass through from jc: they return {@code null} on type mismatch, never throw. The only
 * throwing method is {@link #requireModelResolved()}, which guards model queries on unresolved edit nodes (hard
 * parse contract).</p>
 *
 * <p>Green/throw rule: a parsed subtree - even in soft parse mode - answers throw-free; an unparsed subtree is
 * simply not used by the caller (e.g. not sorted), checked via {@link #isModelResolved()}.</p>
 *
 * @author Janusch Rentenatus
 */
public interface SstNode extends DifferableNode {

    /**
     * The member key (parse) or property name (edit) of this node.
     *
     * @return the name, may be synthetic for array rows
     */
    default String name() {
        return getMemberKey();
    }

    /**
     * The node type - both layers use {@link JsonNodeType} (STRING/NUMBER/LONG/BOOLEAN/OBJECT/ARRAY).
     *
     * @return the node type, never null
     */
    JsonNodeType nodeType();

    /**
     * The direct child with the given name (object member / field property). Subtree penetration by field path;
     * array rows have synthetic names, so this returns null on arrays. Edit objects skip their annotation children.
     *
     * @param name the child name
     * @return the child, or null when absent
     */
    SstNode child(String name);

    /**
     * Scalar text value, null when not a string scalar.
     *
     * @return the text, or null
     */
    String asText();

    /**
     * Floating-point number value, null when not a NUMBER scalar.
     *
     * @return the number, or null
     */
    Double asNumber();

    /**
     * Integer number value, null when not a LONG scalar.
     *
     * @return the long, or null
     */
    Long asLong();

    /**
     * Boolean value, null when not a BOOLEAN scalar.
     *
     * @return the boolean, or null
     */
    Boolean asBoolean();

    /**
     * Raw string view of any scalar (text, number, boolean), null for object/array nodes. Defaults to the raw
     * value text of {@link DifferableNode#getValue()}.
     *
     * @return the scalar as string, or null
     */
    default String scalarValue() {
        return getValue();
    }

    /**
     * Non-throwing check whether this node's type/field is resolved against the model (parse nodes are always
     * resolved; edit nodes only after the on-the-fly parser assigned them - also in soft parse mode).
     *
     * @return true when the subtree answers model queries correctly
     */
    boolean isModelResolved();

    /**
     * Hard contract guard: throws when this node is not model-resolved. Callers in hard parse mode use this;
     * soft parse callers use {@link #isModelResolved()} and skip unresolved subtrees instead.
     *
     * @throws IllegalStateException when {@link #isModelResolved()} is false
     */
    void requireModelResolved();

    /**
     * Numeric meta value of this node, addressed by name: {@code "size"} = number of children (arrays and
     * objects), {@code "length"} = length of the scalar text, {@code "type"} = ordinal of {@link #nodeType()}.
     * Layers may add their own ({@code "id"} on the edit side = edit id). Unknown names return null.
     *
     * @param name the meta name, e.g. {@code "size"}
     * @return the meta value, or null when unknown/not applicable
     */
    default Long metaNumber(String name) {
        if (name == null) {
            return null;
        }
        switch (name) {
            case "size":
                return (long) children().size();
            case "length": {
                final String s = scalarValue();
                return s != null ? (long) s.length() : null;
            }
            case "type":
                return (long) nodeType().ordinal();
            default:
                return null;
        }
    }

    /**
     * String meta value of this node: {@code "literal"}/{@code "value"}/{@code "key"} = the raw scalar text
     * (for enum scalars the literal). {@code "name"} = the enum constant name - needs the model's
     * permittedValues (literal->name map); the edit side resolves it, the parse side returns null by default.
     *
     * @param name the meta name, e.g. {@code "literal"} or {@code "name"}
     * @return the meta text, or null when unknown/not applicable
     */
    default String metaString(String name) {
        if (name == null) {
            return null;
        }
        switch (name) {
            case "literal":
            case "value":
            case "key":
                return scalarValue();
            default:
                return null;
        }
    }
}
