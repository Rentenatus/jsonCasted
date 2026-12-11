/* <copyright>
 * Copyright (c) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.jsoncasted.io.convertservice;

import de.jare.debug.JsonDebugLevel;
import de.jare.jsoncasted.io.JsonParseException;
import de.jare.jsoncasted.lang.JsonNode;
import de.jare.jsoncasted.lang.JsonResource;
import de.jare.jsoncasted.lang.JsonTerms;
import static de.jare.jsoncasted.lang.JsonTerms.TERM_CLASS;
import static de.jare.jsoncasted.lang.JsonTerms.TERM_FILE_NAME;
import static de.jare.jsoncasted.lang.JsonTerms.TERM_WOOD_LINK;
import static de.jare.jsoncasted.lang.JsonTerms.TERM_WOOD_MODEL;
import static de.jare.jsoncasted.lang.JsonTerms.TERM_WOOD_OBJECT_ID;
import static de.jare.jsoncasted.lang.JsonTerms.TERM_WOOD_PROVIDERS;
import de.jare.jsoncasted.lang.LinkNodeEntry;
import de.jare.jsoncasted.lang.LinkingSet;
import de.jare.jsoncasted.model.descriptor.JsonModelDescriptor;
import de.jare.jsoncasted.model.descriptor.JsonTypeDescriptor;
import java.io.File;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * The WoodResolver class handles the resolution of wood (object reference) structures in JSON resources. It manages the
 * loading of external resources referenced via wood providers and coordinates the resolution process across multiple
 * resources.
 *
 * <p>
 * This class uses repository descriptors from the main descriptor to resolve types for external resources, without
 * requiring direct access to the JsonModel instances.
 * </p>
 *
 * @author Janusch Rentenatus
 */
public final class WoodElementResolver {

    /**
     * Private constructor to prevent instantiation of this utility class.
     *
     * @throws IllegalStateException Always thrown as this is a utility class.
     */
    private WoodElementResolver() {
        throw new IllegalStateException("Utility class");
    }

    /**
     * Creates a JsonParseException with source position information from the given node, if the node has position data
     * available.
     *
     * @param node the node that caused the error (may be null).
     * @param message the error message.
     * @return a JsonParseException with position prefix if available, otherwise without.
     */
    private static JsonParseException withPosition(JsonNode node, String message) {
        if (node != null && node.getSourceLine() != null) {
            Integer col = node.getSourceColumn();
            if (col != null) {
                return new JsonParseException(node.getSourceLine(), col, message);
            }
            return new JsonParseException(node.getSourceLine(), message);
        }
        return new JsonParseException(message);
    }

    /**
     * Wraps an existing JsonParseException with source position information from the given node, if the node has
     * position data and the exception does not already have a position prefix.
     *
     * @param node the node that caused the error (may be null).
     * @param ex the original exception.
     * @return a JsonParseException with position prefix if available, otherwise the original.
     */
    private static JsonParseException withPosition(JsonNode node, JsonParseException ex) {
        if (node != null && node.getSourceLine() != null && !ex.getMessage().startsWith("[")) {
            Integer col = node.getSourceColumn();
            if (col != null) {
                return new JsonParseException(node.getSourceLine(), col, ex.getMessage());
            }
            return new JsonParseException(node.getSourceLine(), ex.getMessage());
        }
        return ex;
    }

    /**
     * Resolves all wood references in a JsonSystem.This method attempts to resolve all object references within the
     * system, loading external resources as needed when providers are not found.Attempts to resolve all wood references
     * in a JsonSystem.This method processes the main resource and all registered resources, resolving object references
     * in an iterative manner.<p>
     * Repository descriptors are retrieved directly from the main descriptor's repoDescriptor map, without accessing
     * the JsonModel instances.
     * </p>
     *
     * @param container
     * @param resourceDescriptor
     * @param resolution The WoodResolution containing resolved objects, unresolved keys, and exceptions.
     * @param debugLevel The debug level for controlling debug output.
     */
    public static void resolve(JsonResource container, JsonModelDescriptor resourceDescriptor, WoodResolution resolution, JsonDebugLevel debugLevel) {

        LinkingSet linkingSet = Objects.requireNonNull(container.getLinkingSet(),
                "container.linkingSet must not be null");
        Set<String> remainingKeys = new LinkedHashSet<>(linkingSet.getObjectIdMap().keySet());
        boolean progress = !remainingKeys.isEmpty();

        ConvertService service = new ConvertService(container, resourceDescriptor, resolution, debugLevel);

        while (progress) {
            progress = resolveLoop(remainingKeys, service);
            // `progress` is true only if at least one object could be resolved—that is, only if the set has shrunk.
        }
        for (String unresolved : remainingKeys) {
            resolution.addUnresolvedKey(unresolved);
        }
    }

    /**
     * Performs one iteration of the resolution loop across all resources.
     * Keyed lists (array nodes) carry no class definition and resolve at field level
     * (convertListField / convertStubbedList), so this loop skips them without conversion and
     * removes them from the key set instead of letting them surface as unresolved.
     *
     * @param remainingKeys The set of keys that still need to be resolved.
     * @param service The convert service for resolution.
     * @return true if any progress was made (objects were resolved == the set has shrunk), false otherwise.
     */
    private static boolean resolveLoop(Set<String> remainingKeys, ConvertService service) {
        boolean progress = false;
        Set<String> resolvedThisRound = new LinkedHashSet<>();

        LinkingSet linkingSet = service.getLinkingSet();
        for (String key : remainingKeys) {
            LinkNodeEntry entry = linkingSet.getObjectIdMap().get(key);
            if (entry == null) {
                continue;
            }

            final JsonNode node = entry.getNode();
            if (node != null && node.isArray()) {
                resolvedThisRound.add(key);
                progress = true;
                continue;
            }
            if (!isConvertibleNow(node, linkingSet, service.getResolution())) {
                continue;
            }

            try {
                JsonTypeDescriptor typeDescriptor = resolveContextClass(node, key, service.getDescriptor());
                JsonObjectConverter.convertObject(node, key, typeDescriptor, service);
                resolvedThisRound.add(key);
                progress = true;
            } catch (JsonParseException ex) {
                service.getResolution().addException(withPosition(node, ex));
            }

        }
        remainingKeys.removeAll(resolvedThisRound);
        return progress;
    }

    /**
     * Checks if a JSON node can be converted now, i.e., all its dependencies are resolved.
     *
     * @param node The JSON node to check.
     * @param linkingSet The linking set for resolving object references.
     * @param resolution The current resolution state.
     * @return true if the node can be converted, false otherwise.
     */
    private static boolean isConvertibleNow(JsonNode node,
            LinkingSet linkingSet,
            WoodResolution resolution) {

        if (node == null) {
            return false;
        }
        final String providerName = linkingSet.getProviderName();

        if (node.isArray()) {
            for (JsonNode child : node.asArray()) {
                if (!isConvertibleNow(child, linkingSet, resolution)) {
                    return false;
                }
            }
            return true;
        }

        if (!node.isObject()) {
            return true;
        }

        try {
            String linkKey = node.getLink(providerName);
            if (linkKey != null) {
                if (!resolution.getUnmodifiableResolvedObjects().containsKey(linkKey)) {
                    return false;
                }
            }
            String idKey = node.getObjectId(providerName);
            if (idKey != null) {
                if (!resolution.getUnmodifiableResolvedObjects().containsKey(idKey)) {
                    return isConvertibleBelow(node, linkingSet, resolution);
                }
            }
        } catch (JsonParseException ex) {
            resolution.addException(withPosition(node, ex));
            return false;
        }

        // Objects without their own identity still carry dependencies in their
        // children (e.g. list fields whose stubs link to definitions), so the
        // children must be checked as well - otherwise a parent can convert
        // before the definitions its stubs point to are resolved.
        return isConvertibleBelow(node, linkingSet, resolution);
    }

    /**
     * Checks if all children of a JSON node can be converted now.
     *
     * @param node The JSON node whose children to check.
     * @param linkingSet The linking set for resolving object references.
     * @param resolution The current resolution state.
     * @return true if all children can be converted, false otherwise.
     */
    public static boolean isConvertibleBelow(JsonNode node,
            LinkingSet linkingSet,
            WoodResolution resolution) {
        if (node.asObjectValues() == null) {
            return false;
        }
        for (Map.Entry<String, JsonNode> entry : node.asObjectValues().entrySet()) {
            String key = entry.getKey();
            if (TERM_WOOD_OBJECT_ID.equals(key)
                    || TERM_WOOD_LINK.equals(key)
                    || TERM_CLASS.equals(key)
                    || TERM_WOOD_MODEL.equals(key)
                    || TERM_WOOD_PROVIDERS.equals(key)
                    || JsonTerms.TERM_WOOD_DEFINITIONS.equals(key)) {
                continue;
            }
            if (!isConvertibleNow(entry.getValue(), linkingSet, resolution)) {
                return false;
            }
        }
        return true;
    }

    /**
     * Resolves the context class for a JSON node by extracting the _class field.
     *
     * @param node The JSON node to resolve the class for.
     * @param descriptor The model descriptor for type lookup.
     * @return The resolved type descriptor.
     * @throws JsonParseException If the node is not an object, missing _class, or type not found.
     */
    private static JsonTypeDescriptor resolveContextClass(JsonNode node, String key, JsonModelDescriptor descriptor)
            throws JsonParseException {

        if (node == null || !node.isObject() || node.asObjectValues() == null) {
            throw withPosition(node, "Context node for " + key + " must be an object.");
        }

        JsonNode classNode = node.asObjectValues().get(JsonTerms.TERM_CLASS);
        if (classNode == null) {
            throw withPosition(node, "Missing _class on containment node for " + key + ".");
        }

        String className = classNode.toText();
        JsonTypeDescriptor typeDescriptor = descriptor.getTypePerceptive(className);

        if (typeDescriptor == null) {
            throw withPosition(classNode, "No JsonClass found in descriptor for key " + key + " and _class=" + className);
        }

        return typeDescriptor;
    }

    /**
     * Returns the object values of the {@code _woodModel} node found in the root object of the given resource, or
     * {@code null} if the resource, its root, or the {@code _woodModel} node is missing or not an object.
     *
     * @param resource The JSON resource to scan.
     * @return the values map of the {@code _woodModel} node, or {@code null}.
     */
    private static Map<String, JsonNode> getWoodModelValues(JsonResource resource) {
        if (resource == null || resource.getRoot() == null) {
            return null;
        }
        JsonNode root = resource.getRoot();
        if (!root.isObject()) {
            return null;
        }
        Map<String, JsonNode> values = root.asObjectValues();
        if (values == null) {
            return null;
        }
        JsonNode woodModelNode = values.get(TERM_WOOD_MODEL);
        if (woodModelNode == null || !woodModelNode.isObject()) {
            return null;
        }
        return woodModelNode.asObjectValues();
    }

    /**
     * Extracts the description file path from the {@code _woodModel} node in the root object. Returns the value of the
     * {@code fileName} field, or {@code null} when no {@code _woodModel} node or no {@code fileName} field is present.
     *
     * @param resource The JSON resource to scan.
     * @return the description file path, or {@code null} if not present.
     */
    public static String extractDescriptionFilePath(JsonResource resource) {
        Map<String, JsonNode> modelValues = getWoodModelValues(resource);
        if (modelValues == null) {
            return null;
        }
        JsonNode fileNameNode = modelValues.get(TERM_FILE_NAME);
        if (fileNameNode == null) {
            return null;
        }
        try {
            return fileNameNode.toText();
        } catch (JsonParseException ex) {
            return null;
        }
    }

    /**
     * Resolves a description file path relative to an original file. Tries the absolute path first, then resolves the
     * path relative to the directory of the original file, and finally strips a leading {@code ../} prefix and retries
     * relative resolution.
     *
     * @param descriptionFilePath the file path from the {@code _woodModel} node (may be {@code null}).
     * @param originalFile the source JSON file used as the resolution base (may be {@code null}).
     * @return the resolved {@link File} if it exists, or {@code null} if it cannot be found.
     */
    public static File findDescriptionFile(String descriptionFilePath, File originalFile) {
        if (descriptionFilePath == null || originalFile == null) {
            return null;
        }

        // 1. Absolute Pfade direkt testen
        try {
            Path descPath = Paths.get(descriptionFilePath);
            if (descPath.isAbsolute()) {
                File file = descPath.toFile();
                if (file.exists()) {
                    return file;
                }
            }
        } catch (Exception e) {
            // Ungueltiger Pfad, ignorieren
        }

        // 2. Pfad des Originalverzeichnisses
        Path originalDir = Paths.get(originalFile.getAbsolutePath()).getParent();
        if (originalDir == null) {
            originalDir = Paths.get(System.getProperty("user.dir")); // Fallback: Arbeitsverzeichnis
        }

        // 2a. Mit vollem Pfad (inkl. ../) versuchen
        try {
            Path resolved = originalDir.resolve(descriptionFilePath).normalize();
            File file = resolved.toFile();
            if (file.exists()) {
                return file;
            }
        } catch (Exception e) {
            // Pfadfehler, ignorieren
        }

        // 2b. OHNE "../"-Prefix im Originalverzeichnis suchen
        String cleanPath = descriptionFilePath.replaceFirst("^\\.\\./", "");
        try {
            Path direct = originalDir.resolve(cleanPath);
            File file = direct.toFile();
            if (file.exists()) {
                return file;
            }
        } catch (Exception e) {
            // Ignorieren
        }

        return null;
    }

    /**
     * Extracts description file mapping from the _woodModel node in the root object. When a _woodModel node contains a
     * fileName field (indicating JsonModelDescriptorAsFile), it extracts the file path and associates it with the model
     * name.
     *
     * @param resource The JSON resource to scan.
     * @param resolution The WoodResolution to populate with description file mapping.
     */
    public static void extractDescriptionFiles(JsonResource resource, WoodResolution resolution) {
        JsonNode fileNameNode = null;
        JsonNode modelNameNode = null;
        try {
            Map<String, JsonNode> modelValues = getWoodModelValues(resource);
            if (modelValues == null) {
                return;
            }
            fileNameNode = modelValues.get(TERM_FILE_NAME);
            modelNameNode = modelValues.get("modelName");
            if (fileNameNode == null || modelNameNode == null) {
                return;
            }
            String filePath = fileNameNode.toText();
            String modelName = modelNameNode.toText();
            if (filePath != null && modelName != null) {
                resolution.putDescriptionFile(modelName, filePath);
            }
        } catch (JsonParseException ex) {
            JsonNode causeNode = fileNameNode != null ? fileNameNode : modelNameNode;
            resolution.addException(withPosition(causeNode, ex));
        }
    }

}
