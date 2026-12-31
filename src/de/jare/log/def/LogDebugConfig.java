/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.log.def;

import java.util.ArrayList;
import java.util.List;

/**
 * Root of the logger's debug config: the log directory and the ordered measurements
 * ({@link LogMeasureDefinition}). Stored as JSON via {@link JsonLogConfigDefinition} and read by
 * {@link de.jare.log.Log#loadConfig(java.io.File)}.
 *
 * @author Janusch Rentenatus
 */
public class LogDebugConfig {

    private String logDir = "logs";
    private List<LogMeasureDefinition> measures = new ArrayList<>();

    public LogDebugConfig() {
    }

    public String getLogDir() {
        return logDir;
    }

    public void setLogDir(final String logDir) {
        this.logDir = logDir;
    }

    public List<LogMeasureDefinition> getMeasures() {
        return measures;
    }

    public void setMeasures(final List<LogMeasureDefinition> measures) {
        this.measures = measures != null ? measures : new ArrayList<>();
    }

}
