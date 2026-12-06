/* <copyright>
 * Copyright (C) 2022 Janusch Rentenatus & Thomas Weber 
 * Copyright (c) 2025, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.jsoncasted.io;

import de.jare.jsoncasted.io.JsonCastingLevel;
import de.jare.debug.JsonDebugLevel;
import de.jare.jsoncasted.io.writer.record.DefinitionsContext;
import de.jare.jsoncasted.io.writer.strategy.DefinitionalStrategy;
import de.jare.jsoncasted.io.writer.strategy.PrintStrategy;
import de.jare.jsoncasted.io.writer.walker.ObjectCircleScannerWalker;
import de.jare.jsoncasted.io.writer.walker.RootObjectWriteWalker;
import de.jare.jsoncasted.model.JsonModel;
import de.jare.jsoncasted.model.descriptor.JsonModelDescriptor;
import de.jare.jsoncasted.model.descriptor.def.JsonModelDescriptorDefinition;
import de.jare.jsoncasted.model.item.JsonClass;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileNotFoundException;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.PrintWriter;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * The JsonObjectWriter class provides utility methods for serializing Java objects into JSON format. It supports
 * writing to strings, files, and output streams with configurable character encoding.
 *
 * @author Janusch Rentenatus
 */
public class JsonObjectWriter {

    /**
     * Serializes an object to a JSON string using the specified character encoding.
     *
     * @param ob The object to serialize.
     * @param definition The JSON item definition containing model information.
     * @param root The root JSON class for the object.
     * @param charsetName The name of a supported null null     {@linkplain java.nio.charset.Charset
     *                    charset}, for example "UTF-8".
     * @return JSON string representation of the object.
     * @throws JsonParseException If parsing fails during serialization.
     * @throws IOException If an I/O error occurs during writing.
     * @throws JsonWriteException
     */
    public static String writeToString(Object ob, JsonItemDefinition definition, JsonClass root, String charsetName)
            throws JsonParseException, IOException, JsonWriteException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        write(ob, out, definition, root);
        return new String(out.toByteArray(), java.nio.charset.Charset.forName(charsetName));
    }

    /**
     * Serializes an object to a JSON string using the default character encoding.
     *
     * @param ob The object to serialize.
     * @param definition The JSON item definition containing model information.
     * @param root The root JSON class for the object.
     * @return JSON string representation of the object.
     * @throws JsonParseException If parsing fails during serialization.
     * @throws IOException If an I/O error occurs during writing.
     * @throws JsonWriteException
     */
    public static String writeToString(Object ob, JsonItemDefinition definition, JsonClass root)
            throws JsonParseException, IOException, JsonWriteException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        write(ob, out, definition, root);
        return new String(out.toByteArray(), java.nio.charset.StandardCharsets.UTF_8);
    }

    /**
     * Serializes an object and writes it to a file.
     *
     * @param ob The object to serialize.
     * @param fileObject The target file to write the JSON output.
     * @param definition The JSON item definition containing model information.
     * @param root The root JSON class for the object.
     * @throws JsonParseException If parsing fails during serialization.
     * @throws IOException If an I/O error occurs during writing.
     * @throws JsonWriteException
     */
    public static void write(Object ob, File fileObject, JsonItemDefinition definition, JsonClass root)
            throws JsonParseException, IOException, JsonWriteException {
        writeAtomic(fileObject, out -> write(ob, out, definition, root));
    }

    /**
     * Serializes an object and writes it to a file, using a separate model file for metadata.
     *
     * @param ob The object to serialize.
     * @param fileObject The target file to write the JSON output.
     * @param fileModel The file to write the model metadata.
     * @param definition The JSON item definition containing model information.
     * @param root The root JSON class for the object.
     * @throws JsonParseException If parsing fails during serialization.
     * @throws IOException If an I/O error occurs during writing.
     * @throws JsonWriteException
     */
    public static void write(Object ob, File fileObject, File fileModel, JsonItemDefinition definition, JsonClass root)
            throws JsonParseException, IOException, JsonWriteException {
        writeAtomic(fileModel, out -> {
            JsonModelDescriptor desc = definition.getModel().getOrCreateDescriptor();
            definition.getModel().withSelfDescription(false);   // only filename
            JsonItemDefinition descDefinition = JsonModelDescriptorDefinition.INSTANCE;
            write(desc, out, descDefinition, descDefinition.getRootClass());
        });
        writeAtomic(fileObject, out -> {
            final DefinitionsContext definitionsContext = new DefinitionsContext(definition.getModel(),
                    fileModel.getAbsolutePath());
            definitionsContext.setWoodIdLevel(definition.getWoodIdLevel());
            write(ob, out, definitionsContext, definition.getCastingLevel(), root, JsonDebugLevel.SIMPLE);
        });
    }

    /**
     * Serializes an object to a JSON string using the specified character encoding.Uses the default root class from the
     * definition.
     *
     * @param ob The object to serialize.
     * @param definition The JSON item definition containing model information.
     * @param charsetName The name of a supported charset, for example "UTF-8".
     * @return JSON string representation of the object.
     * @throws JsonParseException If parsing fails during serialization.
     * @throws IOException If an I/O error occurs during writing.
     * @throws JsonWriteException
     */
    public static String writeToString(Object ob, JsonItemDefinition definition, String charsetName)
            throws JsonParseException, IOException, JsonWriteException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        write(ob, out, definition, definition.getRootClass());
        return new String(out.toByteArray(), java.nio.charset.Charset.forName(charsetName));
    }

    /**
     * Serializes an object to a JSON string using the default character encoding.Uses the default root class from the
     * definition.
     *
     * @param ob The object to serialize.
     * @param definition The JSON item definition containing model information.
     * @return JSON string representation of the object.
     * @throws JsonParseException If parsing fails during serialization.
     * @throws IOException If an I/O error occurs during writing.
     * @throws JsonWriteException
     */
    public static String writeToString(Object ob, JsonItemDefinition definition)
            throws JsonParseException, IOException, JsonWriteException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        write(ob, out, definition, definition.getRootClass());
        return new String(out.toByteArray(), java.nio.charset.StandardCharsets.UTF_8);
    }

    /**
     * Serializes an object and writes it to a file. Uses the default root class from the definition.
     *
     * @param ob The object to serialize.
     * @param file The target file to write the JSON output.
     * @param definition The JSON item definition containing model information.
     * @throws JsonParseException If parsing fails during serialization.
     * @throws IOException If an I/O error occurs during writing.
     */
    public static void write(Object ob, File file, JsonItemDefinition definition)
            throws JsonParseException, IOException, JsonWriteException {
        writeAtomic(file, out -> write(ob, out, definition, definition.getRootClass()));
    }

    /**
     * Serializes an object to an output stream.
     *
     * @param ob The object to serialize.
     * @param out The output stream to write the JSON output.
     * @param definition The JSON item definition containing model information.
     * @param root The root JSON class for the object.
     * @throws IOException If an I/O error occurs during writing.
     * @throws JsonParseException If parsing fails during serialization.
     * @throws JsonWriteException
     */
    public static void write(Object ob, OutputStream out, JsonItemDefinition definition, JsonClass root)
            throws IOException, JsonParseException, JsonWriteException {
        final DefinitionsContext definitionsContext = new DefinitionsContext(definition.getModel(), null);
        definitionsContext.setWoodIdLevel(definition.getWoodIdLevel());
        write(ob, out, definitionsContext, definition.getCastingLevel(), root, JsonDebugLevel.SIMPLE);
    }

    /**
     * Serializes an object to an output stream with debug level.
     *
     * @param ob The object to serialize.
     * @param out The output stream to write the JSON output.
     * @param definition The JSON item definition containing model information.
     * @param root The root JSON class for the object.
     * @param debugLevel The debug level for controlling debug output.
     * @throws IOException If an I/O error occurs during writing.
     * @throws JsonWriteException If writing fails due to serialization errors.
     * @throws JsonParseException If parsing fails during serialization.
     */
    public static void write(Object ob, OutputStream out, JsonItemDefinition definition, JsonClass root,
            JsonDebugLevel debugLevel) throws IOException, JsonWriteException, JsonParseException {
        final DefinitionsContext definitionsContext = new DefinitionsContext(definition.getModel(), null);
        definitionsContext.setWoodIdLevel(definition.getWoodIdLevel());
        write(ob, out, definitionsContext, definition.getCastingLevel(), root, debugLevel);
    }

    /**
     * Serializes an object to an output stream.
     *
     * @param ob The object to serialize.
     * @param out The output stream to write the JSON output.
     * @param model
     * @param castingLevel
     * @param root The root JSON class for the object.
     * @throws IOException If an I/O error occurs during writing.
     * @throws JsonParseException If parsing fails during serialization.
     * @throws JsonWriteException
     */
    public static void write(Object ob, OutputStream out, JsonModel model, JsonCastingLevel castingLevel,
            JsonClass root) throws IOException, JsonParseException, JsonWriteException {
        final DefinitionsContext definitionsContext = new DefinitionsContext(model, null);
        write(ob, out, definitionsContext, castingLevel, root, JsonDebugLevel.SIMPLE);
    }

    /**
     * Serializes an object to an output stream with debug level.
     *
     * @param ob The object to serialize.
     * @param out The output stream to write the JSON output.
     * @param definitionsContext The definitions context containing model information.
     * @param castingLevel The casting level for controlling type casting during serialization.
     * @param root The root JSON class for the object.
     * @param debugLevel The debug level for controlling debug output.
     * @throws IOException If an I/O error occurs during writing.
     * @throws JsonWriteException If writing fails due to serialization errors.
     * @throws JsonParseException If parsing fails during serialization.
     */
    public static void write(Object ob, OutputStream out, DefinitionsContext definitionsContext,
            JsonCastingLevel castingLevel, JsonClass root, JsonDebugLevel debugLevel)
            throws IOException, JsonWriteException, JsonParseException {
        final PrintWriter prn = new PrintWriter(AtomicFileWrite.bounded(out));
        final PrintStrategy printStrategy = new PrintStrategy(prn);

        writeInjection(ob, definitionsContext, root, castingLevel, debugLevel);

        final RootObjectWriteWalker walker = new RootObjectWriteWalker(printStrategy, definitionsContext, root,
                castingLevel, debugLevel);
        walker.writeRoot(ob);

        prn.flush();
        if (prn.checkError()) {
            throw new IOException("JsonObjectWriter guard: output exceeds " + AtomicFileWrite.maxOutputBytes()
                    + " bytes (or stream error)");
        }
    }

    /**
     * Pre-scans the object for cycles and containment objects, then serializes it to an output stream.
     *
     * @param ob The object to serialize.
     * @param definitionsContext The definitions context containing model information.
     * @param root The root JSON class for the object.
     * @param castingLevel The casting level for controlling type casting during serialization.
     * @param debugLevel The debug level for controlling debug output.
     * @throws JsonWriteException If writing fails due to serialization errors.
     */
    protected static void writeInjection(Object ob, DefinitionsContext definitionsContext, JsonClass root,
            JsonCastingLevel castingLevel, JsonDebugLevel debugLevel) throws JsonWriteException {
        // Pre-scan for cycles and containment objects
        final ObjectCircleScannerWalker cycleScanner = new ObjectCircleScannerWalker(definitionsContext, castingLevel);
        if (ob != null && root != null) {
            cycleScanner.scan(ob, root);

            // Throw exception if forbidden cycles detected
            if (!cycleScanner.getExceptions().isEmpty()) {
                throw cycleScanner.getExceptions().iterator().next();
            }
        }
        final DefinitionalStrategy strategy = new DefinitionalStrategy(definitionsContext);
        new RootObjectWriteWalker(strategy, definitionsContext, root, castingLevel, debugLevel).writeRoot(ob);
    }

    /**
     * Serializes an object and writes it to a file with debug level.
     *
     * @param ob The object to serialize.
     * @param file The target file to write the JSON output.
     * @param definition The JSON item definition containing model information.
     * @param root The root JSON class for the object.
     * @param debugLevel The debug level for controlling debug output.
     * @throws JsonWriteException If writing fails due to serialization errors.
     * @throws JsonParseException If parsing fails during serialization.
     * @throws IOException If an I/O error occurs during writing.
     */
    public static void write(Object ob, File file, JsonItemDefinition definition, JsonClass root,
            JsonDebugLevel debugLevel) throws JsonWriteException, JsonParseException, IOException {
        writeAtomic(file, out -> write(ob, out, definition, root, debugLevel));
    }

    /**
     * Serializes an object to a JSON string with debug level.
     *
     * @param ob The object to serialize.
     * @param definition The JSON item definition containing model information.
     * @param root The root JSON class for the object.
     * @param debugLevel The debug level for controlling debug output.
     * @return JSON string representation of the object.
     * @throws JsonWriteException If writing fails due to serialization errors.
     * @throws JsonParseException If parsing fails during serialization.
     * @throws IOException If an I/O error occurs during writing.
     */
    public static String writeToString(Object ob, JsonItemDefinition definition, JsonClass root,
            JsonDebugLevel debugLevel) throws JsonWriteException, JsonParseException, IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        write(ob, out, definition, root, debugLevel);
        return new String(out.toByteArray(), java.nio.charset.StandardCharsets.UTF_8);
    }

    /**
     * Serializes an object to a JSON string using the default character encoding. Uses the default root class from the
     * definition with debug level.
     *
     * @param ob The object to serialize.
     * @param definition The JSON item definition containing model information.
     * @param debugLevel The debug level for controlling debug output.
     * @return JSON string representation of the object.
     * @throws JsonWriteException If writing fails due to serialization errors.
     * @throws JsonParseException If parsing fails during serialization.
     * @throws IOException If an I/O error occurs during writing.
     */
    public static String writeToString(Object ob, JsonItemDefinition definition, JsonDebugLevel debugLevel)
            throws JsonWriteException, JsonParseException, IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        write(ob, out, definition, null, debugLevel);
        return new String(out.toByteArray(), java.nio.charset.StandardCharsets.UTF_8);
    }

    /**
     * Serializes an object and writes it to a file with debug level. Uses the default root class from the definition.
     *
     * @param ob The object to serialize.
     * @param file The target file to write the JSON output.
     * @param definition The JSON item definition containing model information.
     * @param debugLevel The debug level for controlling debug output.
     * @throws JsonWriteException If writing fails due to serialization errors.
     * @throws JsonParseException If parsing fails during serialization.
     * @throws IOException If an I/O error occurs during writing.
     */
    public static void write(Object ob, File file, JsonItemDefinition definition, JsonDebugLevel debugLevel)
            throws JsonWriteException, JsonParseException, IOException {
        writeAtomic(file, out -> write(ob, out, definition, definition.getRootClass(), debugLevel));
    }

    /**
     * A write body that may also throw the writer's own checked exceptions.
     */
    @FunctionalInterface
    private interface ThrowingWrite {
        void run(OutputStream out) throws IOException, JsonWriteException, JsonParseException;
    }

    /**
     * Atomic, guarded file write: the body streams into a temp file next to the target (budget
     * {@link AtomicFileWrite#maxOutputBytes()}), which is moved over the target only on success -
     * a crash or a budget abort never leaves a half-written file behind. The writer's checked
     * exceptions keep their type across the {@link AtomicFileWrite} wrap.
     */
    private static void writeAtomic(File file, ThrowingWrite body)
            throws JsonWriteException, JsonParseException, IOException {
        try {
            AtomicFileWrite.write(file.toPath(), out -> {
                try {
                    body.run(out);
                } catch (JsonWriteException | JsonParseException e) {
                    throw new IOException(e);
                }
            });
        } catch (IOException e) {
            if (e.getCause() instanceof JsonWriteException jwe) {
                throw jwe;
            }
            if (e.getCause() instanceof JsonParseException jpe) {
                throw jpe;
            }
            throw e;
        }
    }

}
