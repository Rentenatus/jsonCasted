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
 * The {@code LLM} calculator (generator-as-model.md §5/§9): signature
 * {@link CalculatorSignature#STR_STR_TO_STR}, called as {@code ${LLM(systemPrompt, userPrompt)}} —
 * both operands are interpolated first, so the user prompt can be a collected internal document
 * ({@code param:userParam88}) or any context path. The provider call is delegated to a code-side
 * {@link LlmBackend}; the configuration comes from {@code settings.llm} and is injected per run by
 * the engine ({@link #configure}). Using {@code LLM} without {@code settings.llm} is a
 * {@link GenException}. LLM output is non-deterministic — it is meant for DOC artifacts only
 * (engine guard: kind DOC or explicit {@code allowLlm} on the generator).
 *
 * @author Janusch Rentenatus
 */
public class LlmCalculator implements BiStringCalculator {

    public static final String NAME = "LLM";

    private volatile LlmConfig config;
    private volatile LlmBackend backend;

    public LlmCalculator(LlmBackend backend) {
        this.backend = backend;
    }

    /** called by the engine per generate() run with settings.llm (may be null). */
    public void configure(LlmConfig config) {
        this.config = config;
    }

    public void setBackend(LlmBackend backend) {
        this.backend = backend;
    }

    @Override
    public String getName() {
        return NAME;
    }

    @Override
    public CalculatorSignature getSignature() {
        return CalculatorSignature.STR_STR_TO_STR;
    }

    @Override
    public String calculate(String systemPrompt, String userPrompt) {
        if (config == null) {
            throw new GenException("calculator LLM used but settings.llm is not configured"
                    + " (provider/endpoint/model in GeneratorSettings.llm)");
        }
        if (backend == null) {
            throw new GenException("calculator LLM has no backend (code-side provider) registered");
        }
        return backend.generate(config, systemPrompt, userPrompt);
    }
}
