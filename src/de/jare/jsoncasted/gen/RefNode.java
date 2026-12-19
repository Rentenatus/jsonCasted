/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.jsoncasted.gen;

/**
 * Template node that pulls a reusable fragment by wood link into the current position
 * (generator-as-model.md §4, Ref): {@code link} is a {@code _woodLink} target such as
 * {@code generatorBundle::42}.
 *
 * @author Janusch Rentenatus
 */
public class RefNode implements TemplateNode {

    private String link;

    public RefNode() {
        // JSON reflect construction.
    }

    public RefNode(String link) {
        this.link = link;
    }

    public String getLink() {
        return link;
    }

    public void setLink(String link) {
        this.link = link;
    }
}
