/* <copyright>
 * Copyright (c) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.jsoncasted.project;

import java.io.File;

/**
 * One resolved import of a {@link BundleResolver} (concept CONCEPT_ProjectImports.md section 3):
 * the descriptor entry, the channel it resolved through, the bundle folder (repository and
 * isolated imports resolve to their per-project cache stand) or the guidance problem when
 * nothing matched.
 *
 * @param entry the descriptor entry (may be null when the descriptor itself was unreadable)
 * @param channel the channel the entry resolved through
 * @param bundleFolder the resolved bundle folder, null when unresolved
 * @param problem the guidance line when the channel is UNRESOLVED, otherwise null
 *
 * @author Janusch Rentenatus
 */
public record ResolvedBundle(BundleImport entry, BundleImportResolver.Channel channel,
        File bundleFolder, String problem) {

    public ResolvedBundle {
        java.util.Objects.requireNonNull(channel, "channel must not be null");
    }

    /**
     * @return true when the import resolved to a real bundle folder (every channel but UNRESOLVED)
     */
    public boolean isResolved() {
        return channel != BundleImportResolver.Channel.UNRESOLVED && bundleFolder != null;
    }
}
