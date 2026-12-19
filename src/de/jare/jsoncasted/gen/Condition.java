/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.jsoncasted.gen;

/**
 * Guard expression of a generator (generator-as-model.md §5): a small boolean tree evaluated by the
 * engine against the interpretation context (model, bundle, type, kind, packagePath, simpleName,
 * fqn, inner-loop variable). Implementations are registered as implementors of this interface in
 * {@link GeneratorSetDefinition}.
 *
 * @author Janusch Rentenatus
 */
public interface Condition {
}
