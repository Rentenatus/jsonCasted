/* <copyright>
 * Copyright (C) 2022 Janusch Rentenatus & Thomas Weber 
 * Copyright (c) 2025, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.jsoncasted.model;

import de.jare.jsoncasted.lang.JsonInstance;
import de.jare.jsoncasted.lang.JsonNodeType;
import de.jare.jsoncasted.lang.JsonTerms;
import de.jare.jsoncasted.model.builder.*;
import de.jare.jsoncasted.model.descriptor.JsonModelDescriptor;
import de.jare.jsoncasted.model.item.*;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * The JsonModel class serves as a registry for JSON classes and types. It provides methods for managing JSON class
 * definitions, including retrieval, creation, and deletion.
 *
 * <p>
 * This class is the central type registry in the jsonCasted system, maintaining mappings for:
 * </p>
 * <ul>
 * <li>Concrete classes ({@link JsonClass})</li>
 * <li>Interfaces ({@link JsonInter}) with their implementations</li>
 * <li>Enum types (stored as JsonClass in the enums map)</li>
 * <li>Repository models ({@link JsonRepoModel}) for external resources</li>
 * </ul>
 *
 * <p>
 * Note: This class does NOT automatically register field types. If a class has fields with types that need to be
 * deserialized, those types must be explicitly registered in the model before use.
 * </p>
 *
 * @author Janusch Rentenatus
 */
public class JsonModel {

    final HashMap<String, JsonClass> classes;
    final HashMap<String, JsonInter> interfaces;
    final HashMap<String, JsonClass> enums;
    final JsonDefinitions definitionsRoot;
    private final Set<String> exports;
    private final HashMap<String, JsonRepoModel> repoModels;

    /**
     * Models whose PUBLIC types this model imports (dependent-models.md §4, via {@link #importPublics}).
     */
    private final List<JsonModel> importedModels;
    private final String mName;
    private JsonModelDescriptor descriptor;
    private boolean withSelfDescription;
    private String rootNodeCast;

    /**
     * Constructs a JsonModel instance with a specified model name.
     *
     * @param mName The name of the JSON model.
     */
    public JsonModel(String mName) {
        this.mName = mName;
        this.descriptor = null;
        this.classes = new HashMap<>();
        this.interfaces = new HashMap<>();
        this.enums = new HashMap<>();
        this.exports = new HashSet<>();
        this.repoModels = new HashMap<>();
        this.importedModels = new ArrayList<>();
        this.withSelfDescription = false;
        this.definitionsRoot = new JsonDefinitions(mName + JsonTerms.DEFINITIONS_SUFFIX);
    }

    /**
     * Retrieves the model name.
     *
     * @return The name of the JSON model.
     */
    public String getmName() {
        return mName;
    }

    public boolean isWithSelfDescription() {
        return withSelfDescription;
    }

    public void withSelfDescription(boolean withSelfDescription) {
        this.withSelfDescription = withSelfDescription;
        if (descriptor != null) {
            descriptor.withSelfDescription(withSelfDescription);
        }
    }

    public String getRootNodeCast() {
        return rootNodeCast;
    }

    public void setRootNodeCast(String rootNodeCast) {
        this.rootNodeCast = rootNodeCast;
    }

    public JsonDefinitions getDefinitionsRoot() {
        return definitionsRoot;
    }

    /**
     * Returns whether the root definitions contain any local types.
     *
     * @return {@code true} if root definitions contain types.
     */
    public boolean hasDefinitions() {
        return definitionsRoot.hasTypes();
    }

    /**
     * Returns whether the root definitions contain child definition scopes.
     *
     * @return {@code true} if child definition scopes exist.
     */
    public boolean hasDefinitionChildren() {
        return definitionsRoot.hasChildren();
    }

    /**
     * Returns whether the root definitions are empty.
     *
     * @return {@code true} if no types and no child definition scopes exist.
     */
    public boolean isDefinitionsEmpty() {
        return definitionsRoot.isEmpty();
    }

    /**
     * Adds a type to the root definitions.
     *
     * @param type The type to add.
     */
    public void addDefinitionType(JsonType type) {
        definitionsRoot.addType(type);
    }

    /**
     * Adds a type to the root definitions if absent.
     *
     * @param type The type to add.
     * @return {@code true} if the type was added.
     */
    public boolean addDefinitionTypeIfAbsent(JsonType type) {
        return definitionsRoot.addTypeIfAbsent(type);
    }

    /**
     * Adds a child definitions scope to the root definitions.
     *
     * @param child The child definitions scope.
     */
    public void addDefinitionsChild(JsonDefinitions child) {
        definitionsRoot.addChild(child);
    }

    /**
     * Returns whether the root definitions contain the given type locally.
     *
     * @param cName The canonical type name.
     * @return {@code true} if found locally.
     */
    public boolean containsLocalDefinitionType(String cName) {
        return definitionsRoot.containsLocalType(cName);
    }

    /**
     * Returns the local type from the root definitions.
     *
     * @param cName The canonical type name.
     * @return The type, or {@code null} if not found.
     */
    public JsonType getLocalDefinitionType(String cName) {
        return definitionsRoot.getLocalType(cName);
    }

    /**
     * Finds a type in the definitions tree.
     *
     * @param cName The canonical type name.
     * @return The type, or {@code null} if not found.
     */
    public JsonType findDefinitionType(String cName) {
        return definitionsRoot.findType(cName);
    }

    /**
     * Finds a definitions scope in the definitions tree.
     *
     * @param name The definitions scope name.
     * @return The definitions scope, or {@code null} if not found.
     */
    public JsonDefinitions findDefinitions(String name) {
        return definitionsRoot.findDefinitions(name);
    }

    /**
     * Returns an iterator over the root-local definition types.
     *
     * @return Iterator over local definition types.
     */
    public Iterator<JsonType> definitionTypesIterator() {
        return definitionsRoot.typesIterator();
    }

    /**
     * Returns an iterator over all definition types in the tree.
     *
     * @return Iterator over all definition types.
     */
    public Iterator<JsonType> definitionTypesDeepIterator() {
        return definitionsRoot.typesDeepIterator();
    }

    /**
     * Returns an iterator over the direct child definitions of the root.
     *
     * @return Iterator over child definitions.
     */
    public Iterator<JsonDefinitions> definitionChildrenIterator() {
        return definitionsRoot.childrenIterator();
    }

    /**
     * Returns an iterator over all child definitions in the tree.
     *
     * @return Iterator over all nested child definitions.
     */
    public Iterator<JsonDefinitions> definitionChildrenDeepIterator() {
        return definitionsRoot.childrenDeepIterator();
    }

    /**
     * Removes a local type from the root definitions by name.
     *
     * @param cName The canonical type name.
     * @return The removed type, or {@code null} if not found.
     */
    public JsonType removeLocalDefinitionType(String cName) {
        return definitionsRoot.removeType(cName);
    }

    /**
     * Clears the complete definitions tree.
     */
    public void clearDefinitions() {
        definitionsRoot.clear();
    }

    /**
     * Adds a JSON class to the model registry.
     * <p>
     * Note: This method only registers the class itself. Field types must be registered separately. Unlike previous
     * versions, there is no automatic recursive registration of field types.
     * </p>
     *
     * @param jClass The JSON class to register.
     */
    public void addClass(JsonClass jClass) {
        classes.put(jClass.getcName(), jClass);
        adoptBasicAnnotations(jClass);
    }

    /**
     * Adopts the default annotations of the basic model onto the given type. The basic classes declared by
     * {@link #addBasicModel()} carry their defaults (the doc wildcard annotation) on the String class as the
     * every object, enum and mapping registered after the basic model inherits them automatically. A type with its
     * own declaration of an annotation keeps it - nothing is duplicated. Without the basic model nothing is
     * adopted.
     *
     * @param jType the type that adopts the default annotations
     */
    private void adoptBasicAnnotations(JsonType jType) {
        final JsonClass reference = classes.get("String");
        if (reference == null || jType == null) {
            return;
        }
        for (JsonAnnotation annotation : reference.getAnnotations()) {
            if (jType.getAnnotation(annotation.getName()) == null) {
                final JsonAnnotation adopted = new JsonAnnotation(annotation.getName());
                adopted.setValue(annotation.getValue());
                jType.addAnnotation(adopted);
            }
        }
    }

    /**
     * Adds a JSON interface to the model registry along with all its implementations. The interface and all its
     * concrete implementations are registered in the model.
     *
     * @param inter The JSON interface to register.
     */
    public void addInterface(JsonInter inter) {
        interfaces.put(inter.getcName(), inter);
        adoptBasicAnnotations(inter);
        // First the interface, then the classes, in case the classes recursively reference the interface.
        for (JsonClass jc : inter.iterable()) {
            if (classes.containsKey(jc.getcName())) {
                continue;
            }
            addClass(jc);
        }

    }

    /**
     * Retrieves a JSON class by its name.
     *
     * @param key The name of the JSON class.
     * @return The corresponding JsonClass, or null if not found.
     */
    public JsonClass getJsonClass(String key) {
        return getJsonClass(key, new HashSet<>());
    }

    /**
     * Class lookup with import fallback (dependent-models.md §4/§5): own classes first, then the PUBLIC classes
     * of the imported models (via {@link #importPublics}). The visited set guards against cyclic imports.
     */
    private JsonClass getJsonClass(String key, Set<JsonModel> visited) {
        if (!visited.add(this)) {
            return null;
        }
        final JsonClass own = classes.get(key.trim());
        if (own != null) {
            return own;
        }
        for (JsonModel imported : importedModels) {
            final JsonClass found = imported.getJsonClass(key, visited);
            if (found != null && JsonTypeVisibility.isPublic(found.getVisibility())) {
                return found;
            }
        }
        return null;
    }

    /**
     * Finds a JSON class whose name ends with the specified string. Useful for finding classes by simple name when the
     * full qualified name is unknown.
     *
     * @param cNameEnding The suffix to match.
     * @return The matching JsonClass, or null if none found.
     */
    public JsonClass getEndsWith(String cNameEnding) {
        for (JsonClass jc : classes.values()) {
            if (jc.getcName().endsWith(cNameEnding)) {
                return jc;
            }
        }
        return null;
    }

    /**
     * Retrieves a JSON class by its corresponding Java class.
     *
     * @param clazz The Java class.
     * @return The matching JsonClass, or null if not found.
     */
    public JsonClass getJsonClass(Class<?> clazz) {
        return classes.get(clazz.getTypeName());
    }

    /**
     * Retrieves a JSON interface by its name.
     *
     * @param key The name of the JSON interface.
     * @return The corresponding JsonInter, or null if not found.
     */
    public JsonInter getJsonInter(String key) {
        return getJsonInter(key, new HashSet<>());
    }

    /**
     * Interface lookup with import fallback (dependent-models.md §4/§5): own interfaces first, then the PUBLIC
     * interfaces of the imported models (via {@link #importPublics}). The visited set guards against cyclic
     * imports.
     */
    private JsonInter getJsonInter(String key, Set<JsonModel> visited) {
        if (!visited.add(this)) {
            return null;
        }
        final JsonInter own = interfaces.get(key.trim());
        if (own != null) {
            return own;
        }
        for (JsonModel imported : importedModels) {
            final JsonInter found = imported.getJsonInter(key, visited);
            if (found != null && JsonTypeVisibility.isPublic(found.getVisibility())) {
                return found;
            }
        }
        return null;
    }

    /**
     * Retrieves a JSON enum by its name.
     *
     * @param key The name of the JSON enum.
     * @return The corresponding JsonClass, or null if not found.
     */
    public JsonClass getJsonEnum(String key) {
        return enums.get(key.trim());
    }

    /**
     * Removes a JSON class from the model registry.
     *
     * @param jClass The JSON class to remove.
     * @return The removed JsonClass, or null if not found.
     */
    public JsonClass remove(JsonClass jClass) {
        return classes.remove(jClass.getcName());
    }

    /**
     * Returns an iterator over the registered JSON classes.
     *
     * @return An iterator over JsonClass objects.
     */
    public Iterator<JsonClass> classesIterator() {
        return classes.values().iterator();
    }

    /**
     * Retrieves the set of registered class names.
     *
     * @return A set of class names.
     */
    public Set<String> classesKeySet() {
        return classes.keySet();
    }

    /**
     * Adds a repository model with a given synonym. Repository models allow referencing types from external JSON
     * resources.
     *
     * @param synonym The synonym/identifier for the repository model.
     * @param providerModel The JsonRepoModel instance representing the repository.
     */
    public void addRepoModel(String synonym, JsonRepoModel providerModel) {
        repoModels.put(synonym, providerModel);
    }

    /**
     * Retrieves a repository model by its synonym.
     *
     * @param synonym The synonym/identifier of the repository model.
     * @return The JsonRepoModel instance, or null if not found.
     */
    public JsonRepoModel getRepoModel(String synonym) {
        return repoModels.get(synonym);
    }

    /**
     * Returns an iterator over the registered repository models.
     *
     * @return An iterator over JsonRepoModel objects.
     */
    public Iterator<JsonRepoModel> repoModelsIterator() {
        return repoModels.values().iterator();
    }

    /**
     * Returns the appropriate model for a given provider synonym. If a repository model is registered for the synonym,
     * it is returned. Otherwise, this main model is returned as fallback.
     *
     * @param synonym The provider synonym to look up.
     * @return The JsonModel for the synonym, or this main model if not found.
     */
    public JsonModel getModelForSynonym(String synonym) {
        JsonRepoModel repoModel = repoModels.get(synonym);
        return repoModel != null ? repoModel : this;
    }

    /**
     * Populates the model with basic data types used in JSON processing. Registers primitive wrapper types (String,
     * Integer, Long, Float, Double, Boolean) and their primitive counterparts (int, long, float, double, boolean).
     */
    public void addBasicModel() {
        addInterface(new JsonUnknown("Object"));
        addBasicClass("String", JsonNodeType.STRING, new JsonStringBuilder());
        addBasicClass("Integer", JsonNodeType.LONG, new JsonIntegerObjBuilder());
        addBasicClass("Long", JsonNodeType.LONG, new JsonLongObjBuilder());
        addBasicClass("Float", JsonNodeType.NUMBER, new JsonFloatObjBuilder());
        addBasicClass("Double", JsonNodeType.NUMBER, new JsonDoubleObjBuilder());
        addBasicClass("Boolean", JsonNodeType.BOOLEAN, new JsonBooleanObjBuilder());
        addBasicClass("int", JsonNodeType.LONG, new JsonIntBuilder());
        addBasicClass("long", JsonNodeType.LONG, new JsonLongBuilder());
        addBasicClass("float", JsonNodeType.NUMBER, new JsonFloatBuilder());
        addBasicClass("double", JsonNodeType.NUMBER, new JsonDoubleBuilder());
        addBasicClass("boolean", JsonNodeType.BOOLEAN, new JsonBooleanBuilder());
    }

    /**
     * Creates a basic class and declares the doc wildcard annotation (doc:*) on it as a default: every type of the
     * basic model - and via the adoption every registered type - documents its fields with an {@code @doc}
     * annotation without a per-field declaration (see annotations.md, decision 11).
     *
     * @param cName the canonical name of the class
     * @param nodeType the JSON node type of the class
     * @param builder the builder responsible for instance creation
     */
    private void addBasicClass(String cName, JsonNodeType nodeType, JsonModellClassBuilder builder) {
        final JsonClass jClass = new JsonClass(cName, nodeType, builder);
        jClass.addAnnotation(JsonAnnotation.doc());
        addClass(jClass);
    }

    public List<String> getExports() {
        return new ArrayList<>(exports);
    }

    public Set<String> getExportSet() {
        return Collections.unmodifiableSet(exports);
    }

    public JsonModel addExport(String export) {
        JsonClass jc = getJsonClass(export); // Ensure the class exists in the model before exporting
        if (jc == null) {
            JsonInter ji = getJsonInter(export);
            if (ji == null) {
                throw new IllegalArgumentException("Cannot export unknown type: " + export);
            } else {
                ji.asPublic();
            }
        } else {
            jc.asPublic();
        }
        exports.add(export);
        return this;
    }

    public JsonModel addAllPublic() {
        return addAllPublicClasses().addAllPublicInterfaces();
    }

    public JsonModel addAllPublicClasses() {
        for (JsonClass jc : classes.values()) {
            if (JsonTypeVisibility.isPublic(jc.getVisibility())) {
                exports.add(jc.getcName());
            }
        }
        return this;
    }

    public JsonModel addAllPublicInterfaces() {
        for (JsonInter ji : interfaces.values()) {
            if (JsonTypeVisibility.isPublic(ji.getVisibility())) {
                exports.add(ji.getcName());
            }

        }
        return this;
    }

    /**
     * Checks whether a class name belongs to this model itself (not to an imported model).
     *
     * @param key the class name
     * @return {@code true} when this model owns the class.
     */
    public boolean isOwnClass(String key) {
        return key != null && classes.containsKey(key.trim());
    }

    /**
     * Checks whether an interface name belongs to this model itself (not to an imported model).
     *
     * @param key the interface name
     * @return {@code true} when this model owns the interface.
     */
    public boolean isOwnInterface(String key) {
        return key != null && interfaces.containsKey(key.trim());
    }

    /**
     * Imports the PUBLIC types of another model (dependent-models.md §4/§5): the dependency is recorded in the
     * descriptor's {@code imports} list and the other model's descriptor is wired as an imported model, so
     * {@link #getJsonClass(String)}/{@link #getJsonInter(String)} and the descriptor's type lookup resolve the
     * PUBLIC exports of {@code other} - and only those, PROTECTED types stay internal to their model.
     *
     * @param other the model whose PUBLIC types are imported
     * @return this model.
     */
    public JsonModel importPublics(JsonModel other) {
        Objects.requireNonNull(other, "other");
        if (other == this) {
            throw new IllegalArgumentException("A model cannot import its own publics");
        }
        if (!importedModels.contains(other)) {
            importedModels.add(other);
        }
        final JsonModelDescriptor mine = getOrCreateDescriptor();
        mine.addImportedModel(other.getmName(), other.getOrCreateDescriptor());
        return this;
    }

    /**
     * Returns the models whose PUBLIC types this model imports (via {@link #importPublics}).
     *
     * @return unmodifiable list of imported models.
     */
    public List<JsonModel> getImportedModels() {
        return Collections.unmodifiableList(importedModels);
    }

    public JsonModel addExportFrom(JsonModel otherModel) {
        Set<String> export = otherModel.getExportSet();
        for (JsonClass jc : otherModel.getClassesList()) {
            if (JsonTypeVisibility.isPublic(jc.getVisibility()) && export.contains(jc.getcName())) {
                exports.add(jc.getcName());
            }
        }
        for (JsonInter ji : otherModel.getInterfacesList()) {
            if (JsonTypeVisibility.isPublic(ji.getVisibility()) && export.contains(ji.getcName())) {
                exports.add(ji.getcName());
            }
        }
        return this;
    }

    // Methods for dynamically creating JSON class definitions
    /**
     * Creates a new JSON class with the specified Java class and builder. The class is automatically registered in this
     * model.
     *
     * @param clazz The Java class to model.
     * @param builder The builder for creating instances.
     * @return The newly created JsonClass, already registered in this model.
     */
    public JsonClass newJsonClass(Class<?> clazz, JsonModellClassBuilder builder) {

        return newJsonClassIndividually(clazz, clazz.getTypeName(), builder);
    }

    /**
     * Creates a new JSON class with the specified Java class and builder.The class is automatically registered in this
     * model.
     *
     * @param clazz The Java class to model.
     * @param cNameOrNull
     * @param builder The builder for creating instances.
     * @return The newly created JsonClass, already registered in this model.
     */
    public JsonClass newJsonClassIndividually(Class<?> clazz, String cNameOrNull, JsonModellClassBuilder builder) {
        if (cNameOrNull == null) {
            cNameOrNull = clazz.getTypeName();
        }
        JsonClass ret = new JsonClass(cNameOrNull, builder);
        addClass(ret);
        return ret;
    }

    /**
     * Creates a new JSON class with the specified Java class, node type, and builder. The class is automatically
     * registered in this model.
     *
     * @param clazz The Java class to model.
     * @param nodeType The JSON node type for this class.
     * @param builder The builder for creating instances.
     * @return The newly created JsonClass, already registered in this model.
     */
    public JsonClass newJsonClass(Class<?> clazz, JsonNodeType nodeType, JsonModellClassBuilder builder) {
        return newJsonClassIndividually(clazz, clazz.getTypeName(), nodeType, builder);
    }

    /**
     * Creates a new JSON class with the specified Java class, node type, and builder.The class is automatically
     * registered in this model.
     *
     * @param clazz The Java class to model.
     * @param cNameOrNull
     * @param nodeType The JSON node type for this class.
     * @param builder The builder for creating instances.
     * @return The newly created JsonClass, already registered in this model.
     */
    public JsonClass newJsonClassIndividually(Class<?> clazz, String cNameOrNull, JsonNodeType nodeType,
            JsonModellClassBuilder builder) {
        if (cNameOrNull == null) {
            cNameOrNull = clazz.getTypeName();
        }
        JsonClass ret = new JsonClass(cNameOrNull, nodeType, builder);
        addClass(ret);
        return ret;
    }

    /**
     * Creates a new JSON class using reflection for the specified Java class. Uses the default JsonReflectBuilder for
     * instantiation. The class is automatically registered in this model.
     *
     * @param clazz The Java class to model.
     * @return The newly created JsonClass, already registered in this model.
     */
    public JsonClass newJsonReflect(Class<?> clazz) {
        return newJsonReflectIndividually(clazz, clazz.getTypeName());
    }

    /**
     * Creates a new JSON class using reflection for the specified Java class.Uses the default JsonReflectBuilder for
     * instantiation.Uses theThe class is automatically registered in this model.* @param clazz The Java class to model.
     *
     *
     * @param clazz
     * @param cNameOrNull@return The newly created JsonClass, already registered in this model.
     * @return
     */
    public JsonClass newJsonReflectIndividually(Class<?> clazz, String cNameOrNull) {
        if (cNameOrNull == null) {
            cNameOrNull = clazz.getTypeName();
        }
        JsonClass ret = new JsonClass(cNameOrNull, new JsonReflectBuilder(clazz));
        addClass(ret);
        return ret;
    }

    /**
     * Creates a new JSON class using reflection for the specified Java class. Uses the default JsonReflectBuilder for
     * instantiation. The class is automatically registered in this model.
     *
     * @param clazz The Java class to model.
     * @param skippingNulls Whether to skip null values when building.
     * @return The newly created JsonClass, already registered in this model.
     */
    public JsonClass newJsonReflect(Class<?> clazz, boolean skippingNulls) {
        return newJsonReflectIndividually(clazz, clazz.getTypeName(), skippingNulls);
    }

    /**
     * Creates a new JSON class using reflection for the specified Java claUses the default JsonReflectBuilder for
     * instantiation.ss. The class is automatically registered in this model.el.
     *
     * @param clazz The Java class to model
     * @param cNameOrNull
     * @param skippingNulls Whether to skip null values when building.
     * @return The newly created JsonClass, already registered in this model.
     */
    public JsonClass newJsonReflectIndividually(Class<?> clazz, String cNameOrNull, boolean skippingNulls) {
        if (cNameOrNull == null) {
            cNameOrNull = clazz.getTypeName();
        }
        JsonClass ret = new JsonClass(cNameOrNull, skippingNulls, new JsonReflectBuilder(clazz));
        addClass(ret);
        return ret;
    }

    /**
     * Creates a new JSON class using reflection for the specified Java class, inheriting fields from the specified
     * parent class. The class is automatically registered in this model.
     *
     * @param clazz The Java class to model.
     * @param parent The parent JsonClass to inherit fields from.
     * @return The newly created JsonClass, already registered in this model.
     */
    public JsonClass newJsonReflect(Class<?> clazz, JsonClass parent) {
        return newJsonReflectIndividually(clazz, clazz.getTypeName(), parent);
    }

    /**
     * Creates a new JSON class using reflection for the specified Java class, inheriting fields from the specified
     * parent class.The class is automatically registered in this model.
     *
     * @param clazz The Java class to model.
     * @param cNameOrNull
     * @param parent The parent JsonClass to inherit fields from.
     * @return The newly created JsonClass, already registered in this model.
     */
    public JsonClass newJsonReflectIndividually(Class<?> clazz, String cNameOrNull, JsonClass parent) {
        JsonClass ret = newJsonReflectIndividually(clazz, cNameOrNull);
        ret.addFromSuperclass(parent);
        return ret;
    }

    /**
     * Creates a new JSON class using reflection for the specified Java class, inheriting fields from the specified
     * parent class. The class is automatically registered in this model.
     *
     * @param clazz The Java class to model.
     * @param parent The parent JsonClass to inherit fields from.
     * @param skippingNulls Whether to skip null values when building.
     * @return The newly created JsonClass, already registered in this model.
     */
    public JsonClass newJsonReflect(Class<?> clazz, JsonClass parent, boolean skippingNulls) {
        return newJsonReflectIndividually(clazz, clazz.getTypeName(), parent, skippingNulls);
    }

    /**
     * Creates a new JSON class using reflection for the specified Java class, inheriting fields from the specified
     * parent class.The class is automatically registered in this model.
     *
     * @param clazz The Java class to model.
     * @param cNameOrNull
     * @param parent The parent JsonClass to inherit fields from.
     * @param skippingNulls Whether to skip null values when building.
     * @return The newly created JsonClass, already registered in this model.
     */
    public JsonClass newJsonReflectIndividually(Class<?> clazz, String cNameOrNull, JsonClass parent,
            boolean skippingNulls) {
        JsonClass ret = newJsonReflectIndividually(clazz, cNameOrNull, skippingNulls);
        ret.addFromSuperclass(parent);
        return ret;
    }

    /**
     * Creates a new JSON class for an enum type using name-based resolution. Enum values are resolved by calling the
     * static getByName method on the enum. The class is automatically registered in this model's enum registry.
     *
     * @param clazz The Java enum class to model.
     * @param valuesArray The array of enum templates for name-based lookup.
     * @return The newly created JsonClass, already registered in this model.
     */
    public JsonClass newJsonEnumByName(Class<?> clazz, JsonEnumTemplate... valuesArray) {
        return newJsonEnumByNameIndividually(clazz, clazz.getTypeName(), valuesArray);
    }

    /**
     * Creates a new JSON class for an enum type using name-based resolution.Enum values are resolved by calling the
     * static getByName method on the enum. The class is automatically registered in this model's enum registry.
     *
     * @param clazz The Java enum class to model.
     * @param cNameOrNull
     * @param valuesArray The array of enum templates for name-based lookup.
     * @return The newly created JsonClass, already registered in this model.
     */
    public JsonClass newJsonEnumByNameIndividually(Class<?> clazz, String cNameOrNull,
            JsonEnumTemplate... valuesArray) {
        if (cNameOrNull == null) {
            cNameOrNull = clazz.getTypeName();
        }
        final JsonClass ret = new JsonClass(cNameOrNull, JsonNodeType.STRING, new JsonEnumByNameBuilder(clazz));
        ret.setValuesArray(valuesArray);
        enums.put(ret.getcName(), ret);
        adoptBasicAnnotations(ret);
        return ret;
    }

    /**
     * Creates a new JSON class for an enum type using name-based resolution. Enum values are resolved by calling the
     * static getByName method on the enum. The class is automatically registered in this model's enum registry.
     *
     * @param clazz The Java enum class to model.
     * @param valuesList The list of enum templates for name-based lookup.
     * @return The newly created JsonClass, already registered in this model.
     */
    public JsonClass newJsonEnumByName(Class<?> clazz, List<? extends JsonEnumTemplate> valuesList) {
        return newJsonEnumByNameIndividually(clazz, clazz.getTypeName(), valuesList);
    }

    /**
     * Creates a new JSON class for an enum type using name-based resolution.Enum values are resolved by calling the
     * static getByName method on the enum. * EnuThe class is automatically registered in this model's enum registry.
     *
     *
     * @param clazz The Java enum class to model.
     * @param cNameOrNull * @param valuesList The list of enum templates for name-based lookup.
     * @param valuesList
     * @return The newly created JsonClass, already registered in this model.
     */
    public JsonClass newJsonEnumByNameIndividually(Class<?> clazz, String cNameOrNull,
            List<? extends JsonEnumTemplate> valuesList) {
        if (cNameOrNull == null) {
            cNameOrNull = clazz.getTypeName();
        }
        final JsonClass ret = new JsonClass(cNameOrNull, JsonNodeType.STRING, new JsonEnumByNameBuilder(clazz));
        ret.setValuesArray(valuesList.toArray(JsonEnumTemplate[]::new));
        enums.put(ret.getcName(), ret);
        adoptBasicAnnotations(ret);
        return ret;
    }

    /**
     * Creates a new JSON interface with the specified Java interface type and its allowed implementations. The
     * interface is automatically registered in this model.
     *
     * @param clazz The Java interface class to model.
     * @param jClass The allowed implementations of this interface.
     * @return The newly created JsonInter, already registered in this model.
     */
    public JsonInter newJsonInterface(Class<?> clazz, JsonClass... jClass) {
        return newJsonInterfaceIndividually(clazz, clazz.getTypeName(), jClass);
    }

    /**
     * Creates a new JSON interface with the specified Java interface type and its allowed implementations.The interface
     * is automatically registered in this model.
     *
     * @param clazz The Java interface class to model.
     * @param cNameOrNull
     * @param jClass The allowed implementations of this interface.
     * @return The newly created JsonInter, already registered in this model.
     */
    public JsonInter newJsonInterfaceIndividually(Class<?> clazz, String cNameOrNull, JsonClass... jClass) {
        if (cNameOrNull == null) {
            cNameOrNull = clazz.getTypeName();
        }
        final JsonInter ret = new JsonInterface(cNameOrNull, new JsonReflectBuilder(clazz), jClass);
        interfaces.put(ret.getcName(), ret);
        return ret;
    }

    /**
     * Creates a new JSON map class for the specified Map implementation. Map types represent JSON objects with dynamic
     * keys mapping to values of a specific type. The map is automatically registered in this model.
     *
     * @param clazz The Java Map class to model.
     * @param itemClass The JsonClass for the map values.
     * @param colType The collection type (NONE, LIST, ARRAY).
     * @return The newly created JsonMap, already registered in this model.
     */
    public JsonMap newJsonMap(Class<? extends JsonInstance<?>> clazz, JsonClass itemClass, JsonCollectionType colType) {
        return newJsonMapIndividually(clazz, clazz.getTypeName(), itemClass, colType);
    }

    /**
     * Creates a new JSON map class for the specified Map implementation.Map types represent JSON objects with dynamic
     * keys mapping to values of a specific type.MThe map is automatically registered in this model.
     *
     *
     * @param clazz The Java Map class to model.
     * @param cNameOrNull * @param itemClass The JsonClass for the map values.
     * @param itemClass
     * @param colType The collection type (NONE, LIST, ARRAY).
     * @return The newly created JsonMap, already registered in this model.
     */
    public JsonMap newJsonMapIndividually(Class<? extends JsonInstance<?>> clazz, String cNameOrNull,
            JsonClass itemClass, JsonCollectionType colType) {
        if (cNameOrNull == null) {
            cNameOrNull = clazz.getTypeName() + "<" + itemClass.getcName() + ">"
                    + (colType == JsonCollectionType.NONE ? "" : "[]");
        }
        JsonMap ret = new JsonMap(cNameOrNull, clazz, itemClass, colType);
        addClass(ret);
        return ret;
    }

    /**
     * Creates a new JSON map class for the specified Map implementation with skipping nulls configuration. Map types
     * represent JSON objects with dynamic keys mapping to values of a specific type. The map is automatically
     * registered in this model.
     *
     * @param clazz The Java Map class to model.
     * @param skippingNulls Whether to skip null values when building.
     * @param itemClass The JsonClass for the map values.
     * @param colType The collection type (NONE, LIST, ARRAY).
     * @return The newly created JsonMap, already registered in this model.
     */
    public JsonMap newJsonMap(Class<? extends JsonInstance<?>> clazz, boolean skippingNulls, JsonClass itemClass,
            JsonCollectionType colType) {
        return newJsonMapIndividually(clazz, clazz.getTypeName(), skippingNulls, itemClass, colType);
    }

    /**
     * Creates a new JSON map class for the specified Map implementation with skipping nulls configuration.Map types
     * represent JSON objects with dynamic keys mapping to values of a specific type.MThe map is automatically
     * registered in this model.
     *
     *
     * @param clazz The Java Map class to model.
     * @param cNameOrNull * @param skippingNulls Whether to skip null values when building.
     * @param skippingNulls
     * @param itemClass The JsonClass for the map values.
     * @param colType The collection type (NONE, LIST, ARRAY).
     * @return The newly created JsonMap, already registered in this model.
     */
    public JsonMap newJsonMapIndividually(Class<? extends JsonInstance<?>> clazz, String cNameOrNull,
            boolean skippingNulls, JsonClass itemClass, JsonCollectionType colType) {
        if (cNameOrNull == null) {
            cNameOrNull = clazz.getTypeName() + "<" + itemClass.getcName() + ">"
                    + (colType == JsonCollectionType.NONE ? "" : "[]");
        }
        JsonMap ret = new JsonMap(cNameOrNull, skippingNulls, clazz, itemClass, colType);
        addClass(ret);
        return ret;
    }

    /**
     * Creates a new raw JSON map class (without collection type suffix) using the raw JsonInstance type.The map is
     * automatically registered in this model.
     *
     * @param clazz The raw JsonInstance class to model.
     * @param cNameOrNull
     * @param itemClass The JsonClass for the map values.
     * @return The newly created JsonMap, already registered in this model.
     */
    public JsonMap newRawJsonMapIndividually(Class<? extends JsonInstance> clazz, String cNameOrNull,
            JsonClass itemClass) {
        return newJsonMapIndividually((Class<? extends JsonInstance<?>>) clazz, cNameOrNull, itemClass,
                JsonCollectionType.NONE);
    }

    /**
     * Creates a new raw JSON map class (without collection type suffix) using the raw JsonInstance type.The map is
     * automatically registered in this model.
     *
     * @param clazz The raw JsonInstance class to model.
     * @param cNameOrNull
     * @param skippingNulls Whether to skip null values when building.
     * @param itemClass The JsonClass for the map values.
     * @return The newly created JsonMap, already registered in this model.
     */
    public JsonMap newRawJsonMapIndividually(Class<? extends JsonInstance> clazz, String cNameOrNull,
            boolean skippingNulls, JsonClass itemClass) {
        return newJsonMapIndividually((Class<? extends JsonInstance<?>>) clazz, cNameOrNull, skippingNulls, itemClass,
                JsonCollectionType.NONE);
    }

    /**
     * Creates a new raw JSON map class with the specified collection type using the raw JsonInstance type.The map is
     * automatically registered in this model.
     *
     * @param clazz The raw JsonInstance class to model.
     * @param cNameOrNull
     * @param itemClass The JsonClass for the map values.
     * @param type The collection type.
     * @return The newly created JsonMap, already registered in this model.
     */
    public JsonMap newRawJsonMapIndividually(Class<? extends JsonInstance> clazz, String cNameOrNull,
            JsonClass itemClass, JsonCollectionType type) {
        return newJsonMapIndividually((Class<? extends JsonInstance<?>>) clazz, cNameOrNull, itemClass, type);
    }

    /**
     * Creates a new raw JSON map class with the specified collection type using the raw JsonInstance type.The map is
     * automatically registered in this model.
     *
     * @param clazz The raw JsonInstance class to model.
     * @param cNameOrNull
     * @param skippingNulls Whether to skip null values when building.
     * @param itemClass The JsonClass for the map values.
     * @param type The collection type.
     * @return The newly created JsonMap, already registered in this model.
     */
    public JsonMap newRawJsonMapIndividually(Class<? extends JsonInstance> clazz, String cNameOrNull,
            boolean skippingNulls, JsonClass itemClass, JsonCollectionType type) {
        return newJsonMapIndividually((Class<? extends JsonInstance<?>>) clazz, cNameOrNull, skippingNulls, itemClass,
                type);
    }

    /**
     * Returns a list of all registered classes, with simple-named classes first, followed by fully-qualified class
     * names. This ordering prioritizes more commonly used simple names.
     *
     * @return An ordered list of JsonClass instances.
     */
    public List<JsonClass> getClassesList() {
        List<JsonClass> ordered = new ArrayList<>(classes.size());
        for (JsonClass jc : classes.values()) {
            if (!jc.getcName().contains(".")) {
                ordered.add(jc);
            }
        }
        for (JsonClass jc : classes.values()) {
            if (jc.getcName().contains(".")) {
                ordered.add(jc);
            }
        }
        return ordered;
    }

    /**
     * Returns a list of all registered classes, with simple-named classes first, followed by fully-qualified class
     * names. This ordering prioritizes more commonly used simple names.
     *
     * @return An ordered list of JsonClass instances.
     */
    public List<JsonType> getTypeList() {
        List<JsonType> ordered = new ArrayList<>(classes.size());
        for (JsonClass jc : classes.values()) {
            if (!jc.getcName().contains(".")) {
                ordered.add(jc);
            }
        }
        for (JsonClass jc : classes.values()) {
            if (jc.getcName().contains(".")) {
                ordered.add(jc);
            }
        }
        for (JsonInter ji : interfaces.values()) {
            ordered.add(ji);
        }
        return ordered;
    }

    /**
     * Returns a list of all registered classes, with simple-named classes first, followed by fully-qualified class
     * names. This ordering prioritizes more commonly used simple names.
     *
     * @return An ordered list of JsonClass instances.
     */
    public List<JsonInter> getInterfacesList() {
        List<JsonInter> ordered = new ArrayList<>(interfaces.size());
        for (JsonInter ji : interfaces.values()) {
            ordered.add(ji);
        }
        return ordered;
    }

    /**
     * Returns a sorted list of all registered interfaces. Interfaces are sorted alphabetically by their class name.
     *
     * @return An ordered list of JsonInter instances, sorted by class name.
     */
    public List<JsonInter> getOrderedInterfacesList() {
        List<JsonInter> ordered = new ArrayList<>(interfaces.values());
        ordered.sort(Comparator.comparing(JsonInter::getcName));
        return ordered;
    }

    /**
     * Creates a complete descriptor of this model for introspection purposes. The descriptor includes all types, their
     * fields, dependencies, and relationships. This is useful for editor tools and debugging.
     *
     * @return A JsonModelDescriptor containing the complete model structure.
     */
    public JsonModelDescriptor describe() {
        JsonModelDescriptor context = new JsonModelDescriptor(mName);
        context.withSelfDescription(this.withSelfDescription);
        context.setRootNodeCast(this.rootNodeCast);
        // wire the model imports BEFORE the dependencies are described: describeDependencies must see them so it
        // does not copy imported PUBLIC types into this descriptor (dependent-models.md §11)
        for (JsonModel imported : importedModels) {
            context.addImportedModel(imported.getmName(), imported.getOrCreateDescriptor());
        }
        List<JsonClass> orderedClasses = getClassesList();
        List<JsonInter> orderedInterfaces = getOrderedInterfacesList();

        for (JsonClass jsonClass : orderedClasses) {
            context.addType(jsonClass.describeHead(context));
        }
        for (JsonClass jsonClass : enums.values()) {
            context.addType(jsonClass.describeHead(context));
        }

        for (JsonInter jsonInter : orderedInterfaces) {
            for (JsonClass next : jsonInter.iterable()) {
                if (!context.containsType(next.getcName())) {
                    context.addType(next.describeHead(context));
                    orderedClasses.add(next);
                }
            }
            context.addType(jsonInter.describeHeadInterface(context));
        }

        for (JsonClass jsonClass : orderedClasses) {
            jsonClass.describeDependencies(context);
        }

        repoModels.forEach((synonym, repoModel) -> {
            JsonModelDescriptor repoDescriptor = repoModel.getOrCreateDescriptor();
            context.addRepoDescriptor(synonym, repoDescriptor);
        });

        if (definitionsRoot != null && !definitionsRoot.isEmpty()) {
            context.setDefinitionsRoot(definitionsRoot.describeDefinitions());
        }

        descriptor = context;
        return context;
    }

    /**
     * Returns the cached model descriptor, or creates one if not yet generated. The descriptor is cached for
     * performance, so subsequent calls return the same instance.
     *
     * @return The JsonModelDescriptor for this model.
     */
    public JsonModelDescriptor getOrCreateDescriptor() {
        if (descriptor != null) {
            return descriptor;
        }
        return describe();
    }

}
