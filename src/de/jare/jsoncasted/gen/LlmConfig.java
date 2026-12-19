/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.jsoncasted.gen;

/**
 * LLM configuration of a generator set (generator-as-model.md §5/§9), referenced by
 * {@link GeneratorSettings#getLlm()}. Whitebox rule: {@code provider} is a *name* of a code-side
 * registered LLM provider (e.g. {@code ollama}); the JSON never contains classes or secrets —
 * {@code apiKeyEnv} holds only the *name* of an environment variable the provider reads at runtime.
 * The system/user prompts themselves are ordinary user params of the rule (e.g.
 * {@code userParam90} = system prompt), passed to the {@code LLM} calculator as
 * {@code ${LLM(userParam90, userParam88)}}.
 *
 * @author Janusch Rentenatus
 */
public class LlmConfig {

    private String provider;
    private String endpoint;
    private String model;
    private Double temperature;
    private Integer maxTokens;
    private String apiKeyEnv;

    public LlmConfig() {
        // JSON reflect construction.
    }

    public String getProvider() {
        return provider;
    }

    public void setProvider(String provider) {
        this.provider = provider;
    }

    public String getEndpoint() {
        return endpoint;
    }

    public void setEndpoint(String endpoint) {
        this.endpoint = endpoint;
    }

    public String getModel() {
        return model;
    }

    public void setModel(String model) {
        this.model = model;
    }

    public Double getTemperature() {
        return temperature;
    }

    public void setTemperature(Double temperature) {
        this.temperature = temperature;
    }

    public Integer getMaxTokens() {
        return maxTokens;
    }

    public void setMaxTokens(Integer maxTokens) {
        this.maxTokens = maxTokens;
    }

    public String getApiKeyEnv() {
        return apiKeyEnv;
    }

    public void setApiKeyEnv(String apiKeyEnv) {
        this.apiKeyEnv = apiKeyEnv;
    }
}
