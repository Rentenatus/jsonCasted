/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.jsoncasted.gen;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Template node that emits literal text into the artifact (generator-as-model.md §1, Emit).
 * {@code text} is a <b>list of lines</b>; the engine joins them with {@code "\n"} (plus a final
 * newline at document end), so the generated code stays line-readable inside the JSON.
 *
 * @author Janusch Rentenatus
 */
public class EmitNode implements TemplateNode {

    private List<String> text = new ArrayList<>();

    public EmitNode() {
        // JSON reflect construction.
    }

    public EmitNode(List<String> text) {
        this.text = text;
    }

    public EmitNode(String... lines) {
        this.text = new ArrayList<>(Arrays.asList(lines));
    }

    public List<String> getText() {
        return text;
    }

    public void setText(List<String> text) {
        this.text = text;
    }
}
