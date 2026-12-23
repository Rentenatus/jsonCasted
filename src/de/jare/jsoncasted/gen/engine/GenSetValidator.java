/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.jsoncasted.gen.engine;

import de.jare.jsoncasted.gen.AndCondition;
import de.jare.jsoncasted.gen.Condition;
import de.jare.jsoncasted.gen.ExprCondition;
import de.jare.jsoncasted.gen.Generator;
import de.jare.jsoncasted.gen.GeneratorRule;
import de.jare.jsoncasted.gen.GeneratorSet;
import de.jare.jsoncasted.gen.NotCondition;
import de.jare.jsoncasted.gen.OrCondition;
import de.jare.jsoncasted.gen.PredicateCondition;
import de.jare.jsoncasted.gen.SetDefNode;
import de.jare.jsoncasted.gen.SetOp;
import de.jare.jsoncasted.gen.TemplateKinds;
import de.jare.jsoncasted.gen.TemplateNode;
import de.jare.jsoncasted.gen.engine.calc.CalculatorRegistry;
import de.jare.jsoncasted.gen.engine.calc.CalculatorSignature;
import de.jare.jsoncasted.gen.engine.calc.ExprParser;
import de.jare.jsoncasted.gen.engine.calc.LlmCalculator;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Edit-time validation of a generator set (generator-as-model.md §5): walks all conditions and
 * reports — without running the engine — unknown bool calculators, predicates whose calculator
 * has a non-predicate signature, and expression strings that do not parse. This is the
 * generator-set analogue of the Lane-C descriptor validation: in wjj the findings are shown as
 * markers on the condition nodes while editing.
 *
 * @author Janusch Rentenatus
 */
public final class GenSetValidator {

    private GenSetValidator() {
    }

    public static List<String> validate(GeneratorSet set) {
        return validate(set, new CalculatorRegistry());
    }

    public static List<String> validate(GeneratorSet set, CalculatorRegistry registry) {
        final List<String> problems = new ArrayList<>();
        if (set == null || set.getRules() == null) {
            return problems;
        }
        int ruleNo = 0;
        for (GeneratorRule rule : set.getRules()) {
            ruleNo++;
            final String where = "rule #" + ruleNo + " (kind=" + rule.getKind() + ")";
            if (rule.getSets() != null) {
                int setNo = 0;
                for (SetDefNode def : rule.getSets()) {
                    setNo++;
                    checkSetDef(def, where + " set #" + setNo, problems);
                }
            }
            if (rule.getGenerators() == null) {
                continue;
            }
            int genNo = 0;
            for (Generator gen : rule.getGenerators()) {
                genNo++;
                final String gWhere = where + " generator '" + gen.getName() + "'";
                if (gen.getFileName() != null && gen.getFileName().startsWith("param:")) {
                    final String pname = gen.getFileName().substring(6).trim();
                    if (!pname.matches("[A-Za-z_]\\w*")) {
                        problems.add(gWhere + ": internal document target '" + gen.getFileName()
                                + "' must be param:<identifier>");
                    }
                }
                checkPlaceholders(gen.getFileName(), registry, gWhere + " fileName", problems);
                checkPlaceholdersInTemplate(gen.getBody(), registry, gWhere, problems);
                final boolean llmAllowed = TemplateKinds.DOC.equals(rule.getKind())
                        || Boolean.TRUE.equals(gen.getAllowLlm());
                if (usesLlm(gen) && !llmAllowed) {
                    problems.add(gWhere + ": the LLM calculator is only allowed for kind DOC"
                            + " (or allowLlm=true) — LLM output is non-deterministic and must not enter code");
                }
                if (usesLlm(gen) && (set.getSettings() == null || set.getSettings().getLlm() == null)) {
                    problems.add(gWhere + ": LLM calculator used but settings.llm is not configured");
                }
                if (gen.getGuard() != null) {
                    checkCondition(gen.getGuard(), registry, gWhere + " guard", problems);
                }
                if (gen.getBody() != null) {
                    checkTemplate(gen.getBody(), registry, gWhere, problems);
                }
            }
        }
        return problems;
    }

    private static void checkTemplate(TemplateNode node, CalculatorRegistry registry, String where, List<String> problems) {
        if (node instanceof de.jare.jsoncasted.gen.IfNode ifNode) {
            if (ifNode.getCondition() != null) {
                checkCondition(ifNode.getCondition(), registry, where + " if", problems);
            }
            if (ifNode.getThenBody() != null) {
                for (TemplateNode child : ifNode.getThenBody()) {
                    checkTemplate(child, registry, where, problems);
                }
            }
            if (ifNode.getElseBody() != null) {
                for (TemplateNode child : ifNode.getElseBody()) {
                    checkTemplate(child, registry, where, problems);
                }
            }
        } else if (node instanceof de.jare.jsoncasted.gen.ForEachNode forEach) {
            if (forEach.getBody() != null) {
                for (TemplateNode child : forEach.getBody()) {
                    checkTemplate(child, registry, where, problems);
                }
            }
        }
    }

    // ------------------------------------------------------------------
    // ${...} placeholder scanning: calculator name + arity against the registry
    // ------------------------------------------------------------------

    private static final Pattern PLACEHOLDER = Pattern.compile("\\$\\{([^}]+)\\}");
    private static final Pattern CALC_CALL = Pattern.compile("([A-Za-z_]\\w*)\\((.*)\\)", Pattern.DOTALL);
    private static final Pattern LLM_CALL = Pattern.compile("\\$\\{\\s*" + LlmCalculator.NAME + "\\s*\\(",
            Pattern.CASE_INSENSITIVE);

    private static boolean usesLlm(Generator gen) {
        if (gen.getFileName() != null && LLM_CALL.matcher(gen.getFileName()).find()) {
            return true;
        }
        return templateUsesLlm(gen.getBody());
    }

    private static boolean templateUsesLlm(TemplateNode node) {
        if (node == null) {
            return false;
        }
        if (node instanceof de.jare.jsoncasted.gen.EmitNode emit && emit.getText() != null) {
            for (String line : emit.getText()) {
                if (LLM_CALL.matcher(line).find()) {
                    return true;
                }
            }
        }
        if (node instanceof de.jare.jsoncasted.gen.ForEachNode f && f.getBody() != null) {
            for (TemplateNode c : f.getBody()) {
                if (templateUsesLlm(c)) {
                    return true;
                }
            }
        }
        if (node instanceof de.jare.jsoncasted.gen.IfNode i) {
            if (i.getThenBody() != null) {
                for (TemplateNode c : i.getThenBody()) {
                    if (templateUsesLlm(c)) {
                        return true;
                    }
                }
            }
            if (i.getElseBody() != null) {
                for (TemplateNode c : i.getElseBody()) {
                    if (templateUsesLlm(c)) {
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private static void checkPlaceholdersInTemplate(TemplateNode node, CalculatorRegistry registry,
            String where, List<String> problems) {
        if (node instanceof de.jare.jsoncasted.gen.EmitNode emit && emit.getText() != null) {
            for (String line : emit.getText()) {
                checkPlaceholders(line, registry, where + " emit", problems);
            }
        } else if (node instanceof de.jare.jsoncasted.gen.ForEachNode f && f.getBody() != null) {
            for (TemplateNode c : f.getBody()) {
                checkPlaceholdersInTemplate(c, registry, where, problems);
            }
        } else if (node instanceof de.jare.jsoncasted.gen.IfNode i) {
            if (i.getThenBody() != null) {
                for (TemplateNode c : i.getThenBody()) {
                    checkPlaceholdersInTemplate(c, registry, where, problems);
                }
            }
            if (i.getElseBody() != null) {
                for (TemplateNode c : i.getElseBody()) {
                    checkPlaceholdersInTemplate(c, registry, where, problems);
                }
            }
        }
    }

    private static void checkPlaceholders(String text, CalculatorRegistry registry, String where, List<String> problems) {
        if (text == null) {
            return;
        }
        final Matcher m = PLACEHOLDER.matcher(text);
        while (m.find()) {
            final String expr = m.group(1);
            final Matcher call = CALC_CALL.matcher(expr);
            if (!call.matches()) {
                continue; // plain path — resolved at runtime
            }
            final String name = call.group(1);
            final int argc = countTopLevelArgs(call.group(2).trim());
            if (registry.hasStringCalculator(name)) {
                if (argc != 1) {
                    problems.add(where + ": calculator " + name + " (STRING_TO_STRING) takes 1 argument, got " + argc);
                }
            } else if (registry.hasBiStringCalculator(name)) {
                if (argc != 2) {
                    problems.add(where + ": calculator " + name + " (STR_STR_TO_STR) takes 2 arguments, got " + argc);
                }
            } else if (registry.hasBoolCalculator(name) || registry.hasSetCalculator(name)) {
                problems.add(where + ": calculator " + name + " is a condition/set calculator, not usable in ${...}");
            } else {
                problems.add(where + ": unknown calculator '" + name + "'");
            }
        }
    }

    private static int countTopLevelArgs(String args) {
        if (args.isEmpty()) {
            return 0;
        }
        int depth = 0;
        char quote = 0;
        int count = 1;
        for (int i = 0; i < args.length(); i++) {
            final char c = args.charAt(i);
            if (quote != 0) {
                if (c == quote) {
                    quote = 0;
                }
            } else if (c == '\'' || c == '"') {
                quote = c;
            } else if (c == '(') {
                depth++;
            } else if (c == ')') {
                depth--;
            } else if (c == ',' && depth == 0) {
                count++;
            }
        }
        return count;
    }

    private static void checkSetDef(SetDefNode def, String where, List<String> problems) {
        if (def == null) {
            problems.add(where + ": null set definition");
            return;
        }
        final String name = def.getName();
        final String sWhere = name == null || name.isBlank() ? where : where + " '" + name + "'";
        if (name == null || name.isBlank()) {
            problems.add(sWhere + ": missing set name");
        }
        if (def.getSource() == null || def.getSource().isBlank()) {
            problems.add(sWhere + ": missing source set path");
        }
        if (def.getOp() == SetOp.DEPSORT) {
            if (def.getQuery() != null && !def.getQuery().isBlank()) {
                problems.add(sWhere + ": DEPSORT does not use query (use dependencies[] instead)");
            }
            if (def.getDependencies() == null || def.getDependencies().isEmpty()) {
                problems.add(sWhere + ": DEPSORT requires a non-empty dependencies[] array"
                        + " (e.g. [\"fields.typeName\"])");
            } else {
                for (String d : def.getDependencies()) {
                    if (d == null || d.isBlank()) {
                        problems.add(sWhere + ": DEPSORT dependencies[] contains a blank path");
                    }
                }
            }
            if (def.getSearchGetter() != null && !def.getSearchGetter().isBlank()
                    && !def.getSearchGetter().matches("[A-Za-z_]\\w*(\\[-?\\d+\\])?(\\.[A-Za-z_]\\w*(\\[-?\\d+\\])?)*")) {
                problems.add(sWhere + ": searchGetter '" + def.getSearchGetter()
                        + "' must be a dot-path of identifiers with optional [n]/[-1] index suffixes");
            }
        }
    }

    private static void checkCondition(Condition c, CalculatorRegistry registry, String where, List<String> problems) {
        if (c instanceof AndCondition and && and.getOperands() != null) {
            for (Condition op : and.getOperands()) {
                checkCondition(op, registry, where, problems);
            }
        } else if (c instanceof OrCondition or && or.getOperands() != null) {
            for (Condition op : or.getOperands()) {
                checkCondition(op, registry, where, problems);
            }
        } else if (c instanceof NotCondition not) {
            checkCondition(not.getOperand(), registry, where, problems);
        } else if (c instanceof ExprCondition expr) {
            try {
                ExprParser.parse(expr.getExpr());
            } catch (GenException e) {
                problems.add(where + ": " + e.getMessage());
            }
        } else if (c instanceof PredicateCondition pred) {
            if (pred.getCalc() == null || !registry.hasBoolCalculator(pred.getCalc())) {
                problems.add(where + ": unknown bool calculator '" + pred.getCalc() + "' at path '" + pred.getPath() + "'");
                return;
            }
            final CalculatorSignature sig = registry.getBoolCalculator(pred.getCalc()).getSignature();
            if (sig == CalculatorSignature.STRING_TO_BOOL) {
                problems.add(where + ": calculator " + pred.getCalc() + " (STRING_TO_BOOL) is for ExprCondition, not a predicate");
            } else if ((sig == CalculatorSignature.STR_STR_TO_BOOL || sig == CalculatorSignature.STR_NUM_TO_BOOL)
                    && (pred.getValue() == null)) {
                problems.add(where + ": predicate '" + pred.getPath() + "' with calculator " + pred.getCalc() + " needs a value");
            }
        }
    }
}
