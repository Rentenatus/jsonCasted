/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.jsoncasted.gen.engine.calc;

import de.jare.jsoncasted.gen.LlmConfig;
import de.jare.jsoncasted.gen.engine.GenException;
import de.jare.jsonpost.PostJsonClient;
import de.jare.jsonpost.item.PostChatOptions;

/**
 * Default {@link LlmBackend} for the provider name {@code ollama}, wire-compatible with the
 * harness (wjj src_jh {@code OllamaProvider}): one stateless call =
 * {@code POST <endpoint>/api/chat} (default endpoint http://localhost:11434) with
 * {@code messages:[system?, user]}, {@code stream:false} and {@code options} — all through the
 * shared jc {@link PostJsonClient} service methods, so harness and generator post the same
 * shape and nothing is implemented twice. Deliberate difference to the harness: no
 * {@code "format":"json"} pin — the generator wants free prose for DOC artifacts, the harness
 * wants strict JSON. Health probe = {@code GET /api/tags} via {@link PostJsonClient#probe}.
 * When {@code apiKeyEnv} is set, the key is read from that environment variable and sent as
 * {@code Authorization: Bearer} via {@link PostJsonClient#authHeaderFromEnv(String)} — the key
 * itself never appears in any JSON. Keeps the whitebox and offline story: a local Ollama
 * (e.g. http://localhost:11434) needs no cloud and no key.
 *
 * @author Janusch Rentenatus
 */
public class OllamaLlmBackend implements LlmBackend {

    public static final String PROVIDER = "ollama";
    public static final String DEFAULT_ENDPOINT = "http://localhost:11434";
    private static final int CHAT_TIMEOUT_MS = 120_000;
    private static final int PROBE_TIMEOUT_MS = 1_000;

    private final PostJsonClient client = new PostJsonClient();

    private static String endpointOf(LlmConfig config) {
        return config.getEndpoint() == null || config.getEndpoint().isBlank()
                ? DEFAULT_ENDPOINT : config.getEndpoint().replaceAll("/+$", "");
    }

    @Override
    public boolean isAvailable(LlmConfig config) {
        return client.probe(endpointOf(config) + "/api/tags", PROBE_TIMEOUT_MS);
    }

    @Override
    public String generate(LlmConfig config, String systemPrompt, String userPrompt) throws GenException {
        final String endpoint = endpointOf(config);
        final PostChatOptions options = new PostChatOptions(config.getTemperature(), config.getMaxTokens());
        final java.util.Map<String, String> headers = PostJsonClient.authHeaderFromEnv(config.getApiKeyEnv());
        if (config.getApiKeyEnv() != null && !config.getApiKeyEnv().isBlank() && headers == null) {
            throw new GenException("LLM: environment variable " + config.getApiKeyEnv() + " is not set");
        }
        try {
            return client.chatText(endpoint + "/api/chat", config.getModel(), systemPrompt, userPrompt,
                    options, null /* no format pin: free prose for DOC artifacts */, headers, CHAT_TIMEOUT_MS);
        } catch (Exception e) {
            throw new GenException("LLM: call to " + endpoint + "/api/chat failed: " + e.getMessage(), e);
        }
    }
}
