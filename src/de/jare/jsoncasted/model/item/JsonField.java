/* <copyright>
 * Copyright (C) 2022 Janusch Rentenatus & Thomas Weber 
 * Copyright (c) 2025, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.jsoncasted.model.item;

import de.jare.jsoncasted.io.JsonValidationMethod;
import de.jare.jsoncasted.model.FieldKind;
import de.jare.jsoncasted.model.JsonCollectionType;
import de.jare.jsoncasted.model.JsonType;
import de.jare.jsoncasted.sst.dsl.DslComparatorDef;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * The JsonField class represents a single field in a JSON object. It defines the field name, type, collection behavior,
 * accessor methods, and validation rules.
 *
 * <p>
 * A JsonField encapsulates all metadata needed to serialize and deserialize a field between JSON and Java
 * representations. This includes:</p>
 * <ul>
 * <li>Field name and JSON type</li>
 * <li>Collection semantics (list, array, or none)</li>
 * <li>Getter and setter method names for Java object access</li>
 * <li>Validation method for data validation</li>
 * <li>Field kind (attribute, containment, or reference)</li>
 * </ul>
 *
 * @author Janusch Rentenatus
 */
public class JsonField {

    private final String fName;
    private final JsonType jType;
    private final boolean asList;
    private final boolean asArray;
    private final String getter;
    private final String setter;
    private FieldKind kind;
    private JsonValidationMethod validationMethod;
    private int sortKey;
    private boolean sameCollection = true;
    private boolean equalsCollection = false;
    private final JsonAnnotationSupport annotationSupport = new JsonAnnotationSupport();
    private final List<DslComparatorDef> comparators = new ArrayList<>();

    /**
     * Constructs a JsonField instance with collection type and validation method.
     *
     * @param fName The name of the field.
     * @param jType The JSON type of the field.
     * @param colType The collection type (LIST, ARRAY, or NONE).
     * @param getter The getter method name.
     * @param setter The setter method name.
     * @param validationMethod The validation method for the field.
     */
    public JsonField(String fName, JsonType jType, JsonCollectionType colType, String getter, String setter, JsonValidationMethod validationMethod) {
        this.fName = fName;
        this.jType = jType;
        if (jType == null) {
            throw new NullPointerException("JsonType for '" + fName + "' is null.");
        }
        this.asList = colType == JsonCollectionType.LIST;
        this.asArray = colType == JsonCollectionType.ARRAY;
        this.getter = getter;
        this.setter = setter;
        this.validationMethod = validationMethod;
        this.kind = jType.isReflective() ? FieldKind.REFERENCE : (jType.isBoxOrPrimitive() ? FieldKind.ATTRIBUTE : FieldKind.CONTAINMENT);
    }

    /**
     * Constructs a JsonField instance without collection type.
     *
     * @param fName The name of the field.
     * @param jType The JSON type of the field.
     * @param getter The getter method name.
     * @param setter The setter method name.
     * @param validationMethod The validation method for the field.
     */
    public JsonField(String fName, JsonType jType, String getter, String setter, JsonValidationMethod validationMethod) {
        this(fName, jType, JsonCollectionType.NONE, getter, setter, validationMethod);
    }

    /**
     * Constructs a JsonField instance.
     *
     * @param parent JsonType for calculating of getter and setter method prefix.
     * @param fName The name of the field.
     * @param jType The JSON type of the field.
     * @param type JsonCollectionType
     * @param getterSetterNorm word root of getter and setter method name.
     * @param validationMethod The validation method for the field.
     */
    public JsonField(JsonType parent, String fName, JsonType jType, JsonCollectionType type, String getterSetterNorm, JsonValidationMethod validationMethod) {
        this.fName = fName;
        this.jType = jType;
        if (jType == null) {
            throw new NullPointerException("JsonType for '" + fName + "' is null.");
        }
        this.asList = type == JsonCollectionType.LIST;
        this.asArray = type == JsonCollectionType.ARRAY;
        this.getter = parent.getterPre(jType) + getterSetterNorm;
        this.setter = parent.setterPre(jType) + getterSetterNorm;
        this.validationMethod = validationMethod;
        this.kind = jType.isReflective() ? FieldKind.REFERENCE : (jType.isBoxOrPrimitive() ? FieldKind.ATTRIBUTE : FieldKind.CONTAINMENT);
    }

    /**
     * Constructs a JsonField instance.
     *
     * @param parent JsonType for calculating of getter and setter method prefix.
     * @param fName The name of the field.
     * @param jType The JSON type of the field.
     * @param getterSetterNorm word root of getter and setter method name.
     * @param validationMethod The validation method for the field.
     */
    public JsonField(JsonType parent, String fName, JsonType jType, String getterSetterNorm, JsonValidationMethod validationMethod) {
        this(parent, fName, jType, JsonCollectionType.NONE, getterSetterNorm, validationMethod);
    }

    /**
     * Constructs a JsonField instance.
     *
     * @param parent JsonType for calculating of getter and setter method prefix.
     * @param fName The name of the field.
     * @param jType The JSON type of the field.
     * @param type JsonCollectionType
     * @param validationMethod The validation method for the field.
     */
    public JsonField(JsonType parent, String fName, JsonType jType, JsonCollectionType type, JsonValidationMethod validationMethod) {
        String getterSetterNorm = Character.toUpperCase(fName.charAt(0)) + fName.substring(1);
        this.fName = fName;
        this.jType = jType;
        if (jType == null) {
            throw new NullPointerException("JsonType for '" + fName + "' is null.");
        }
        this.asList = type == JsonCollectionType.LIST;
        this.asArray = type == JsonCollectionType.ARRAY;
        this.getter = parent.getterPre(jType) + getterSetterNorm;
        this.setter = parent.setterPre(jType) + getterSetterNorm;
        this.validationMethod = validationMethod;
        this.kind = jType.isReflective() ? FieldKind.REFERENCE : (jType.isBoxOrPrimitive() ? FieldKind.ATTRIBUTE : FieldKind.CONTAINMENT);
    }

    /**
     * Constructs a JsonField instance with standard Java method naming conventions.
     *
     * @param parent JsonType for calculating of getter and setter method prefix.
     * @param fName The name of the field.
     * @param jType The JSON type of the field.
     * @param validationMethod The validation method for the field.
     */
    public JsonField(JsonType parent, String fName, JsonType jType, JsonValidationMethod validationMethod) {
        this(parent, fName, jType, JsonCollectionType.NONE, validationMethod);
    }

    /**
     * Determines whether the field is a constructor parameter.
     *
     * @return false, since standard fields are not constructor parameters.
     */
    public boolean isConstructorParam() {
        return false;
    }

    /**
     * Copy constructor for the import cloner (dependent-models.md §11, Clone-at-Import): copies all state of
     * {@code src}, only the field type is remapped (package-private).
     *
     * @param src the field to copy.
     * @param newJType the remapped field type (clone or own type of the importing model).
     */
    JsonField(JsonField src, JsonType newJType) {
        this.fName = src.fName;
        this.jType = newJType;
        this.asList = src.asList;
        this.asArray = src.asArray;
        this.getter = src.getter;
        this.setter = src.setter;
        this.kind = src.kind;
        this.validationMethod = src.validationMethod;
        this.sortKey = src.sortKey;
        this.sameCollection = src.sameCollection;
        this.equalsCollection = src.equalsCollection;
        this.comparators.addAll(src.comparators);
        for (JsonAnnotation annotation : src.annotationSupport.getAnnotations()) {
            final JsonAnnotation copy = new JsonAnnotation(annotation.getName());
            copy.setValue(annotation.getValue());
            this.annotationSupport.addAnnotation(copy);
        }
    }

    /**
     * Returns the field name.
     *
     * @return The field name.
     */
    public String getfName() {
        return fName;
    }

    /**
     * Checks whether the field is a list.
     *
     * @return true if the field represents a list, false otherwise.
     */
    public boolean isAsList() {
        return asList;
    }

    /**
     * Checks whether the field is a list or an array.
     *
     * @return true if the field is a collection (list or array), false otherwise.
     */
    public boolean isAsListOrArray() {
        return asList || asArray;
    }

    /**
     * Checks whether the field is an array.
     *
     * @return true if the field represents an array, false otherwise.
     */
    public boolean isAsArray() {
        return asArray;
    }

    /**
     * Retrieves the JSON type of the field.
     *
     * @return The JSON type.
     */
    public JsonType getjType() {
        return jType;
    }

    /**
     * Retrieves the getter method name.
     *
     * @return The getter method name.
     */
    public String getGetter() {
        return getter;
    }

    /**
     * Retrieves the setter method name.
     *
     * @return The setter method name.
     */
    public String getSetter() {
        return setter;
    }

    /**
     * Returns the field kind (ATTRIBUTE, CONTAINMENT, or REFERENCE).
     *
     * @return The field kind.
     */
    public FieldKind getKind() {
        return kind;
    }

    /**
     * Sets the field kind.
     *
     * @param kind The field kind to set.
     */
    public void setKind(FieldKind kind) {
        this.kind = kind;
    }

    /**
     * Marks this field as a containment field. Containment fields represent composed objects that are serialized
     * inline.
     *
     * @return this JsonField for method chaining.
     */
    public JsonField makeAsContainment() {
        this.kind = FieldKind.CONTAINMENT;
        return this;
    }

    /**
     * Marks this field as a reference field. Reference fields represent objects that are referenced by identifier.
     *
     * @return this JsonField for method chaining.
     */
    public JsonField makeAsReference() {
        this.kind = FieldKind.REFERENCE;
        return this;
    }

    /**
     * Marks this field as a definitional field.
     *
     * @return this JsonField for method chaining.
     */
    public JsonField makeAsDefinitional() {
        this.kind = FieldKind.DEFINITIONAL;
        return this;
    }

    /**
     * Returns the sort key of this field. Fields with equal sort keys keep their declaration order; a smaller sort
     * key sorts first. The default is 0.
     *
     * @return the sort key
     */
    public int getSortKey() {
        return sortKey;
    }

    /**
     * Sets the sort key of this field for explicit ordering. Fields with equal sort keys keep their declaration
     * order; a smaller sort key sorts first. The default is 0.
     *
     * @param sortKey the sort key
     * @return this JsonField for method chaining
     */
    public JsonField withSortKey(int sortKey) {
        this.sortKey = sortKey;
        return this;
    }

    /**
     * Returns the collection sharing policy for this list field: the same list instance at several fields is written
     * once as a wood identified definition and referenced at the other places. Default is {@code true}.
     *
     * @return true when the instance identity of the collection value is kept on writing.
     */
    public boolean isSameCollection() {
        return sameCollection;
    }

    /**
     * Declares the instance identity policy for this list field. The default is {@code true}: a list instance that
     * hangs at several sharing enabled fields becomes one definition with a wood id, the other occurrences become
     * bare id references.
     *
     * @param sameCollection whether to keep the instance identity of the collection value.
     * @return this field, for a fluent declaration.
     */
    public JsonField withSameCollection(boolean sameCollection) {
        this.sameCollection = sameCollection;
        return this;
    }

    /**
     * Returns the content equality policy for this list field: lists that are component-wise identical share one
     * wood id - same size first, then element by element: primitives by value, objects by instance. Default is
     * {@code false}.
     *
     * @return true when equal collections share one wood id.
     */
    public boolean isEqualsCollection() {
        return equalsCollection;
    }

    /**
     * Declares the content equality policy for this list field. It wins over {@link #withSameCollection(boolean)}:
     * identical instances are also component-wise identical. The comparison is component-wise - the size leads,
     * then every element: primitives by value, objects by instance identity.
     *
     * @param equalsCollection whether equal collections share one wood id.
     * @return this field, for a fluent declaration.
     */
    public JsonField withEqualsCollection(boolean equalsCollection) {
        this.equalsCollection = equalsCollection;
        return this;
    }

    /**
     * Declares a field level annotation on this field.
     *
     * @param name The annotation name without the {@code @} prefix.
     */
    public void addAnnotation(String name) {
        annotationSupport.addAnnotation(name);
    }

    /**
     * Declares a field level annotation on this field.
     *
     * @param annotation The annotation to declare.
     */
    public void addAnnotation(JsonAnnotation annotation) {
        annotationSupport.addAnnotation(annotation);
    }

    /**
     * Returns the declared field level annotation with the given name.
     *
     * @param name The annotation name without the {@code @} prefix.
     * @return The annotation, or {@code null} if none is declared under that name.
     */
    public JsonAnnotation getAnnotation(String name) {
        return annotationSupport.getAnnotation(name);
    }

    /**
     * Returns all declared field level annotations.
     *
     * @return An unmodifiable list of annotations, empty if none are declared.
     */
    public List<JsonAnnotation> getAnnotations() {
        return annotationSupport.getAnnotations();
    }

    /**
     * Declares a named comparator for this collection field (sstnode.md, sortableList concept): the
     * declaration is plain data (name + DSL spec) and flows into the field descriptor, so the editor can offer it
     * for sorting. The spec is NOT parsed here - that happens on use via {@link DslComparatorDef#toComparator()}.
     * The call order is the offer order in the editor.
     *
     * @param name the reference name used by the {@code @sortableList:<thisField>} whitelist.
     * @param spec the DSL spec, e.g. {@code "age, -lower(name)"}.
     * @return this field, for a fluent declaration.
     */
    public JsonField addComparator(String name, String spec) {
        comparators.add(new DslComparatorDef(name, spec));
        return this;
    }

    /**
     * Declares a comparator for this collection field (sstnode.md, sortableList concept).
     *
     * @param def the comparator declaration.
     * @return this field, for a fluent declaration.
     */
    public JsonField addComparator(DslComparatorDef def) {
        comparators.add(Objects.requireNonNull(def, "def"));
        return this;
    }

    /**
     * Returns the declared comparators of this collection field, in declaration order.
     *
     * @return An unmodifiable list of declarations, empty if none are declared.
     */
    public List<DslComparatorDef> getComparators() {
        return Collections.unmodifiableList(comparators);
    }

    /**
     * Checks whether the field satisfies the validation method.
     *
     * @return true if validation is satisfied, false otherwise.
     */
    public boolean satisfyValidation() {
        return validationMethod != null && validationMethod.satisfyValidation();
    }

    /**
     * Validates the field value against the provided target.
     *
     * @param xFromJson The value extracted from JSON.
     * @param target The target object.
     * @return true if validation passes, false otherwise.
     */
    public boolean validate(Object xFromJson, Object target) {
        if (validationMethod == null) {
            return true;
        }
        return validationMethod.validate(xFromJson, target);
    }

    /**
     * Returns the collection type of this field.
     *
     * @return The JsonCollectionType (LIST, ARRAY, or NONE).
     */
    JsonCollectionType getCollectionType() {
        if (isAsArray()) {
            return JsonCollectionType.ARRAY;
        } else if (isAsList()) {
            return JsonCollectionType.LIST;
        }
        return JsonCollectionType.NONE;
    }
}
