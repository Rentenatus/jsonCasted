/* <copyright>
 * Copyright (c) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.jsoncasted.lang;

/**
 * Constants for special JSON property names used in the jsonCasted and Wood Json Jack systems.
 *
 * <p>
 * These terms are used as reserved property names in JSON structures to convey type information, object identities, and
 * resource references.</p>
 *
 * @author Janusch Rentenatus
 */
public class JsonTerms {

    /**
     * Property name for explicit class type declaration.
     * <p>
     * Used in JSON: {@code "_class": "com.example.MyClass"}</p>
     */
    public static final String TERM_CLASS = "_class";

    /**
     * Property name for object identifier within a resource.
     * <p>
     * Used in JSON: {@code "_woodObjectId": "123456"}</p>
     */
    public static final String TERM_WOOD_OBJECT_ID = "_woodObjectId";

    /**
     * Property name for cross-resource reference link.
     * <p>
     * Used in JSON: {@code "_woodLink": "save::123456"}</p>
     */
    public static final String TERM_WOOD_LINK = "_woodLink";

    /**
     * Property name for resolver identifier used e.g. in cycle resolution.
     */
    public static final String TERM_RESOLVER_ID = "_resolverId";

    /**
     * Property name for cycle resolver identifier.
     */
    public static final String TERM_CYCLE_RESOLVER_ID = "_cycle_resolverId";

    /**
     * Property name for external resource provider definitions.
     * <p>
     * Used in JSON: {@code "_woodProviders": [...]}</p>
     */
    public static final String TERM_WOOD_PROVIDERS = "_woodProviders";

    /**
     * JsonModelDescription is itself model data. Because Wood Json Jack always deserializes a file into generic tree
     * nodes first, a save file may embed a special subtree such as _model that contains the model description.
     */
    public static final String TERM_WOOD_MODEL = "_woodModel";

    /**
     * Property name for the woodScript hook section: a root-level {@code "_woodScript": {...}}
     * subtree declares Python scripts that run (debounced) after edits — consumed by
     * jsonCasted_edit's python_api.ScriptHook, written back on save like the other meta keys.
     */
    public static final String TERM_WOOD_SCRIPT = "_woodScript";

    /**
     * Property name for definitions container.
     * <p>
     * Used in JSON: {@code "_woodDefinitions": {...}</p>
     */
    public static final String TERM_WOOD_DEFINITIONS = "_woodDefinitions";

    /**
     * Checks whether a JSON property name is a wood meta term (structural key such as
     * {@code _class}, {@code _woodObjectId}, {@code _woodLink}, {@code _woodProviders}, {@code _woodModel},
     * {@code _woodScript}, {@code _woodDefinitions}). Meta terms carry wiring/definition content, not model
     * fields - consumers keep them visible but exempt them from model checking.
     *
     * @param key the property name to check, may be null
     * @return true when the key is a reserved wood meta term
     */
    public static boolean isWoodMetaTerm(String key) {
        return TERM_CLASS.equals(key)
                || TERM_WOOD_OBJECT_ID.equals(key)
                || TERM_WOOD_LINK.equals(key)
                || TERM_RESOLVER_ID.equals(key)
                || TERM_CYCLE_RESOLVER_ID.equals(key)
                || TERM_WOOD_PROVIDERS.equals(key)
                || TERM_WOOD_MODEL.equals(key)
                || TERM_WOOD_SCRIPT.equals(key)
                || TERM_WOOD_DEFINITIONS.equals(key);
    }

    /**
     * Checks whether a name is forbidden as a MODEL FIELD name: the wood identity/wiring terms
     * ({@code _woodObjectId}, {@code _woodLink}, {@code _class}, {@code _woodModel}, {@code _woodScript},
     * {@code _woodDefinitions}, resolver ids). {@code _woodProviders} is deliberately NOT forbidden -
     * it is a declared field of the project/bundle descriptor ({@code WoodProviderBox}).
     *
     * @param key the field name to check, may be null
     * @return true when the name is reserved and must not be declared as a model field
     */
    public static boolean isReservedFieldName(String key) {
        return isWoodMetaTerm(key) && !TERM_WOOD_PROVIDERS.equals(key);
    }

    public static String DEFINITIONS_SUFFIX = "_def";

    public static final String SELF_SYNONYM = "self";
    public static final String THIS_SYNONYM = "this";
    public static final String COLONCOLON = "::";

    public static final String PREFIX_THIS = THIS_SYNONYM + COLONCOLON;
    public static final String PREFIX_SELF = SELF_SYNONYM + COLONCOLON;

    /**
     * Property name for model file reference.
     * <p>
     * Used in JSON: {@code "fileName": "path/to/model.json"}</p>
     */
    public static final String TERM_FILE_NAME = "fileName";

    /**
     * Annotation name (without the {@code @} prefix) of the repository restriction (repositories.md):
     * the allowed concrete type keys of an object's root-Object collection fields, e.g. on a JsonRepo instance.
     * <p>
     * Used in JSON: {@code "@allowedTypeKeys": ["Calculator22", "Calculator42"]}</p>
     */
    public static final String TERM_ANNOTATION_ALLOWED_TYPE_KEYS = "allowedTypeKeys";

    /**
     * Type name of the root Object interface - the element type of unrestricted (polymorphic) collection fields
     * such as JsonRepo.contents.
     */
    public static final String ROOT_OBJECT_TYPE = "Object";

    /**
     * Annotation name (without the {@code @} prefix) of the sortable list whitelist (sstnode.md): the names
     * of the comparator declarations (DslComparatorDef) that may be offered for sorting this collection field, e.g.
     * on a model instance.
     * <p>
     * Field level composite form only, used in JSON: {@code "@sortableList:contents": ["byAge", "byNameDesc"]}</p>
     */
    public static final String TERM_ANNOTATION_SORTABLE_LIST = "sortableList";

    /**
     * Annotation name (without the {@code @} prefix) of the WoodJsonJack field hiding (annotations concept):
     * a field whose descriptor declares {@code @woodHidden} is not rendered as its own row in the wjj
     * TREE only (decided 2026-12-21: the Object/Attributes panes deliberately still show the field).
     * The field is still parsed and serialized like any normal field (the EditTree keeps it).
     */
    public static final String TERM_ANNOTATION_WOOD_HIDDEN = "woodHidden";

    // ------------------------------------------------------------------------
    // Model descriptor (meta-model) keys: the JSON keys of the descriptor structures declared in
    // JsonModelDescriptorDefinition / JsonModelDescriptorDefinitionAsFile (and the other
    // *Definition classes). Centralized here so that a typo at a consumer site is a
    // compile-time error instead of a silent key mismatch (precedent: "constructParams" vs
    // "constructorParams" in wjj ModelViewController, 2026-12-21). Display templates
    // (@editString "${...}") intentionally keep their literals - they are presentation, not keys.
    // ------------------------------------------------------------------------

    /** Descriptor key: model name constructor param of a JsonModelDescriptor. JSON: {@code "modelName": "M"} */
    public static final String TERM_MODEL_NAME = "modelName";

    /** Descriptor key: flat type map of a JsonModelDescriptor (non-own / primitive / external types). JSON: {@code "describedTypes": {...}} */
    public static final String TERM_DESCRIBED_TYPES = "describedTypes";

    /** Descriptor key: definitional map of repo descriptors. JSON: {@code "repoDescriptors": {...}} */
    public static final String TERM_REPO_DESCRIPTORS = "repoDescriptors";

    /** Descriptor key: package tree of own classes (level M2). JSON: {@code "classesRepo": {...}} */
    public static final String TERM_CLASSES_REPO = "classesRepo";

    /** Descriptor key: package tree of own interfaces (level M2). JSON: {@code "interfacesRepo": {...}} */
    public static final String TERM_INTERFACES_REPO = "interfacesRepo";

    /** Descriptor key: package tree of own enums (level M1a). JSON: {@code "enumsRepo": {...}} */
    public static final String TERM_ENUMS_REPO = "enumsRepo";

    /** Descriptor key: package tree of own strategies (level M1a). JSON: {@code "strategiesRepo": {...}} */
    public static final String TERM_STRATEGIES_REPO = "strategiesRepo";

    /** Descriptor key: model/bundle imports list. JSON: {@code "imports": [...]} */
    public static final String TERM_IMPORTS = "imports";

    /** Descriptor key: generator assignment map (level repo -> generator set key). JSON: {@code "generators": {...}} */
    public static final String TERM_GENERATORS = "generators";

    /** Descriptor key: self-description flag. JSON: {@code "withSelfDescription": true} */
    public static final String TERM_WITH_SELF_DESCRIPTION = "withSelfDescription";

    /** Descriptor key: root node cast type name. JSON: {@code "rootNodeCast": "Person"} */
    public static final String TERM_ROOT_NODE_CAST = "rootNodeCast";

    /** Descriptor key: type name of a JsonTypeDescriptor / JsonFieldTypeNote. JSON: {@code "typeName": "Person"} */
    public static final String TERM_TYPE_NAME = "typeName";

    /** Descriptor key: implementor list of a type. JSON: {@code "implementors": [...]} */
    public static final String TERM_IMPLEMENTORS = "implementors";

    /** Descriptor key: constructor param list of a type. JSON: {@code "constructorParams": [...]} */
    public static final String TERM_CONSTRUCTOR_PARAMS = "constructorParams";

    /** Descriptor key: field list of a type. JSON: {@code "fields": [...]} */
    public static final String TERM_FIELDS = "fields";

    /** Descriptor key: node type enum of a type. JSON: {@code "nodeType": "OBJECT"} */
    public static final String TERM_NODE_TYPE = "nodeType";

    /** Descriptor key: skippingNulls flag of a type. JSON: {@code "skippingNulls": true} */
    public static final String TERM_SKIPPING_NULLS = "skippingNulls";

    /** Descriptor key: primitive flag of a type. JSON: {@code "primitive": false} */
    public static final String TERM_PRIMITIVE = "primitive";

    /** Descriptor key: reflective flag of a type. JSON: {@code "reflective": false} */
    public static final String TERM_REFLECTIVE = "reflective";

    /** Descriptor key: mappingAllFields note of a type. JSON: {@code "mappingAllFields": {...}} */
    public static final String TERM_MAPPING_ALL_FIELDS = "mappingAllFields";

    /** Descriptor key: parent type reference. JSON: {@code "parent": {...}} */
    public static final String TERM_PARENT = "parent";

    /** Descriptor key: permittedValues literal->name map of a free enum type. JSON: {@code "permittedValues": {...}} */
    public static final String TERM_PERMITTED_VALUES = "permittedValues";

    /** Descriptor key: visibility enum of a type (OWN/EXTERNAL/DEEP_EXTERNAL origin is TERM_ORIGIN). JSON: {@code "visibility": "PUBLIC"} */
    public static final String TERM_VISIBILITY = "visibility";

    /** Descriptor key: origin enum of a type (OWN/EXTERNAL/DEEP_EXTERNAL). JSON: {@code "origin": "EXTERNAL"} */
    public static final String TERM_ORIGIN = "origin";

    /** Descriptor key: field name of a JsonFieldDescriptor. JSON: {@code "fieldName": "name"} */
    public static final String TERM_FIELD_NAME = "fieldName";

    /** Descriptor key: required flag ctor param of a field. JSON: {@code "required": false} */
    public static final String TERM_REQUIRED = "required";

    /** Descriptor key: constructorParam flag ctor param of a field. JSON: {@code "constructorParam": false} */
    public static final String TERM_CONSTRUCTOR_PARAM = "constructorParam";

    /** Descriptor key: getter name ctor param of a field. JSON: {@code "getter": "getName"} */
    public static final String TERM_GETTER = "getter";

    /** Descriptor key: setter name ctor param of a field. JSON: {@code "setter": "setName"} */
    public static final String TERM_SETTER = "setter";

    /** Descriptor key: field kind enum of a field. JSON: {@code "kind": "DEFINITIONAL"} */
    public static final String TERM_KIND = "kind";

    /** Descriptor key: sort key of a field. JSON: {@code "sortKey": 10000} */
    public static final String TERM_SORT_KEY = "sortKey";

    /** Descriptor key: comparator declarations of a field. JSON: {@code "comparators": [...]} */
    public static final String TERM_COMPARATORS = "comparators";

    /** Descriptor key: annotation list of a type/field/other descriptor. JSON: {@code "annotations": [...]} */
    public static final String TERM_ANNOTATIONS = "annotations";

    /** Descriptor key: collection type note ctor param. JSON: {@code "collectionType": "LIST"} */
    public static final String TERM_COLLECTION_TYPE = "collectionType";

    /** Descriptor key: sameCollection flag of a type note. JSON: {@code "sameCollection": true} */
    public static final String TERM_SAME_COLLECTION = "sameCollection";

    /** Descriptor key: equalsCollection flag of a type note. JSON: {@code "equalsCollection": false} */
    public static final String TERM_EQUALS_COLLECTION = "equalsCollection";

    /** Descriptor key: generic name (annotation name, comparator name). JSON: {@code "name": "..."} */
    public static final String TERM_NAME = "name";

    /** Descriptor key: DSL spec of a comparator. JSON: {@code "spec": "..."} */
    public static final String TERM_SPEC = "spec";

    /** Descriptor key: params list (comparator params, rule params). JSON: {@code "params": [...]} */
    public static final String TERM_PARAMS = "params";

    /** Descriptor key: repository name ctor param of a JsonRepo (root repo: {@code "repoName": ""}). JSON: {@code "repoName": "de.jare"} */
    public static final String TERM_REPO_NAME = "repoName";

    /** Descriptor key: contents list of a JsonRepo. JSON: {@code "contents": [...]} */
    public static final String TERM_CONTENTS = "contents";

    /** Descriptor key: subRepos list of a JsonRepo. JSON: {@code "subRepos": [...]} */
    public static final String TERM_SUB_REPOS = "subRepos";
}
