/*
 * Copyright (c) 2026, Janusch Rentenatus. This program and the accompanying materials
 * are made available under the terms of the Eclipse Public License v2.0 which
 * accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 */
package de.jare.jsoncasted.model;

import de.jare.jsoncasted.lang.JsonTerms;
import de.jare.jsoncasted.model.descriptor.JsonModelDescriptor;
import de.jare.jsoncasted.model.descriptor.JsonTypeDescriptor;
import de.jare.jsoncasted.model.item.JsonClass;
import static org.testng.Assert.*;
import org.testng.annotations.Test;

/**
 * Tests for the repository restriction annotation (repositories-konzept.md): the JsonRepo class stays a single
 * unrestricted class, but it declares the object level annotation {@code allowedTypeKeys}, so every repo instance
 * can restrict its {@code contents} element types per {@code "@allowedTypeKeys": [...]} in the modeling.
 *
 * @author Janusch Rentenatus
 */
public class JsonRepoModelNGTest {

    /**
     * The repo class itself declares NO annotation - only the contents field does (field level form
     * {@code "@allowedTypeKeys:contents"}). A bare object level {@code "@allowedTypeKeys"} on a repo instance
     * therefore stays undeclared (WARNING in the editor).
     */
    @Test
    public void repoClassDeclaresNoAnnotationItself() {
        final JsonRepoModel model = new JsonRepoModel("repoAnnTest");
        model.addBasicModel();
        final JsonClass repo = model.getOrCreateRepo();

        assertNull(repo.getAnnotation(JsonTerms.TERM_ANNOTATION_ALLOWED_TYPE_KEYS),
                "the repo class must NOT declare allowedTypeKeys - only the contents field does");
        assertTrue(repo.getAnnotations().stream()
                        .noneMatch(a -> JsonTerms.TERM_ANNOTATION_ALLOWED_TYPE_KEYS.equals(a.getName())),
                "no object level allowedTypeKeys on the repo class: " + repo.getAnnotations());
    }

    /**
     * The contents field declares the annotation on field level, so the composite form
     * {@code "@allowedTypeKeys:contents"} is a declared annotation (no WARNING in the editor), and it flows into
     * the field descriptor.
     */
    @Test
    public void contentsFieldDeclaresFieldLevelAnnotation() {
        final JsonRepoModel model = new JsonRepoModel("repoFieldAnnTest");
        model.addBasicModel();
        final JsonClass repo = model.getOrCreateRepo();

        assertNotNull(repo.getField("contents").getAnnotation(JsonTerms.TERM_ANNOTATION_ALLOWED_TYPE_KEYS),
                "contents must declare allowedTypeKeys on field level (repositories-konzept.md)");

        final JsonModelDescriptor descriptor = model.describe();
        final JsonTypeDescriptor repoType = descriptor.getType("JsonRepo");
        assertNotNull(repoType, "the repo type in the full descriptor");
        assertNotNull(repoType.getField("contents"), "contents in the type descriptor");
        assertTrue(repoType.getField("contents").getAnnotations().stream()
                        .anyMatch(a -> JsonTerms.TERM_ANNOTATION_ALLOWED_TYPE_KEYS.equals(a.getName())),
                "the field descriptor must carry the field level allowedTypeKeys declaration");
        assertTrue(repoType.getAnnotations().stream()
                        .noneMatch(a -> JsonTerms.TERM_ANNOTATION_ALLOWED_TYPE_KEYS.equals(a.getName())),
                "but the type itself must not declare it");
    }

    /**
     * The repo class itself stays unrestricted: one class, contents stays a plain list of the root Object
     * interface - the restriction lives only in the instance annotation.
     */
    @Test
    public void repoClassStaysASingleUnrestrictedClass() {
        final JsonRepoModel model = new JsonRepoModel("repoPlainTest");
        model.addBasicModel();
        final JsonClass repo = model.getOrCreateRepo();

        assertSame(model.getOrCreateRepo(), repo, "one repo class, created once");
        assertNotNull(repo.getField("contents"), "contents field exists");
        assertEquals(repo.getField("contents").getjType().getcName(), JsonTerms.ROOT_OBJECT_TYPE,
                "contents stays a list of the root Object interface");
    }
}
