# Definitions Concept in jsonCasted / WoodJsonJack

**See also**: [dependent-models.md](dependent-models.md) — wood ID as identity (PUBLIC ⇒ ID at birth), while `JsonDefinitions` is only the place/scope.

## Overview

The `definitions` concept describes a structural area in the model where outsourced objects are collected instead of being fully inline-serialized at every usage site. A `JsonDefinitions` node therefore defines no mechanism for object identity, but a **place** resp. a hierarchical scope for definitions.

The identity of a referenced object is not managed by `JsonDefinitions` in this approach, but by the provider system. In the wood context this happens via a provider with a `synonym` and an object ID, so references can be formulated e.g. as `_woodLink: "save::123456"`.

## Basic idea

The model deliberately separates three things:

- `JsonType` describes **which kind** of object is allowed at a place.
- The provider system describes **which concrete object** is meant, i.e. identity and external addressing.
- `JsonDefinitions` describes **where** an outsourced object is stored within the model or JSON structure.

Thus `definitions` takes over the same kind of responsibility that in model-driven systems often appears as definition space, repository area or dedicated container for referenceable content. The node is therefore not an ID register and not a link resolver, but a structural collection point for objects that are later only to be referenced.

## Motivation

The concept is particularly useful when the same object instance occurs multiple times domain-wise or should be reachable from several places. Without `definitions`, an object would either have to be duplicated multiple times or there would be no clean separation between ownership structure and reference structure.

With a definitions area, an object can be written once at the intended place and only linked at all other places. That reduces redundancy, stabilizes identity and fits well with an editor like WoodJsonJack, where the same domain elements can be visible or usable at several places.

## Role of `JsonDefinitions`

A `JsonDefinitions` object (in package `de.jare.jsoncasted.model.item`, file: `JsonDefinitions.java`) forms a named scope within a hierarchical structure. It can contain local types and additionally further subordinate `JsonDefinitions` areas, so a tree of definition scopes arises.

The `JsonType`s registered in `JsonDefinitions` do not directly describe concrete instances, but which types may or are expected to be stored in this area as definitions. The actual instances only arise in connection with serialization, provider resolution and object-ID management.

### Implementation details of the `JsonDefinitions` class

The class `JsonDefinitions` offers the following central functionalities:

#### Core attributes
- **name**: the name of the definitions scope (immutable, final)
- **parent**: reference to the parent scope (can be null for root scopes)
- **types**: list of `JsonType` instances allowed in this scope
- **children**: list of subordinate `JsonDefinitions` scopes

#### Hierarchy operations
- `getParent()` / `hasParent()`: navigation to the parent instance
- `getRoot()`: determines the root of the definitions tree
- `getDepth()`: computes the nesting depth (0 for root)
- `isAncestorOf(JsonDefinitions)`: checks ancestor-descendant relationship

#### Type management
- `addType(JsonType)` / `addTypeIfAbsent(JsonType)`: adding types
- `removeType(JsonType)` / `removeType(String cName)`: removing types
- `getLocalType(String cName)`: looks up a type by canonical name
- `findType(String cName)`: recursive search in the entire subtree
- `containsLocalType(JsonType)` / `containsLocalType(String)`: existence check
- `getTypes()` / `getTypesDeep()`: access to all types (local and recursive)
- `hasTypes()` / `isEmpty()`: status checks

#### Child-scope management
- `addChild(JsonDefinitions)` / `addChildIfAbsent(JsonDefinitions)`: adding child scopes
- `removeChild(JsonDefinitions)` / `removeChild(String)`: removing child scopes
- `getChild(String)`: looks up a direct child scope by name
- `findDefinitions(String)`: recursive search for scope names
- `containsChild(JsonDefinitions)` / `containsChild(String)`: existence check
- `getChildren()` / `getChildrenDeep()`: access to all child scopes

#### Validation and consistency
- Cycle check: `addChild()` throws `IllegalArgumentException` on:
  - self-reference (scope contains itself)
  - circular hierarchy (child is ancestor of the parent scope)
  - already existing parent reference
- `clear()` / `clearTypes()` / `clearChildren()`: cleanup operations

#### Descriptor generation
- `describe()`: creates a `JsonDefinitionsDescriptor` for tooling purposes

## Interaction with fields

At the field level, the semantics are described via `FieldKind` (enum in `FieldKind.java`). A field can thus be attribute, containment or reference; in particular reference fields domain-wise point to an object that does not have to be embedded inline.

### `FieldKind` enum

The enum defines three field types:

- **ATTRIBUTE**: simple value field, no object reference (e.g. primitive types)
- **CONTAINMENT**: ownership/composition — the child is part of the parent tree (inline serialized)
- **REFERENCE**: reference field — points to another object via ID/link

Every `JsonField` (class `JsonField.java`) has a `FieldKind`, automatically determined:

```java
// in the JsonField constructor
this.kind = jType.isDefinitional() ? FieldKind.REFERENCE 
            : (jType.isPrimitive() ? FieldKind.ATTRIBUTE : FieldKind.CONTAINMENT);
```

Manual adjustment is possible via:
- `makeAsContainment()`: forces CONTAINMENT
- `makeAsReference()`: forces REFERENCE
- `makeAsDefinitional()`: forces DEFINITIONAL (field is an owner of the reference set)
- `setKind(FieldKind)`: direct assignment

**Persistence in the model description:** `kind` is a first-class field of `JsonFieldDescriptor` and is
persisted in `*_model.json` (the meta-model registers the `FieldKind` enum and declares `kind` on the field
descriptor), together with the collection sharing flags `sameCollection`/`equalsCollection`. A bundle running
from a file-based model description therefore round-trips field kinds; legacy files without `kind` load
with `kind == null` and consumers fall back to the type-based constructor defaults.

Once a field is treated as a reference, `definitions` is the natural target location for the outsourced representation of the referenced object. The field itself then only contains the link or the reference information, while the actual object representation lies in the matching definitions scope.

## Interaction with the provider system

The provider system encapsulates the external origin and addressing of referenced objects. In the WoodJsonJack architecture a provider defines a synonym and a file, so a link can use a namespace-like prefix plus ID (e.g. `save::123456`).

This keeps the responsibilities cleanly separated:

- **provider** govern file, namespace and identity resolution
- **`JsonDefinitions`** governs the structural storage location within the model
- **validators** and model rules check whether this structure is consistent

This separation is important because it keeps the definitions structure lightweight. `JsonDefinitions` does not have to create object IDs, parse links or resolve external sources; it only describes the place where defined objects belong.

## Hierarchy and scopes

`JsonDefinitions` is hierarchically structured. A scope has a name, can have local types, can contain children and can be searched recursively, e.g. for types or named definitions areas.

This allows modeling different definition levels, for example:
- **global definitions** at the model root for general, reusable types
- **specialized sub-areas** for certain subsystems or document segments
- **module-specific scopes** for domain-coherent definitions

The hierarchy thus serves not identification itself, but the **organization** and domain classification of definition objects.

### Example hierarchy

```
Model Root
└── definitions (root scope)
    ├── global
    │   ├── Person
    │   ├── Address
    │   └── Company
    └── domain
        ├── customer
        │   └── Customer
        └── order
            ├── Order
            └── OrderItem
```

## Descriptor view

For tooling and editor support, a `JsonDefinitions` tree can be converted into a `JsonDefinitionsDescriptor` (class in `JsonDefinitionsDescriptor.java`). This descriptor contains the scope hierarchy and the canonical type names, thus deliberately staying lightweight and not duplicating full type metadata.

### `JsonDefinitionsDescriptor` class

The descriptor offers a structural representation without the full `JsonType` objects:

#### Core attributes
- **name**: name of the descriptor scope (immutable, final)
- **parent**: reference to the parent descriptor
- **describedTypes**: Map<String, String> with canonical type names (key = value)
- **children**: list of child descriptors

#### Important methods
- `addType(String cName)`: adds a type name
- `addChild(JsonDefinitionsDescriptor)`: adds a child descriptor
- `validate()`: validates the consistency of the entire descriptor tree
- `findType(String)` / `findDefinitions(String)`: recursive search
- `getTypesDeep()` / `getChildrenDeep()`: recursive access

#### Advantages of the descriptor approach

1. **Lightweight**: only type names, no full type definitions
2. **Serializable**: simpler persistence for tooling
3. **Validatable**: own validation logic (e.g. check empty names)
4. **Tree structure**: preserves the hierarchical relationships

This is useful for inspection, UI display, model description and validation, because the structure of the definitions space remains visible without embedding all type objects again.

## Validation of the concept

A dedicated validation system was designed for the definitions concept, oriented on EMF-like validator architectures. The system is based on the following components:

### Validation architecture

1. **`ValidationContext`** (`ValidationContext.java`):
   - holds the validation context (model, result, information map)
   - offers convenience methods: `info()`, `warning()`, `error()`
   - every diagnostic has: severity, code, message, source

2. **`ValidationResult`** (`ValidationResult.java`):
   - collects `ValidationDiagnostic` entries
   - supports: `add()`, `merge()`, `isValid()`, `isClean()`
   - `isValid()`: true when no errors (warnings are allowed)
   - `isClean()`: true when no errors and no warnings

3. **`DefinitionsValidator`** (`DefinitionsValidator.java`):
   - functional interface for definitions-specific validators
   - method: `void validate(JsonDefinitions, ValidationContext)`

### Standard validators for definitions

In package `de.jare.jsoncasted.model.validation.defdefault`:

#### `EmptyDefinitionsNameValidator`

Checks that a definitions scope has a valid name:

```java
public class EmptyDefinitionsNameValidator implements DefinitionsValidator {
    public static final String EMPTY_DEFINITIONS_NAME_CODE = "definitions.name.blank";
    
    @Override
    public void validate(JsonDefinitions definitions, ValidationContext context) {
        if (definitions.getName() == null || definitions.getName().isBlank()) {
            context.error(EMPTY_DEFINITIONS_NAME_CODE, 
                         "Definitions name must not be blank.", 
                         definitions);
        }
    }
}
```

#### `DuplicateChildNameValidator`

Checks for duplicate child names within a scope:

```java
public class DuplicateChildNameValidator implements DefinitionsValidator {
    public static final String DUPLICATE_CHILD_NAME_CODE = "definitions.child.name.duplicate";
    
    @Override
    public void validate(JsonDefinitions definitions, ValidationContext context) {
        Set<String> childNames = new HashSet<>();
        Set<String> duplicateNames = new HashSet<>();
        
        for (JsonDefinitions child : definitions.childrenIterator()) {
            String name = child.getName();
            if (name != null && !name.isBlank()) {
                if (childNames.contains(name)) {
                    duplicateNames.add(name);
                } else {
                    childNames.add(name);
                }
            }
        }
        
        for (String duplicateName : duplicateNames) {
            context.error(DUPLICATE_CHILD_NAME_CODE,
                         "Duplicate child name in definitions scope: " + duplicateName,
                         definitions);
        }
    }
}
```

### Validator registration

The validators are registered via a modular system:

1. **`ValidatorContributor`** (`ValidatorContributor.java`):
   - interface for contributor classes
   - method: `void contributeValidators(ValidatorRegistry, JsonModel)`

2. **`ValidatorRegistry`** (`ValidatorRegistry.java`):
   - manages validators by category (model, type, field, definitions)
   - methods: `addModelValidator()`, `addTypeValidator()`, etc.

3. **`CoreValidatorContributor`** (`CoreValidatorContributor.java`):
   - registers the standard validators
   - adds `EmptyDefinitionsNameValidator` and `DuplicateChildNameValidator`

4. **`ValidationRunner`** (`ValidationRunner.java`):
   - runs the validation with all registered validators
   - processes the entire model (types, fields, definitions)

## Integration into the overall model

### `JsonModel` class

The central model (`JsonModel.java`) contains:
- a collection of `JsonType` instances (type definitions), held in the maps `classes`,
  `interfaces`, `enums` and — per `generation-levels.md` — **`strategies`** (M1a strategy entries
  that may declare `implements` of M2 interfaces)
- a **`generators` map** (`generation-levels.md` §2, package-tree.md C5): repo name → generator
  key (`classes`/`interfaces`/`enums`/`strategies` → `"<genSetKey>"`), binding each map/repo to
  a generator set of the bundle (M2 repos → OVERWRITE, M1a repos → MERGE)
- a `JsonDefinitions` instance as the root of the definitions tree
- methods for managing both structures

### Descriptor generation

The `JsonModelDescriptor` (`JsonModelDescriptor.java`) serves as the central registration point:
- manages `JsonTypeDescriptor` instances for all types
- contains `definitionsRoot` of type `JsonDefinitionsDescriptor`
- offers `setDefinitionsRoot()` for integration

The generation typically happens via:
```java
JsonModel model = ...;
JsonModelDescriptor modelDescriptor = model.describe();
JsonDefinitionsDescriptor definitionsDescriptor = 
    model.getDefinitionsRoot().describe();
modelDescriptor.setDefinitionsRoot(definitionsDescriptor);
```

## Advantages

| Aspect | Benefit |
|---|---|
| **Redundancy avoidance** | Objects do not have to be fully repeated at every usage site. |
| **Clear responsibilities** | Type, identity and storage location remain separated. |
| **Good editor support** | The definitions tree can be separately described, validated and visualized. |
| **Referenceability** | Multiply used objects can be defined once and linked many times. |
| **Extensibility** | Additional rules can be modularly supplemented via validators and contributors. |
| **Lightweight descriptors** | Descriptor classes enable efficient tooling integration. |

## Delimitation

`definitions` is **not**:

- **A general type register**: although `JsonType` assignments can be maintained there, it is primarily a structural container
- **A provider replacement**: identity and addressing are governed by providers
- **An ID management system**: object IDs are managed externally (e.g. by WoodProvider)
- **A link resolver**: resolving references is the job of the provider system

The concept is instead best understood as a **model-side definitions space**: a named, hierarchical place for objects whose identity is already governed elsewhere and which can therefore be pulled out of the inline structure and only referenced.

## Implementation example

### Creating a definitions hierarchy

```java
// root definitions scope
JsonDefinitions rootDefinitions = new JsonDefinitions("root");

// global scope for shared types
JsonDefinitions globalScope = new JsonDefinitions("global");
rootDefinitions.addChild(globalScope);

// domain-specific scopes
JsonDefinitions domainScope = new JsonDefinitions("domain");
rootDefinitions.addChild(domainScope);

JsonDefinitions customerScope = new JsonDefinitions("customer");
domainScope.addChild(customerScope);

// adding types
JsonType personType = ...; // JsonClass instance
JsonType addressType = ...;
globalScope.addType(personType);
globalScope.addType(addressType);

JsonType customerType = ...;
customerScope.addType(customerType);
```

### Running validation

```java
// create model with definitions
JsonModel model = new JsonModel();
model.setDefinitionsRoot(rootDefinitions);

// prepare validation
ValidationResult result = new ValidationResult();
ValidationContext context = new ValidationContext(model, result);

// register standard validators
ValidatorRegistry registry = new ValidatorRegistry();
CoreValidatorContributor contributor = new CoreValidatorContributor();
contributor.contributeValidators(registry, model);

// run validation
ValidationRunner runner = new ValidationRunner(registry);
runner.validate(model, result);

// check result
if (result.isValid()) {
    System.out.println("Model is valid");
} else {
    for (ValidationDiagnostic diagnostic : result.getDiagnostics()) {
        System.out.println(diagnostic.getSeverity() + ": " + 
                          diagnostic.getMessage());
    }
}
```

### Generating a descriptor for tooling

```java
// generate descriptor from JsonDefinitions
JsonDefinitionsDescriptor descriptor = 
    rootDefinitions.describe();

// analyze structure
System.out.println("Definitions root: " + descriptor.getName());
System.out.println("Depth level: " + descriptor.getDepth());
System.out.println("Local types: " + descriptor.typeNames());
System.out.println("Child scopes: " + descriptor.getChildren().size());

// recursive search
JsonDefinitionsDescriptor customerDesc = 
    descriptor.findDefinitions("customer");
if (customerDesc != null) {
    System.out.println("Customer scope found with " + 
                     customerDesc.size() + " types");
}

// validate the descriptor
try {
    descriptor.validate();
    System.out.println("Descriptor is valid");
} catch (IllegalStateException e) {
    System.err.println("Descriptor validation failed: " + e.getMessage());
}
```

## Conclusion

The definitions concept in jsonCasted/WoodJsonJack offers a clean separation between:
- **type definition** (what is allowed) → `JsonType`
- **object identity** (which concrete object) → provider system
- **structural storage location** (where it is stored) → `JsonDefinitions`

This architecture enables:
- clear responsibilities
- easy extensibility
- good tooling support
- consistent validation
- flexible hierarchies for complex models

Combined with the descriptor system and the modular validation framework, this creates a robust, maintainable system for managing referenceable objects in JSON structures.
