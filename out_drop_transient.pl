#!/usr/bin/perl
use strict;
use warnings;

sub read_norm {
    my ($file) = @_;
    open my $fh, '<', $file or die "open $file: $!";
    local $/;
    my $s = <$fh>;
    close $fh;
    $s =~ s/\r\n/\n/g;
    return $s;
}

sub write_norm {
    my ($file, $s) = @_;
    open my $out, '>', $file or die "write $file: $!";
    print $out $s;
    close $out;
    print "patched $file\n";
}

sub replace_once {
    my ($file, $anchor, $insert) = @_;
    my $s = read_norm($file);
    my $count = () = $s =~ /\Q$anchor\E/g;
    die "anchor found $count times (want 1) in $file\n" unless $count == 1;
    $s =~ s/\Q$anchor\E/$insert/;
    write_norm($file, $s);
}

sub remove_once {
    my ($file, $anchor) = @_;
    replace_once($file, $anchor, "");
}

# ---------- 1) JsonAnnotation: drop the transient flag ----------
replace_once('src/de/jare/jsoncasted/model/item/JsonAnnotation.java',
        " * An annotation is implicitly defined as an array of strings. Transient annotations are session-local in the\n * editor and are skipped when the tree is saved back to JSON.</p>",
        " * An annotation is implicitly defined as an array of strings. Every annotation is persistent - its values are\n * written back on save.</p>");
remove_once('src/de/jare/jsoncasted/model/item/JsonAnnotation.java', "    private boolean transientFlag;\n");
remove_once('src/de/jare/jsoncasted/model/item/JsonAnnotation.java', <<'EOT');

    /**
     * Constructs an annotation.
     *
     * @param name The annotation name without the {@code @} prefix.
     * @param transientFlag {@code true} if the annotation is skipped on save, {@code false} otherwise.
     */
    public JsonAnnotation(String name, boolean transientFlag) {
        this.name = name;
        this.transientFlag = transientFlag;
    }
EOT
remove_once('src/de/jare/jsoncasted/model/item/JsonAnnotation.java', <<'EOT');

    /**
     * Checks whether the annotation is transient. Transient annotations are not written back on save.
     *
     * @return {@code true} if the annotation is transient, {@code false} otherwise.
     */
    public boolean isTransient() {
        return transientFlag;
    }

    /**
     * Sets the transient flag of the annotation.
     *
     * @param transientFlag {@code true} to skip the annotation on save, {@code false} otherwise.
     */
    public void setTransient(boolean transientFlag) {
        this.transientFlag = transientFlag;
    }
EOT
replace_once('src/de/jare/jsoncasted/model/item/JsonAnnotation.java',
        "     * Constructs a persistent annotation.",
        "     * Constructs an annotation.");

# ---------- 2) JsonAnnotationSupport ----------
remove_once('src/de/jare/jsoncasted/model/item/JsonAnnotationSupport.java', <<'EOT');

    /**
     * Declares an annotation.
     *
     * @param name The annotation name without the {@code @} prefix.
     * @param transientFlag {@code true} if the annotation is skipped on save, {@code false} otherwise.
     */
    public void addAnnotation(String name, boolean transientFlag) {
        addAnnotation(new JsonAnnotation(name, transientFlag));
    }
EOT

# ---------- 3) JsonClass ----------
remove_once('src/de/jare/jsoncasted/model/item/JsonClass.java', <<'EOT');
    /**
     * Declares an object level annotation on this type.
     *
     * @param name The annotation name without the {@code @} prefix.
     * @param transientFlag {@code true} if the annotation is skipped on save, {@code false} otherwise.
     */
    @Override
    public void addAnnotation(String name, boolean transientFlag) {
        annotationSupport.addAnnotation(name, transientFlag);
    }

EOT

# ---------- 4) JsonField ----------
remove_once('src/de/jare/jsoncasted/model/item/JsonField.java', <<'EOT');
    /**
     * Declares a field level annotation on this field.
     *
     * @param name The annotation name without the {@code @} prefix.
     * @param transientFlag {@code true} if the annotation is skipped on save, {@code false} otherwise.
     */
    public void addAnnotation(String name, boolean transientFlag) {
        annotationSupport.addAnnotation(name, transientFlag);
    }

EOT

# ---------- 5) JsonInterface ----------
remove_once('src/de/jare/jsoncasted/model/item/JsonInterface.java', <<'EOT');
    /**
     * Declares an object level annotation on this type.
     *
     * @param name The annotation name without the {@code @} prefix.
     * @param transientFlag {@code true} if the annotation is skipped on save, {@code false} otherwise.
     */
    @Override
    public void addAnnotation(String name, boolean transientFlag) {
        annotationSupport.addAnnotation(name, transientFlag);
    }

EOT

# ---------- 6) JsonType ----------
remove_once('src/de/jare/jsoncasted/model/JsonType.java', <<'EOT');

    /**
     * Declares an object level annotation on this type. The default implementation is empty.
     *
     * @param name The annotation name without the {@code @} prefix.
     * @param transientFlag {@code true} if the annotation is skipped on save, {@code false} otherwise.
     */
    public default void addAnnotation(String name, boolean transientFlag) {
    }
EOT

# ---------- 7) JsonModel: adoption without the flag ----------
replace_once('src/de/jare/jsoncasted/model/JsonModel.java',
        "                final JsonAnnotation adopted = new JsonAnnotation(annotation.getName(), annotation.isTransient());",
        "                final JsonAnnotation adopted = new JsonAnnotation(annotation.getName());");

# ---------- 8) JsonModelDescriptorDefinition: drop the reflected transientFlag field ----------
remove_once('src/de/jare/jsoncasted/model/descriptor/def/JsonModelDescriptorDefinition.java',
        "        descriptAnnotation.addField(\"transientFlag\", asBoolean, \"isTransient\", \"setTransient\").withSortKey(11000);\n");

# ---------- 9) tests: drop the isTransient assertions ----------
remove_once('test/de/jare/jsoncasted/model/descriptor/AnnotationValueAdoptionNGTest.java',
        "        assertFalse(created.isTransient());\n");
remove_once('test/de/jare/jsoncasted/model/item/AnnotationValueNGTest.java',
        "        assertFalse(editString.isTransient());\n");

# ---------- 10) concept doc ----------
replace_once('src/de/jare/jsoncasted/model/annotations.md',
        "Zusätzlich sind Annotationen **transient** moeglich: transiente Annotationen\nwie `\` werden bei der Serialisierung nicht rausgeschrieben und sind\ndamit sitzungslokal im Editor.\n\n",
        "");
replace_once('src/de/jare/jsoncasted/model/annotations.md',
        "1. **JsonAnnotation ist eine eigene Klasse** (model.item): Name,\n   transient-Flag, implizit \"String-Array\". Keine JsonField-Subklasse.",
        "1. **JsonAnnotation ist eine eigene Klasse** (model.item): Name,\n   optionaler Deklarationswert, implizit \"String-Array\". Keine JsonField-Subklasse.");
replace_once('src/de/jare/jsoncasted/model/annotations.md',
        "9. **transient-Flag** (statt \"optional\", keine Kollision mit `required`):\n   gilt auf beiden Ebenen. Der Filter sitzt im Editor-Save (Baum -> JSON):\n   transiente Annotationen samt Teilbaum weglassen. Sicherheitsnetz: ohne\n   geladenes Descriptor-Modell wird NICHTS gefiltert.",
        "9. **transient-Flag: ENTFERNT.** Annotationen sind immer persistent,\n   es gibt keine sitzungslokalen Annotationen mehr. Die urspruengliche\n   Idee (abgeleitete Infos wie \ nur fuer die Sitzung in den Baum\n   haengen) wartet auf einen besseren Loesungsort: einen Regenerations-\n   bzw. Schleuder-Diff, der sichtbar macht, welche Dateiteile generiert\n   und welche handeditiert sind.");
replace_once('src/de/jare/jsoncasted/model/annotations.md',
        "    `JsonAnnotation` (neben name und transientFlag) ist der generische",
        "    `JsonAnnotation` (neben name) ist der generische");
replace_once('src/de/jare/jsoncasted/model/annotations.md',
        "    darf mehrzeilig sein. Die Annotationsliste der Datei bleibt ART-ONLY\n    (name, transientFlag - das Reflektionsfeld `value` auf\n    descriptAnnotation ist wieder entfernt).",
        "    darf mehrzeilig sein. Die Annotationsliste der Datei bleibt ART-ONLY\n    (nur name - das Reflektionsfeld `value` auf descriptAnnotation ist\n    ebenfalls entfernt).");
replace_once('src/de/jare/jsoncasted/model/annotations.md',
        "   Transient-Filter entsteht mit dem ersten Writer; bis dahin ist das\n   Verhalten nur hier festgehalten. Der Builder-Grundsatz (\"feldgetrieben,",
        "   Transient-Filter existiert nicht mehr - Annotationen sind immer\n   persistent. Der Builder-Grundsatz (\"feldgetrieben,");
replace_once('src/de/jare/jsoncasted/model/annotations.md',
        "   Kind-Struktur in Composite Keys zurueck und laesst transiente Annotationen\n   weg - jsonCasted io bzw. mit dem ersten Writer.",
        "   Kind-Struktur in Composite Keys zurueck - jsonCasted io bzw. mit dem\n   ersten Writer.");

print "all patches applied\n";
