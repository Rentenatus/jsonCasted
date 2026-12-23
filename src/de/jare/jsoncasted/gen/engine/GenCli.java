/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.jsoncasted.gen.engine;

import java.io.File;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;

/**
 * CLI wrapper over the headless core {@link GenService} (maven-plugin.md §3) — zero-infrastructure
 * fallback for the Maven mojo ({@code exec-maven-plugin}) and for scripts:
 *
 * <pre>{@code
 * java -cp jsoncasted.jar de.jare.jsoncasted.gen.engine.GenCli <bundleDir>
 *     [--projectRoot=DIR] [--targetRootM2=DIR] [--srcRootM1a=DIR] [--sidecarDir=DIR]
 *     [--encoding=UTF-8] [--no-fail] [--agentMerge]
 * }</pre>
 *
 * Exit code 1 when the run report has ERRORs and failOnError is on (default), else 0.
 *
 * @author Janusch Rentenatus
 */
public final class GenCli {

    private GenCli() {
    }

    public static void main(String[] args) throws Exception {
        if (args.length == 0) {
            System.err.println("usage: GenCli <bundleDir> [--projectRoot=DIR] [--targetRootM2=DIR] "
                    + "[--srcRootM1a=DIR] [--sidecarDir=DIR] [--encoding=UTF-8] [--no-fail] [--agentMerge]");
            System.exit(2);
            return;
        }
        final Path bundleDir = Path.of(args[0]);
        final Map<String, String> kv = new HashMap<>();
        boolean agentMerge = false;
        boolean failOnError = true;
        for (int i = 1; i < args.length; i++) {
            final String a = args[i];
            if (a.startsWith("--")) {
                final int eq = a.indexOf('=');
                if (eq < 0) {
                    if ("--agentMerge".equals(a)) {
                        agentMerge = true;
                    } else if ("--no-fail".equals(a)) {
                        failOnError = false;
                    } else {
                        System.err.println("unknown flag: " + a);
                        System.exit(2);
                        return;
                    }
                } else {
                    kv.put(a.substring(2, eq), a.substring(eq + 1));
                }
            } else {
                System.err.println("unexpected argument: " + a);
                System.exit(2);
                return;
            }
        }
        final GenService.GenOptions def = GenService.GenOptions.defaults(bundleDir);
        final GenService.GenOptions o = new GenService.GenOptions(
                bundleDir,
                new File(kv.getOrDefault("projectRoot", def.projectRoot().getPath())),
                new File(kv.getOrDefault("targetRootM2", def.targetRootM2().getPath())),
                new File(kv.getOrDefault("srcRootM1a", def.srcRootM1a().getPath())),
                new File(kv.getOrDefault("sidecarDir", def.sidecarDir().getPath())),
                kv.getOrDefault("encoding", def.encoding()),
                failOnError, agentMerge, null);
        final GenRunReport report = GenService.runGen(o);
        for (GenRunReport.MarkerEntry m : report.toMarkers()) {
            System.out.println(m.severity() + " " + m.code() + " " + m.path() + " — " + m.message());
        }
        System.out.println(report.toJson());
        System.exit(report.hasErrors() && failOnError ? 1 : 0);
    }
}
