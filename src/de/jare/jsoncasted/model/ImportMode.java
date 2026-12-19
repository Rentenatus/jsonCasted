package de.jare.jsoncasted.model;

public enum ImportMode {

    /**
     * Import mode for {@link JsonModel#importPublics(JsonModel, ImportMode)} (dependent-models.md §11).
     */
    FULL,
    /**
     * Only the PUBLIC surface is imported: fields whose type would become DEEP_EXTERNAL (PROTECTED in the source
     * model) are cut from the clones and the type is not cloned at all. This is the DEFAULT.
     */
    SURFACE_ONLY

}
