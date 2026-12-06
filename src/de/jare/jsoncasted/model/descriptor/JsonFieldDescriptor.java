/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.jsoncasted.model.descriptor;

import de.jare.jsoncasted.model.FieldKind;
import de.jare.jsoncasted.model.JsonCollectionType;
import de.jare.jsoncasted.model.item.JsonAnnotation;
import de.jare.jsoncasted.sst.dsl.DslComparatorDef;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Objects;

/**
 * Describes a field or property of a JSON-mappable type.
 *
 * <p>
 * This class captures all metadata about a field including:</p>
 * <ul>
 * <li>Field name and type</li>
 * <li>Collection type (NONE, ARRAY, LIST)</li>
 * <li>Whether the field is required</li>
 * <li>Whether it's a constructor parameter or a setter field</li>
 * <li>Getter and setter method names</li>
 * <li>Field kind (ATTRIBUTE, CONTAINMENT, REFERENCE)</li>
 * </ul>
 *
 * <p>
 * Constructor parameters typically have only a getter and are set during instantiation. Setter fields have both getter
 * and setter and are set after construction.</p>
 *
 * @author Janusch Rentenatus
 */
public class JsonFieldDescriptor extends JsonFieldTypeNote implements de.jare.jsoncasted.model.item.JsonAnnotationCarrier {

    private final String fieldName;
    private final boolean required;
    private final boolean constructorParam;
    private String getter;
    private String setter;
    private FieldKind kind;
    private Integer sortKey;
    private final List<JsonAnnotation> annotations = new ArrayList<>();
    private List<DslComparatorDef> comparators = new ArrayList<>();

    /**
     * Constructs a field descriptor with minimal information.
     *
     * @param jsonName the field name.
     * @param typeName the type name.
     */
    public JsonFieldDescriptor(String jsonName, String typeName) {
        this(jsonName, typeName, null, false, false, null, null);
    }

    /**
     * Constructs a complete field descriptor.
     *
     * @param fieldName the field name (must not be null).
     * @param typeName the type name (must not be null).
     * @param collectionType the collection type (NONE, ARRAY, or LIST).
     * @param required whether the field is required.
     * @param constructorParam whether this is a constructor parameter.
     * @param getter the getter method name.
     * @param setter the setter method name.
     */
    public JsonFieldDescriptor(String fieldName,
            String typeName,
            JsonCollectionType collectionType,
            boolean required,
            boolean constructorParam,
            String getter,
            String setter) {
        super(typeName, collectionType);
        this.fieldName = Objects.requireNonNull(fieldName, "jsonName");
        this.required = required;
        this.constructorParam = constructorParam;
        this.getter = getter;
        this.setter = setter;
    }

    /**
     * Returns the field name.
     *
     * @return the field name.
     */
    public String getFieldName() {
        return fieldName;
    }

    public String getGetter() {
        return getter;
    }

    public String getSetter() {
        return setter;
    }

    /**
     * Checks if this is a required field.
     *
     * @return {@code true} if the field is required.
     */
    public boolean isRequired() {
        return required;
    }

    /**
     * Checks if this is a constructor parameter.
     *
     * @return {@code true} if this is a constructor parameter.
     */
    public boolean isConstructorParam() {
        return constructorParam;
    }

    /**
     * Checks if this is a setter field (not a constructor parameter).
     *
     * @return {@code true} if this is a setter field.
     */
    public boolean isSetterField() {
        return !constructorParam;
    }

    /**
     * Validates this field descriptor.
     *
     * @throws IllegalStateException if validation fails (blank names, inconsistent field types).
     */
    public void validate() {
        if (fieldName.isBlank()) {
            throw new IllegalStateException("jsonName is blank");
        }
        if (getTypeName().isBlank()) {
            throw new IllegalStateException("typeName is blank");
        }
        if (constructorParam && setter != null) {
            throw new IllegalStateException("Constructor param must not have a setter: " + fieldName);
        }
        if (!constructorParam && getter != null && setter == null) {
            throw new IllegalStateException("Setter field without setter: " + fieldName);
        }
    }

    /**
     * Returns the field kind.
     *
     * @return the FieldKind.
     */
    public FieldKind getKind() {
        return kind;
    }

    /**
     * Sets the field kind.
     *
     * @param kind the FieldKind to set.
     */
    public void setKind(FieldKind kind) {
        this.kind = kind;
    }

    /**
     * Returns the sort key of the field, or null if no explicit sort key is set.
     *
     * @return the sort key or null.
     */
    public Integer getSortKey() {
        return sortKey;
    }

    /**
     * Sets the sort key of the field.
     *
     * @param sortKey the sort key to set, or null for none.
     */
    public void setSortKey(Integer sortKey) {
        this.sortKey = sortKey;
    }

    /**
     * Adds a declared field level annotation.
     *
     * @param annotation the annotation to add.
     */
    public void addAnnotation(JsonAnnotation annotation) {
        annotations.add(Objects.requireNonNull(annotation, "annotation"));
    }

    /**
     * Sets the declared field level annotations (used when loading a descriptor file).
     *
     * @param annotations the annotations to set, or null to clear.
     */
    public void setAnnotations(List<JsonAnnotation> annotations) {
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
    }

    /**
     * Returns all declared field level annotations.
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
     * Returns the declared comparators of this collection field (sstnode-konzept.md, sortableList concept), in
     * declaration order. Pure data: the DSL spec of each entry is unparsed until the editor builds it.
     *
     * @return an unmodifiable list of declarations, empty if none are declared.
     */
    public List<DslComparatorDef> getComparators() {
        return Collections.unmodifiableList(comparators);
    }

    /**
     * Sets the declared comparators (used when generating or loading a descriptor).
     *
     * @param comparators the declarations, or null to clear.
     */
    public void setComparators(List<DslComparatorDef> comparators) {
        this.comparators = comparators != null ? new ArrayList<>(comparators) : new ArrayList<>();
    }

    /**
     * Finds a declared comparator by its reference name (the name the {@code @sortableList:<field>} whitelist uses).
     *
     * @param name the reference name.
     * @return the declaration, or {@code null} if none is declared under that name.
     */
    public DslComparatorDef getComparator(String name) {
        if (name == null) {
            return null;
        }
        for (DslComparatorDef next : comparators) {
            if (name.equals(next.getName())) {
                return next;
            }
        }
        return null;
    }

    @Override
    public String toString() {
        return "JsonFieldDescriptor["
                + "jsonName=" + fieldName
                + ", typeName=" + getTypeName()
                + ", collectionType=" + getCollectionType()
                + ", required=" + required
                + ", kind=" + (kind == null ? null : kind.getName())
                + ", constructorParam=" + constructorParam
                + ", getter=" + getter
                + ", setter=" + setter
                + "]";
    }

}
