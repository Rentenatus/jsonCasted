/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.jsoncasted.model.descriptor;

import de.jare.jsoncasted.lang.JsonInstance;
import de.jare.jsoncasted.lang.JsonNodeType;
import de.jare.jsoncasted.lang.JsonTerms;
import de.jare.jsoncasted.model.JsonTypeOrigin;
import de.jare.jsoncasted.model.JsonTypeVisibility;
import de.jare.jsoncasted.model.item.JsonAnnotation;
import de.jare.jsoncasted.model.item.JsonAnnotationCarrier;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * General description of a JSON-mappable type.
 *
 * <p>
 * This class can be used for both reflective types (discovered via reflection) and purely descriptive types (defined
 * programmatically). It captures all metadata needed to serialize and deserialize objects of this type.</p>
 *
 * <p>
 * A type descriptor contains:</p>
 * <ul>
 * <li>Type name and node type (OBJECT, ARRAY, STRING, etc.)</li>
 * <li>Parent type for inheritance</li>
 * <li>List of implementors (for interfaces)</li>
 * <li>Constructor parameters and regular fields</li>
 * <li>Permitted values (for enums)</li>
 * <li>Flags for skipping nulls, primitives, recursive types</li>
 * </ul>
 *
 * @author Janusch Rentenatus
 */
public class JsonTypeDescriptor implements de.jare.jsoncasted.model.item.JsonAnnotationCarrier {

    private final String typeName;
    private final List<JsonTypeDescriptor> implementors = new ArrayList<>();
    private final List<JsonFieldDescriptor> constructorParams = new ArrayList<>();
    private final List<JsonFieldDescriptor> fields = new ArrayList<>();
    // JsonInstance (not plain LinkedHashMap) so the meta-model can declare this as a JsonMap field and the
    // writer's keysForWriteIterator cast succeeds - same as JsonModelDescriptor.describedTypes.
    private final JsonInstance<String> permittedValues = new JsonInstance<>();
    private final List<JsonAnnotation> annotations = new ArrayList<>();

    private JsonNodeType nodeType;
    private boolean skippingNulls;
    private boolean primitive;
    private boolean reflective;

    /**
     * A mask type for all fields, that contains this class for wood editor.
     *
     */
    private JsonFieldTypeNote mappingAllFields;
    private JsonTypeDescriptor parent;

    /**
     * Visibility of this type (dependent-models.md §3). {@code null} means the default PROTECTED - only an
     * explicit PUBLIC is written into description files, so existing model.json files stay unchanged.
     */
    private JsonTypeVisibility visibility;

    /**
     * Origin of this type (dependent-models.md §11, Clone-at-Import): {@code null} = OWN (the default, not
     * serialized), EXTERNAL = clone of a PUBLIC type of an imported model, DEEP_EXTERNAL = clone that came along in
     * the transitive closure but was PROTECTED there. External clones are visible with structure but must never be
     * built or re-exported by the importing model.
     */
    private JsonTypeOrigin origin;

    /**
     * Transient strategy marker (package-tree.md C5, generation-levels.md §2): marks an M1a
     * strategy leaf so the four-repo persisted view routes it into {@code strategiesRepo}.
     * Never serialized (not declared in the meta-model), never read from files.
     */
    private transient boolean strategy;

    public boolean isStrategy() {
        return strategy;
    }

    public void setStrategy(boolean strategy) {
        this.strategy = strategy;
    }

    /**
     * Constructs a type descriptor with the specified type name.
     *
     * @param typeName the name of the type (must not be null).
     */
    public JsonTypeDescriptor(String typeName) {
        this.typeName = Objects.requireNonNull(typeName, "typeName");
        this.mappingAllFields = null;
    }

    /**
     * Returns the type name.
     *
     * @return the type name.
     */
    public String getTypeName() {
        return typeName;
    }

    /**
     * Returns the parent type descriptor.
     *
     * @return the parent type, or {@code null} if none.
     */
    public JsonTypeDescriptor getParent() {
        return parent;
    }

    /**
     * Sets the parent type descriptor.
     *
     * @param parent the parent type to set.
     */
    public void setParent(JsonTypeDescriptor parent) {
        this.parent = parent;
    }

    /**
     * Checks if this type contains the specified type in its supertype hierarchy.
     *
     * @param suspectedType the type to check for.
     * @return {@code true} if the type is in the hierarchy.
     */
    public boolean containsSuper(JsonTypeDescriptor suspectedType) {
        if (parent == null) {
            return false;
        }
        if (parent.getTypeName().equals(suspectedType.getTypeName()) && parent.getNodeType() == suspectedType.getNodeType()) {
            return true;
        }
        return parent.containsSuper(suspectedType);
    }

    /**
     * Returns the mapping for all fields (used for map types).
     *
     * @return the field descriptor for mapping all fields, or {@code null} if none.
     */
    public JsonFieldTypeNote getMappingAllFields() {
        return mappingAllFields;
    }

    /**
     * Sets the mapping for all fields.
     *
     * @param mappingAllFields the field descriptor to set.
     */
    public void setMappingAllFields(JsonFieldTypeNote mappingAllFields) {
        this.mappingAllFields = mappingAllFields;
    }

    /**
     * Returns an unmodifiable list of constructor parameters.
     *
     * @return the list of constructor parameter descriptors.
     */
    public List<JsonFieldDescriptor> getConstructorParams() {
        return Collections.unmodifiableList(constructorParams);
    }

    public void setConstructorParams(List<JsonFieldDescriptor> constructorParams) {
        this.constructorParams.clear();
        if (constructorParams != null) {
            this.constructorParams.addAll(constructorParams);
        }
    }

    /**
     * Returns an unmodifiable list of implementors (for interface types).
     *
     * @return the list of type descriptors that implement this type.
     */
    public List<JsonTypeDescriptor> getImplementors() {
        return Collections.unmodifiableList(implementors);
    }

    public void setImplementors(List<JsonTypeDescriptor> implementors) {
        this.implementors.clear();
        if (implementors != null) {
            this.implementors.addAll(implementors);
        }
    }

    /**
     * Checks if this type contains the specified type (by name).
     *
     * @param check the type descriptor to check.
     * @return {@code true} if this type matches or contains the specified type.
     */
    public boolean contains(JsonTypeDescriptor check) {
        if (this == check || this.getTypeName().equals(check.getTypeName())) {
            return true;
        }
        if (JsonTerms.ROOT_OBJECT_TYPE.equals(this.getTypeName())) {
            // root Object is the quasi-<?> cast: it contains every type, mirroring
            // JsonUnknown.contains() at model level (model/item/JsonUnknown.java)
            return true;
        }
        for (JsonTypeDescriptor implementor : implementors) {
            if (implementor == check || implementor.getTypeName().equals(check.getTypeName())) {
                return true;
            }
        }
        return false;
    }

    /**
     * Returns an unmodifiable list of all fields.
     *
     * @return the list of field descriptors.
     */
    public List<JsonFieldDescriptor> getFields() {
        return Collections.unmodifiableList(fields);
    }

    public void setFields(List<JsonFieldDescriptor> fields) {
        this.fields.clear();
        if (fields != null) {
            this.fields.addAll(fields);
        }
    }

    /**
     * Returns the permitted values map (for enum types).
     *
     * @return a map of literal strings to names.
     */
    public Map<String, String> getPermittedValues() {
        return permittedValues;
    }

    /**
     * Enum constants of a freely modeled enum type (the {@link #getPermittedValues() permittedValues}
     * <b>values</b> = the names, in declaration order) as a list — the generator
     * {@code ForEach path="enumLiterals"} iterates this (loop variable {@code enumLiteral}).
     *
     * @return the enum constant names, empty for non-enum types.
     */
    public List<String> getEnumLiterals() {
        if (permittedValues == null || permittedValues.isEmpty()) {
            return List.of();
        }
        return new ArrayList<>(permittedValues.values());
    }

    /**
     * Returns all fields (constructor params + regular fields).
     *
     * @return unmodifiable list of all field descriptors.
     */
    public List<JsonFieldDescriptor> getAllFields() {
        List<JsonFieldDescriptor> all = new ArrayList<>(constructorParams);
        all.addAll(fields);
        return Collections.unmodifiableList(all);
    }

    /**
     * Finds a field by its name.
     *
     * @param paramName the field name to search for.
     * @return the matching field descriptor, or {@code null} if not found.
     */
    public JsonFieldDescriptor getField(String paramName) {
        for (JsonFieldDescriptor field : constructorParams) {
            if (field.getFieldName().equals(paramName)) {
                return field;
            }
        }
        for (JsonFieldDescriptor field : fields) {
            if (field.getFieldName().equals(paramName)) {
                return field;
            }
        }
        return null;
    }

    /**
     * Returns the JSON node type for this type.
     *
     * @return the JsonNodeType.
     */
    public JsonNodeType getNodeType() {
        return nodeType;
    }

    /**
     * Checks if null values should be skipped during serialization.
     *
     * @return {@code true} if nulls are skipped.
     */
    public boolean isSkippingNulls() {
        return skippingNulls;
    }

    /**
     * Checks if this is a primitive type.
     *
     * @return {@code true} if primitive.
     */
    public boolean isPrimitive() {
        return primitive;
    }

    /**
     * Checks if this type will be recursive build.
     *
     * @return {@code true} if recursive.
     */
    public boolean isReflective() {
        return reflective;
    }

    /**
     * Adds a constructor parameter and returns this descriptor for chaining.
     *
     * @param param the constructor parameter descriptor to add.
     * @return this type descriptor.
     */
    public JsonTypeDescriptor addConstructorParam(JsonFieldDescriptor param) {
        constructorParams.add(Objects.requireNonNull(param, "param"));
        return this;
    }

    /**
     * Adds an implementor and returns this descriptor for chaining.
     *
     * @param implementor the implementing type descriptor to add.
     * @return this type descriptor.
     */
    public JsonTypeDescriptor addImplementor(JsonTypeDescriptor implementor) {
        implementors.add(Objects.requireNonNull(implementor, "implementor"));
        return this;
    }

    /**
     * Adds a field and returns this descriptor for chaining.
     *
     * @param field the field descriptor to add.
     * @return this type descriptor.
     */
    public JsonTypeDescriptor addField(JsonFieldDescriptor field) {
        Objects.requireNonNull(field, "field");
        if (de.jare.jsoncasted.lang.JsonTerms.isReservedFieldName(field.getFieldName())) {
            throw new IllegalArgumentException(
                    "Reserved wood meta term cannot be a field of a model description: '" + field.getFieldName() + "'");
        }
        fields.add(field);
        return this;
    }

    /**
     * Adds a declared annotation.
     *
     * @param annotation the annotation to add.
     */
    @Override
    public void addAnnotation(JsonAnnotation annotation) {
        annotations.add(Objects.requireNonNull(annotation, "annotation"));
    }

    /**
     * Replaces the declared annotations and returns this descriptor for chaining.
     *
     * @param annotations the annotations to set, or null to clear.
     * @return this type descriptor.
     */
    public JsonTypeDescriptor withAnnotations(List<JsonAnnotation> annotations) {
        this.annotations.clear();
        if (annotations != null) {
            for (JsonAnnotation next : annotations) {
                // Null elements (e.g. from a "[null]" entry) are poison for
                // every later lookup - they never enter the list.
                if (next != null) {
                    this.annotations.add(next);
                }
            }
        }
        return this;
    }

    /**
     * Sets the declared annotations (used when loading a descriptor file).
     *
     * @param annotations the annotations to set, or null to clear.
     */
    public void setAnnotations(List<JsonAnnotation> annotations) {
        withAnnotations(annotations);
    }

    /**
     * Returns all declared annotations.
     *
     * @return an unmodifiable list of annotations, empty if none are declared.
     */
    public List<JsonAnnotation> getAnnotations() {
        return Collections.unmodifiableList(annotations);
    }

    /**
     * Returns the declared annotation with the given name.
     *
     * @param name the annotation name without the {@code @} prefix.
     * @return the annotation, or {@code null} if none is declared under that name.
     */
    public JsonAnnotation getAnnotation(String name) {
        for (JsonAnnotation next : annotations) {
            if (next.getName().equals(name)) {
                return next;
            }
        }
        return null;
    }

    /**
     * Sets the node type and returns this descriptor for chaining.
     *
     * @param nodeType the JSON node type.
     * @return this type descriptor.
     */
    public JsonTypeDescriptor withNodeType(JsonNodeType nodeType) {
        this.nodeType = nodeType;
        return this;
    }

    /**
     * Sets whether nulls should be skipped and returns this descriptor for chaining.
     *
     * @param skippingNulls whether to skip nulls.
     * @return this type descriptor.
     */
    public JsonTypeDescriptor withSkippingNulls(boolean skippingNulls) {
        this.skippingNulls = skippingNulls;
        return this;
    }

    /**
     * Sets whether this is a primitive type and returns this descriptor for chaining.
     *
     * @param primitive whether this is primitive.
     * @return this type descriptor.
     */
    public JsonTypeDescriptor withPrimitive(boolean primitive) {
        this.primitive = primitive;
        return this;
    }

    /**
     * Sets whether this is a recursive for chaining.
     *
     * @param reflective whether this is reflective.
     * @return this type descriptor.
     */
    public JsonTypeDescriptor withReflective(boolean reflective) {
        this.reflective = reflective;
        return this;
    }

    /**
     * Returns the raw visibility of this type: {@code null} means the default PROTECTED (dependent-models.md §3).
     *
     * @return the visibility, or {@code null} for the PROTECTED default.
     */
    public JsonTypeVisibility getVisibility() {
        return visibility;
    }

    /**
     * Sets the visibility and returns this descriptor for chaining. Only an explicit PUBLIC is stored in
     * description files; {@code null} restores the PROTECTED default.
     *
     * @param visibility the visibility, {@code null} for the default.
     * @return this type descriptor.
     */
    public JsonTypeDescriptor withVisibility(JsonTypeVisibility visibility) {
        this.visibility = visibility;
        return this;
    }

    /**
     * Sets the visibility.
     *
     * @param visibility the visibility, {@code null} for the default.
     */
    public void setVisibility(JsonTypeVisibility visibility) {
        this.visibility = visibility;
    }

    /**
     * Effective visibility check: only an explicit PUBLIC is public, {@code null} (the default) is PROTECTED.
     *
     * @return {@code true} when this type is explicitly PUBLIC.
     */
    public boolean isPublic() {
        return JsonTypeVisibility.isPublic(visibility);
    }

    /**
     * Returns the raw origin of this type: {@code null} means OWN (the default, not serialized).
     *
     * @return the origin, or {@code null} for OWN.
     */
    public JsonTypeOrigin getOrigin() {
        return origin;
    }

    /**
     * Sets the origin.
     *
     * @param origin the origin, {@code null} for OWN.
     */
    public void setOrigin(JsonTypeOrigin origin) {
        this.origin = origin;
    }

    /**
     * Sets the origin and returns this descriptor for chaining.
     *
     * @param origin the origin, {@code null} for OWN.
     * @return this type descriptor.
     */
    public JsonTypeDescriptor withOrigin(JsonTypeOrigin origin) {
        this.origin = origin;
        return this;
    }

    /**
     * Effective check: is this descriptor an imported clone (EXTERNAL or DEEP_EXTERNAL)?
     *
     * @return {@code true} when this type comes from an import and must be linked, not built.
     */
    public boolean isExternal() {
        return JsonTypeOrigin.isExternal(origin);
    }


    /**
     * Adds permitted values from a map and returns this descriptor for chaining.
     *
     * @param withPermittedValues the map of literal to name strings.
     * @return this type descriptor.
     */
    public JsonTypeDescriptor withPermittedValues(Map<String, String> withPermittedValues) {
        if (withPermittedValues == null) {
            return this;
        }
        this.permittedValues.putAll(withPermittedValues);
        return this;
    }

    /**
     * Checks if this type has constructor parameters.
     *
     * @return {@code true} if there are constructor parameters.
     */
    public boolean hasConstructorParams() {
        return !constructorParams.isEmpty();
    }

    /**
     * Returns the number of constructor parameters (arity).
     *
     * @return the constructor parameter count.
     */
    public int constructorArity() {
        return constructorParams.size();
    }

    /**
     * Validates this type descriptor.
     *
     * @throws IllegalStateException if validation fails (blank type name, inconsistent field types).
     */
    public void validate() {
        if (typeName.isBlank()) {
            throw new IllegalStateException("typeName is blank");
        }
        for (JsonFieldDescriptor param : constructorParams) {
            if (!param.isConstructorParam()) {
                throw new IllegalStateException("Constructor param expected: " + param.getFieldName());
            }
        }
        for (JsonFieldDescriptor field : fields) {
            if (field.isConstructorParam()) {
                throw new IllegalStateException("Setter field expected: " + field.getFieldName());
            }
        }
    }

    @Override
    public String toString() {
        return "JsonTypeDescriptor["
                + "typeName=" + typeName
                + ", nodeType=" + nodeType
                + ", primitive=" + primitive
                + ", reflective=" + reflective
                + ", ctor=" + constructorParams.size()
                + ", fields=" + fields.size()
                + "]";
    }

}
