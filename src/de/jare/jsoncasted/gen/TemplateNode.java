/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.jsoncasted.gen;

/**
 * One node of a generator's template tree (generator-as-model.md §1): the body of a generator is a
 * tree of {@code TemplateNode}s — Emit, ForEach, If, Ref. Implementations are registered as
 * implementors of this interface in {@link GeneratorSetDefinition}.
 *
 * @author Janusch Rentenatus
 */
public interface TemplateNode {
}
