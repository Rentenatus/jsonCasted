/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.jsoncasted.model.descriptor;

import de.jare.debug.JsonDebugLevel;
import de.jare.jsoncasted.io.JsonObjectWriter;
import de.jare.jsoncasted.io.JsonParseException;
import de.jare.jsoncasted.io.JsonWriteException;
import de.jare.jsoncasted.lang.JsonInstance;
import de.jare.jsoncasted.lang.JsonNode;
import de.jare.jsoncasted.model.JsonTypeOrigin;
import de.jare.jsoncasted.model.descriptor.def.JsonModelDescriptorDefinition;
import de.jare.jsoncasted.model.item.JsonAnnotation;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Description of a complete JsonModel.
 *
 * <p>
 * This class serves as the registry of all described types in a model. It provides methods for adding, looking up, and
 * managing type descriptors, as well as validation of the complete model structure.</p>
 *
 * <p>
 * Key features:</p>
 * <ul>
 * <li>Type registration and lookup by name</li>
 * <li>Support for perceptual type matching (handling simple vs. qualified names)</li>
 * <li>Validation of type consistency</li>
 * <li>Unmodifiable views of all registered types</li>
 * <li>Repository descriptor registry for external resource models</li>
 * </ul>
 *
 * @author Janusch Rentenatus
 */
public class JsonModelDescriptor {

    private final String modelName;
    private final JsonInstance<JsonTypeDescriptor> describedTypes = new JsonInstance<>();
    private final JsonInstance<JsonModelDescriptor> repoDescriptors = new JsonInstance<>();

    /**
     * Model references this model imports PUBLIC types from (dependent-models.md §4). {@code null} until the
     * first import - with skippingNulls an unused imports list is not written into description files.
     */
    private List<String> imports;

    private JsonDefinitionsDescriptor definitionsRoot;
    private boolean withSelfDescription;
    private String rootNodeCast;
    private transient volatile Map<String, List<JsonFieldDescriptor>> fieldMap;
    private transient volatile Map<String, List<JsonTypeDescriptor>> typesByField;

    /**
     * Constructs a model descriptor with the specified model name.
     *
     * @param modelName the name of the model (must not be null).
     */
    public JsonModelDescriptor(String modelName) {
        this.modelName = Objects.requireNonNull(modelName, "modelName");
    }

    // -------------------------------------------------------------------------
    // Base data
    // -------------------------------------------------------------------------
    /**
     * Returns the model name.
     *
     * @return the model name.
     */
    public String getModelName() {
        return modelName;
    }

    public boolean isWithSelfDescription() {
        return withSelfDescription;
    }

    public void withSelfDescription(boolean withSelfDescription) {
        this.withSelfDescription = withSelfDescription;
    }

    public String getRootNodeCast() {
        return rootNodeCast;
    }

    public void setRootNodeCast(String rootNodeCast) {
        this.rootNodeCast = rootNodeCast;
    }

    public JsonDefinitionsDescriptor getDefinitionsRoot() {
        return definitionsRoot;
    }

    public void setDefinitionsRoot(JsonDefinitionsDescriptor definitionsRoot) {
        this.definitionsRoot = definitionsRoot;
    }

    /**
     * Returns the number of described types.
     *
     * @return the type count.
     */
    public int size() {
        return describedTypes.size();
    }

    /**
     * Checks if this model has no described types.
     *
     * @return {@code true} if empty.
     */
    public boolean isEmpty() {
        return describedTypes.isEmpty();
    }

    /**
     * Checks if this model has at least one described type.
     *
     * @return {@code true} if not empty.
     */
    public boolean isNotEmpty() {
        return !describedTypes.isEmpty();
    }

    // -------------------------------------------------------------------------
    // Query / Lookup
    // -------------------------------------------------------------------------
    /**
     * Checks if a type with the specified name is registered.
     *
     * @param typeName the type name to check.
     * @return {@code true} if the type is registered.
     */
    public boolean containsType(String typeName) {
        return typeName != null && describedTypes.containsKey(typeName);
    }

    /**
     * Checks if a type with the specified name is described.
     *
     * @param typeName the type name to check.
     * @return {@code true} if the type is described.
     */
    public boolean isDescribed(String typeName) {
        return containsType(typeName);
    }

    /**
     * Returns the type descriptor for the specified type name.
     *
     * @param typeName the type name to look up.
     * @return the type descriptor, or {@code null} if not found.
     */
    public JsonTypeDescriptor getType(String typeName) {
        if (typeName == null) {
            return null;
        }
        return describedTypes.get(typeName);
    }

    // -------------------------------------------------------------------------
    // Clone-at-Import (dependent-models.md §11): import the PUBLIC types of another model as deep clones
    // -------------------------------------------------------------------------
    /**
     * Imports the PUBLIC types of another model as deep clones (Clone-at-Import, dependent-models.md §11):
     * every own PUBLIC type of {@code other} plus the transitive closure of its field types is cloned into this
     * descriptor. Clones of types that were PUBLIC in the other model get origin {@link JsonTypeOrigin#EXTERNAL},
     * closure types that were PROTECTED there get {@link JsonTypeOrigin#DEEP_EXTERNAL}. Own types of this model
     * are never overwritten (shadowing), and clones of the other model are not re-exported (only OWN entries are
     * imported). After the import this descriptor is self-contained - the other model is not needed at runtime.
     *
     * @param other the model whose PUBLIC types are imported
     * @return the number of directly imported (EXTERNAL) types
     */
    public int importPublicTypesFrom(JsonModelDescriptor other) {
        Objects.requireNonNull(other, "other");
        final Map<String, JsonTypeDescriptor> cache = new HashMap<>();
        int count = 0;
        for (String name : other.getTypeNames()) {
            final JsonTypeDescriptor type = other.getType(name);
            if (type == null || JsonTypeOrigin.isExternal(type.getOrigin()) || !type.isPublic()) {
                continue; // only own PUBLIC exports are imported; clones are not re-exported
            }
            if (describedTypes.containsKey(name)) {
                continue; // own type shadows the import
            }
            cloneTypeDeep(other, type, JsonTypeOrigin.EXTERNAL, cache);
            count++;
        }
        return count;
    }

    /**
     * Deep-clones a type of the source model into this descriptor (recursively, cycle-safe via the cache) and
     * registers the clone. Field types that are not present yet are cloned along (transitive closure).
     */
    private JsonTypeDescriptor cloneTypeDeep(JsonModelDescriptor sourceModel, JsonTypeDescriptor source,
            JsonTypeOrigin origin, Map<String, JsonTypeDescriptor> cache) {
        final JsonTypeDescriptor cached = cache.get(source.getTypeName());
        if (cached != null) {
            return cached;
        }
        final JsonTypeDescriptor clone = new JsonTypeDescriptor(source.getTypeName())
                .withNodeType(source.getNodeType())
                .withVisibility(source.getVisibility())
                .withOrigin(origin)
                .withSkippingNulls(source.isSkippingNulls())
                .withPrimitive(source.isPrimitive())
                .withReflective(source.isReflective());
        if (source.getPermittedValues() != null) {
            clone.withPermittedValues(new LinkedHashMap<>(source.getPermittedValues()));
        }
        cache.put(source.getTypeName(), clone); // before recursion: cycles end here
        if (source.getMappingAllFields() != null) {
            clone.setMappingAllFields(new JsonFieldTypeNote(
                    source.getMappingAllFields().getTypeName(), source.getMappingAllFields().getCollectionType()));
        }
        clone.setFields(cloneFieldsDeep(sourceModel, source.getFields(), cache));
        clone.setConstructorParams(cloneFieldsDeep(sourceModel, source.getConstructorParams(), cache));
        if (source.getAnnotations() != null) {
            for (JsonAnnotation annotation : source.getAnnotations()) {
                clone.addAnnotation(copyAnnotation(annotation));
            }
        }
        if (source.getParent() != null) {
            clone.setParent(cloneTypeDeep(sourceModel, source.getParent(),
                    source.getParent().isPublic() ? JsonTypeOrigin.EXTERNAL : JsonTypeOrigin.DEEP_EXTERNAL, cache));
        }
        if (source.getImplementors() != null) {
            for (JsonTypeDescriptor implementor : source.getImplementors()) {
                clone.addImplementor(cloneTypeDeep(sourceModel, implementor,
                        implementor.isPublic() ? JsonTypeOrigin.EXTERNAL : JsonTypeOrigin.DEEP_EXTERNAL, cache));
            }
        }
        describedTypes.putIfAbsent(clone.getTypeName(), clone);
        return clone;
    }

    private List<JsonFieldDescriptor> cloneFieldsDeep(JsonModelDescriptor sourceModel,
            List<JsonFieldDescriptor> fields, Map<String, JsonTypeDescriptor> cache) {
        final List<JsonFieldDescriptor> out = new ArrayList<>();
        if (fields == null) {
            return out;
        }
        for (JsonFieldDescriptor fd : fields) {
            final JsonFieldDescriptor copy = new JsonFieldDescriptor(fd.getFieldName(), fd.getTypeName(),
                    fd.getCollectionType(), fd.isRequired(), fd.isConstructorParam(), fd.getGetter(), fd.getSetter());
            copy.setKind(fd.getKind());
            copy.setSortKey(fd.getSortKey());
            copy.setSameCollection(fd.isSameCollection());
            copy.setEqualsCollection(fd.isEqualsCollection());
            if (fd.getAnnotations() != null) {
                for (JsonAnnotation annotation : fd.getAnnotations()) {
                    copy.addAnnotation(copyAnnotation(annotation));
                }
            }
            if (fd.getComparators() != null) {
                copy.setComparators(new ArrayList<>(fd.getComparators()));
            }
            out.add(copy);
            // transitive closure: clone the referenced type along if it is not present yet
            final String refName = fd.getTypeName();
            if (refName != null && !describedTypes.containsKey(refName) && !cache.containsKey(refName)) {
                final JsonTypeDescriptor ref = sourceModel.getType(refName);
                if (ref != null) {
                    cloneTypeDeep(sourceModel, ref,
                            ref.isPublic() ? JsonTypeOrigin.EXTERNAL : JsonTypeOrigin.DEEP_EXTERNAL, cache);
                }
            }
        }
        return out;
    }

    private static JsonAnnotation copyAnnotation(JsonAnnotation annotation) {
        final JsonAnnotation copy = new JsonAnnotation(annotation.getName());
        copy.setValue(annotation.getValue());
        return copy;
    }

    /**
     * Returns the type descriptor for the specified type name with perceptual matching.
     *
     * <p>
     * Perceptual matching attempts to find types even if the name doesn't match exactly, for example by matching simple
     * names against fully qualified names.</p>
     *
     * @param typeName the type name to look up.
     * @return the type descriptor, or {@code null} if not found.
     */
    public JsonTypeDescriptor getTypePerceptive(String typeName) {
        if (typeName == null) {
            return null;
        }
        final JsonTypeDescriptor ret = describedTypes.getOrDefault(typeName, null);
        if (ret != null) {
            return ret;
        }
        if (typeName.contains(".")) {
            return null;
        }
        final String endingName = "." + typeName;
        for (String key : describedTypes.keySet()) {
            if (key.endsWith(endingName)) {
                return describedTypes.get(key);
            }
        }
        return null;
    }

    /**
     * Returns the type descriptor for the specified type name.
     *
     * @param typeName the type name to look up.
     * @return the type descriptor.
     * @throws IllegalStateException if the type is not found.
     */
    public JsonTypeDescriptor requireType(String typeName) {
        JsonTypeDescriptor type = describedTypes.get(typeName);
        if (type == null) {
            throw new IllegalStateException("Unknown descriptor type: " + typeName);
        }
        return type;
    }

    /**
     * Returns the type descriptor for the specified type name, or a fallback if not found.
     *
     * @param typeName the type name to look up.
     * @param fallback the fallback descriptor to return if not found.
     * @return the type descriptor or fallback.
     */
    public JsonTypeDescriptor getOrDefault(String typeName, JsonTypeDescriptor fallback) {
        return describedTypes.getOrDefault(typeName, fallback);
    }

    // -------------------------------------------------------------------------
    // Repository descriptor lookup
    // -------------------------------------------------------------------------
    /**
     * Checks if a repository descriptor with the specified synonym is registered.
     *
     * @param synonym the repository synonym to check.
     * @return {@code true} if the repository descriptor is registered.
     */
    public boolean containsRepoDescriptor(String synonym) {
        return synonym != null && repoDescriptors.containsKey(synonym);
    }

    /**
     * Returns the repository descriptor for the specified synonym.
     *
     * @param synonym the repository synonym to look up.
     * @return the repository descriptor, or {@code null} if not found.
     */
    public JsonModelDescriptor getRepoDescriptor(String synonym) {
        if (synonym == null) {
            return null;
        }
        return repoDescriptors.get(synonym);
    }

    /**
     * Returns the repository descriptor for the specified synonym.
     *
     * @param synonym the repository synonym to look up.
     * @return the repository descriptor, or {@code this} if not found.
     */
    public JsonModelDescriptor getRepoDescriptorOrThis(String synonym) {
        if (synonym == null) {
            return this;
        }
        return repoDescriptors.getOrDefault(synonym, this);
    }

    /**
     * Returns the repository descriptor for the specified synonym.
     *
     * @param synonym the repository synonym to look up.
     * @return the repository descriptor.
     * @throws IllegalStateException if the repository descriptor is not found.
     */
    public JsonModelDescriptor requireRepoDescriptor(String synonym) {
        JsonModelDescriptor descriptor = repoDescriptors.get(synonym);
        if (descriptor == null) {
            throw new IllegalStateException("Unknown repository descriptor for synonym: " + synonym);
        }
        return descriptor;
    }

    public void setRepoDescriptors(JsonInstance<JsonModelDescriptor> repoDescriptors) {
        this.repoDescriptors.clear();
        if (repoDescriptors != null) {
            this.repoDescriptors.putAll(repoDescriptors);
        }
    }

    // -------------------------------------------------------------------------
    // Model imports (dependent-models.md §4: B imports the PUBLIC exports of A)
    // -------------------------------------------------------------------------
    /**
     * Returns the raw model references this model imports from. {@code null} when nothing is imported - the
     * null default keeps the field out of description files (withSkippingNulls).
     *
     * @return the import references, or {@code null}.
     */
    public List<String> getImports() {
        return imports;
    }

    /**
     * Sets the import references (used by the description file parser).
     *
     * @param imports the import references, {@code null} for none.
     */
    public void setImports(List<String> imports) {
        this.imports = imports;
    }

    /**
     * Records a model reference as imported.
     *
     * @param modelRef the model reference (name/path), analog to a bundle import
     * @return this descriptor.
     */
    public JsonModelDescriptor addImport(String modelRef) {
        if (imports == null) {
            imports = new ArrayList<>();
        }
        if (!imports.contains(modelRef)) {
            imports.add(modelRef);
        }
        return this;
    }

    // -------------------------------------------------------------------------
    // Registration
    // -------------------------------------------------------------------------
    /**
     * Adds a type if the name is not already registered.
     *
     * @param type the type descriptor to add.
     * @return this model descriptor.
     */
    public JsonModelDescriptor addType(JsonTypeDescriptor type) {
        Objects.requireNonNull(type, "type");
        describedTypes.putIfAbsent(type.getTypeName(), type);
        return this;
    }

    /**
     * Adds a repository descriptor for the specified synonym.
     *
     * @param synonym the repository synonym.
     * @param descriptor the repository descriptor to add.
     * @return this model descriptor.
     */
    public JsonModelDescriptor addRepoDescriptor(String synonym, JsonModelDescriptor descriptor) {
        Objects.requireNonNull(synonym, "synonym");
        Objects.requireNonNull(descriptor, "descriptor");
        repoDescriptors.putIfAbsent(synonym, descriptor);
        return this;
    }

    /**
     * Registers the type and returns the actually stored entry.
     *
     * @param type the type descriptor to register.
     * @return the stored type descriptor.
     */
    public JsonTypeDescriptor registerAndGet(JsonTypeDescriptor type) {
        Objects.requireNonNull(type, "type");
        describedTypes.putIfAbsent(type.getTypeName(), type);
        return describedTypes.get(type.getTypeName());
    }

    /**
     * Adds all types, existing ones remain unchanged.
     *
     * @param types the collection of type descriptors to add.
     * @return this model descriptor.
     */
    public JsonModelDescriptor addAll(Collection<JsonTypeDescriptor> types) {
        Objects.requireNonNull(types, "types");
        for (JsonTypeDescriptor type : types) {
            addType(type);
        }
        return this;
    }

    /**
     * Creates a type via the factory only if it doesn't exist yet.
     *
     * @param typeName the name of the type.
     * @param supplier the supplier to create the type descriptor.
     * @return the type descriptor (existing or newly created).
     */
    public JsonTypeDescriptor computeIfAbsent(String typeName,
            java.util.function.Supplier<JsonTypeDescriptor> supplier) {
        Objects.requireNonNull(typeName, "typeName");
        Objects.requireNonNull(supplier, "supplier");

        JsonTypeDescriptor current = describedTypes.get(typeName);
        if (current != null) {
            return current;
        }

        JsonTypeDescriptor created = Objects.requireNonNull(supplier.get(), "supplier result");
        if (!typeName.equals(created.getTypeName())) {
            throw new IllegalStateException("Type name mismatch: key=" + typeName
                    + ", descriptor=" + created.getTypeName());
        }

        describedTypes.putIfAbsent(typeName, created);
        return describedTypes.get(typeName);
    }

    // -------------------------------------------------------------------------
    // Remove / Clear
    // -------------------------------------------------------------------------
    /**
     * Removes a type by its name.
     *
     * @param typeName the name of the type to remove.
     * @return the removed type descriptor, or {@code null} if not found.
     */
    public JsonTypeDescriptor removeType(String typeName) {
        if (typeName == null) {
            return null;
        }
        return describedTypes.remove(typeName);
    }

    /**
     * Removes a type descriptor.
     *
     * @param type the type descriptor to remove.
     * @return {@code true} if the type was removed.
     */
    public boolean removeType(JsonTypeDescriptor type) {
        if (type == null) {
            return false;
        }
        return describedTypes.remove(type.getTypeName(), type);
    }

    /**
     * Removes all types.
     */
    public void clear() {
        describedTypes.clear();
    }

    // -------------------------------------------------------------------------
    // Views
    // -------------------------------------------------------------------------
    /**
     * Returns an unmodifiable collection of all type descriptors.
     *
     * @return collection of all types.
     */
    public Collection<JsonTypeDescriptor> getTypes() {
        return Collections.unmodifiableCollection(describedTypes.values());
    }

    /**
     * Returns an unmodifiable set of all type names.
     *
     * @return set of type names.
     */
    public Set<String> getTypesKeys() {
        return Collections.unmodifiableSet(describedTypes.keySet());
    }

    /**
     * Returns an unmodifiable set of type entries.
     *
     * @return set of entries.
     */
    public Set<Map.Entry<String, JsonTypeDescriptor>> getTypesEntries() {
        return Collections.unmodifiableSet(describedTypes.entrySet());
    }

    /**
     * Returns an unmodifiable map of all types.
     *
     * @return map of type names to descriptors.
     */
    public Map<String, JsonTypeDescriptor> getTypeMap() {
        return Collections.unmodifiableMap(describedTypes);
    }

    /**
     * Returns repository descriptors.
     *
     * @return map
     */
    public Map<String, JsonModelDescriptor> getRepoDescriptors() {
        return repoDescriptors;
    }

    public JsonInstance<JsonTypeDescriptor> getDescribedTypes() {
        return describedTypes;
    }

    public void setDescribedTypes(JsonInstance<JsonTypeDescriptor> describedTypes) {
        this.describedTypes.clear();
        if (describedTypes != null) {
            this.describedTypes.putAll(describedTypes);
        }
    }

    /**
     * Adopts the annotation values from the raw description tree (annotation concept, decision 13). The cast based
     * parse is field driven and blind for {@code @} keys, so the values ride the raw node tree: every @ key on a
     * described type entry or field entry hands its value to the matching annotation declaration of the descriptor -
     * array elements joined line by line (javadoc style, a multi line @doc reads as several elements), an inline
     * string counts as its single line. Without a declaration the adoption creates one, so a hand edited value
     * reaches a silent model too.
     *
     * @param rawDescription the raw root node of a description file, or {@code null}
     * @return the number of adopted values
     */
    public int adoptAnnotationValues(JsonNode rawDescription) {
        if (rawDescription == null || !rawDescription.isObject()) {
            return 0;
        }
        final JsonNode describedTypes = rawDescription.asObjectValues().get("describedTypes");
        if (describedTypes == null || !describedTypes.isObject()) {
            return 0;
        }
        int adopted = 0;
        for (Map.Entry<String, JsonNode> entry : describedTypes.asObjectValues().entrySet()) {
            final JsonNode typeEntry = entry.getValue();
            if (typeEntry == null || !typeEntry.isObject()) {
                continue;
            }
            final JsonTypeDescriptor type = getType(typeNameOf(entry.getKey(), typeEntry));
            if (type == null) {
                continue;
            }
            adopted += adoptValuesOf(type, typeEntry);
            for (String listName : new String[]{"constructorParams", "fields"}) {
                final JsonNode fieldEntries = typeEntry.asObjectValues().get(listName);
                if (fieldEntries == null || !fieldEntries.isArray()) {
                    continue;
                }
                for (JsonNode fieldEntry : fieldEntries.asArray()) {
                    if (fieldEntry == null || !fieldEntry.isObject()) {
                        continue;
                    }
                    final JsonFieldDescriptor field = type.getField(fieldNameOf(fieldEntry));
                    if (field != null) {
                        adopted += adoptValuesOf(field, fieldEntry);
                    }
                }
            }
        }
        return adopted;
    }

    /**
     * Adopts every @ key of one entry node onto the declarations of the carrier: the array elements joined line by
     * line, or the inline string as its single line. A blank or empty value hands nothing over.
     *
     * @param carrier the carrier holding the declarations (type or field descriptor)
     * @param entryNode the raw entry node of the description
     * @return the number of adopted values of this entry
     */
    private static int adoptValuesOf(de.jare.jsoncasted.model.item.JsonAnnotationCarrier carrier, JsonNode entryNode) {
        int adopted = 0;
        for (Map.Entry<String, JsonNode> param : entryNode.asObjectValues().entrySet()) {
            final String key = param.getKey();
            if (key == null || key.length() <= 1 || !key.startsWith("@")) {
                continue;
            }
            final String annotationName = key.substring(1);
            if (annotationName.isBlank()) {
                continue;
            }
            final JsonNode value = param.getValue();
            if (value == null) {
                continue;
            }
            final String joined = value.isArray()
                    ? joinLines(value.asArray())
                    : textOrNull(value);
            if (joined == null) {
                continue;
            }
            de.jare.jsoncasted.model.item.JsonAnnotation declaration = carrier.getAnnotation(annotationName);
            if (declaration == null) {
                declaration = new de.jare.jsoncasted.model.item.JsonAnnotation(annotationName);
                carrier.addAnnotation(declaration);
            }
            declaration.setValue(joined);
            adopted++;
        }
        return adopted;
    }

    /**
     * Joins the elements of an annotation value array line by line - the javadoc style value form of the description
     * world. An empty array carries no value.
     *
     * @param values the raw array elements
     * @return the joined lines, or {@code null} when the array is empty
     */
    private static String joinLines(List<JsonNode> values) {
        final StringBuilder joined = new StringBuilder();
        for (JsonNode next : values) {
            final String text = next == null ? "" : next.asText();
            if (joined.length() > 0) {
                joined.append('\n');
            }
            joined.append(text == null ? "" : text);
        }
        return joined.length() == 0 ? null : joined.toString();
    }

    /**
     * Derives the field name of a described field entry: the fieldName entry of the raw node.
     *
     * @param fieldEntry the raw field entry node
     * @return the field name, or {@code null} when the entry carries none
     */
    private static String fieldNameOf(JsonNode fieldEntry) {
        final JsonNode name = fieldEntry.asObjectValues().get("fieldName");
        return name == null ? null : name.asText();
    }

    /**
     * Returns the text of a node, or {@code null} for blank text or missing nodes.
     *
     * @param node the node, or {@code null}
     * @return the non-blank text, or {@code null}
     */
    private static String textOrNull(JsonNode node) {
        final String text = node == null ? null : node.asText();
        return text == null || text.isBlank() ? null : text;
    }

    /**
     * Derives the type name of a described type entry: the typeName entry wins, the map key is the fallback.
     *
     * @param mapKey the key of the type entry in the describedTypes map
     * @param typeEntry the raw type entry node
     * @return the type name for the descriptor lookup
     */
    private static String typeNameOf(String mapKey, JsonNode typeEntry) {
        final JsonNode name = typeEntry.asObjectValues().get("typeName");
        final String text = name == null ? null : name.asText();
        return text == null || text.isBlank() ? mapKey : text;
    }

    // -------------------------------------------------------------------------
    // Validation
    // -------------------------------------------------------------------------
    /**
     * Validates this model descriptor.
     *
     * @throws IllegalStateException if validation fails.
     */
    public void validate() {
        if (modelName.isBlank()) {
            throw new IllegalStateException("modelName is blank");
        }

        for (Map.Entry<String, JsonTypeDescriptor> entry : describedTypes.entrySet()) {
            String key = entry.getKey();
            JsonTypeDescriptor type = entry.getValue();

            if (type == null) {
                throw new IllegalStateException("Descriptor type is null for key: " + key);
            }

            if (!key.equals(type.getTypeName())) {
                throw new IllegalStateException("Descriptor key mismatch: key=" + key
                        + ", typeName=" + type.getTypeName());
            }

            type.validate();
        }

        for (Map.Entry<String, JsonModelDescriptor> entry : repoDescriptors.entrySet()) {
            String key = entry.getKey();
            JsonModelDescriptor descriptor = entry.getValue();

            if (descriptor == null) {
                throw new IllegalStateException("Repository descriptor is null for key: " + key);
            }

            descriptor.validate();
        }
    }

    // -------------------------------------------------------------------------
    // Helper methods
    // -------------------------------------------------------------------------
    /**
     * Returns an unmodifiable list of all type names.
     *
     * @return list of type names.
     */
    public List<String> getTypeNames() {
        return Collections.unmodifiableList(new ArrayList<>(describedTypes.keySet()));
    }

    /**
     * Checks if all specified type names are contained in this model.
     *
     * @param typeNames the collection of type names to check.
     * @return {@code true} if all type names are present.
     */
    public boolean containsAllTypeNames(Collection<String> typeNames) {
        if (typeNames == null) {
            return false;
        }
        return describedTypes.keySet().containsAll(typeNames);
    }

    // -------------------------------------------------------------------------
    // Field map
    // -------------------------------------------------------------------------
    /**
     * Returns the transient field map, creating and populating it on first access.
     *
     * <p>
     * The map groups every registered {@link JsonFieldDescriptor} across all described types by its
     * {@link JsonFieldDescriptor#getFieldName() field name}. The returned map is unmodifiable.</p>
     *
     * @return unmodifiable map from field name to the list of field descriptors with that name.
     */
    public Map<String, List<JsonFieldDescriptor>> getOrCreateFieldMap() {
        if (fieldMap == null) {
            synchronized (this) {
                if (fieldMap == null) {
                    generateFieldMap();
                }
            }
        }
        return Collections.unmodifiableMap(fieldMap);
    }

    /**
     * Returns the cached map from field name to the types declaring that field, creating it together with the field
     * map if necessary. Both maps are built and published in one step, so they are always consistent with each other.
     *
     * @return an unmodifiable map from field name to the declaring types
     */
    public Map<String, List<JsonTypeDescriptor>> getOrCreateTypesByField() {
        if (typesByField == null) {
            synchronized (this) {
                if (typesByField == null) {
                    generateFieldMap();
                }
            }
        }
        return Collections.unmodifiableMap(typesByField);
    }

    /**
     * (Re)builds the transient field map from scratch.
     *
     * <p>
     * Iterates over all described types and their fields, grouping each {@link JsonFieldDescriptor} by its field name.
     * Any previous content is discarded.</p>
     */
    public void generateFieldMap() {
        // Build locally and publish only the completed maps: the fields are
        // volatile, so readers on the fast path must never observe a
        // half-filled map while another thread is still generating them.
        Map<String, List<JsonFieldDescriptor>> fieldIndex = new HashMap<>();
        Map<String, List<JsonTypeDescriptor>> typeIndex = new HashMap<>();
        for (JsonTypeDescriptor type : describedTypes.values()) {
            for (JsonFieldDescriptor field : type.getAllFields()) {
                fieldIndex.computeIfAbsent(field.getFieldName(), k -> new ArrayList<>()).add(field);
                typeIndex.computeIfAbsent(field.getFieldName(), k -> new ArrayList<>()).add(type);
            }
        }
        fieldMap = fieldIndex;
        typesByField = typeIndex;
    }

    /**
     * Clears the transient field map, releasing the cached data.
     */
    public void clearFieldMap() {
        fieldMap = null;
        typesByField = null;
    }

    // -------------------------------------------------------------------------
    // Serialization
    // -------------------------------------------------------------------------
    /**
     * Saves this model descriptor to a JSON file.
     *
     * @param filename the target JSON file path.
     * @throws JsonParseException if parsing fails during serialization.
     * @throws JsonWriteException if writing fails due to serialization errors.
     * @throws IOException if an I/O error occurs during writing.
     */
    public void saveAs(String filename) throws JsonParseException, JsonWriteException, IOException {
        File file = new File(filename);
        JsonObjectWriter.write(this, file, JsonModelDescriptorDefinition.INSTANCE, JsonModelDescriptorDefinition.getInstance().getDescriptModel());
    }

    /**
     * Saves this model descriptor to a JSON file with debug level.
     *
     * @param filename the target JSON file path.
     * @param debugLevel the debug level for controlling debug output.
     * @throws JsonParseException if parsing fails during serialization.
     * @throws JsonWriteException if writing fails due to serialization errors.
     * @throws IOException if an I/O error occurs during writing.
     */
    public void saveAs(String filename, JsonDebugLevel debugLevel) throws JsonParseException, JsonWriteException, IOException {
        File file = new File(filename);
        JsonObjectWriter.write(this, file, JsonModelDescriptorDefinition.INSTANCE, JsonModelDescriptorDefinition.getInstance().getDescriptModel(), debugLevel);
    }

    @Override
    public String toString() {
        return "JsonModelDescriptor[modelName=" + modelName
                + ", types=" + describedTypes.size()
                + ", repoDescriptors=" + repoDescriptors.size()
                + ", rootNodeCast=" + rootNodeCast + "]";
    }
}
