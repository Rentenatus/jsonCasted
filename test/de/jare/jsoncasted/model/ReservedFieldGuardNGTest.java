/* <copyright>
 * Copyright (c) 2026, Janusch Rentenatus. This program and the accompanying materials
 * are made available under the terms of the Eclipse Public License v2.0 which
 * accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.jsoncasted.model;

import de.jare.jsoncasted.model.descriptor.JsonFieldDescriptor;
import de.jare.jsoncasted.model.descriptor.JsonTypeDescriptor;
import de.jare.jsoncasted.model.item.JsonClass;
import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertThrows;
import org.testng.annotations.Test;

/**
 * Guard against reserved wood meta terms as model fields: system members
 * ({@code _woodObjectId}, {@code _woodLink}, {@code _woodProviders}, {@code _woodModel},
 * {@code _class}, {@code _woodScript}, {@code _woodDefinitions}, resolver ids) are identity/wiring,
 * never user fields. Enforced both in the model API ({@link JsonClass#add}) and in the model
 * description side ({@link JsonTypeDescriptor#addField}), so externally loaded description files
 * cannot declare them either.
 *
 * @author Janusch Rentenatus
 */
public class ReservedFieldGuardNGTest {

    public static class Sample {
        public String name;
    }

    private JsonClass newClass() {
        return new JsonModel("guardTest").newJsonReflect(Sample.class);
    }

    @Test
    public void modelRejectsReservedFieldNames() {
        final JsonModel model = new JsonModel("guardTest2");
        model.addBasicModel();
        final JsonClass clazz = model.newJsonReflect(Sample.class);
        final JsonType stringType = model.getJsonClass("String");
        assertThrows(IllegalArgumentException.class,
                () -> clazz.addField("_woodObjectId", stringType));
        assertThrows(IllegalArgumentException.class,
                () -> clazz.addField("_woodLink", stringType));
        assertThrows(IllegalArgumentException.class,
                () -> clazz.addField("_woodModel", stringType));
        assertThrows(IllegalArgumentException.class,
                () -> clazz.addField("_class", stringType));
        assertThrows(IllegalArgumentException.class,
                () -> clazz.addCParam("_woodLink", stringType));
        // _woodProviders is a declared field of the project descriptor (WoodProviderBox) - allowed
        clazz.addCParam("_woodProviders", stringType);
        // a normal field still works
        clazz.addField("id", stringType);
        assertEquals(clazz.getField("id").getfName(), "id");
    }

    @Test
    public void modelDescriptionRejectsReservedFieldNames() {
        final JsonTypeDescriptor type = new JsonTypeDescriptor("com.example.Some");
        assertThrows(IllegalArgumentException.class,
                () -> type.addField(new JsonFieldDescriptor("_woodObjectId", "String")));
        assertThrows(IllegalArgumentException.class,
                () -> type.addField(new JsonFieldDescriptor("_woodScript", "String")));
        // a normal description field still works
        type.addField(new JsonFieldDescriptor("name", "String"));
        assertEquals(type.getFields().size(), 1);
    }
}
