package de.jare.jsoncasted.model.item;

import de.jare.jsoncasted.model.item.JsonCParam;
import de.jare.jsoncasted.model.JsonType;
import de.jare.jsoncasted.model.item.JsonInter;
import de.jare.jsoncasted.model.JsonTypeVisibility;

import java.util.ArrayList;
import java.util.HashMap;
import de.jare.jsoncasted.model.item.JsonUnknown;
import de.jare.jsoncasted.model.ImportMode;
import de.jare.jsoncasted.model.JsonModel;
import de.jare.jsoncasted.model.item.JsonClass;
import de.jare.jsoncasted.model.item.JsonMap;
import de.jare.jsoncasted.model.item.JsonField;
import de.jare.jsoncasted.model.item.JsonAnnotation;
import de.jare.jsoncasted.model.JsonTypeOrigin;
import java.util.Map;
import de.jare.jsoncasted.model.item.JsonInterface;

public class JsonModelCloner {

    private final JsonModel source;
    private final JsonModel target;
    private final ImportMode mode;
    private final Map<String, JsonClass> classCache = new HashMap<>();
    private final Map<String, JsonInter> interCache = new HashMap<>();

    private JsonModelCloner(JsonModel source, JsonModel target) {
        this(source, target, ImportMode.FULL);
    }

    private JsonModelCloner(JsonModel source, JsonModel target, ImportMode mode) {
        this.source = source;
        this.target = target;
        this.mode = mode;
    }

    /**
     * Imports the own PUBLIC types of the source model plus the transitive closure of their field types into the
     * target model (Clone-at-Import, dependent-models.md §11 Variante B). Clones of PUBLIC types get origin
     * EXTERNAL, closure types that were PROTECTED in the source get DEEP_EXTERNAL. Own types of the target are never
     * overwritten (shadowing), clones are not re-exported (only origin OWN is imported). Pure model-level operation:
     * no descriptor is generated here.
     *
     * @param source the model whose PUBLIC types are imported
     * @param target the importing model
     * @return the number of directly imported (EXTERNAL) types
     */
    public static int importPublicTypes(JsonModel source, JsonModel target) {
        return importPublicTypes(source, target, ImportMode.FULL);
    }

    public static int importPublicTypes(JsonModel source, JsonModel target, ImportMode mode) {
        final JsonModelCloner cloner = new JsonModelCloner(source, target, mode);
        int count = 0;
        for (JsonClass jc : source.getClassesList()) {
            if (jc.getOrigin() != null || !JsonTypeVisibility.isPublic(jc.getVisibility())) {
                continue; // only own PUBLIC exports are imported; clones are not re-exported
            }
            if (target.getDeepClass(jc.getcName()) != null) {
                continue; // own type shadows the import
            }
            cloner.cloneClassDeep(jc, JsonTypeOrigin.EXTERNAL);
            count++;
        }
        for (JsonInter ji : source.getInterfacesList()) {
            if (ji.getOrigin() != null || !JsonTypeVisibility.isPublic(ji.getVisibility()) || !(ji instanceof JsonInterface)) {
                continue;
            }
            if (target.getDeepInter(ji.getcName()) != null) {
                continue;
            }
            cloner.cloneInterDeep((JsonInterface) ji, JsonTypeOrigin.EXTERNAL);
            count++;
        }
        return count;
    }

    private static JsonTypeOrigin originOf(JsonType type) {
        return JsonTypeVisibility.isPublic(type.getVisibility()) ? JsonTypeOrigin.EXTERNAL : JsonTypeOrigin.DEEP_EXTERNAL;
    }

    private JsonClass cloneClassDeep(JsonClass src, JsonTypeOrigin origin) {
        final JsonClass cached = classCache.get(src.getcName());
        if (cached != null) {
            return cached;
        }
        final JsonClass existing = target.getDeepClass(src.getcName());
        if (existing != null) {
            return existing; // Klon-Regel 2: bereits im Ziel gehostete Klasse (own ODER EXTERNAL aus anderem Import) wird akzeptiert, nie ueberklont
        }
        if (src instanceof JsonMap) {
            throw new IllegalArgumentException("Import of map type '" + src.getcName() + "' is not supported yet");
        }
        final JsonClass clone = new JsonClass(src.getcName(), src.getNodeType(), src.isSkippingNulls(), src.builderRef());
        clone.withSkippingEmpty(src.isSkippingEmpty());
        clone.withReflective(src.isReflective());
        clone.setValuesArray(src.getValuesArray());
        clone.setVisibility(JsonTypeVisibility.PROTECTED); // Klon-Regel 1: Origin ueberbügelt die Visibility - ein Klon ist nie PUBLIC (B kapselt A, C kapselt B und kennt A nicht)
        clone.setOrigin(origin);
        for (JsonAnnotation annotation : src.getAnnotations()) {
            clone.addAnnotation(copyAnnotation(annotation));
        }
        classCache.put(src.getcName(), clone); // before recursion: cycles end here
        if (src.getParent() != null) {
            clone.setParent(cloneClassDeep(src.getParent(), originOf(src.getParent())));
        }
        for (JsonField jf : src.fieldsInKeyOrder()) {
            final JsonType fieldType = jf.getjType();
            if (mode == ImportMode.SURFACE_ONLY && isCuttable(fieldType)) {
                continue; // SURFACE_ONLY: Feld auf DEEP_EXTERNAL-Typ wird gekappt, Typ wird nicht geklont
            }
            final JsonType remapped = remapType(fieldType);
            clone.putFieldCopy(jf instanceof JsonCParam
                    ? new JsonCParam((JsonCParam) jf, remapped)
                    : new JsonField(jf, remapped));
        }
        target.addClass(clone);
        return clone;
    }

    private JsonInter cloneInterDeep(JsonInterface src, JsonTypeOrigin origin) {
        final JsonInter cached = interCache.get(src.getcName());
        if (cached != null) {
            return cached;
        }
        final JsonInter existing = target.getDeepInter(src.getcName());
        if (existing != null) {
            return existing; // Klon-Regel 2: siehe oben
        }
        final JsonInterface clone = new JsonInterface(src.getcName(), src.builderRef());
        clone.setVisibility(JsonTypeVisibility.PROTECTED); // Klon-Regel 1: Origin ueberbügelt die Visibility - ein Klon ist nie PUBLIC
        clone.setOrigin(origin);
        for (JsonAnnotation annotation : src.getAnnotations()) {
            clone.addAnnotation(copyAnnotation(annotation));
        }
        interCache.put(src.getcName(), clone);
        for (JsonClass implementor : src.iterable()) {
            clone.addImplementorClone(cloneClassDeep(implementor, originOf(implementor)));
        }
        target.addInterface(clone);
        return clone;
    }

    /**
     * SURFACE_ONLY cut rule: a field is cut when its type would become DEEP_EXTERNAL (PROTECTED in the source) and
     * the target does not already host a type of that name (own or EXTERNAL from another import - those fields are
     * kept and remapped to the hosted entry). Primitives/boxes and the shared unknown type are never cut.
     */
    private boolean isCuttable(JsonType fieldType) {
        if (fieldType == null || fieldType instanceof JsonUnknown) {
            return false;
        }
        if (target.getDeepClass(fieldType.getcName()) != null || target.getDeepInter(fieldType.getcName()) != null) {
            return false; // already hosted in the target -> keep + remap
        }
        final JsonClass direct = fieldType.getDirectClass();
        if (direct == null || direct.isBoxOrPrimitive()) {
            if (!(fieldType instanceof JsonInter)) {
                return false; // primitives/boxes stay
            }
        }
        return originOf(fieldType) == JsonTypeOrigin.DEEP_EXTERNAL;
    }

    private JsonType remapType(JsonType type) {
        if (type == null) {
            return null;
        }
        final JsonClass inTarget = target.getDeepClass(type.getcName());
        if (inTarget != null) {
            return inTarget; // the importing model's own (or already cloned) type wins
        }
        if (type instanceof JsonUnknown) {
            return type; // the shared unknown/Object type is not cloned
        }
        if (type instanceof JsonInter) {
            return cloneInterDeep((JsonInterface) type, originOf(type));
        }
        final JsonClass direct = type.getDirectClass();
        if (direct == null || direct.isBoxOrPrimitive()) {
            return type; // primitives/boxes are shared instances
        }
        return cloneClassDeep(direct, originOf(direct));
    }

    private static JsonAnnotation copyAnnotation(JsonAnnotation annotation) {
        final JsonAnnotation copy = new JsonAnnotation(annotation.getName());
        copy.setValue(annotation.getValue());
        return copy;
    }

    private static boolean isDeepExternal(JsonType type) {
        return type != null && type.getOrigin() == JsonTypeOrigin.DEEP_EXTERNAL;
    }

    public static int cleanUpExternals(JsonModel model) {
        // 1) Felder/Parent/Implementoren auf DEEP_EXTERNAL kappen
        for (JsonClass jc : new ArrayList<>(model.getClassesList())) {
            for (JsonField jf : new ArrayList<>(jc.fieldsInKeyOrder())) {
                if (isDeepExternal(jf.getjType())) {
                    jc.removeField(jf.getfName());
                }
            }
            if (isDeepExternal(jc.getParent())) {
                jc.setParent(null);
            }
        }
        for (JsonInter ji : new ArrayList<>(model.getInterfacesList())) {
            if (ji instanceof JsonInterface jif) {
                jif.retainNonDeepExternalImplementors();
            }
        }
        // 2) DEEP_EXTERNAL-Typen entfernen
        int removed = 0;
        for (JsonClass jc : new ArrayList<>(model.getClassesList())) {
            if (jc.getOrigin() == JsonTypeOrigin.DEEP_EXTERNAL) {
                model.removeClass(jc.getcName());
                removed++;
            }
        }
        for (JsonInter ji : new ArrayList<>(model.getInterfacesList())) {
            if (ji.getOrigin() == JsonTypeOrigin.DEEP_EXTERNAL) {
                model.removeInter(ji.getcName());
                removed++;
            }
        }
        return removed;
    }

}
