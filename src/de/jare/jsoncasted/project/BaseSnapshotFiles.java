/* <copyright>
 * Copyright (c) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.jsoncasted.project;

import de.jare.jsoncasted.io.AtomicFileWrite;
import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

/**
 * Sidecar storage for the merge base of editor trees (CONCEPT_ModelEditor.md §1.1 / P0 "drop the
 * second DOM"): instead of retaining the parsed {@code JsonResource} DOM of the origin file in every
 * open {@code EditTree}, only a plain file copy is kept on disk and re-parsed lazily, exactly when a
 * 3-way merge/diff against the external state actually runs (rare - most edits save without conflict).
 *
 * <p>Location: inside a wood project the sidecars live in {@code <root>/.wood/tmp/base/} (same
 * convention as the import cache {@code .wood/cache}); for standalone files outside any project
 * they fall back to {@code java.io.tmpdir/woodjj-base/}. The sidecar name is the SHA-256 of the
 * canonical origin path, so two tabs on the same file share one sidecar (reference counted).
 *
 * <p>All writes go through {@link AtomicFileWrite} (streaming, budget-guarded, temp-rename), and
 * each directory is cleaned once per JVM (age + count cap) plus on demand via {@link #cleanup}.
 *
 * @author Janusch Rentenatus
 */
public final class BaseSnapshotFiles {

    /** Project-local tmp folder below {@code .wood} (next to {@code .wood/cache}). */
    public static final String TMP_FOLDER = "tmp";
    /** Base sidecar folder below the tmp folder. */
    public static final String BASE_FOLDER = "base";
    /** Change journal folder below the tmp folder (ChangeRecorder of the edit layer). */
    public static final String CHANGES_FOLDER = "changes";
    /** Max sidecar files per base dir before the oldest are pruned. */
    public static final int MAX_BASE_FILES = 200;
    /** Max sidecar age before pruning: 7 days. */
    public static final long MAX_BASE_AGE_MILLIS = 7L * 24 * 60 * 60 * 1000;

    private static final Map<Path, Integer> REFS = new HashMap<>();
    private static final Set<Path> CLEANED_DIRS = new HashSet<>();

    private BaseSnapshotFiles() {
    }

    /**
     * @param projectRoot the project root folder
     * @return the base sidecar dir of the project ({@code <root>/.wood/tmp/base})
     */
    public static Path baseDirForProject(File projectRoot) {
        return Paths.get(projectRoot.getAbsolutePath(), ProjectFileService.PROJECT_FOLDER,
                TMP_FOLDER, BASE_FOLDER);
    }

    private static Path systemBaseDir() {
        return Paths.get(System.getProperty("java.io.tmpdir"), "woodjj-base");
    }

    /**
     * Resolves the sidecar path for an origin file: inside a wood project (nearest ancestor with
     * {@code .wood/project.json}) below the project's base dir, else below the system temp base dir.
     *
     * @param origin the origin file of the tree
     * @return the sidecar path (not necessarily existing yet)
     */
    public static Path sidecarFor(File origin) throws IOException {
        return baseDirOf(origin, BASE_FOLDER).resolve(sha256Hex(origin.getCanonicalFile().getPath()) + ".json");
    }

    /**
     * Resolves the change-journal path for an origin file (same location scheme as the base
     * sidecars, but in the {@code changes} subfolder).
     *
     * @param origin the origin file of the tree
     * @return the journal path (not necessarily existing yet)
     */
    public static Path journalFor(File origin) throws IOException {
        return baseDirOf(origin, CHANGES_FOLDER).resolve(sha256Hex(origin.getCanonicalFile().getPath()) + ".json");
    }

    private static Path baseDirOf(File origin, String subfolder) throws IOException {
        final File canonical = origin.getCanonicalFile();
        File dir = canonical.getParentFile();
        File projectRoot = null;
        final ProjectFileService service = new ProjectFileService();
        while (dir != null) {
            if (service.isProjectRoot(dir)) {
                projectRoot = dir;
                break;
            }
            dir = dir.getParentFile();
        }
        final Path tmp = projectRoot != null
                ? Paths.get(projectRoot.getAbsolutePath(), ProjectFileService.PROJECT_FOLDER, TMP_FOLDER)
                : systemBaseDir();
        return tmp.resolve(subfolder);
    }

    /**
     * Stores a copy of {@code source} as the sidecar of {@code origin} (atomic, budget-guarded) and
     * takes one reference on it.
     *
     * @param origin the origin file whose base this is
     * @param source the file to copy (usually the origin file itself at import/save time)
     * @return the sidecar path
     */
    public static Path storeCopy(File origin, File source) throws IOException {
        final Path sidecar = sidecarFor(origin);
        AtomicFileWrite.write(sidecar, out -> Files.copy(source.toPath(), out));
        acquire(sidecar);
        maybeCleanup(sidecar.getParent());
        return sidecar;
    }

    /**
     * Takes one reference on a sidecar (shared by several trees/tabs of the same file).
     */
    public static synchronized void acquire(Path sidecar) {
        REFS.merge(sidecar, 1, Integer::sum);
    }

    /**
     * Drops one reference; when the last reference goes, the sidecar file is deleted.
     *
     * @return true when the sidecar was deleted
     */
    public static synchronized boolean release(Path sidecar) {
        if (sidecar == null) {
            return false;
        }
        final Integer n = REFS.get(sidecar);
        if (n == null) {
            return false;
        }
        if (n <= 1) {
            REFS.remove(sidecar);
            try {
                Files.deleteIfExists(sidecar);
            } catch (IOException ignored) {
                // tmp cleanup is best effort
            }
            return true;
        }
        REFS.put(sidecar, n - 1);
        return false;
    }

    /**
     * Force cleanup of a base dir (e.g. on project open/close): prune by age, then by count.
     */
    public static void cleanup(Path dir) {
        cleanup(dir, MAX_BASE_FILES, MAX_BASE_AGE_MILLIS);
    }

    /**
     * Prunes the sidecar files of a base dir: files older than maxAge, then the oldest beyond
     * maxFiles. Best effort - a broken tmp dir never breaks the editor.
     */
    public static void cleanup(Path dir, int maxFiles, long maxAgeMillis) {
        if (dir == null || !Files.isDirectory(dir)) {
            return;
        }
        try (Stream<Path> s = Files.list(dir)) {
            final long now = System.currentTimeMillis();
            final java.util.List<Path> files = new java.util.ArrayList<>();
            s.filter(p -> p.getFileName().toString().endsWith(".json")).forEach(p -> {
                try {
                    if (now - Files.getLastModifiedTime(p).toMillis() > maxAgeMillis) {
                        Files.deleteIfExists(p);
                    } else {
                        files.add(p);
                    }
                } catch (IOException ignored) {
                    // single file - skip
                }
            });
            if (files.size() > maxFiles) {
                files.sort((a, b) -> {
                    try {
                        return Long.compare(Files.getLastModifiedTime(a).toMillis(),
                                Files.getLastModifiedTime(b).toMillis());
                    } catch (IOException e) {
                        return 0;
                    }
                });
                for (int i = 0; i < files.size() - maxFiles; i++) {
                    try {
                        Files.deleteIfExists(files.get(i));
                    } catch (IOException ignored) {
                        // best effort
                    }
                }
            }
        } catch (IOException ignored) {
            // dir not listable - nothing to clean
        }
    }

    private static void maybeCleanup(Path dir) {
        synchronized (CLEANED_DIRS) {
            if (dir == null || !CLEANED_DIRS.add(dir)) {
                return;
            }
        }
        cleanup(dir);
    }

    private static String sha256Hex(String s) {
        try {
            final MessageDigest md = MessageDigest.getInstance("SHA-256");
            final byte[] digest = md.digest(s.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            final StringBuilder sb = new StringBuilder(digest.length * 2);
            for (byte b : digest) {
                sb.append(Character.forDigit((b >> 4) & 0xF, 16));
                sb.append(Character.forDigit(b & 0xF, 16));
            }
            return sb.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
