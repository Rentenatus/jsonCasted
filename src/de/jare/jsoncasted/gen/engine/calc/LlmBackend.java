/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.jsoncasted.gen.engine.calc;

import de.jare.jsoncasted.gen.LlmConfig;
import de.jare.jsoncasted.gen.engine.GenException;

/**
 * Code-side LLM provider backend (whitebox): the {@link LlmCalculator} delegates the actual call
 * here. Implementations live in code, never in JSON — the generator document only names the
 * provider in {@code settings.llm}. Tests inject a mock backend.
 *
 * @author Janusch Rentenatus
 */
public interface LlmBackend {

    /**
     * @param config       the settings.llm node (provider name, endpoint, model, temperature, maxTokens, apiKeyEnv)
     * @param systemPrompt system prompt (first operand of {@code ${LLM(sys, user)}})
     * @param userPrompt   user prompt (second operand — the flexible content, e.g. a collected document)
     * @return the generated text
     * @throws GenException on transport/config errors
     */
    String generate(LlmConfig config, String systemPrompt, String userPrompt) throws GenException;

    /**
     * Cheap health probe (harness convention: ollama answers {@code GET /api/tags}). Default true;
     * backends with a real endpoint should probe.
     */
    default boolean isAvailable(LlmConfig config) {
        return true;
    }
}
