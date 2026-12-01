/* <copyright>
 * Copyright (c) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.jsoncasted.io;

import de.jare.jsoncasted.lang.JsonNode;
import java.io.BufferedOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/**
 * Atomic, size-guarded file persistence for the JSON writers of this library (fix of the
 * writer-OOM class of bugs, see CONCEPT_ModelEditor.md §1.2): content is streamed into a temp
 * file next to the target, guarded by the {@link #maxOutputBytes()} budget, and only on success
 * atomically moved over the target - a crash or a budget abort never leaves a half-written
 * file behind and never touches the previous content.
 *
 * <p>The budget defaults to 64 MB and is configurable via the system property
 * {@code jsoncasted.maxOutputBytes}; {@link JsonNodeWriter#MAX_OUTPUT_BYTES} reads the same
 * property, so there is one single knob for all writers.
 *
 * @author Janusch Rentenatus
 */
public final class AtomicFileWrite {

    /** System property name of the output budget in bytes. */
    public static final String MAX_OUTPUT_BYTES_PROPERTY = "jsoncasted.maxOutputBytes";

    /** Default output budget: 64 MB. */
    public static final long DEFAULT_MAX_OUTPUT_BYTES = 64L * 1024 * 1024;

    private AtomicFileWrite() {
    }

    /**
     * @return the output budget in bytes (system property {@value #MAX_OUTPUT_BYTES_PROPERTY},
     *         default {@value #DEFAULT_MAX_OUTPUT_BYTES})
     */
    public static long maxOutputBytes() {
        return Long.getLong(MAX_OUTPUT_BYTES_PROPERTY, DEFAULT_MAX_OUTPUT_BYTES);
    }

    /**
     * A write body that receives the guarded temp stream.
     */
    @FunctionalInterface
    public interface StreamBody {
        void write(OutputStream out) throws IOException;
    }

    /**
     * Wraps a stream and counts bytes; throws {@link IOException} once the budget
     * {@link #maxOutputBytes()} is exceeded, so a runaway writer fails fast instead of
     * growing the heap to OOM.
     */
    public static OutputStream bounded(final OutputStream out) {
        final long limit = maxOutputBytes();
        return new java.io.FilterOutputStream(out) {
            private long count;

            @Override
            public void write(int b) throws IOException {
                if (++count > limit) {
                    throw new IOException("AtomicFileWrite guard: output exceeds " + limit + " bytes");
                }
                out.write(b);
            }

            @Override
            public void write(byte[] b, int off, int len) throws IOException {
                count += len;
                if (count > limit) {
                    throw new IOException("AtomicFileWrite guard: output exceeds " + limit + " bytes");
                }
                out.write(b, off, len);
            }
        };
    }

    /**
     * Streams the body into a temp file next to the target and atomically moves it over the
     * target on success. On any failure (including the budget abort) the temp file is deleted
     * and the original target stays untouched.
     *
     * @param target the file to write
     * @param body the content producer, receives the guarded temp stream
     * @throws IOException on I/O errors and when the output budget is exceeded
     */
    public static void write(Path target, StreamBody body) throws IOException {
        final Path abs = target.toAbsolutePath();
        final Path parent = abs.getParent();
        if (parent != null) {
            Files.createDirectories(parent);
        }
        final Path tmp = Files.createTempFile(parent, "atomicwrite-", ".tmp");
        boolean ok = false;
        try (OutputStream out = bounded(new BufferedOutputStream(Files.newOutputStream(tmp)))) {
            body.write(out);
            ok = true;
        } finally {
            if (!ok) {
                Files.deleteIfExists(tmp);
            }
        }
        try {
            Files.move(tmp, abs, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (AtomicMoveNotSupportedException e) {
            Files.move(tmp, abs, StandardCopyOption.REPLACE_EXISTING);
        }
    }

    /**
     * Atomic variant of {@link Files#writeString}: the content is streamed through the guard and
     * temp-renamed over the target.
     */
    public static void writeString(Path target, String content) throws IOException {
        write(target, out -> out.write(content.getBytes(StandardCharsets.UTF_8)));
    }

    /**
     * Atomic streaming variant of {@link JsonNodeWriter#write(JsonNode, java.io.File)}: the node is
     * written directly to the temp file (never as one big string in the heap), guarded, then
     * temp-renamed.
     */
    public static void writeNode(Path target, JsonNode node) throws IOException {
        write(target, out -> {
            try {
                JsonNodeWriter.write(node, out);
            } catch (JsonParseException e) {
                throw new IOException("cannot serialize node to " + target, e);
            }
        });
    }
}
