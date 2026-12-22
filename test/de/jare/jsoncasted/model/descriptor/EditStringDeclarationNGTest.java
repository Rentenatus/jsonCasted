/* <copyright>
 * Copyright (c) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.jsoncasted.model.descriptor;

import de.jare.debug.JsonDebugLevel;
import de.jare.jsoncasted.io.JsonObjectWriter;
import de.jare.jsoncasted.io.parserservice.JsonParserService;
import de.jare.jsoncasted.lang.JsonResource;
import de.jare.jsoncasted.model.descriptor.def.JsonModelDescriptorDefinition;
import de.jare.jsoncasted.model.item.JsonAnnotation;
import static org.testng.Assert.*;
import org.testng.annotations.Test;

/**
 * Tests of the editString declaration values of the description model itself (annotation concept, decision 13):
 * {@link JsonModelDescriptorDefinition} declares a default display template per descriptor type, so the entries of
 * describedTypes/fields render as readable text (e.g. the typeName) instead of a bare Object row. The templates
 * flow through describeHead into the generated description and survive a parse roundtrip via the raw value
 * adoption.
 *
 * @author Janusch Rentenatus
 */
public class EditStringDeclarationNGTest {

    private static String templateOf(JsonModelDescriptor descriptor, String typeName) {
        final JsonTypeDescriptor type = descriptor.getType(typeName);
        assertNotNull(type, "type in descriptor: " + typeName);
        final JsonAnnotation ann = type.getAnnotation(JsonAnnotation.EDIT_STRING);
        assertNotNull(ann, "editString declaration on " + typeName);
        return ann.getValue();
    }

    /**
     * The self description carries the default templates of the description model types.
     */
    @Test
    public void selfDescriptorCarriesDefaultTemplates() {
        final JsonModelDescriptor descriptor = JsonModelDescriptorDefinition.getInstance().getModel().getOrCreateDescriptor();

        assertEquals(templateOf(descriptor, "de.jare.jsoncasted.model.descriptor.JsonTypeDescriptor"), "Type ${typeName}:${nodeType}");
        assertEquals(templateOf(descriptor, "de.jare.jsoncasted.model.descriptor.JsonFieldDescriptor"), "${fieldName}: ${typeName}");
        assertEquals(templateOf(descriptor, "de.jare.jsoncasted.lang.JsonInstance<de.jare.jsoncasted.model.descriptor.JsonTypeDescriptor>"),
                "map[${size}]", "the describedTypes map type masks the map container with its size");
        assertEquals(templateOf(descriptor, "de.jare.jsoncasted.model.item.JsonAnnotation"), "@${name}");
        assertEquals(templateOf(descriptor, "de.jare.jsoncasted.model.descriptor.JsonModelDescriptor"), "${modelName}");
        assertEquals(templateOf(descriptor, "JsonRepo"), "Repository ${repoName}",
                "the package-tree repo node (repo trees, package-tree.md C5) renders as Repository <repoName>");
    }

    /**
     * The repoName constructor param of the repo type declares @woodHidden in the meta-model: the node
     * label already shows the name ("Repository ${repoName}"), so the field row is hidden in wjj.
     */
    @Test
    public void repoNameDeclaresWoodHidden() {
        final JsonModelDescriptor descriptor = JsonModelDescriptorDefinition.getInstance().getModel().getOrCreateDescriptor();
        final JsonTypeDescriptor repo = descriptor.getType("JsonRepo");
        assertNotNull(repo, "JsonRepo in the meta-model");
        JsonFieldDescriptor repoName = null;
        for (JsonFieldDescriptor p : repo.getConstructorParams()) {
            if ("repoName".equals(p.getFieldName())) {
                repoName = p;
            }
        }
        assertNotNull(repoName, "repoName ctor param");
        assertNotNull(repoName.getAnnotation("woodHidden"),
                "repoName declares @woodHidden - the field row is hidden, the label shows the name");
    }

    /**
     * Roundtrip (write + raw adoption, the same path the editor uses when loading a description file): the
     * generated description carries the templates as "@editString" values and adoptAnnotationValues restores them
     * as declaration values on the type entries.
     */
    @Test
    public void templatesSurviveDescriptionRoundtrip() throws Exception {
        final JsonModelDescriptorDefinition def = JsonModelDescriptorDefinition.getInstance();
        final JsonModelDescriptor descriptor = def.getModel().getOrCreateDescriptor();
        final String json = JsonObjectWriter.writeToString(descriptor, def, def.getRootClass());
        assertTrue(json.contains("\"@editString\""), "the description carries @editString values");
        assertTrue(json.contains("Type ${typeName}:${nodeType}"), "the typeName template is written");

        // reparse the raw tree and adopt the annotation values onto a fresh descriptor (editor load path)
        final JsonResource res = JsonParserService.parse(json, JsonDebugLevel.SIMPLE);
        final JsonModelDescriptor reloaded = def.getModel().getOrCreateDescriptor();
        final int adopted = reloaded.adoptAnnotationValues(res.getRoot());
        assertTrue(adopted >= 4, "at least the four descriptor type templates are adopted: " + adopted);

        assertEquals(templateOf(reloaded, "de.jare.jsoncasted.model.descriptor.JsonTypeDescriptor"), "Type ${typeName}:${nodeType}",
                "the template is adopted back as declaration value");
        assertEquals(templateOf(reloaded, "de.jare.jsoncasted.model.descriptor.JsonFieldDescriptor"), "${fieldName}: ${typeName}");
        assertEquals(templateOf(reloaded, "de.jare.jsoncasted.model.item.JsonAnnotation"), "@${name}");
        assertEquals(templateOf(reloaded, "de.jare.jsoncasted.model.descriptor.JsonModelDescriptor"), "${modelName}");
    }
}
