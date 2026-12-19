/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.jsonpost.item;

/**
 * Sampling options of a chat request ({@code options} in the ollama/hosted payload):
 * {@code temperature}, {@code num_predict} (max tokens), {@code seed}, {@code top_p}.
 * Null fields are left out of the posted JSON. Shared by the harness providers and the
 * generator's LLM backend, so both post the same shape.
 *
 * @author Janusch Rentenatus
 */
public class PostChatOptions {

    private Double temperature;
    private Integer numPredict;
    private Long seed;
    private Double topP;

    public PostChatOptions() {
    }

    public PostChatOptions(Double temperature, Integer numPredict) {
        this.temperature = temperature;
        this.numPredict = numPredict;
    }

    public Double getTemperature() {
        return temperature;
    }

    public void setTemperature(Double temperature) {
        this.temperature = temperature;
    }

    public Integer getNumPredict() {
        return numPredict;
    }

    public void setNumPredict(Integer numPredict) {
        this.numPredict = numPredict;
    }

    public Long getSeed() {
        return seed;
    }

    public void setSeed(Long seed) {
        this.seed = seed;
    }

    public Double getTopP() {
        return topP;
    }

    public void setTopP(Double topP) {
        this.topP = topP;
    }
}
