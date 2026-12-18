/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.jsoncasted.gen.engine;

/**
 * Signals a generator interpretation error (unresolved context path, unresolved Ref link,
 * unresolvable scope element).
 *
 * @author Janusch Rentenatus
 */
public class GenException extends RuntimeException {

    public GenException(String message) {
        super(message);
    }

    public GenException(String message, Throwable cause) {
        super(message, cause);
    }
}
