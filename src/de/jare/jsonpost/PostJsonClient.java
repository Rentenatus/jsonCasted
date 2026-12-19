/* <copyright>
 * Copyright (C) 2022 Janusch Rentenatus  
 * Copyright (c) 2025, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.jsonpost;

import de.jare.jsoncasted.item.JsonItem;
import de.jare.jsoncasted.item.builder.JsonBuilder;
import de.jare.jsoncasted.model.JsonBuildException;
import de.jare.jsoncasted.model.item.JsonClass;
import de.jare.jsoncasted.io.JsonItemDefinition;
import de.jare.jsoncasted.io.JsonParseException;
import de.jare.jsoncasted.io.JsonParser;
import de.jare.jsoncasted.io.JsonObjectWriter;
import de.jare.jsoncasted.io.JsonWriteException;
import de.jare.jsoncasted.io.convertservice.WoodResolution;
import java.io.IOException;
import java.util.List;
import java.util.logging.Level;
import java.util.logging.Logger;

/**
 * Simple client for posting JSON requests to a server and receiving JSON responses. It handles serialization and
 * deserialization of JSON objects based on provided definitions and classes.
 *
 * @author Janusch Rentenatus
 */
public class PostJsonClient {

    // ------------------------------------------------------------------
    // chat service methods — shared by the harness providers and the
    // generator's LLM backend, so both post the same wire format
    // ------------------------------------------------------------------

    /**
     * One-call stateless chat completion: builds a {@link de.jare.jsonpost.item.PostChatRequest}
     * (system message when non-blank, then user message, {@code stream:false}), posts it via
     * {@link #postChat} and returns the assistant's {@code message.content}.
     *
     * @param url        full chat URL, e.g. {@code http://localhost:11434/api/chat}
     * @param model      model name
     * @param system     system prompt, may be null/blank
     * @param user       user prompt
     * @param options    sampling options, may be null (posted as {@code options})
     * @param format     ollama format pin (e.g. {@code "json"}), may be null — the generator
     *                   wants free prose and passes null, the harness pins "json"
     * @param headers    extra HTTP headers, may be null — see {@link #authHeaderFromEnv(String)}
     * @param timeoutMs  read/connect timeout in ms
     * @return the generated text (never null; empty when the response has no message)
     */
    public String chatText(String url, String model, String system, String user,
            de.jare.jsonpost.item.PostChatOptions options, String format,
            java.util.Map<String, String> headers, int timeoutMs) throws JsonBuildException, IOException {
        final de.jare.jsonpost.item.PostChatRequest request =
                new de.jare.jsonpost.item.PostChatRequest(model);
        if (system != null && !system.isBlank()) {
            request.addMessage("system", system);
        }
        request.addMessage("user", user == null ? "" : user);
        request.setStream(false);
        request.setFormat(format);
        request.setOptions(options);
        final de.jare.jsonpost.item.PostChatResponse response =
                headers == null ? postChat(request, url, timeoutMs) : postChat(request, url, timeoutMs, headers);
        return response.getMessage() == null || response.getMessage().getContent() == null
                ? "" : response.getMessage().getContent();
    }

    /** Like {@link #chatText(String, String, String, String, de.jare.jsonpost.item.PostChatOptions, String, java.util.Map, int)} without extra headers. */
    public String chatText(String url, String model, String system, String user,
            de.jare.jsonpost.item.PostChatOptions options, String format, int timeoutMs)
            throws JsonBuildException, IOException {
        return chatText(url, model, system, user, options, format, null, timeoutMs);
    }

    /**
     * Cheap health probe: GETs the url and reports whether it answered 2xx — e.g. ollama's
     * {@code /api/tags} (pass {@code baseUrl + "/api/tags"}). Never throws.
     */
    public boolean probe(String url, int timeoutMs) {
        try {
            getRaw(url, timeoutMs);
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    /**
     * Builds the {@code Authorization: Bearer} header from an environment variable — the API key
     * itself never appears in any JSON document, only the variable's name is stored in config.
     *
     * @param envVarName name of the environment variable holding the key
     * @return a singleton header map, or null when the variable is unset/blank
     */
    public static java.util.Map<String, String> authHeaderFromEnv(String envVarName) {
        if (envVarName == null || envVarName.isBlank()) {
            return null;
        }
        final String key = System.getenv(envVarName);
        if (key == null || key.isBlank()) {
            return null;
        }
        return java.util.Map.of("Authorization", "Bearer " + key);
    }

    /**
     * Posts a JSON request to the specified URL and returns the deserialized response object.
     *
     * @param request The request object to be serialized and sent.
     * @param url The URL to which the request is posted.
     * @param timeoutDelay The timeout delay for the HTTP request.
     * @param definition The JSON item definition for serialization and deserialization.
     * @param writeClass The JSON class for writing the request.
     * @param readClass The JSON class for reading the response.
     * @return The deserialized response object.
     * @throws JsonBuildException
     * @throws IOException
     */
    public Object post(Object request, String url, int timeoutDelay, JsonItemDefinition definition, final JsonClass writeClass, final JsonClass readClass) throws JsonBuildException, IOException {
        String answer = post(request, url, timeoutDelay, definition, writeClass);
        return buildObject(answer, definition, readClass);
    }

    /**
     * Like {@link #post(Object, String, int, JsonItemDefinition, JsonClass, JsonClass)}, but
     * with extra HTTP headers (e.g. {@code Authorization: Bearer <key>} for hosted providers).
     */
    public Object post(Object request, String url, int timeoutDelay, JsonItemDefinition definition, final JsonClass writeClass, final JsonClass readClass, java.util.Map<String, String> headers) throws JsonBuildException, IOException {
        String answer = post(request, url, timeoutDelay, definition, writeClass, headers);
        return buildObject(answer, definition, readClass);
    }

    /**
     * Posts a JSON request to the specified URL and returns the raw JSON response as a string.
     *
     * @param request The request object to be serialized and sent.
     * @param url The URL to which the request is posted.
     * @param timeoutDelay The timeout delay for the HTTP request.
     * @param definition The JSON item definition for serialization and deserialization.
     * @param writeClass The JSON class for writing the request.
     * @return The raw JSON response as a string.
     * @throws JsonBuildException
     * @throws IOException
     */
    public String post(Object request, String url, int timeoutDelay, JsonItemDefinition definition, final JsonClass writeClass) throws JsonBuildException, IOException {
        return post(request, url, timeoutDelay, definition, writeClass, (java.util.Map<String, String>) null);
    }

    /**
     * Like {@link #post(Object, String, int, JsonItemDefinition, JsonClass)}, but with extra
     * HTTP headers on the connection.
     */
    public String post(Object request, String url, int timeoutDelay, JsonItemDefinition definition, final JsonClass writeClass, java.util.Map<String, String> headers) throws JsonBuildException, IOException {
        String post = "{}";
        boolean hasWrite = request != null && writeClass != null;
        if (hasWrite) try {
            post = JsonObjectWriter.writeToString(request, definition, writeClass);
        } catch (JsonParseException | IOException | JsonWriteException ex) {
            Logger.getGlobal().log(Level.SEVERE, null, ex);
        }

        // Erstellen Sie eine URL, die auf den lokalen Server zeigt
        String answer = "";
        // Erstellen Sie eine HTTP-Verbindung zu der URL
        final PostJsonConnection connectionGuard = new PostJsonConnection();
        try {
            connectionGuard.createHttpURLConnection(url, timeoutDelay, headers);
            if (hasWrite) {
                connectionGuard.write(post);
                answer = connectionGuard.read();
            } else {
                answer = "Can't write request.";
            }
        } catch (IOException ioe) {
            throw ioe;
        } catch (Exception ex) {
            throw new JsonBuildException("Exception occurred: " + ex.getMessage(), ex);
        } finally {
            // Schließen Sie die Verbindung 
            connectionGuard.disconnect();
        }
        return answer;
    }

    /**
     * Chat-style typed post: serializes a {@link de.jare.jsonpost.item.PostChatRequest} with
     * the {@link de.jare.jsonpost.def.JsonPostDefinition} and parses the answer into a
     * {@link de.jare.jsonpost.item.PostChatResponse} - the definition-driven path for
     * message-based APIs (ollama /api/chat, hosted chat completions).
     *
     * @param request the chat request bean
     * @param url the URL to post to
     * @param timeoutDelay read/connect timeout in ms
     * @return the parsed chat response
     * @throws JsonBuildException on serialization errors
     * @throws IOException on transport errors
     */
    public de.jare.jsonpost.item.PostChatResponse postChat(de.jare.jsonpost.item.PostChatRequest request, String url, int timeoutDelay) throws JsonBuildException, IOException {

        de.jare.jsonpost.def.JsonPostDefinition def = de.jare.jsonpost.def.JsonPostDefinition.INSTANCE;
        return (de.jare.jsonpost.item.PostChatResponse) post(request, url, timeoutDelay, def,
                def.getChatRequestRoot(), def.getChatResponseRoot());
    }

    /**
     * Like {@link #postChat(de.jare.jsonpost.item.PostChatRequest, String, int)}, but with
     * extra HTTP headers - e.g. {@code Authorization: Bearer <apiKey>} for hosted providers.
     */
    public de.jare.jsonpost.item.PostChatResponse postChat(de.jare.jsonpost.item.PostChatRequest request, String url, int timeoutDelay, java.util.Map<String, String> headers) throws JsonBuildException, IOException {

        de.jare.jsonpost.def.JsonPostDefinition def = de.jare.jsonpost.def.JsonPostDefinition.INSTANCE;
        return (de.jare.jsonpost.item.PostChatResponse) post(request, url, timeoutDelay, def,
                def.getChatRequestRoot(), def.getChatResponseRoot(), headers);
    }

    /**
     * Posts a raw JSON string to the specified URL and returns the raw response string -
     * the lightweight variant for APIs that do not need a JsonItemDefinition (e.g. a local
     * ollama {@code /api/generate} call).
     *
     * @param body the raw JSON request body
     * @param url the URL to post to
     * @param timeoutDelay read/connect timeout in ms
     * @return the raw response body
     * @throws IOException on transport errors or non-2xx responses
     */
    public String postRaw(String body, String url, int timeoutDelay) throws IOException {

        final PostJsonConnection connectionGuard = new PostJsonConnection();
        try {
            connectionGuard.createHttpURLConnection(url, timeoutDelay);
            connectionGuard.write(body);
            return connectionGuard.read();
        } finally {
            connectionGuard.disconnect();
        }
    }

    /**
     * Sends a GET request and returns the raw response string - e.g. for health probes
     * like ollama's {@code /api/tags}.
     *
     * @param url the URL to query
     * @param timeoutDelay read/connect timeout in ms
     * @return the raw response body
     * @throws IOException on transport errors or non-2xx responses
     */
    public String getRaw(String url, int timeoutDelay) throws IOException {

        return getRaw(url, timeoutDelay, null);
    }

    /**
     * Like {@link #getRaw(String, int)}, but with extra HTTP headers (e.g. Authorization
     * for authenticated GET endpoints).
     */
    public String getRaw(String url, int timeoutDelay, java.util.Map<String, String> headers) throws IOException {

        final PostJsonConnection connectionGuard = new PostJsonConnection();
        try {
            connectionGuard.createHttpURLConnection(url, timeoutDelay, "GET", false, headers);
            return connectionGuard.read();
        } finally {
            connectionGuard.disconnect();
        }
    }

    /**
     * Builds an object from the JSON response string using the provided definition and read class.
     *
     * @param answer The JSON response string to be deserialized.
     * @param definition The JSON item definition for deserialization.
     * @param readClass The JSON class for reading the response.
     * @return The deserialized object.
     * @throws JsonBuildException
     * @throws IOException
     */
    public Object buildObject(String answer, JsonItemDefinition definition, final JsonClass readClass) throws JsonBuildException, IOException {
        JsonItem obj = null;
        try {
            WoodResolution reso = JsonParser.parse(answer, definition.getDescriptor(), readClass.getcName());
            if (reso.hasExceptions()) {
                final List<JsonParseException> exceptions = reso.getUnmodifiableExceptions();
                for (Exception exception : exceptions) {
                    Logger.getGlobal().log(Level.SEVERE, "Parsing error: ", exception);
                }
            }
            obj = reso.getAnswer();
        } catch (JsonParseException ex) {
            Logger.getGlobal().log(Level.SEVERE, "Error caught during parsing: ", ex);
        }
        return JsonBuilder.buildInstance(definition.getModel(), true, obj);
    }

}
