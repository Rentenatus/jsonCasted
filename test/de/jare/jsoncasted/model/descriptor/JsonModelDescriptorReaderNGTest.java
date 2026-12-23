/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.jsoncasted.model.descriptor;

import de.jare.jsoncasted.model.JsonModel;
import de.jare.jsoncasted.model.item.JsonClass;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import static org.testng.Assert.*;
import org.testng.annotations.Test;

/**
 * Tests of the jc read rail for model description files ({@link JsonModelDescriptorReader}):
 * a model built in code → {@code describe()} → {@code saveAs(file)} → {@code read(file)} must come
 * back as an equivalent descriptor (model-bound load via the descriptor meta-model, no domain builder
 * step — M1b stays a modeling).
 *
 * @author Janusch Rentenatus
 */
public class JsonModelDescriptorReaderNGTest {

    public static class Demo {
        public String name;
        public int count;
    }

    private static JsonModelDescriptor demoDescriptor() {
        final JsonModel m = new JsonModel("demoModel");
        m.addBasicModel();
        final JsonClass a = m.newJsonReflectIndividually(Demo.class, "de.jare.demo.Demo");
        a.addField("name", m.getJsonClass("String"));
        a.addField("count", m.getJsonClass("Integer"));
        m.setRootNodeCast(a.getcName());
        return m.describe();
    }

    @Test
    public void savedDescriptorReadsBackEquivalent() throws Exception {
        final JsonModelDescriptor original = demoDescriptor();
        final Path tmp = Files.createTempDirectory("desc-reader");
        final Path file = tmp.resolve("demo_model.json");
        original.saveAs(file.toString());

        final JsonModelDescriptor read = JsonModelDescriptorReader.read(file);
        assertEquals(read.getModelName(), original.getModelName());
        assertEquals(read.getRootNodeCast(), original.getRootNodeCast());
        assertNotNull(read.getLastValidation(), "default validator ran on load");

        final JsonTypeDescriptor a = read.getType("de.jare.demo.Demo");
        assertNotNull(a, "type present after roundtrip: " + read.getDescribedTypes());
        assertEquals(a.getAllFields().stream().map(JsonFieldDescriptor::getFieldName).toList(),
                List.of("name", "count"));
        // repo tree was rebuilt from the flat map (package-tree.md C5 normalize)
        assertNotNull(read.getClassesRepo());
        assertTrue(JsonModelDescriptor.repoHasTypes(read.getClassesRepo()));
    }

    @Test
    public void readJsonFromStringWorks() throws Exception {
        final JsonModelDescriptor original = demoDescriptor();
        final Path tmp = Files.createTempDirectory("desc-reader2");
        final Path file = tmp.resolve("demo_model.json");
        original.saveAs(file.toString());
        final String json = Files.readString(file);

        final JsonModelDescriptor read = JsonModelDescriptorReader.readJson(json, "inline");
        assertEquals(read.getModelName(), "demoModel");
        assertNotNull(read.getType("de.jare.demo.Demo"));
    }
}
