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
import de.jare.log.LogTriggerType;

/**
 * JSON model definition for the logger's debug config ({@link LogDebugConfig} root with
 * {@link LogMeasureDefinition}s and {@link LogTriggerDef}s). The trigger type enum is registered via
 * {@code newJsonEnumByName(..., VALUES)} so it persists by name; category/level stay plain strings
 * (scheme-independent).
 *
 * @author Janusch Rentenatus
 */
public class JsonLogConfigDefinition implements JsonItemDefinition {

    public static final JsonLogConfigDefinition INSTANCE = new JsonLogConfigDefinition();

    public static JsonLogConfigDefinition getInstance() {
        return INSTANCE;
    }

    private final JsonModel model;
    private final JsonClass configRoot;

    public JsonLogConfigDefinition() {
        model = new JsonModel("Jc_LogConfig");
        model.addBasicModel();

        final JsonClass asString = model.getJsonClass("String");
        final JsonClass asLong = model.getJsonClass("Long");
        final JsonClass asInt = model.getJsonClass("Integer");
        final JsonClass asBoolean = model.getJsonClass("Boolean");

        final JsonClass typeEnum = model.newJsonEnumByName(LogTriggerType.class, LogTriggerType.VALUES);

        final JsonClass triggerDef = model.newJsonReflect(LogTriggerDef.class);
        triggerDef.addField("type", typeEnum);
        triggerDef.addField("click", asLong);
        triggerDef.addField("count", asInt);
        triggerDef.addField("maxClick", asLong);
        triggerDef.addField("category", asString);
        triggerDef.addField("level", asString);
        triggerDef.addField("name", asString);

        final JsonClass measureDef = model.newJsonReflect(LogMeasureDefinition.class);
        measureDef.addField("name", asString);
        measureDef.addField("enabled", asBoolean);
        measureDef.addField("captureLevel", asString);
        measureDef.addField("start", triggerDef);
        measureDef.addField("end", triggerDef, JsonCollectionType.LIST);

        configRoot = model.newJsonReflect(LogDebugConfig.class);
        configRoot.addField("logDir", asString);
        configRoot.addField("measures", measureDef, JsonCollectionType.LIST);

        model.setRootNodeCast(configRoot.getcName());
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
