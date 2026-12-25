/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.jsoncasted.project;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * One persisted, repeatable generator run of a bundle, declared in the bundle descriptor
 * (`.woodbundle.json` → {@code genRuns[]}): a named profile the wjj UI (profile dropdown),
 * the maven plugin ({@code -Djsoncasted.profile=...}) or {@code GenService} can apply on top of
 * {@link de.jare.jsoncasted.gen.engine.GenService.GenOptions}. All fields optional except
 * {@code name}:
 * <ul>
 *   <li>{@code model} — override of the {@code _woodModel.fileName} taken from the bundle main
 *       (which descriptor/model JSON this run generates from);</li>
 *   <li>{@code keys} — entry-wise override of the descriptor's {@code generators} map
 *       (repoKey → {@code GeneratorSet.name});</li>
 *   <li>{@code onlyKeys} — restrict the run to these generator keys (level repos resolving to
 *       another key are skipped);</li>
 *   <li>{@code agentMerge} — override of the agentMerge flag (harness agent for OPEN conflicts).</li>
 * </ul>
 * Profiles travel with the bundle (git, clones) and are visible to every assistant reading the
 * descriptor.
 *
 * @author Janusch Rentenatus
 */
public class GenRunProfile {

    /** One entry of the {@code keys} override list: level repo → generator set key. */
    public static class KeyBinding {
        private String repo;
        private String key;

        public KeyBinding() {
            // JSON reflect construction.
        }

        public KeyBinding(String repo, String key) {
            this.repo = repo;
            this.key = key;
        }

        public String getRepo() {
            return repo;
        }

        public void setRepo(String repo) {
            this.repo = repo;
        }

        public String getKey() {
            return key;
        }

        public void setKey(String key) {
            this.key = key;
        }
    }

    private String name;
    private String model;
    private List<KeyBinding> keys;
    private List<String> onlyKeys;
    private Boolean agentMerge;

    public GenRunProfile() {
        // JSON reflect construction.
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getModel() {
        return model;
    }

    public void setModel(String model) {
        this.model = model;
    }

    public List<KeyBinding> getKeys() {
        if (keys == null) {
            keys = new ArrayList<>();
        }
        return keys;
    }

    public void setKeys(List<KeyBinding> keys) {
        this.keys = keys;
    }

    /** @return the {@code keys} list as repo → key map (for {@code GenOptions.withProfile}). */
    public Map<String, String> keysAsMap() {
        final Map<String, String> m = new LinkedHashMap<>();
        for (KeyBinding b : getKeys()) {
            if (b.getRepo() != null && b.getKey() != null) {
                m.put(b.getRepo(), b.getKey());
            }
        }
        return m;
    }

    public List<String> getOnlyKeys() {
        if (onlyKeys == null) {
            onlyKeys = new ArrayList<>();
        }
        return onlyKeys;
    }

    public void setOnlyKeys(List<String> onlyKeys) {
        this.onlyKeys = onlyKeys;
    }

    public Boolean getAgentMerge() {
        return agentMerge;
    }

    public void setAgentMerge(Boolean agentMerge) {
        this.agentMerge = agentMerge;
    }
}
