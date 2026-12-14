/* <copyright>
 * Copyright (C) 2022 Janusch Rentenatus & Thomas Weber 
 * Copyright (c) 2025, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.jsonconfig.def;

import de.jare.jsoncasted.io.JsonCastingLevel;
import de.jare.jsoncasted.io.JsonItemDefinition;
import static de.jare.jsoncasted.io.JsonValidationMethod.ENDSWITH;
import static de.jare.jsoncasted.io.JsonValidationMethod.EQUALS;
import de.jare.jsoncasted.item.JsonItem;
import de.jare.jsoncasted.item.builder.BuilderService;
import de.jare.jsoncasted.lang.JsonInstance;
import de.jare.jsoncasted.model.JsonBuildException;
import static de.jare.jsoncasted.model.JsonCollectionType.ARRAY;
import static de.jare.jsoncasted.model.JsonCollectionType.LIST;
import de.jare.jsoncasted.model.JsonModel;
import de.jare.jsoncasted.model.JsonType;
import de.jare.jsoncasted.model.builder.JsonReflectBuilder;
import de.jare.jsoncasted.model.item.JsonClass;
import de.jare.jsoncasted.model.item.JsonAnnotation;
import de.jare.jsoncasted.model.item.JsonMap;
import de.jare.jsonconfig.item.ConfigFeature;
import de.jare.jsonconfig.item.ConfigLogging;
import de.jare.jsonconfig.item.ConfigProfile;
import de.jare.jsonconfig.item.ConfigProfileType;
import de.jare.jsonconfig.item.ConfigRoot;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 *
 * @author Janusch Rentenatus
 */
public class JsonConfigDefinition implements JsonItemDefinition {

    public static final JsonConfigDefinition INSTANCE = new JsonConfigDefinition();

    public static JsonConfigDefinition getInstance() {
        return INSTANCE;
    }

    private final JsonModel model;
    private final JsonClass configRoot;

    public JsonConfigDefinition() {
        model = new JsonModel("JsonConfig");
        model.addBasicModel();

        final JsonClass asString = model.getJsonClass("String");
        final JsonClass asBoolean = model.getJsonClass("Boolean");

        JsonClass profileType = model.newJsonEnumByName(ConfigProfileType.class);

        JsonMap stringMap = model.newRawJsonMapIndividually(JsonInstance.class, (String) null, asString);
        JsonMap stringArrayMap = model.newRawJsonMapIndividually(JsonInstance.class, (String) null, asString, ARRAY);
        JsonMap booleanMap = model.newRawJsonMapIndividually(JsonInstance.class, (String) null, asBoolean);

        stringMap.addAnnotation(JsonAnnotation.editString("map[${size}]"));
        stringArrayMap.addAnnotation(JsonAnnotation.editString("map[${size}]"));
        booleanMap.addAnnotation(JsonAnnotation.editString("map[${size}]"));
         
        JsonClass logging = model.newJsonReflect(ConfigLogging.class);

        logging.addField("level", asString).addAnnotation(JsonAnnotation.doc("Log level of this logger."));
        logging.addField("path", asString).addAnnotation(JsonAnnotation.doc("File path of the log."));

        // Declaration values (annotation concept, decision 13): a logging config displays as its level and path,
        // the level is shouted by the upper filter.
        logging.addAnnotation(JsonAnnotation.doc("Logging configuration: a level and a file path."));
        logging.addAnnotation(JsonAnnotation.editString("${level|upper}: ${path}"));

        JsonClass feature = model.newJsonClass(ConfigFeature.class,
                new JsonReflectBuilder(ConfigFeature.class) {
            @Override
            public List<ConfigFeature> buildList(JsonType jType, BuilderService builderService, Iterator<JsonItem> listIterator, int size) throws JsonBuildException {
                ArrayList<ConfigFeature> list = new ArrayList<>(size);
                while (listIterator.hasNext()) {
                    JsonItem next = listIterator.next();
                    Object elem = next.buildInstance(builderService);
                    list.add((ConfigFeature) elem);
                }
                return list;
            }
        });

        feature.addField("featureLogging", logging);
        feature.addField("feature", asString, ENDSWITH).addAnnotation(JsonAnnotation.doc("Name of the feature."));
        feature.addField("comments", asString, ARRAY);
        feature.addField("settings", stringMap);
        feature.addField("labels", stringArrayMap);
        feature.addField("enablements", booleanMap);

        // Declaration values (annotation concept, decision 13): a feature displays via its feature name.
        feature.addAnnotation(JsonAnnotation.doc("A feature with its own logging, settings and labels."));
        feature.addAnnotation(JsonAnnotation.editString("${feature}"));

        JsonClass profile = model.newJsonReflect(ConfigProfile.class);

        profile.addField("profileLogging", logging);
        profile.addField("profile", asString, EQUALS).addAnnotation(JsonAnnotation.doc("Name of the profile."));
        profile.addField("type", profileType).addAnnotation(JsonAnnotation.doc("Type of the profile."));
        profile.addField("comments", asString, ARRAY);
        profile.addField("features", feature, LIST).addAnnotation(JsonAnnotation.doc("The features of this profile."));

        // Declaration values (annotation concept, decision 13): the profile type displays via its profile field,
        // the doc declaration carries the description of the type itself. Transport rides describeHead and the
        // annotations list of the description file.
        profile.addAnnotation(JsonAnnotation.editString("${profile}"));
        profile.addAnnotation(JsonAnnotation.doc("This is a profile."));

        configRoot = model.newJsonReflect(ConfigRoot.class);

        configRoot.addField("mainLogging", logging).addAnnotation(JsonAnnotation.doc("The main logging of the seed."));
        configRoot.addField("comments", asString, ARRAY);
        configRoot.addField("profiles", profile, LIST).addAnnotation(JsonAnnotation.doc("The profiles of the seed."));

        // Declaration values (annotation concept, decision 13): the root displays itself with its main logging -
        // the object field contributes its own display text recursively (level and path).
        configRoot.addAnnotation(JsonAnnotation.doc("Root of a seed configuration.",
                "It carries the main logging and the profiles."));
        configRoot.addAnnotation(JsonAnnotation.editString("config ${mainLogging}"));

        model.setRootNodeCast(configRoot.getcName());
    }

    @Override
    public JsonModel getModel() {
        return model;
    }

    @Override
    public JsonCastingLevel getCastingLevel() {
        return JsonCastingLevel.NEVER;
    }
}
