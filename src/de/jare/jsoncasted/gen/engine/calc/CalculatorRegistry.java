/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.jsoncasted.gen.engine.calc;

import de.jare.jsoncasted.gen.engine.GenException;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Registry of calculators by name (case-insensitive), split by signature: string calculators
 * (STRING_TO_STRING, called as {@code ${Name(path)}} in templates), set calculators
 * (SET_TO_SET / SQL_SET_TO_SET, used by SetDefNode) and boolean calculators (STR_TO_BOOL,
 * STR_STR_TO_BOOL, STR_NUM_TO_BOOL, STRING_TO_BOOL — the condition leaves of the generator).
 * Whitebox rule: templates reference only names of code-side registered calculators — never classes.
 *
 * @author Janusch Rentenatus
 */
public class CalculatorRegistry {

    private final Map<String, GenCalculator> stringCalculators = new LinkedHashMap<>();
    private final Map<String, SetCalculator> setCalculators = new LinkedHashMap<>();
    private final Map<String, BoolCalculator> boolCalculators = new LinkedHashMap<>();
    private final Map<String, BiStringCalculator> biStringCalculators = new LinkedHashMap<>();

    public CalculatorRegistry() {
        DefaultCalculators.registerAll(this);
    }

    public CalculatorRegistry(boolean withDefaults) {
        if (withDefaults) {
            DefaultCalculators.registerAll(this);
        }
    }

    public void register(GenCalculator calculator) {
        if (calculator == null || calculator.getName() == null) {
            throw new GenException("calculator without name");
        }
        if (calculator.getSignature() != CalculatorSignature.STRING_TO_STRING) {
            throw new GenException("GenCalculator must have signature STRING_TO_STRING: " + calculator.getName());
        }
        stringCalculators.put(normalize(calculator.getName()), calculator);
    }

    public void registerSetCalculator(SetCalculator calculator) {
        if (calculator == null || calculator.getName() == null) {
            throw new GenException("set calculator without name");
        }
        final CalculatorSignature sig = calculator.getSignature();
        if (sig != CalculatorSignature.SET_TO_SET && sig != CalculatorSignature.SQL_SET_TO_SET) {
            throw new GenException("SetCalculator must have signature SET_TO_SET or SQL_SET_TO_SET: " + calculator.getName());
        }
        setCalculators.put(normalize(calculator.getName()), calculator);
    }

    public GenCalculator get(String name) {
        final GenCalculator calc = stringCalculators.get(normalize(name));
        if (calc == null) {
            throw new GenException("unknown calculator: " + name);
        }
        return calc;
    }

    public SetCalculator getSetCalculator(String name) {
        final SetCalculator calc = setCalculators.get(normalize(name));
        if (calc == null) {
            throw new GenException("unknown set calculator: " + name);
        }
        return calc;
    }

    public void registerBoolCalculator(BoolCalculator calculator) {
        if (calculator == null || calculator.getName() == null) {
            throw new GenException("bool calculator without name");
        }
        final CalculatorSignature sig = calculator.getSignature();
        if (sig != CalculatorSignature.STR_TO_BOOL && sig != CalculatorSignature.STR_STR_TO_BOOL
                && sig != CalculatorSignature.STR_NUM_TO_BOOL && sig != CalculatorSignature.STRING_TO_BOOL) {
            throw new GenException("BoolCalculator must have a *_TO_BOOL signature: " + calculator.getName());
        }
        boolCalculators.put(normalize(calculator.getName()), calculator);
    }

    public BoolCalculator getBoolCalculator(String name) {
        final BoolCalculator calc = boolCalculators.get(normalize(name));
        if (calc == null) {
            throw new GenException("unknown bool calculator: " + name);
        }
        return calc;
    }

    public boolean hasBoolCalculator(String name) {
        return boolCalculators.containsKey(normalize(name));
    }

    public void registerBiStringCalculator(BiStringCalculator calculator) {
        if (calculator == null || calculator.getName() == null) {
            throw new GenException("bi-string calculator without name");
        }
        if (calculator.getSignature() != CalculatorSignature.STR_STR_TO_STR) {
            throw new GenException("BiStringCalculator must have signature STR_STR_TO_STR: " + calculator.getName());
        }
        biStringCalculators.put(normalize(calculator.getName()), calculator);
    }

    public BiStringCalculator getBiStringCalculator(String name) {
        final BiStringCalculator calc = biStringCalculators.get(normalize(name));
        if (calc == null) {
            throw new GenException("unknown bi-string calculator: " + name);
        }
        return calc;
    }

    public boolean hasBiStringCalculator(String name) {
        return biStringCalculators.containsKey(normalize(name));
    }

    public boolean hasStringCalculator(String name) {
        return stringCalculators.containsKey(normalize(name));
    }

    public boolean hasSetCalculator(String name) {
        return setCalculators.containsKey(normalize(name));
    }

    private static String normalize(String name) {
        return name == null ? null : name.toLowerCase();
    }
}
