/*
 * Copyright (c) 2026, Janusch Rentenatus. This program and the accompanying materials
 * are made available under the terms of the Eclipse Public License v2.0 which
 * accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 */
package de.jare.jsoncasted.sst;

import de.jare.debug.JsonDebugLevel;
import de.jare.jsoncasted.io.parserservice.JsonParserService;
import de.jare.jsoncasted.lang.JsonNodeType;
import de.jare.jsoncasted.lang.JsonResource;
import static org.testng.Assert.*;
import org.testng.annotations.Test;

/**
 * Tests for the parse side of the common node view (sstnode-konzept.md): {@link de.jare.jsoncasted.lang.JsonNode}
 * implements {@link SstNode} directly - typed scalar accessors pass through with null-on-mismatch, child/children
 * navigate the subtree, parse nodes are always model-resolved.
 *
 * @author Janusch Rentenatus
 */
public class SstNodeNGTest {

    private static final String JSON = "{\n"
            + "  \"s\": \"txt\",\n"
            + "  \"n\": 1.5,\n"
            + "  \"l\": 7,\n"
            + "  \"b\": true,\n"
            + "  \"o\": {\"x\": 2, \"y\": \"inner\"},\n"
            + "  \"arr\": [1, 2]\n"
            + "}\n";

    private static SstNode parseRoot() throws Exception {
        final JsonResource res = JsonParserService.parse(JSON, JsonDebugLevel.SIMPLE);
        assertNotNull(res);
        return res.getRoot();
    }

    /**
     * Typed scalar accessors pass through; null on type mismatch, never throwing.
     */
    @Test
    public void typedScalarAccessorsPassThrough() throws Exception {
        final SstNode root = parseRoot();

        assertEquals(root.child("s").asText(), "txt");
        assertNull(root.child("s").asNumber(), "string node has no number");
        assertEquals(root.child("n").asNumber(), 1.5);
        assertNull(root.child("n").asText(), "number node has no text");
        assertEquals(root.child("l").asLong(), Long.valueOf(7L));
        assertEquals(root.child("b").asBoolean(), Boolean.TRUE);
        assertNull(root.child("b").asLong());
    }

    /**
     * scalarValue() is the raw string view of any scalar; null for object/array.
     */
    @Test
    public void scalarValueIsRawStringView() throws Exception {
        final SstNode root = parseRoot();

        assertEquals(root.child("s").scalarValue(), "txt");
        assertEquals(root.child("n").scalarValue(), "1.5");
        assertEquals(root.child("l").scalarValue(), "7");
        assertEquals(root.child("b").scalarValue(), "true");
        assertNull(root.child("o").scalarValue(), "object has no scalar");
        assertNull(root.child("arr").scalarValue(), "array has no scalar");
    }

    /**
     * child()/children()/nodeType() penetrate the subtree like reflection over nodes.
     */
    @Test
    public void childAndChildrenNavigateSubtree() throws Exception {
        final SstNode root = parseRoot();

        assertEquals(root.nodeType(), JsonNodeType.OBJECT);
        assertEquals(root.children().size(), 6);
        assertEquals(root.name() == null || root.name().isEmpty(), true, "root has no member key");

        final SstNode o = root.child("o");
        assertNotNull(o);
        assertEquals(o.nodeType(), JsonNodeType.OBJECT);
        assertEquals(o.child("x").asLong(), Long.valueOf(2L));
        assertEquals(o.child("y").asText(), "inner");
        assertNull(o.child("missing"));

        final SstNode arr = root.child("arr");
        assertEquals(arr.nodeType(), JsonNodeType.ARRAY);
        assertEquals(arr.children().size(), 2);
        assertEquals(((SstNode) arr.children().get(0)).asLong(), Long.valueOf(1L));
        assertNull(arr.child("x"), "array rows have synthetic names - child(name) is null");
    }

    /**
     * Parse nodes are always model-resolved: guard is a no-op, require does not throw.
     */
    @Test
    public void parseNodesAreAlwaysResolved() throws Exception {
        final SstNode root = parseRoot();
        assertTrue(root.isModelResolved());
        assertTrue(root.child("o").isModelResolved());
        root.requireModelResolved(); // must not throw
        root.child("arr").requireModelResolved(); // must not throw
    }
}
