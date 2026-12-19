/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.jsoncasted.gen;

/**
 * Well-known template kinds (generator-as-model.md §3) with their default file-name suffixes.
 * The kind switch is open: a rule may use a custom kind string together with an explicit
 * fileNamePattern — no meta-model change needed.
 *
 * @author Janusch Rentenatus
 */
public final class TemplateKinds {

    public static final String CLASS = "CLASS";
    public static final String INTERFACE = "INTERFACE";
    public static final String IMPL = "IMPL";
    public static final String DELEGATE = "DELEGATE";
    public static final String BUILDER = "BUILDER";
    public static final String TEST = "TEST";
    public static final String SCHEMA = "SCHEMA";
    public static final String DOC = "DOC";

    private TemplateKinds() {
    }

    /**
     * Default file-name suffix per well-known kind ({@code {simpleName}{suffix}.java}); custom
     * kinds default to the plain simple name.
     *
     * @param kind the template kind
     * @return the default suffix, never null
     */
    public static String defaultSuffix(String kind) {
        if (kind == null) {
            return "";
        }
        return switch (kind) {
            case INTERFACE -> "Interface";
            case IMPL -> "Impl";
            case DELEGATE -> "Delegate";
            case BUILDER -> "Builder";
            case TEST -> "Test";
            case SCHEMA -> ".schema";
            case DOC -> ".md";
            default -> "";
        };
    }
}
