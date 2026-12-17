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
     * tree/panes - it is still parsed and serialized like any normal field (the EditTree keeps it).
     */
    public static final String TERM_ANNOTATION_WOOD_HIDDEN = "woodHidden";
}
