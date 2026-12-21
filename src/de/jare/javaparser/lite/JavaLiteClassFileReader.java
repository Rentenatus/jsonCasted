/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.javaparser.lite;

import java.io.ByteArrayInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Reads one {@code .class} file (bytecode) into a {@link LiteCompilationUnit} at signature level
 * (concept: jc docs/concepts/lite-parse-model.md — the jar/classpath lane): the constant pool gives
 * exactly the Layer-2 information (types, fields, method signatures, annotations), so no decompiler is
 * needed and bodies stay opaque (no {@code bodyRaw} from bytecode — the server serves signatures,
 * which is what agent navigation needs). Malformed classes recover into an ERROR node.
 *
 * @author Janusch Rentenatus
 */
final class JavaLiteClassFileReader {

    private static final int ACC_PUBLIC = 0x0001;
    private static final int ACC_PRIVATE = 0x0002;
    private static final int ACC_PROTECTED = 0x0004;
    private static final int ACC_STATIC = 0x0008;
    private static final int ACC_FINAL = 0x0010;
    private static final int ACC_INTERFACE = 0x0200;
    private static final int ACC_ABSTRACT = 0x0400;
    private static final int ACC_ENUM = 0x4000;
    private static final int ACC_ANNOTATION = 0x2000;
    private static final int ACC_RECORD = 0x10000;
    private static final int ACC_SYNCHRONIZED = 0x0020;
    private static final int ACC_NATIVE = 0x0100;
    private static final int ACC_STRICTFP = 0x0800;
    private static final int ACC_VOLATILE = 0x0040;
    private static final int ACC_TRANSIENT = 0x0080;

    private JavaLiteClassFileReader() {
    }

    /** Reads one class file; {@code entryName} becomes the unit's sourceFile (e.g. {@code a/b/C.class}). */
    static LiteCompilationUnit read(byte[] bytes, String entryName) {
        final LiteCompilationUnit unit = new LiteCompilationUnit();
        unit.setSourceFile(entryName);
        try {
            new Reader(bytes, unit).run();
        } catch (Exception e) {
            unit.getErrors().add(new ErrorNode(0, "cannot read class file " + entryName + ": " + e.getMessage(), ""));
        }
        return unit;
    }

    private static final class Reader {

        private final DataInputStream in;
        private final LiteCompilationUnit unit;
        private String[] cp;   // utf8 per constant-pool index (only Utf8 entries stored)
        private int[] cpTags;  // tag per index
        private int[] cpRef;   // single u2 reference per index (tags 7, 8, 16, 19, 20)
        private Object[] cpVal; // numeric/string value per index (tags 3, 4, 5, 6, 8)
        private String thisSimpleName; // simple name of this_class, for constructor normalization

        Reader(byte[] bytes, LiteCompilationUnit unit) {
            this.in = new DataInputStream(new ByteArrayInputStream(bytes));
            this.unit = unit;
        }

        void run() throws IOException {
            final long magic = in.readInt() & 0xFFFFFFFFL;
            if (magic != 0xCAFEBABEL) {
                throw new IOException("not a class file (magic " + Long.toHexString(magic) + ")");
            }
            in.readUnsignedShort(); // minor
            in.readUnsignedShort(); // major
            readConstantPool();
            final int access = in.readUnsignedShort();
            final String thisClass = className(in.readUnsignedShort());
            final String superClass = className(in.readUnsignedShort());

            final TypeDecl type = new TypeDecl();
            final int dot = thisClass.lastIndexOf('/');
            unit.setPackageName(dot < 0 ? "" : thisClass.substring(0, dot).replace('/', '.'));
            type.setName(dot < 0 ? thisClass : thisClass.substring(dot + 1));
            // keep the full binary simple name incl. '$' (anonymous/inner classes): '$' is a valid
            // Java identifier part, so the printed source reparses with the same name
            thisSimpleName = type.getName();
            type.setModifiers(modifiers(access, true));
            if ((access & ACC_INTERFACE) != 0) {
                type.setKind((access & ACC_ANNOTATION) != 0 ? TypeKind.ANNOTATION_TYPE : TypeKind.INTERFACE);
            } else if ((access & ACC_ENUM) != 0) {
                type.setKind(TypeKind.ENUM);
            } else if ((access & ACC_RECORD) != 0) {
                type.setKind(TypeKind.RECORD);
            } else {
                type.setKind(TypeKind.CLASS);
            }
            if (superClass != null && !superClass.equals("java/lang/Object") && type.getKind() != TypeKind.ENUM) {
                type.setExtendsName(superClass.replace('/', '.'));
            }
            final int ifaces = in.readUnsignedShort();
            for (int i = 0; i < ifaces; i++) {
                type.getImplementsNames().add(className(in.readUnsignedShort()).replace('/', '.'));
            }
            // class-level annotations are filled from the attribute table below

            final int fields = in.readUnsignedShort();
            for (int i = 0; i < fields; i++) {
                type.getFields().add(readField());
            }
            final int methods = in.readUnsignedShort();
            for (int i = 0; i < methods; i++) {
                type.getMethods().add(readMethod());
            }
            readAttributes(null, type, null); // class attributes: annotations, Record header, SourceFile
            // package-info / module-info are not types — the unit stays empty (like in source loading)
            if (!"package-info".equals(type.getName()) && !"module-info".equals(type.getName())) {
                unit.getTypes().add(type);
            }
        }

        private void readConstantPool() throws IOException {
            final int count = in.readUnsignedShort();
            cp = new String[count];
            cpTags = new int[count];
            cpRef = new int[count];
            cpVal = new Object[count];
            int i = 1;
            while (i < count) {
                final int tag = in.readUnsignedByte();
                cpTags[i] = tag;
                switch (tag) {
                    case 1 -> cp[i] = in.readUTF();
                    case 3 -> cpVal[i] = in.readInt();
                    case 4 -> cpVal[i] = in.readFloat();
                    case 5 -> { cpVal[i] = in.readLong(); i++; }
                    case 6 -> { cpVal[i] = in.readDouble(); i++; }
                    case 7, 8, 16, 19, 20 -> cpRef[i] = in.readUnsignedShort();
                    case 9, 10, 11, 12, 17, 18 -> { in.readUnsignedShort(); in.readUnsignedShort(); }
                    case 15 -> { in.readUnsignedByte(); in.readUnsignedShort(); }
                    default -> throw new IOException("unknown constant pool tag " + tag);
                }
                i++;
            }
        }

        private String utf(int index) {
            return index > 0 && index < cp.length ? cp[index] : null;
        }

        /** Class entry (tag 7): its name_index points to a Utf8 — resolve two hops. */
        private String className(int index) {
            if (index <= 0 || index >= cpTags.length || cpTags[index] != 7) {
                return null;
            }
            return utf(cpRef[index]);
        }

        private FieldDecl readField() throws IOException {
            final int access = in.readUnsignedShort();
            final FieldDecl f = new FieldDecl();
            f.setName(utf(in.readUnsignedShort()));
            f.setType(descriptorToType(utf(in.readUnsignedShort())));
            f.setModifiers(modifiers(access, false));
            readAttributes(f, null, null);
            return f;
        }

        private MethodDecl readMethod() throws IOException {
            final int access = in.readUnsignedShort();
            final MethodDecl m = new MethodDecl();
            final String name = utf(in.readUnsignedShort());
            final String desc = utf(in.readUnsignedShort());
            final boolean ctor = "<init>".equals(name);
            m.setConstructor(ctor);
            // normalize the constructor name to the class name, as in source — the printer needs it
            m.setName(ctor ? thisSimpleName : name);
            m.setModifiers(modifiers(access, false));
            final String[] sig = methodDescriptor(desc);
            if (!m.isConstructor()) {
                m.setReturnType(sig[0]);
            }
            for (int i = 1; i < sig.length; i++) { // sig[0] is the return type, sig[1..] the params
                final ParamDecl p = new ParamDecl();
                p.setType(sig[i]);
                p.setName("arg" + (i - 1));
                m.getParams().add(p);
            }
            readAttributes(null, null, m);
            return m;
        }

        /**
         * Reads an attribute table; fills annotations/throws/initializer into the given target.
         * target may be a FieldDecl, TypeDecl or MethodDecl (exactly one non-null).
         */
        private void readAttributes(FieldDecl field, TypeDecl type, MethodDecl method) throws IOException {
            final int count = in.readUnsignedShort();
            for (int i = 0; i < count; i++) {
                final String name = utf(in.readUnsignedShort());
                final long len = in.readInt() & 0xFFFFFFFFL;
                final byte[] data = in.readNBytes((int) len);
                switch (name) {
                    case "RuntimeVisibleAnnotations", "RuntimeInvisibleAnnotations" -> {
                        final List<String> annos = readAnnotations(data);
                        if (field != null) {
                            field.getAnnotations().addAll(annos);
                        } else if (type != null) {
                            type.getAnnotations().addAll(annos);
                        } else if (method != null) {
                            method.getAnnotations().addAll(annos);
                        }
                    }
                    case "Exceptions" -> {
                        if (method != null) {
                            final DataInputStream a = new DataInputStream(new ByteArrayInputStream(data));
                            final int n = a.readUnsignedShort();
                            for (int k = 0; k < n; k++) {
                                method.getThrowsNames().add(className(a.readUnsignedShort()).replace('/', '.'));
                            }
                        }
                    }
                    case "ConstantValue" -> {
                        if (field != null && data.length >= 2) {
                            final int idx = ((data[0] & 0xFF) << 8) | (data[1] & 0xFF);
                            field.setInitializerRaw(constValueRaw(idx));
                        }
                    }
                    default -> { /* skipped */ }
                }
            }
        }

        /** ConstantValue as source-compatible raw text — strings quoted/escaped, so printing reparses. */
        private String constValueRaw(int idx) {
            if (idx <= 0 || idx >= cpTags.length) {
                return String.valueOf(idx);
            }
            if (cpTags[idx] == 8) { // CONSTANT_String → u2 → Utf8
                final String s = utf(cpRef[idx]);
                final StringBuilder sb = new StringBuilder("\"");
                for (int i = 0; s != null && i < s.length(); i++) {
                    final char c = s.charAt(i);
                    switch (c) {
                        case '"' -> sb.append("\\\"");
                        case '\\' -> sb.append("\\\\");
                        case '\n' -> sb.append("\\n");
                        case '\r' -> sb.append("\\r");
                        case '\t' -> sb.append("\\t");
                        default -> sb.append(c);
                    }
                }
                return sb.append('"').toString();
            }
            return String.valueOf(cpVal[idx] != null ? cpVal[idx] : idx);
        }

        private List<String> readAnnotations(byte[] data) throws IOException {
            final List<String> result = new ArrayList<>();
            final DataInputStream a = new DataInputStream(new ByteArrayInputStream(data));
            final int n = a.readUnsignedShort();
            for (int i = 0; i < n; i++) {
                final String type = descriptorToType(utf(a.readUnsignedShort()));
                // simple name, as written in source (the imports live in the referencing unit)
                final int dot = type.lastIndexOf('.');
                result.add("@" + (dot < 0 ? type : type.substring(dot + 1)));
                skipElementPairs(a);
            }
            return result;
        }

        private void skipElementPairs(DataInputStream a) throws IOException {
            final int pairs = a.readUnsignedShort();
            for (int i = 0; i < pairs; i++) {
                a.readUnsignedShort(); // name
                skipElementValue(a);
            }
        }

        private void skipElementValue(DataInputStream a) throws IOException {
            final int tag = a.readUnsignedByte();
            switch (tag) {
                case 'B', 'C', 'D', 'F', 'I', 'J', 'S', 'Z', 's' -> a.readUnsignedShort();
                case 'e' -> { a.readUnsignedShort(); a.readUnsignedShort(); }
                case 'c' -> a.readUnsignedShort();
                case '@' -> { a.readUnsignedShort(); skipElementPairs(a); }
                case '[' -> {
                    final int n = a.readUnsignedShort();
                    for (int i = 0; i < n; i++) {
                        skipElementValue(a);
                    }
                }
                default -> throw new IOException("unknown element_value tag " + (char) tag);
            }
        }

        private List<String> modifiers(int access, boolean isType) {
            final List<String> mods = new ArrayList<>();
            if ((access & ACC_PUBLIC) != 0) {
                mods.add("public");
            }
            if ((access & ACC_PRIVATE) != 0) {
                mods.add("private");
            }
            if ((access & ACC_PROTECTED) != 0) {
                mods.add("protected");
            }
            if ((access & ACC_STATIC) != 0) {
                mods.add("static");
            }
            if ((access & ACC_FINAL) != 0) {
                mods.add("final");
            }
            if ((access & ACC_ABSTRACT) != 0 && !isType) {
                mods.add("abstract");
            }
            if (isType && (access & ACC_ABSTRACT) != 0 && (access & ACC_INTERFACE) == 0) {
                mods.add("abstract");
            }
            if ((access & ACC_SYNCHRONIZED) != 0 && !isType) { // 0x0020 is ACC_SUPER on classes, not synchronized
                mods.add("synchronized");
            }
            if ((access & ACC_NATIVE) != 0) {
                mods.add("native");
            }
            if ((access & ACC_STRICTFP) != 0) {
                mods.add("strictfp");
            }
            if ((access & ACC_VOLATILE) != 0) {
                mods.add("volatile");
            }
            if ((access & ACC_TRANSIENT) != 0) {
                mods.add("transient");
            }
            return mods;
        }

        /** Field type descriptor → dotted Java type. */
        private static String descriptorToType(String desc) {
            if (desc == null) {
                return null;
            }
            int dims = 0;
            int i = 0;
            while (i < desc.length() && desc.charAt(i) == '[') {
                dims++;
                i++;
            }
            final char c = i < desc.length() ? desc.charAt(i) : 'L';
            String base = switch (c) {
                case 'B' -> "byte";
                case 'C' -> "char";
                case 'D' -> "double";
                case 'F' -> "float";
                case 'I' -> "int";
                case 'J' -> "long";
                case 'S' -> "short";
                case 'Z' -> "boolean";
                case 'V' -> "void";
                case 'L' -> desc.substring(i + 1, desc.indexOf(';', i)).replace('/', '.');
                default -> desc;
            };
            final StringBuilder sb = new StringBuilder(base);
            for (int d = 0; d < dims; d++) {
                sb.append("[]");
            }
            return sb.toString();
        }

        /** Method descriptor `(...)R` → [returnType, param1, param2, ...]. */
        private static String[] methodDescriptor(String desc) {
            final List<String> parts = new ArrayList<>();
            int i = 1; // skip '('
            while (i < desc.length() && desc.charAt(i) != ')') {
                int start = i;
                while (desc.charAt(i) == '[') {
                    i++;
                }
                if (desc.charAt(i) == 'L') {
                    i = desc.indexOf(';', i) + 1;
                } else {
                    i++;
                }
                parts.add(descriptorToType(desc.substring(start, i)));
            }
            i++; // skip ')'
            parts.add(0, descriptorToType(desc.substring(i)));
            return parts.toArray(new String[0]);
        }
    }
}
