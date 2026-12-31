/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.log.def;

import de.jare.jsoncasted.io.JsonCastingLevel;
import de.jare.jsoncasted.io.JsonItemDefinition;
import de.jare.jsoncasted.model.JsonCollectionType;
import de.jare.jsoncasted.model.JsonModel;
import de.jare.jsoncasted.model.item.JsonClass;
import de.jare.log.LogBuffer;
import de.jare.log.LogEntry;

/**
 * JSON model definition for the log: a {@link LogBuffer} root with a list of {@link LogEntry}.
 * Level and category are stored scheme-independent as plain strings, severity as int — so saved
 * logs stay readable and loadable after a {@link de.jare.log.LogLevelScheme} swap. Used to save the
 * collected log entries as JSON and to read them back:
 *
 * <pre>
 * String json = JsonObjectWriter.writeToString(buffer, JsonLogDefinition.INSTANCE);
 * WoodResolution reso = JsonParser.parse(json, JsonLogDefinition.INSTANCE.getDescriptor(),
 *         JsonLogDefinition.INSTANCE.getRootClass().getcName(), JsonDebugLevel.SIMPLE);
 * LogBuffer back = (LogBuffer) JsonBuilder.buildInstance(JsonLogDefinition.INSTANCE.getModel(), true, reso.getAnswer());
 * </pre>
 *
 * @author Janusch Rentenatus
 */
public class JsonLogDefinition implements JsonItemDefinition {

    public static final JsonLogDefinition INSTANCE = new JsonLogDefinition();

    public static JsonLogDefinition getInstance() {
        return INSTANCE;
    }

    private final JsonModel model;
    private final JsonClass logRoot;

    public JsonLogDefinition() {
        model = new JsonModel("Jc_Log");
        model.addBasicModel();

        final JsonClass asString = model.getJsonClass("String");
        final JsonClass asLong = model.getJsonClass("long");
        final JsonClass asInt = model.getJsonClass("int");

        final JsonClass entry = model.newJsonReflect(LogEntry.class);
        entry.addField("sequence", asLong);
        entry.addField("timestamp", asLong);
        entry.addField("category", asString);
        entry.addField("level", asString);
        entry.addField("severity", asInt);
        entry.addField("message", asString);
        entry.addField("detail", asString);

        logRoot = model.newJsonReflect(LogBuffer.class);
        logRoot.addField("entries", entry, JsonCollectionType.LIST);
        logRoot.addField("maxEntries", asInt);

        model.setRootNodeCast(logRoot.getcName());
    }

    @Override
    public JsonModel getModel() {
        return model;
    }

    @Override
    public JsonCastingLevel getCastingLevel() {
        return JsonCastingLevel.NECESSARY_CLASS_DEF;
    }

}
