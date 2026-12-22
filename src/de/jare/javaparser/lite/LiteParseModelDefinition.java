/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.javaparser.lite;

import de.jare.jsoncasted.lang.JsonTerms;
import de.jare.jsoncasted.io.JsonCastingLevel;
import de.jare.jsoncasted.io.JsonItemDefinition;
import de.jare.jsoncasted.model.JsonCollectionType;
import de.jare.jsoncasted.model.JsonModel;
import de.jare.jsoncasted.model.item.JsonAnnotation;
import de.jare.jsoncasted.model.item.JsonClass;

/**
 * Code-first meta model of the Java Lite parse model (concept: jc docs/concepts/lite-parse-model.md
 * §3): the POJOs are reflected here, {@code describe()} generates {@code javaparser_model.json}, and
 * with that descriptor the lite tree is a normal wjj-editable model (tree, diff, undo, validation).
 * {@code @editString} annotations give the compact one-line display, e.g. a method shows its
 * signature.
 *
 * @author Janusch Rentenatus
 */
public class LiteParseModelDefinition implements JsonItemDefinition {

    public static final LiteParseModelDefinition INSTANCE = new LiteParseModelDefinition();

    public static LiteParseModelDefinition getInstance() {
        return INSTANCE;
    }

    private final JsonModel model;
    private final JsonClass root;

    public LiteParseModelDefinition() {
        model = new JsonModel("JavaLiteModel");
        model.addBasicModel();

        final JsonClass asString = model.getJsonClass("String");
        final JsonClass asBoolean = model.getJsonClass("Boolean");
        final JsonClass asInt = model.getJsonClass("Integer");
        final JsonClass typeKindEnum = model.newJsonEnumByName(TypeKind.class, TypeKind.VALUES);

        final JsonClass errorNode = model.newJsonReflect(ErrorNode.class, true).withSkippingNulls(true);
        errorNode.addField("offset", asInt, "getOffset", "setOffset");
        errorNode.addField("message", asString, "getMessage", "setMessage");
        errorNode.addField("rawText", asString, "getRawText", "setRawText");
        errorNode.addAnnotation(JsonAnnotation.editString("ERROR @${offset}: ${message}"));

        final JsonClass paramDecl = model.newJsonReflect(ParamDecl.class, true).withSkippingNulls(true);
        paramDecl.addField(JsonTerms.TERM_ANNOTATIONS, asString, JsonCollectionType.LIST);
        paramDecl.addField("finalModifier", asBoolean, "isFinalModifier", "setFinalModifier");
        paramDecl.addField("type", asString, "getType", "setType");
        paramDecl.addField(JsonTerms.TERM_NAME, asString, "getName", "setName");
        paramDecl.addField("varargs", asBoolean, "isVarargs", "setVarargs");
        paramDecl.addField("offset", asInt, "getOffset", "setOffset");
        paramDecl.addAnnotation(JsonAnnotation.editString("${type} ${name}"));

        final JsonClass methodDecl = model.newJsonReflect(MethodDecl.class, true).withSkippingNulls(true);
        methodDecl.addField("constructor", asBoolean, "isConstructor", "setConstructor");
        methodDecl.addField("modifiers", asString, JsonCollectionType.LIST);
        methodDecl.addField(JsonTerms.TERM_ANNOTATIONS, asString, JsonCollectionType.LIST);
        methodDecl.addField("typeParameters", asString, "getTypeParameters", "setTypeParameters");
        methodDecl.addField("returnType", asString, "getReturnType", "setReturnType");
        methodDecl.addField(JsonTerms.TERM_NAME, asString, "getName", "setName");
        methodDecl.addField(JsonTerms.TERM_PARAMS, paramDecl, JsonCollectionType.LIST);
        methodDecl.addField("throwsNames", asString, JsonCollectionType.LIST);
        methodDecl.addField("leadingComments", asString, JsonCollectionType.LIST);
        methodDecl.addField("bodyRaw", asString, "getBodyRaw", "setBodyRaw").addAnnotation(JsonAnnotation.doc("Opaque method body without braces — printed verbatim, never parsed (REWRITE Lite Layer 2)."));
        methodDecl.addField("signatureStart", asInt, "getSignatureStart", "setSignatureStart");
        methodDecl.addField("bodyStart", asInt, "getBodyStart", "setBodyStart");
        methodDecl.addField("bodyEnd", asInt, "getBodyEnd", "setBodyEnd");
        methodDecl.addAnnotation(JsonAnnotation.editString("${name}(${size} params)")); // refined by parser; size of params list

        final JsonClass fieldDecl = model.newJsonReflect(FieldDecl.class, true).withSkippingNulls(true);
        fieldDecl.addField("modifiers", asString, JsonCollectionType.LIST);
        fieldDecl.addField(JsonTerms.TERM_ANNOTATIONS, asString, JsonCollectionType.LIST);
        fieldDecl.addField("type", asString, "getType", "setType").addAnnotation(JsonAnnotation.doc("Null for enum constants."));
        fieldDecl.addField(JsonTerms.TERM_NAME, asString, "getName", "setName");
        fieldDecl.addField("initializerRaw", asString, "getInitializerRaw", "setInitializerRaw").addAnnotation(JsonAnnotation.doc("Opaque initializer text, never parsed."));
        fieldDecl.addField("leadingComments", asString, JsonCollectionType.LIST);
        fieldDecl.addField("offset", asInt, "getOffset", "setOffset");
        fieldDecl.addAnnotation(JsonAnnotation.editString("${type} ${name}"));

        final JsonClass typeDecl = model.newJsonReflect(TypeDecl.class, true).withSkippingNulls(true);
        typeDecl.addField(JsonTerms.TERM_KIND, typeKindEnum, "getKind", "setKind");
        typeDecl.addField(JsonTerms.TERM_NAME, asString, "getName", "setName");
        typeDecl.addField("modifiers", asString, JsonCollectionType.LIST);
        typeDecl.addField(JsonTerms.TERM_ANNOTATIONS, asString, JsonCollectionType.LIST);
        typeDecl.addField("typeParameters", asString, "getTypeParameters", "setTypeParameters");
        typeDecl.addField("headerParamsRaw", asString, "getHeaderParamsRaw", "setHeaderParamsRaw").addAnnotation(JsonAnnotation.doc("Record header parameters as raw text, never parsed."));
        typeDecl.addField("headerParamsRaw", asString, "getHeaderParamsRaw", "setHeaderParamsRaw").addAnnotation(JsonAnnotation.doc("Record header parameters as raw text, never parsed."));
        typeDecl.addField("extendsName", asString, "getExtendsName", "setExtendsName");
        typeDecl.addField("implementsNames", asString, JsonCollectionType.LIST);
        typeDecl.addField("leadingComments", asString, JsonCollectionType.LIST);
        typeDecl.addField("methods", methodDecl, JsonCollectionType.LIST);
        typeDecl.addField(JsonTerms.TERM_FIELDS, fieldDecl, JsonCollectionType.LIST);
        typeDecl.addField("nestedTypes", typeDecl, JsonCollectionType.LIST);
        typeDecl.addField("errors", errorNode, JsonCollectionType.LIST);
        fieldDecl.addField("anonymousClass", typeDecl, "getAnonymousClass", "setAnonymousClass")
                .addAnnotation(JsonAnnotation.doc("Structured body of a 'new X() { ... }' field initializer (kind ANONYMOUS) — enables signature edits inside anonymous classes."));
        typeDecl.addField("startOffset", asInt, "getStartOffset", "setStartOffset");
        typeDecl.addField("bodyStart", asInt, "getBodyStart", "setBodyStart");
        typeDecl.addField("bodyEnd", asInt, "getBodyEnd", "setBodyEnd");
        typeDecl.addAnnotation(JsonAnnotation.editString("${kind} ${name}"));

        final JsonClass importDecl = model.newJsonReflect(ImportDecl.class, true).withSkippingNulls(true);
        importDecl.addField(JsonTerms.TERM_NAME, asString, "getName", "setName");
        importDecl.addField("staticImport", asBoolean, "isStaticImport", "setStaticImport");
        importDecl.addField("offset", asInt, "getOffset", "setOffset");
        importDecl.addAnnotation(JsonAnnotation.editString("import ${name}"));

        root = model.newJsonReflect(LiteCompilationUnit.class, true).withSkippingNulls(true);
        root.addField("packageName", asString, "getPackageName", "setPackageName");
        root.addField("sourceFile", asString, "getSourceFile", "setSourceFile").addAnnotation(JsonAnnotation.doc("Path relative to the project source root when loaded as a project; null for ad-hoc parses."));
        root.addField(JsonTerms.TERM_IMPORTS, importDecl, JsonCollectionType.LIST);
        root.addField("types", typeDecl, JsonCollectionType.LIST);
        root.addField("errors", errorNode, JsonCollectionType.LIST);
        root.addField("startOffset", asInt, "getStartOffset", "setStartOffset");
        root.addField("endOffset", asInt, "getEndOffset", "setEndOffset");
        root.addAnnotation(JsonAnnotation.editString("unit ${packageName} (${size} types)"));

        model.setRootNodeCast(root.getcName());
    }

    @Override
    public JsonModel getModel() {
        return model;
    }

    public JsonClass getLiteRoot() {
        return root;
    }

    @Override
    public JsonCastingLevel getCastingLevel() {
        return JsonCastingLevel.ALWAYS_CLASS_DEF;
    }
}
