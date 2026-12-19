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

# ---------- 1) JsonTypeDescriptor: implement carrier, drop the editString special field ----------
replace_once('src/de/jare/jsoncasted/model/descriptor/JsonTypeDescriptor.java',
        "public class JsonTypeDescriptor {",
        "public class JsonTypeDescriptor implements de.jare.jsoncasted.model.item.JsonAnnotationCarrier {");
replace_once('src/de/jare/jsoncasted/model/descriptor/JsonTypeDescriptor.java',
        "import de.jare.jsoncasted.model.item.JsonAnnotation;\n",
        "import de.jare.jsoncasted.model.item.JsonAnnotation;\nimport de.jare.jsoncasted.model.item.JsonAnnotationCarrier;\n");
replace_once('src/de/jare/jsoncasted/model/descriptor/JsonTypeDescriptor.java', <<'EOT',
    private JsonTypeDescriptor parent;

    /**
     * The editString display template of this type (annotation concept): adopted from the @editString entry of a
     * description file, never serialized as a regular field. Null when the type has no template.
     */
    private String editString;
EOT
        "    private JsonTypeDescriptor parent;\n");
replace_once('src/de/jare/jsoncasted/model/descriptor/JsonTypeDescriptor.java', <<'EOT',

    /**
     * Returns the editString display template of this type (annotation concept). The template is adopted from the
     * {@code @editString} entry of a description file and never serialized as a regular field.
     *
     * @return the display template, or {@code null} when the type has none
     */
    public String getEditString() {
        return editString;
    }

    /**
     * Sets the editString display template of this type.
     *
     * @param editString the display template, or {@code null} to clear it
     */
    public void setEditString(String editString) {
        this.editString = editString;
    }
EOT
        "\n");

# ---------- 2) JsonFieldDescriptor: implement carrier ----------
replace_once('src/de/jare/jsoncasted/model/descriptor/JsonFieldDescriptor.java',
        "public class JsonFieldDescriptor extends JsonFieldTypeNote {",
        "public class JsonFieldDescriptor extends JsonFieldTypeNote implements de.jare.jsoncasted.model.item.JsonAnnotationCarrier {");

# ---------- 3) ObjectWriteWalker: emission of valued annotations as @ keys ----------
replace_once('src/de/jare/jsoncasted/io/writer/walker/ObjectWriteWalker.java',
        "import de.jare.jsoncasted.model.item.JsonClass;\n",
        "import de.jare.jsoncasted.model.item.JsonAnnotation;\nimport de.jare.jsoncasted.model.item.JsonAnnotationCarrier;\nimport de.jare.jsoncasted.model.item.JsonClass;\n");
replace_once('src/de/jare/jsoncasted/io/writer/walker/ObjectWriteWalker.java', <<'EOT',
            hasFieldKeys = hasFieldKeys || isFollowing;

            List< GetterFieldInfo> fieldInfos = objectGetter.extractFields(jClass, ob);
EOT
        <<'EOT');
            hasFieldKeys = hasFieldKeys || isFollowing;

            // Annotation values (annotation concept, decision 13): a carrier emits its valued annotation
            // declarations as @ keys - the file form of a declaration value is the @ key on the carrier, never a
            // structured attribute of the annotations list. Lines of the value become the array elements.
            if (ob instanceof JsonAnnotationCarrier carrier) {
                for (JsonAnnotation annotation : carrier.getAnnotations()) {
                    final String annotationValue = annotation.getValue();
                    if (annotationValue == null || annotationValue.isBlank()) {
                        continue;
                    }
                    strategy.writeAttrName(jClass, isFollowing, "@" + annotation.getName(), iString);
                    writeAnnotationValue(annotationValue, iString);
                    isFollowing = true;
                }
            }

            List< GetterFieldInfo> fieldInfos = objectGetter.extractFields(jClass, ob);
EOT
replace_once('src/de/jare/jsoncasted/io/writer/walker/ObjectWriteWalker.java', <<'EOT',
    protected void writeList(JsonType jTypeItem, Object attr, JsonField jField, Object definitionalOwner, WriteNodePath iString) {
EOT
        <<'EOT');
    /**
     * Writes the value of an annotation declaration as a string array: the lines of the declaration value become the
     * elements, javadoc style - a multi line documentation reads as several elements, an editString template as one.
     *
     * @param annotationValue the declaration value
     * @param iString the indentation string for formatted output
     */
    private void writeAnnotationValue(String annotationValue, WriteNodePath iString) {
        final String[] lines = annotationValue.split("\n", -1);
        strategy.writeStartArray(JSON_CLASS_STRING, null, true, iString);
        try {
            for (int i = 0; i < lines.length; i++) {
                if (i > 0) {
                    strategy.writeArraySeparator(true, iString);
                }
                strategy.writePrimitive(JSON_CLASS_STRING, lines[i], iString);
            }
        } finally {
            strategy.writeEndArray(null, true, true, iString);
        }
    }

    protected void writeList(JsonType jTypeItem, Object attr, JsonField jField, Object definitionalOwner, WriteNodePath iString) {
EOT

# ---------- 4) JsonModelDescriptor: general annotation value adoption ----------
my $old_adopt = <<'EOT';
    /**
     * Adopts the editString display templates from the raw description tree (annotation concept). The cast based
     * parse is field driven and therefore blind for {@code @} keys, so the templates ride the raw node tree: each
     * type entry with a single element {@code @editString} string array hands its template to the matching type
     * descriptor. Entries with zero or multiple elements are skipped here - the editor validation reports them.
     *
     * @param rawDescription the raw root node of a description file, or {@code null}
     * @return the number of adopted templates
     */
    public int adoptEditStrings(JsonNode rawDescription) {
        if (rawDescription == null || !rawDescription.isObject()) {
            return 0;
        }
        final JsonNode describedTypes = rawDescription.asObjectValues().get("describedTypes");
        if (describedTypes == null || !describedTypes.isObject()) {
            return 0;
        }
        int adopted = 0;
        for (Map.Entry<String, JsonNode> entry : describedTypes.asObjectValues().entrySet()) {
            final JsonNode typeEntry = entry.getValue();
            if (typeEntry == null || !typeEntry.isObject()) {
                continue;
            }
            final JsonNode annotationValue = typeEntry.asObjectValues()
                    .get("@" + JsonAnnotation.EDIT_STRING);
            final String template = singleEditTemplate(annotationValue);
            if (template == null) {
                continue;
            }
            final JsonTypeDescriptor type = getType(typeNameOf(entry.getKey(), typeEntry));
            if (type != null) {
                type.setEditString(template);
                adopted++;
            }
        }
        return adopted;
    }

    /**
     * Extracts the template of an editString annotation value: exactly one string element is a valid template, an
     * inline string counts as its single element, everything else (zero, multiple, blank) is invalid and skipped.
     *
     * @param annotationValue the raw annotation value node, or {@code null}
     * @return the template, or {@code null} when the value is invalid
     */
    private static String singleEditTemplate(JsonNode annotationValue) {
        if (annotationValue == null) {
            return null;
        }
        if (annotationValue.isArray()) {
            final List<JsonNode> values = annotationValue.asArray();
            return values.size() == 1 ? textOrNull(values.get(0)) : null;
        }
        return textOrNull(annotationValue);
    }
EOT
my $new_adopt = <<'EOT';
    /**
     * Adopts the annotation values from the raw description tree (annotation concept, decision 13). The cast based
     * parse is field driven and blind for {@code @} keys, so the values ride the raw node tree: every @ key on a
     * described type entry or field entry hands its value to the matching annotation declaration of the descriptor -
     * array elements joined line by line (javadoc style, a multi line @doc reads as several elements), an inline
     * string counts as its single line. Without a declaration the adoption creates one, so a hand edited value
     * reaches a silent model too.
     *
     * @param rawDescription the raw root node of a description file, or {@code null}
     * @return the number of adopted values
     */
    public int adoptAnnotationValues(JsonNode rawDescription) {
        if (rawDescription == null || !rawDescription.isObject()) {
            return 0;
        }
        final JsonNode describedTypes = rawDescription.asObjectValues().get("describedTypes");
        if (describedTypes == null || !describedTypes.isObject()) {
            return 0;
        }
        int adopted = 0;
        for (Map.Entry<String, JsonNode> entry : describedTypes.asObjectValues().entrySet()) {
            final JsonNode typeEntry = entry.getValue();
            if (typeEntry == null || !typeEntry.isObject()) {
                continue;
            }
            final JsonTypeDescriptor type = getType(typeNameOf(entry.getKey(), typeEntry));
            if (type == null) {
                continue;
            }
            adopted += adoptValuesOf(type, typeEntry);
            for (String listName : new String[]{"constructorParams", "fields"}) {
                final JsonNode fieldEntries = typeEntry.asObjectValues().get(listName);
                if (fieldEntries == null || !fieldEntries.isArray()) {
                    continue;
                }
                for (JsonNode fieldEntry : fieldEntries.asArray()) {
                    if (fieldEntry == null || !fieldEntry.isObject()) {
                        continue;
                    }
                    final JsonFieldDescriptor field = type.getField(fieldNameOf(fieldEntry));
                    if (field != null) {
                        adopted += adoptValuesOf(field, fieldEntry);
                    }
                }
            }
        }
        return adopted;
    }

    /**
     * Adopts every @ key of one entry node onto the declarations of the carrier: the array elements joined line by
     * line, or the inline string as its single line. A blank or empty value hands nothing over.
     *
     * @param carrier the carrier holding the declarations (type or field descriptor)
     * @param entryNode the raw entry node of the description
     * @return the number of adopted values of this entry
     */
    private static int adoptValuesOf(de.jare.jsoncasted.model.item.JsonAnnotationCarrier carrier, JsonNode entryNode) {
        int adopted = 0;
        for (Map.Entry<String, JsonNode> param : entryNode.asObjectValues().entrySet()) {
            final String key = param.getKey();
            if (key == null || key.length() <= 1 || !key.startsWith("@")) {
                continue;
            }
            final String annotationName = key.substring(1);
            if (annotationName.isBlank()) {
                continue;
            }
            final JsonNode value = param.getValue();
            if (value == null) {
                continue;
            }
            final String joined = value.isArray()
                    ? joinLines(value.asArray())
                    : textOrNull(value);
            if (joined == null) {
                continue;
            }
            de.jare.jsoncasted.model.item.JsonAnnotation declaration = carrier.getAnnotation(annotationName);
            if (declaration == null) {
                declaration = new de.jare.jsoncasted.model.item.JsonAnnotation(annotationName);
                carrier.addAnnotation(declaration);
            }
            declaration.setValue(joined);
            adopted++;
        }
        return adopted;
    }

    /**
     * Joins the elements of an annotation value array line by line - the javadoc style value form of the description
     * world. An empty array carries no value.
     *
     * @param values the raw array elements
     * @return the joined lines, or {@code null} when the array is empty
     */
    private static String joinLines(List<JsonNode> values) {
        final StringBuilder joined = new StringBuilder();
        for (JsonNode next : values) {
            final String text = next == null ? "" : next.asText();
            if (joined.length() > 0) {
                joined.append('\n');
            }
            joined.append(text == null ? "" : text);
        }
        return joined.length() == 0 ? null : joined.toString();
    }

    /**
     * Derives the field name of a described field entry: the fieldName entry of the raw node.
     *
     * @param fieldEntry the raw field entry node
     * @return the field name, or {@code null} when the entry carries none
     */
    private static String fieldNameOf(JsonNode fieldEntry) {
        final JsonNode name = fieldEntry.asObjectValues().get("fieldName");
        return name == null ? null : name.asText();
    }
EOT
replace_once('src/de/jare/jsoncasted/model/descriptor/JsonModelDescriptor.java', $old_adopt, $new_adopt);

# ---------- 5) JsonModelDescriptorDefinition: drop the value reflection field, fix the comment ----------
{
    my $file = 'src/de/jare/jsoncasted/model/descriptor/def/JsonModelDescriptorDefinition.java';
    my $s = read_norm($file);
    my $line = "        descriptAnnotation.addField(\"value\", asString, \"getValue\", \"setValue\").withSortKey(12000);\n";
    my $count = () = $s =~ /\Q$line\E/g;
    die "value field line found $count times (want 1)\n" unless $count == 1;
    $s =~ s/\Q$line\E//g;
    my $old_comment = "shows the annotation row automatically; the runtime adoption runs JsonModelDescriptor.adoptEditStrings.\n";
    $count = () = $s =~ /\Q$old_comment\E/g;
    die "comment found $count times (want 1)\n" unless $count == 1;
    $s =~ s/\Q$old_comment\E/shows the annotation row automatically; the runtime adoption runs JsonModelDescriptor.adoptAnnotationValues.\n/;
    write_norm($file, $s);
}

# ---------- 6) annotations.md: correct decision 13 ----------
{
    my $file = 'src/de/jare/jsoncasted/model/annotations.md';
    my $s = read_norm($file);
    my $start = index($s, "13. **Deklarationswert");
    die "decision 13 start not found\n" if $start < 0;
    my $endmark = "(ein-elementiges\n    String-Array).\n";
    my $end = index($s, $endmark, $start);
    die "decision 13 end not found\n" if $end < 0;
    $end += length($endmark);
    my $block = <<'EOT';
13. **Deklarationswert (editString-Konzept, allgemein):** Annotationen
    duerfen einen WERT auf der Deklaration tragen - der Slot auf
    `JsonAnnotation` (neben name und transientFlag) ist der generische
    In-Memory-Traeger fuer Typ-Wissen, das im Modell selbst leben soll,
    ohne dass das Modell weiss, was der Wert *bedeutet*. Fabriken:
    `JsonAnnotation.editString("${profile}")`, `JsonAnnotation.doc("Text")`,
    `JsonAnnotation.doc()` (Wildcard, wertfrei). DIE DATEI-FORM IST IMMER
    DER @-KEY: describe/saveAs emittiert Wert-Annotationen als
    `"@name": [wert]` am Typ- und Feld-Eintrag (Traeger-Interface
    `JsonAnnotationCarrier` auf JsonTypeDescriptor und JsonFieldDescriptor),
    die Zeilen des Werts werden die Array-Elemente - javadoc-artig, @doc
    darf mehrzeilig sein. Die Annotationsliste der Datei bleibt ART-ONLY
    (name, transientFlag - das Reflektionsfeld `value` auf
    descriptAnnotation ist wieder entfernt). Der Parse liest die @-Keys
    zurueck: `JsonModelDescriptor.adoptAnnotationValues(raw)` setzt die
    Werte auf die Deklarationen im Deskriptor (Array-Elemente zeilenweise
    gejoint, fehlende Deklaration wird angelegt). Der Laufzeit-Speicher ist
    die Annotation selbst (das editString-Sonderfeld auf
    JsonTypeDescriptor ist entfernt), die Leseseite ist generisch:
    `getAnnotation(name).getValue()`. Instanzwerte (@-Keys an Objekten und
    Feldern der Modellierung) bleiben unberuehrt; der editString-Validator
    gilt fuer die @-Key-Form (ein-elementiges String-Array), @doc ist
    davon ausgenommen.
EOT
    substr($s, $start, $end - $start, $block);
    write_norm($file, $s);
}

# ---------- 7) testng.xml: rename the adoption test class ----------
replace_once('testng.xml',
        "            <class name=\"de.jare.jsoncasted.model.descriptor.EditStringAdoptionNGTest\"/>\n",
        "            <class name=\"de.jare.jsoncasted.model.descriptor.AnnotationValueAdoptionNGTest\"/>\n");

print "all patches applied\n";
