/* <copyright>
 * Copyright (c) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.jsoncasted.sst.dsl.def;

import de.jare.jsoncasted.lang.JsonTerms;
import de.jare.jsoncasted.io.JsonCastingLevel;
import de.jare.jsoncasted.io.JsonItemDefinition;
import de.jare.jsoncasted.model.JsonCollectionType;
import de.jare.jsoncasted.model.JsonModel;
import de.jare.jsoncasted.model.item.JsonClass;
import de.jare.jsoncasted.sst.dsl.DslComparatorDef;
import de.jare.jsoncasted.sst.dsl.DslComparatorList;

/**
 * Definition of the comparator registry file format (sstnode.md): a {@link DslComparatorList} root holding
 * {@link DslComparatorDef} entries. Lets a project keep reusable comparator declarations in one JSON file that is
 * parsed like any other modeled file - pure data, no class loading.
 *
 * <p>
 * The same {@code DslComparatorDef} type is also registered inside
 * {@link de.jare.jsoncasted.model.descriptor.def.JsonModelDescriptorDefinition}, so field level
 * {@code comparators} lists roundtrip through description files.</p>
 *
 * @author Janusch Rentenatus
 */
public class DslDescriptorDefinition implements JsonItemDefinition {

    /**
     * Singleton instance.
     */
    public static final DslDescriptorDefinition INSTANCE = new DslDescriptorDefinition();

    /**
     * Returns the singleton instance.
     *
     * @return The singleton DslDescriptorDefinition instance.
     */
    public static DslDescriptorDefinition getInstance() {
        return INSTANCE;
    }

    private final JsonModel model;
    private final JsonClass dslComparatorDef;
    private final JsonClass dslComparatorList;

    /**
     * Constructs the definition and builds its model.
     */
    public DslDescriptorDefinition() {
        model = new JsonModel("DSL Comparator Model");
        model.addBasicModel();

        final JsonClass asString = model.getJsonClass("String");

        dslComparatorDef = model.newJsonReflect(DslComparatorDef.class)
                .withSkippingNulls(true)
                .withSkippingEmpty(true);
        dslComparatorDef.addField(JsonTerms.TERM_NAME, asString, "getName", "setName").withSortKey(10000);
        dslComparatorDef.addField(JsonTerms.TERM_SPEC, asString, "getSpec", "setSpec").withSortKey(11000);
        dslComparatorDef.addField(JsonTerms.TERM_PARAMS, asString, JsonCollectionType.LIST).withSortKey(12000);

        dslComparatorList = model.newJsonReflect(DslComparatorList.class)
                .withSkippingNulls(true)
                .withSkippingEmpty(true);
        dslComparatorList.addField(JsonTerms.TERM_COMPARATORS, dslComparatorDef, JsonCollectionType.LIST);

        model.setRootNodeCast(dslComparatorList.getcName());
    }

    @Override
    public JsonModel getModel() {
        return model;
    }

    /**
     * Returns the JsonClass of {@link DslComparatorDef}.
     *
     * @return the comparator definition type.
     */
    public JsonClass getDslComparatorDef() {
        return dslComparatorDef;
    }

    /**
     * Returns the JsonClass of {@link DslComparatorList} (the root).
     *
     * @return the registry root type.
     */
    public JsonClass getDslComparatorList() {
        return dslComparatorList;
    }

    @Override
    public JsonCastingLevel getCastingLevel() {
        return JsonCastingLevel.NEVER;
    }
}
