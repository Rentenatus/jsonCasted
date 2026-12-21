/* <copyright>
 * Copyright (C) 2022 Janusch Rentenatus & Thomas Weber 
 * Copyright (c) 2025, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.jsoncasted.model.descriptor.def;

import de.jare.jsoncasted.lang.JsonTerms;
import de.jare.jsoncasted.io.JsonCastingLevel;
import de.jare.jsoncasted.io.JsonItemDefinition;
import de.jare.jsoncasted.lang.JsonInstance;
import de.jare.jsoncasted.lang.JsonNodeType;
import de.jare.jsoncasted.model.FieldKind;
import de.jare.jsoncasted.model.JsonCollectionType;
import de.jare.jsoncasted.model.JsonModel;
import de.jare.jsoncasted.model.JsonRepo;
import de.jare.jsoncasted.model.JsonTypeOrigin;
import de.jare.jsoncasted.model.JsonTypeVisibility;
import de.jare.jsoncasted.model.descriptor.JsonFieldDescriptor;
import de.jare.jsoncasted.model.descriptor.JsonFieldTypeNote;
import de.jare.jsoncasted.model.descriptor.JsonModelDescriptor;
import de.jare.jsoncasted.model.descriptor.JsonTypeDescriptor;
import de.jare.jsoncasted.model.item.JsonAnnotation;
import de.jare.jsoncasted.model.item.JsonClass;
import de.jare.jsoncasted.model.item.JsonInter;
import de.jare.jsoncasted.model.item.JsonMap;
import de.jare.jsoncasted.sst.dsl.DslComparatorDef;

/**
 * Definition of the JSON model descriptor structure. This class defines the structure of a JSON model descriptor,
 * including its types, fields, and relationships. It provides a singleton instance for accessing the model descriptor
 * definition.
 *
 * The description of this model is a description description. It is a meta-model that describes how to describe models
 * in JSON format.
 *
 * @author Janusch Rentenatus
 */
public class JsonModelDescriptorDefinition implements JsonItemDefinition {

    public static final JsonModelDescriptorDefinition INSTANCE = new JsonModelDescriptorDefinition();

    public static JsonModelDescriptorDefinition getInstance() {
        return INSTANCE;
    }

    private final JsonModel model;
    private final JsonClass descriptType;
    private final JsonClass descriptField;
    private final JsonClass descriptAnnotation;
    private final JsonClass descriptModel;

    public JsonModelDescriptorDefinition() {
        model = new JsonModel("Full Model");
        model.addBasicModel();

        final JsonClass asString = model.getJsonClass("String");
        final JsonClass asBoolean = model.getJsonClass("Boolean");
        final JsonClass asInteger = model.getJsonClass("Integer");

        //JsonMap stringMap = model.newRawJsonMapIndividually((new JsonInstance<String>()).getClass(), (String) null, asString);
        JsonClass collectionTypeEnum = model.newJsonEnumByName(JsonCollectionType.class);
        JsonClass nodeTypeEnum = model.newJsonEnumByName(JsonNodeType.class);
        JsonClass visibilityEnum = model.newJsonEnumByName(JsonTypeVisibility.class, JsonTypeVisibility.VALUES);
        JsonClass originEnum = model.newJsonEnumByName(JsonTypeOrigin.class, JsonTypeOrigin.VALUES);
        // field kind is persisted (was transient before): a bundle running from a file-based model description
        // must round-trip DEFINITIONAL/REFERENCE/... of its fields, otherwise a rebuilt JsonModel falls back to
        // constructor defaults and the writer would inline instead of link (duplicate _woodObjectId risk).
        JsonClass kindEnum = model.newJsonEnumByName(FieldKind.class, FieldKind.VALUES);

        JsonClass descriptTypeNote = model.newJsonReflect(JsonFieldTypeNote.class);
        descriptTypeNote.addCParam(JsonTerms.TERM_TYPE_NAME, asString).withSortKey(11000);
        descriptTypeNote.addCParam(JsonTerms.TERM_COLLECTION_TYPE, collectionTypeEnum).withSortKey(12000);
        // collection sharing policies are persisted too (were transient before): on load they fell back to the
        // Java defaults (sameCollection=true, equalsCollection=false), losing an explicit sameCollection=false.
        descriptTypeNote.addField(JsonTerms.TERM_SAME_COLLECTION, asBoolean, "isSameCollection", "setSameCollection").withSortKey(12500);
        descriptTypeNote.addField(JsonTerms.TERM_EQUALS_COLLECTION, asBoolean, "isEqualsCollection", "setEqualsCollection").withSortKey(12600);

        descriptField = model.newJsonReflect(JsonFieldDescriptor.class, descriptTypeNote)
                .withSkippingNulls(true)
                .withSkippingEmpty(true);
        descriptField.addCParam(JsonTerms.TERM_FIELD_NAME, asString).withSortKey(10000);
        descriptField.addCParam(JsonTerms.TERM_REQUIRED, asBoolean).withSortKey(13000);
        descriptField.addCParam(JsonTerms.TERM_CONSTRUCTOR_PARAM, asBoolean).withSortKey(14000);
        descriptField.addCParam(JsonTerms.TERM_GETTER, asString).withSortKey(15000);
        descriptField.addCParam(JsonTerms.TERM_SETTER, asString).withSortKey(16000);
        descriptField.addField(JsonTerms.TERM_KIND, kindEnum, "getKind", "setKind").withSortKey(16500);
        descriptField.addField(JsonTerms.TERM_SORT_KEY, asInteger, "getSortKey", "setSortKey").withSortKey(17000);
        // editString display templates (annotation concept): every field entry renders as "fieldName: typeName"
        // in the tree instead of a bare Object row.
        descriptField.addAnnotation(JsonAnnotation.editString("${fieldName}: ${typeName}"));

        // sortableList concept (sstnode.md): a collection field can declare named comparators as plain
        // data (DslComparatorDef: name + unparsed DSL spec + params), so description files carry them and the
        // editor offers them for sorting. Same registration as in DslDescriptorDefinition.
        JsonClass dslComparatorDef = model.newJsonReflect(DslComparatorDef.class)
                .withSkippingNulls(true)
                .withSkippingEmpty(true);
        dslComparatorDef.addField(JsonTerms.TERM_NAME, asString, "getName", "setName").withSortKey(10000);
        dslComparatorDef.addField(JsonTerms.TERM_SPEC, asString, "getSpec", "setSpec").withSortKey(11000);
        dslComparatorDef.addField(JsonTerms.TERM_PARAMS, asString, JsonCollectionType.LIST).withSortKey(12000);
        descriptField.addField(JsonTerms.TERM_COMPARATORS, dslComparatorDef, JsonCollectionType.LIST).withSortKey(18000);

        descriptAnnotation = model.newJsonReflect(JsonAnnotation.class)
                .withSkippingNulls(true)
                .withSkippingEmpty(true);
        descriptAnnotation.addCParam(JsonTerms.TERM_NAME, asString).withSortKey(10000);
        descriptAnnotation.addAnnotation(JsonAnnotation.editString("@${name}"));
        descriptField.addField(JsonTerms.TERM_ANNOTATIONS, descriptAnnotation, JsonCollectionType.LIST);

        descriptType = model.newJsonReflect(JsonTypeDescriptor.class)
                .withSkippingNulls(true)
                .withSkippingEmpty(true);
        descriptType.addCParam(JsonTerms.TERM_TYPE_NAME, asString);
        descriptType.addField(JsonTerms.TERM_IMPLEMENTORS, descriptType, JsonCollectionType.LIST)
                .makeAsReference();
        descriptType.addField(JsonTerms.TERM_CONSTRUCTOR_PARAMS, descriptField, JsonCollectionType.LIST);
        descriptType.addField(JsonTerms.TERM_FIELDS, descriptField, JsonCollectionType.LIST);
        descriptType.addField(JsonTerms.TERM_NODE_TYPE, nodeTypeEnum, "getNodeType", "withNodeType");
        descriptType.addField(JsonTerms.TERM_SKIPPING_NULLS, asBoolean, "isSkippingNulls", "withSkippingNulls");
        descriptType.addField(JsonTerms.TERM_PRIMITIVE, asBoolean, "isPrimitive", "withPrimitive");
        descriptType.addField(JsonTerms.TERM_REFLECTIVE, asBoolean, "isReflective", "withReflective");
        descriptType.addField(JsonTerms.TERM_MAPPING_ALL_FIELDS, descriptTypeNote)
                .makeAsDefinitional();
        descriptType.addField(JsonTerms.TERM_PARENT, descriptType)
                .makeAsReference();
        descriptType.addField(JsonTerms.TERM_ANNOTATIONS, descriptAnnotation, JsonCollectionType.LIST);
        // visibility (dependent-models.md §3): PUBLIC types are exportable/referenceable and their instances get a
        // wood id at birth. Default PROTECTED stays null and is skipped (withSkippingNulls), so existing
        // description files only carry the field when a type is explicitly PUBLIC.
        descriptType.addField(JsonTerms.TERM_VISIBILITY, visibilityEnum, "getVisibility", "withVisibility");
        // origin key (dependent-models.md §11, Clone-at-Import): OWN is the null default and is not written;
        // EXTERNAL/DEEP_EXTERNAL mark cloned types of an imported model in the description file.
        descriptType.addField(JsonTerms.TERM_ORIGIN, originEnum, "getOrigin", "withOrigin");
        // permittedValues (free enums): literal -> name map of an enum type, plain data without a Java enum
        // class. Empty for non-enum types and skipped (withSkippingEmpty), so only enum entries carry the field.
        JsonMap permittedValuesMap = model.newRawJsonMapIndividually(JsonInstance.class, (String) null, asString);
        descriptType.addField(JsonTerms.TERM_PERMITTED_VALUES, permittedValuesMap, "getPermittedValues", "withPermittedValues");
        // editString (annotation concept): a declared object annotation of every type entry, so description files
        // can carry the display template of the described type as "@editString": ["${name}"]. The model editor
        // shows the annotation row automatically; the runtime adoption runs JsonModelDescriptor.adoptAnnotationValues.
        // The declaration value is the default template of the description model itself: a type entry of
        // describedTypes renders as "Type <typeName>:<nodeType>" instead of a bare Object row.
        descriptType.addAnnotation(JsonAnnotation.editString("Type ${typeName}:${nodeType}"));

        JsonMap typeMap = model.newRawJsonMapIndividually((new JsonInstance<JsonTypeDescriptor>()).getClass(), (String) null, descriptType);
        JsonMap modeldMap = model.newRawJsonMapIndividually((new JsonInstance<JsonModelDescriptor>()).getClass(), (String) null, descriptField);
        // the maps themselves render as "map[<size>]" instead of a bare Object row (meta param ${size})
        typeMap.addAnnotation(JsonAnnotation.editString("map[${size}]"));
        modeldMap.addAnnotation(JsonAnnotation.editString("map[${size}]"));
        descriptModel = model.newJsonReflect(JsonModelDescriptor.class)
                .withSkippingNulls(true);
        descriptModel.addCParam(JsonTerms.TERM_MODEL_NAME, asString);
        // NOT definitional: with package-tree C5 the own types live in the four repo trees (whose
        // contents/subRepos stay definitional). A second definitional owner here would let the same
        // type instance be claimed by both the flat map and a tree, producing duplicate
        // _woodObjectId entries in the written file.
        descriptModel.addField(JsonTerms.TERM_DESCRIBED_TYPES, typeMap);
        descriptModel.addField(JsonTerms.TERM_REPO_DESCRIPTORS, modeldMap)
                .makeAsDefinitional();
        // package trees (package-tree.md, variant C5): the persisted four repos group OWN types into
        // nested JsonRepo nodes by package segment (root repoName "" = default package). contents
        // hosts the JsonTypeDescriptor leaves (_class-tagged under the root Object interface),
        // subRepos the child repos. Basic/primitive and EXTERNAL/DEEP_EXTERNAL types stay in the
        // flat describedTypes map.
        JsonClass repoType = model.newJsonReflectIndividually(JsonRepo.class, "JsonRepo")
                .withSkippingNulls(true)
                .withSkippingEmpty(true);
        // repoName renders in the node label ("Repository ${repoName}") - hide the field row in wjj
        repoType.addCParam(JsonTerms.TERM_REPO_NAME, asString).addAnnotation(JsonAnnotation.woodHidden());
        JsonInter asObject = model.getJsonInter("Object");
        repoType.addField(JsonTerms.TERM_CONTENTS, asObject, JsonCollectionType.LIST).makeAsDefinitional();
        repoType.addField(JsonTerms.TERM_SUB_REPOS, repoType, JsonCollectionType.LIST).makeAsDefinitional();
        // display template: a repo node renders as "Repository <repoName>" in tree and panes
        repoType.addAnnotation(JsonAnnotation.editString("Repository ${repoName}"));
        // C5 four-repo persisted shape (package-tree.md §3.6): one repo per level map, 1:1.
        // classesRepo/interfacesRepo = M2 (OVERWRITE), enumsRepo/strategiesRepo = M1a (MERGE).
        descriptModel.addField(JsonTerms.TERM_CLASSES_REPO, repoType, "getClassesRepo", "setClassesRepo");
        descriptModel.addField(JsonTerms.TERM_INTERFACES_REPO, repoType, "getInterfacesRepo", "setInterfacesRepo");
        descriptModel.addField(JsonTerms.TERM_ENUMS_REPO, repoType, "getEnumsRepo", "setEnumsRepo");
        descriptModel.addField(JsonTerms.TERM_STRATEGIES_REPO, repoType, "getStrategiesRepo", "setStrategiesRepo");
        // model imports (dependent-models.md §4): the model references this model imports PUBLIC types from -
        // null/empty default, so description files only carry the field when imports exist.
        descriptModel.addField(JsonTerms.TERM_IMPORTS, asString, JsonCollectionType.LIST);
        // generation-level assignment (generation-levels.md §2): level repo -> GeneratorSet name key;
        // keys resolve by NAME in the bundle's gen partition (GeneratorSets), never by file name
        JsonMap generatorsMap = model.newRawJsonMapIndividually(JsonInstance.class, (String) null, asString);
        generatorsMap.addAnnotation(JsonAnnotation.editString("map[${size}]"));
        descriptModel.addField(JsonTerms.TERM_GENERATORS, generatorsMap);
        descriptModel.addField(JsonTerms.TERM_WITH_SELF_DESCRIPTION, asBoolean, "isWithSelfDescription", "withSelfDescription");
        descriptModel.addField(JsonTerms.TERM_ROOT_NODE_CAST, asString, "getRootNodeCast", "setRootNodeCast");
        descriptModel.addAnnotation(JsonAnnotation.editString("${modelName}"));

        model.setRootNodeCast(descriptModel.getcName());

    }

    @Override
    public JsonModel getModel() {
        return model;
    }

    public JsonClass getDescriptType() {
        return descriptType;
    }

    public JsonClass getDescriptField() {
        return descriptField;
    }

    public JsonClass getDescriptAnnotation() {
        return descriptAnnotation;
    }

    public JsonClass getDescriptModel() {
        return descriptModel;
    }

    @Override
    public JsonCastingLevel getCastingLevel() {
        return JsonCastingLevel.NEVER;
    }
}
