/* <copyright>
 * Copyright (c) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.jsoncasted.model;

import de.jare.debug.JsonDebugLevel;
import de.jare.jsoncasted.io.JsonObjectWriter;
import de.jare.jsoncasted.io.JsonParser;
import de.jare.jsoncasted.io.convertservice.WoodResolution;
import de.jare.jsoncasted.io.parserservice.JsonParserService;
import de.jare.jsoncasted.item.builder.JsonBuilder;
import de.jare.jsoncasted.lang.JsonResource;
import de.jare.jsoncasted.lang.JsonTerms;
import de.jare.jsoncasted.model.descriptor.JsonFieldDescriptor;
import de.jare.jsoncasted.model.descriptor.JsonModelDescriptor;
import de.jare.jsoncasted.model.descriptor.def.JsonModelDescriptorDefinition;
import de.jare.jsoncasted.model.item.JsonClass;
import de.jare.jsoncasted.model.item.JsonField;
import de.jare.jsoncasted.sst.dsl.DslComparatorDef;
import java.util.List;
import static org.testng.Assert.*;
import org.testng.annotations.Test;

/**
 * Tests of the sortableList field declaration transport (sstnode-konzept.md): {@code JsonField.addComparator(...)}
 * attaches plain data declarations (name + unparsed spec + params) to the field, they flow into the
 * {@link JsonFieldDescriptor} on {@code describe()}, and the {@code comparators} list roundtrips through a
 * description file (generate + parse via {@link JsonModelDescriptorDefinition}).
 *
 * @author Janusch Rentenatus
 */
public class SortableFieldDescriptorNGTest {

    private static JsonRepoModel sortableModel() {
        final JsonRepoModel model = new JsonRepoModel("sortableTest");
        model.addBasicModel();
        final JsonClass repo = model.getOrCreateRepo();
        final JsonField contents = repo.getField("contents");
        contents.addAnnotation(JsonTerms.TERM_ANNOTATION_SORTABLE_LIST);
        contents.addComparator("byNameDesc", "-lower(name)");
        contents.addComparator(new DslComparatorDef("byLower", "lower(${0})").withParam("name"));
        return model;
    }

    /**
     * addComparator attaches the declarations to the field in call order; the spec stays unparsed data.
     */
    @Test
    public void fieldCarriesComparatorDeclarationsInOrder() {
        final JsonField contents = sortableModel().getOrCreateRepo().getField("contents");
        assertEquals(contents.getComparators().size(), 2);
        assertEquals(contents.getComparators().get(0).getName(), "byNameDesc");
        assertEquals(contents.getComparators().get(0).getSpec(), "-lower(name)");
        assertEquals(contents.getComparators().get(1).getName(), "byLower");
        assertEquals(contents.getComparators().get(1).getParams(), List.of("name"));
        assertNotNull(contents.getAnnotation(JsonTerms.TERM_ANNOTATION_SORTABLE_LIST),
                "the field declares the sortableList annotation for the composite whitelist form");
    }

    /**
     * describe() copies the declarations into the field descriptor, next to the annotation declaration.
     */
    @Test
    public void describeCopiesComparatorsIntoFieldDescriptor() {
        final JsonModelDescriptor descriptor = sortableModel().describe();
        final JsonFieldDescriptor fd = descriptor.getType("JsonRepo").getField("contents");
        assertNotNull(fd);
        assertEquals(fd.getComparators().size(), 2);
        assertEquals(fd.getComparator("byNameDesc").getSpec(), "-lower(name)");
        assertEquals(fd.getComparator("byLower").getParams(), List.of("name"));
        assertNull(fd.getComparator("nope"));
        assertNotNull(fd.getAnnotation(JsonTerms.TERM_ANNOTATION_SORTABLE_LIST));
    }

    /**
     * Roundtrip: the descriptor written to JSON and parsed back still carries the comparator declarations - the
     * description model knows DslComparatorDef and the comparators field.
     */
    @Test
    public void comparatorsSurviveDescriptionRoundtrip() throws Exception {
        final JsonModelDescriptor descriptor = sortableModel().describe();
        final JsonModelDescriptorDefinition def = JsonModelDescriptorDefinition.getInstance();
        final String json = JsonObjectWriter.writeToString(descriptor, def, def.getRootClass());
        assertTrue(json.contains("\"comparators\""), "the description carries the comparators list: " + json);
        assertTrue(json.contains("byNameDesc"), "the comparator name is in the description");

        final JsonResource res = JsonParserService.parse(json, JsonDebugLevel.SIMPLE);
        final WoodResolution resolution = JsonParser.parse(res, def.getDescriptor(), def.getRootClass().getcName(), JsonDebugLevel.SIMPLE);
        final Object build = JsonBuilder.buildInstance(def.getModel(), false, resolution.getAnswer());
        final JsonModelDescriptor reloaded = (JsonModelDescriptor) build;

        final JsonFieldDescriptor fd2 = reloaded.getType("JsonRepo").getField("contents");
        assertNotNull(fd2, "contents in the reloaded descriptor");
        assertEquals(fd2.getComparators().size(), 2, "comparators survive the roundtrip");
        assertEquals(fd2.getComparator("byNameDesc").getSpec(), "-lower(name)");
        assertEquals(fd2.getComparator("byLower").getSpec(), "lower(${0})");
        assertEquals(fd2.getComparator("byLower").getParams(), List.of("name"), "params survive the roundtrip");
        assertNotNull(fd2.getAnnotation(JsonTerms.TERM_ANNOTATION_SORTABLE_LIST),
                "the annotation declaration survives too");
    }

    /**
     * The reloaded declaration is usable: toComparator() parses the spec only now.
     */
    @Test
    public void reloadedDeclarationBuildsComparatorOnUse() throws Exception {
        final JsonModelDescriptor descriptor = sortableModel().describe();
        final JsonModelDescriptorDefinition def = JsonModelDescriptorDefinition.getInstance();
        final String json = JsonObjectWriter.writeToString(descriptor, def, def.getRootClass());
        final JsonResource res = JsonParserService.parse(json, JsonDebugLevel.SIMPLE);
        final WoodResolution resolution = JsonParser.parse(res, def.getDescriptor(), def.getRootClass().getcName(), JsonDebugLevel.SIMPLE);
        final JsonModelDescriptor reloaded = (JsonModelDescriptor) JsonBuilder.buildInstance(def.getModel(), false, resolution.getAnswer());

        final DslComparatorDef byLower = reloaded.getType("JsonRepo").getField("contents").getComparator("byLower");
        assertEquals(byLower.toComparator().key(), "lower(name)", "${0} substituted with the param, then parsed");
    }
}
