package mirrors;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;

/**
 * Mirror of the oagg finding (agg/cons/FormulaGraph.java, agg/xt_basis/csp/ALR_CSP.java): the ','
 * inside generic constructor args 'new HashMap<String, Integer>()' must not split a
 * multi-declaration; nested '>>' must not confuse the scanner; comparisons ('1 < 2') still split.
 */
class OaggGenericCtorArgsInMultiDecl {
    final HashMap<String, Integer> m = new HashMap<String, Integer>(), n = new HashMap<>();
    final Map<String, HashSet<Object>> deep = new HashMap<String, HashSet<Object>>();
    int x = 1 < 2, y = 2 > 1 ? 3 : 4;
}
