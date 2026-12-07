# jsonCasted (jc) — Handbook for Standalone Use (without WoodJsonJack)

> **What this book is:** a practical, example-driven manual for using the `jsoncasted`
> library on its own — no Swing UI (that lives in WoodJsonJack / `wjj`), no MCP server.
> Everything here runs in a plain Java 21 program, a service, a CLI, or a test.
>
> For the deep architecture see [../JSON_CASTED.md](../JSON_CASTED.md)
> (technical reference, 1800+ lines). This handbook is the *how-to* book.

---

## 1. What jsonCasted does in one paragraph

jsonCasted is a **type-safe JSON deserialization and casting engine**. You give it JSON
text plus a *model* (a whitelist of allowed classes/fields), and it produces fully
instantiated Java objects — with polymorphism, enums, collections, cross-file references
("wood links", EMF-style), and field-level validation. It can also write Java objects
back to JSON. Security comes from the whitelist: unknown `_class` values are rejected
in strict mode instead of being instantiated.

```
JSON text ──▶ JsonResource (raw parse) ──▶ JsonNode/JsonItem (typed tree, refs resolved)
                                                              │
Java objects ◀── BuilderService/JsonBuilder ◀─────────────────┘
```

---

## 2. Setup

Maven (Java 21):

```xml
<dependency>
    <groupId>de.jare.jsoncasted</groupId>
    <artifactId>jsoncasted</artifactId>
    <version>0.1.0-SNAPSHOT</version>
</dependency>
```

Build from source: `mvn install` in this repository (installs the jar into `~/.m2`).
The library has **no third-party dependencies**.

---

## 3. Quickstart — JSON in, Java objects out (5 steps)

A complete minimal example. Model classes:

```java
package com.example;

public class Logging {
    private String level;
    private String path;
    public String getLevel() { return level; }
    public void setLevel(String level) { this.level = level; }
    public String getPath() { return path; }
    public void setPath(String path) { this.path = path; }
}

public class ConfigRoot {
    private Logging mainLogging;
    private java.util.List<String> comments;
    public Logging getMainLogging() { return mainLogging; }
    public void setMainLogging(Logging l) { this.mainLogging = l; }
    public java.util.List<String> getComments() { return comments; }
    public void setComments(java.util.List<String> c) { this.comments = c; }
}
```

The model definition (programmatic — this *is* the whitelist):

```java
package com.example;

import de.jare.jsoncasted.io.JsonItemDefinition;
import de.jare.jsoncasted.model.JsonClass;
import de.jare.jsoncasted.model.JsonModel;
import de.jare.jsoncasted.model.descriptor.JsonModelDescriptor;
import static de.jare.jsoncasted.model.JsonCollectionType.LIST;

public class AppDefinition implements JsonItemDefinition {

    private final JsonModel model = new JsonModel("MyApp");
    private final JsonClass root;

    public AppDefinition() {
        model.addBasicModel();                       // String, Boolean, numbers, ...
        JsonClass asString = model.getJsonClass("String");

        JsonClass logging = model.newJsonReflect(Logging.class);
        logging.addField("level", asString);
        logging.addField("path", asString);

        root = model.newJsonReflect(ConfigRoot.class);
        root.addField("mainLogging", logging);
        root.addField("comments", asString, LIST);   // List<String>
        model.addClass(root);
    }

    @Override public JsonModel getModel() { return model; }
    @Override public JsonModelDescriptor getDescriptor() { return model.describe(); }
    @Override public JsonClass getRootClass() { return root; }
}
```

The pipeline (this exact 5-step shape is used everywhere in jc/jce/wjj):

```java
import de.jare.jsoncasted.io.JsonDebugLevel;
import de.jare.jsoncasted.io.parserservice.JsonParserService;
import de.jare.jsoncasted.io.JsonParser;
import de.jare.jsoncasted.item.JsonItem;
import de.jare.jsoncasted.item.builder.JsonBuilder;
import de.jare.jsoncasted.lang.JsonResource;
import de.jare.jsoncasted.lang.WoodResolution;

public class Main {
    public static void main(String[] args) throws Exception {
        AppDefinition definition = new AppDefinition();

        // 1. parse raw JSON (string, file, URL, Reader all supported)
        String json = """
            {
              "mainLogging": { "level": "10", "path": "./logs" },
              "comments": ["first", "second"]
            }
            """;
        JsonResource resource = JsonParserService.parse(json, JsonDebugLevel.SIMPLE);

        // 2. resolve references + convert to a typed tree
        WoodResolution resolution = JsonParser.parse(
                resource, definition.getDescriptor(),
                definition.getRootClass().getcName(), JsonDebugLevel.SIMPLE);

        // 3. typed model tree
        JsonItem item = resolution.getAnswer();

        // 4. build Java objects (strict=false -> unknown classes become null, not exceptions)
        Object result = JsonBuilder.buildInstance(definition.getModel(), false, item);

        // 5. cast and use
        ConfigRoot cfg = (ConfigRoot) result;
        System.out.println(cfg.getMainLogging().getLevel());   // 10
        System.out.println(cfg.getComments());                  // [first, second]
    }
}
```

Notes:

- `JsonParser.parse(resource, descriptor, rootClassName)` needs the root class name
  (`definition.getRootClass().getcName()`), because the JSON itself may not carry `_class`.
- Add `"_class": "com.example.ConfigRoot"` to the JSON if you prefer explicit typing;
  the root class name parameter still wins as fallback.

---

## 4. Parsing entry points

`de.jare.jsoncasted.io.parserservice.JsonParserService`:

```java
JsonResource r1 = JsonParserService.parse(String json, JsonDebugLevel level);
JsonResource r2 = JsonParserService.parse(File file, JsonDebugLevel level);
JsonResource r3 = JsonParserService.parse(URL url, JsonDebugLevel level);
JsonResource r4 = JsonParserService.parse(Reader reader, String filename, JsonDebugLevel level);
```

- `JsonDebugLevel` — `NONE / SIMPLE / INFO / DETAIL` controls parser logging.
- Parse errors are `JsonParseException` with a structured position in the message:
  `"[line:col] message"` (line 1-based, column 0-based) — always show this to users,
  it is meant for diagnostics, not just failures.
- The raw tree is `JsonResource` → `JsonNode` (`getRoot()`, `asObjectValues()`,
  `asArray()`, `asText()`, `asLong()`, `asNumber()`, `asBoolean()`, `getType()`).
  You can work with the raw tree alone if you do not need typed objects.

Lenient dialect note: the parser accepts **wood-JSON** (unquoted member keys), so files
written by jsonCasted itself re-parse fine. Strict JSON is of course accepted too.

---

## 5. Model definition (the whitelist)

### 5.1 Basic types

`model.addBasicModel()` registers `String`, `Boolean`, `Long`/`Integer`/`Double`
(number classes), etc. Grab them by name:

```java
JsonClass asString  = model.getJsonClass("String");
JsonClass asBoolean = model.getJsonClass("Boolean");
JsonClass asLong    = model.getJsonClass("long");
```

### 5.2 Reflect a Java class

```java
JsonClass logging = model.newJsonReflect(Logging.class);            // fields via getters/setters
JsonClass strict  = model.newJsonReflect(Logging.class, true);      // skippingNulls: nulls omitted on write
JsonClass named   = model.newJsonReflectIndividually(Logging.class, "com.example.LoggingV2");
```

Fields are declared explicitly (whitelist!):

```java
logging.addField("level", asString);                    // scalar
logging.addField("path", asString);
root.addField("comments", asString, LIST);              // List<String>
root.addField("tags", asString, ARRAY);                 // String[]
root.addField("props", asString, "getProps", "setProps"); // explicit getter/setter
```

`addField` overloads (see `JsonClass`): `(jsonName, type)`, `(jsonName, type, collectionType)`,
`(jsonName, type, getter, setter)`, plus variants taking a `JsonValidationMethod`.

### 5.3 Constructor parameters (immutable objects)

```java
public class Point {
    private final int x, y;
    public Point(int x, int y) { this.x = x; this.y = y; }
    public int getX() { return x; } public int getY() { return y; }
}

JsonClass point = model.newJsonReflect(Point.class);
point.addCParam("x", model.getJsonClass("long"));
point.addCParam("y", model.getJsonClass("long"));
// JSON {"_class":"Point","x":1,"y":2} -> new Point(1, 2)
```

### 5.4 Enums

```java
JsonClass profileType = model.newJsonEnumByName(ConfigProfileType.class);
// JSON uses the enum constant NAME ("DEV"), not the ordinal
```

### 5.5 Maps

```java
JsonMap stringMap = model.newRawJsonMapIndividually(JsonInstance.class, (String) null, asString);
```

### 5.6 Annotations on model elements (doc, editString, ...)

```java
import de.jare.jsoncasted.model.item.JsonAnnotation;
logging.addField("level", asString).addAnnotation(JsonAnnotation.doc("Log level of this logger."));
```

Annotations are stored in the model and serialized into the description file as `@doc`
style keys — this is what editors (wjj) display.

### 5.7 The description file (`_woodModel`) — save and reload a model

A `JsonModel` can describe itself as JSON (the "description"), which is the same format
jce/wjj read from a file's `_woodModel` member:

```java
JsonModelDescriptor descriptor = model.describe();
descriptor.saveAs("myapp_description.json");          // write the description file

// read it back: parse the description file against the meta model
// (de.jare.jsoncasted.model.descriptor.def.JsonModelDescriptorDefinition)
JsonModelDescriptorDefinition meta = JsonModelDescriptorDefinition.getInstance();
JsonResource raw = JsonParserService.parse(new File("myapp_description.json"), JsonDebugLevel.SIMPLE);
WoodResolution res = JsonParser.parse(raw, meta.getDescriptor(), meta.getRootClass().getcName(), JsonDebugLevel.SIMPLE);
JsonModelDescriptor loaded = (JsonModelDescriptor) JsonBuilder.buildInstance(meta.getModel(), false, res.getAnswer());
```

Round-trip: `JsonConfigDefinition.getInstance().getDescriptor().saveAs(...)` is the
pattern used in tests (`JsonEditServerExtrasTestNG`). A JSON file that carries
`"_woodModel": { "name": "...", "fileName": "..." }` points at its description file.

### 5.8 Polymorphism

Register interfaces/abstract classes and their implementations; JSON picks the concrete
type via `_class`:

```java
JsonInterface feature = model.newJsonInterface(ConfigFeature.class);
model.addClass(model.newJsonReflect(ConcreteFeatureA.class, feature));
// JSON: { "_class": "com.example.ConcreteFeatureA", ... }
```

---

## 6. Wood references (cross-file links, EMF-style)

Three meta keys (constants in `de.jare.jsoncasted.lang.JsonTerms`):

| key | meaning |
|---|---|
| `_woodObjectId` | this object's stable id (qualified by its provider) |
| `_woodLink` | reference to another object: `"provider::id"` |
| `_woodProviders` | root-level array declaring provider synonyms → files |

```java
String mainJson = """
    {
      "_woodProviders": [ { "synonym": "data", "filename": "data.json" } ],
      "person": { "_woodLink": "data::person-1" }
    }
    """;
String dataJson = """
    { "person-1": { "_woodObjectId": "person-1", "_class": "com.example.Person", "name": "Alice" } }
    """;

JsonSystem sys = JsonSystem.of(JsonParserService.parse(mainJson, JsonDebugLevel.SIMPLE));
WoodProxyResolver.resolveProviders(sys, JsonDebugLevel.INFO);          // loads data.json
WoodResolution resolution = new WoodResolution();
WoodElementResolver.resolve(sys.getMainResource(), definition.getDescriptor(), resolution, JsonDebugLevel.INFO);
JsonItem item = JsonNodeConverter.convert(sys.getMainResource(),
        definition.getRootClass().getcName(), definition.getDescriptor(), resolution, JsonDebugLevel.INFO);
ConfigRoot root = (ConfigRoot) JsonBuilder.buildInstance(definition.getModel(), false, item);
// root.getPerson().getName() == "Alice"  (the object from the other file)
```

`this::` / `self::` prefixes resolve against the current provider (`JsonTerms.SELF_SYNONYM` /
`THIS_SYNONYM`, `::` separator).

### 6.1 Complete meta-key reference (`JsonTerms`)

Every constant of `de.jare.jsoncasted.lang.JsonTerms`, what it means, and where it is handled:

| constant | JSON key / value | meaning | handled in |
|---|---|---|---|
| `TERM_CLASS` | `_class` | polymorphic discriminator: concrete type key of a node | `CastingParser`, `JsonClass` |
| `TERM_WOOD_OBJECT_ID` | `_woodObjectId` | stable object identity within a resource (provider-qualified) | `WoodIdParser`, `LinkingSet` |
| `TERM_WOOD_LINK` | `_woodLink` | reference to another object, `"synonym::id"` | `WoodElementResolver` |
| `TERM_RESOLVER_ID` | `_resolverId` | resolver identifier, e.g. used during cycle resolution | resolver internals |
| `TERM_CYCLE_RESOLVER_ID` | `_cycle_resolverId` | cycle-resolver identifier (see §"Cycle handling") | `JsonParser.checkCycles` |
| `TERM_WOOD_PROVIDERS` | `_woodProviders` | root-level array of external provider definitions (`synonym` + `fileName`) | `WoodProxyResolver`, jce `EditTreeWriter.writeWoodProviders` |
| `TERM_WOOD_MODEL` | `_woodModel` | model reference in a save file: `{ "name": …, "fileName": … }` → description file | jce `EditTreeWriter.writeWoodModel`, `WoodElementResolver.extractDescriptionFilePath` |
| `TERM_WOOD_SCRIPT` | `_woodScript` | script-hook section (Python scripts running after edits) — consumed by jce `python_api.ScriptHook`, see the jce handbook §4.4 | jce `JsonTreeConverter`/`EditTreeWriter` |
| `TERM_WOOD_DEFINITIONS` | `_woodDefinitions` | container for detached-but-referenced objects (deleted yet still linked) | `RootParser`, jce `EditTreeWriter.writeWoodDefinitions` |
| `SELF_SYNONYM` / `THIS_SYNONYM` | `self` / `this` | provider synonyms for self-reference | `JsonTerms` |
| `COLONCOLON` | `::` | link separator (`synonym::id`) | link parsing |
| `PREFIX_THIS` / `PREFIX_SELF` | `this::` / `self::` | derived link prefixes | link normalization |
| `TERM_FILE_NAME` | `fileName` | member of `_woodModel` / `_woodProviders` entries: the file path | `WoodElementResolver.findDescriptionFile` |
| `TERM_ANNOTATION_ALLOWED_TYPE_KEYS` | `@allowedTypeKeys` | annotation: whitelist of concrete type keys allowed in an unrestricted collection field (e.g. `JsonRepo.contents`) | wjj hard mode (`model.allowedTypeKeys`) |
| `TERM_ANNOTATION_SORTABLE_LIST` | `@sortableList:<field>` | annotation: names of `DslComparatorDef` comparators offered for sorting that collection field | wjj Sort submenu (`SortNodesCommand`) |
| `ROOT_OBJECT_TYPE` | `Object` | type name of the root Object interface — element type of unrestricted polymorphic collections | model basic types |

---

## 7. Building Java objects

```java
// strict: any unknown class / build error -> JsonBuildException
Object strict = JsonBuilder.buildInstance(model, true, item);

// lenient: unknown classes become null, build continues
Object lenient = JsonBuilder.buildInstance(model, false, item);
```

Custom instantiation logic via `JsonModellClassBuilder` (register on the JsonClass), or use
`BuilderService` directly for lower-level control:

```java
import de.jare.jsoncasted.item.builder.BuilderService;
BuilderService builders = new BuilderService(model, true);   // strict
Object o = builders.buildObject(item);
```

---

## 8. Writing JSON back

```java
import de.jare.jsoncasted.io.JsonObjectWriter;   // Java object -> JSON
import de.jare.jsoncasted.io.JsonItemWriter;     // JsonItem (typed tree) -> JSON
import de.jare.jsoncasted.io.JsonNodeWriter;     // JsonNode (raw tree) -> JSON

// Java object graph -> JSON string (uses the model of the definition)
String json = JsonObjectWriter.writeToString(configRoot, definition, definition.getRootClass());
JsonObjectWriter.write(configRoot, new File("out.json"), definition, definition.getRootClass());

// typed tree / raw tree
String s2 = JsonItemWriter.writeToString(item);
String s3 = JsonNodeWriter.writeToString(resource.getRoot());
```

Null handling depends on the class's `skippingNulls` flag (§5.2). Writing is whitelist
driven as well: only declared fields are written.

---

## 9. Validation

Two levels:

1. **Build-time** — strict mode (`buildInstance(model, true, item)`) throws
   `JsonBuildException` on unknown classes/fields.
2. **Field validation methods** — declared per field:

```java
import static de.jare.jsoncasted.io.JsonValidationMethod.ENDSWITH;
import static de.jare.jsoncasted.io.JsonValidationMethod.EQUALS;

logging.addField("level", asString, "getLevel", "setLevel", JsonCollectionType.NONE, ENDSWITH);
// allowed: NONE, EQUALS, ENDSWITH — the field value is checked against the annotation value
```

3. **Model validation** — `ValidationRunner.validate(JsonModel)` returns
   `ValidationResult<ValidationDiagnostic>` (errors/warnings about the model itself):

```java
import de.jare.jsoncasted.validation.model.ValidationRunner;
ValidationResult<ValidationDiagnostic> res = new ValidationRunner().validate(model);
res.getErrors().forEach(d -> System.err.println(d.getMessage()));
```

---

## 10. Repositories / multi-file projects

`de.jare.jsoncasted.model.JsonRepo` holds named contents and sub-repos;
`de.jare.jsoncasted.project` builds multi-file projects on top (provider wiring is the
`_woodProviders` mechanism of §6).

```java
JsonRepo repo = new JsonRepo("myProject");
repo.getContents().add(parsedResource);
```

---

## 11. Errors, security, limits

| situation | type | notes |
|---|---|---|
| malformed JSON | `JsonParseException` | message carries `[line:col]` — surface it in UI/CLI |
| unknown `_class` in strict mode | `JsonBuildException` | the whitelist doing its job |
| write errors | `JsonWriteException` | |
| cycles in references | `JsonParser.checkCycles(resolution)` | call after parsing a resolution |

Security model: **nothing outside the model is instantiated**. Keep the model small;
that is the whole point of the whitelist.

---

## 12. Complete CLI skeleton

```java
public class JcCli {
    public static void main(String[] args) throws Exception {
        AppDefinition def = new AppDefinition();
        File in = new File(args[0]);
        try {
            JsonResource res = JsonParserService.parse(in, JsonDebugLevel.SIMPLE);
            WoodResolution resolution = JsonParser.parse(res, def.getDescriptor(),
                    def.getRootClass().getcName(), JsonDebugLevel.SIMPLE);
            JsonItem item = resolution.getAnswer();
            JsonParser.checkCycles(resolution);
            Object built = JsonBuilder.buildInstance(def.getModel(), true, item); // strict
            ConfigRoot cfg = (ConfigRoot) built;
            System.out.println("level=" + cfg.getMainLogging().getLevel());
            // write back
            JsonObjectWriter.write(cfg, new File(args[1]), def, def.getRootClass());
        } catch (JsonParseException e) {
            System.err.println("Parse error: " + e.getMessage());   // contains [line:col]
            System.exit(2);
        } catch (JsonBuildException e) {
            System.err.println("Build error (whitelist): " + e.getMessage());
            System.exit(3);
        }
    }
}
```

---

## 13. Where to see more executable examples

- `test/` — the TestNG suite (`mvn test`) is full of runnable usage examples
  (parse/build/write/refs/validation round trips).
- `src/de/jare/jsonconfig/` — a complete worked model (`JsonConfigDefinition` +
  item classes `ConfigRoot`, `ConfigLogging`, `ConfigProfile`, ...) used as the seed
  model across jc/jce tests.
- `docs/JSON_CASTED.md` §8–§14 — advanced features and full API reference.
