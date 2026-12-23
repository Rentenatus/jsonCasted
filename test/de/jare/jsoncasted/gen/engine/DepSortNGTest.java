/* <copyright>
 * Copyright (C) 2026, Janusch Rentenatus. This program and the accompanying materials are made available under the
 * terms of the Eclipse Public License v2.0 which accompanies this distribution, and is available at
 * http://www.eclipse.org/legal/epl-v20.html
 * </copyright>
 */
package de.jare.jsoncasted.gen.engine;

import de.jare.jsoncasted.gen.DepTraversal;
import de.jare.jsoncasted.gen.EmitNode;
import de.jare.jsoncasted.gen.ForEachNode;
import de.jare.jsoncasted.gen.Generator;
import de.jare.jsoncasted.gen.GeneratorRule;
import de.jare.jsoncasted.gen.GeneratorSet;
import de.jare.jsoncasted.gen.OnCycle;
import de.jare.jsoncasted.gen.SetDefNode;
import de.jare.jsoncasted.gen.SetOp;
import de.jare.jsoncasted.gen.SortMode;
import de.jare.jsoncasted.gen.TemplateKinds;
import de.jare.jsoncasted.model.JsonModel;
import de.jare.jsoncasted.model.item.JsonClass;
import de.jare.jsoncasted.model.descriptor.JsonFieldDescriptor;
import de.jare.jsoncasted.model.descriptor.JsonModelDescriptor;
import de.jare.jsoncasted.model.descriptor.JsonTypeDescriptor;
import org.testng.annotations.Test;

import java.util.ArrayList;
import java.util.List;

import static org.testng.Assert.assertEquals;
import static org.testng.Assert.assertThrows;
import static org.testng.Assert.assertTrue;

/**
 * DEPSORT set op (generator-as-model.md §5): dependency sort of a custom set — names via
 * searchGetter (nested path, [n]/[-1] index), edges via dependencies[] (collections iterated,
 * additive), depth sort ASC/DESC, traversal PRE/POST, cycle policy ERROR/IGNORE.
 */
public class DepSortNGTest {

    private static JsonTypeDescriptor type(String name, String... fieldTypeNames) {
        final JsonTypeDescriptor t = new JsonTypeDescriptor(name);
        for (String ftn : fieldTypeNames) {
            t.addField(new JsonFieldDescriptor(ftn.substring(ftn.lastIndexOf('.') + 1), ftn));
        }
        return t;
    }

    private static SetDefNode def(String searchGetter, List<String> dependencies) {
        final SetDefNode def = new SetDefNode();
        def.setName("sorted");
        def.setSource("src");
        def.setOp(SetOp.DEPSORT);
        def.setElementType(JsonTypeDescriptor.class.getName());
        def.setSearchGetter(searchGetter);
        def.setDependencies(dependencies);
        return def;
    }

    private static List<String> names(List<Object> items) {
        final List<String> out = new ArrayList<>();
        for (Object o : items) {
            out.add(((JsonTypeDescriptor) o).getTypeName());
        }
        return out;
    }

    @Test
    public void postAscEmitsDependenciesFirst() {
        // A -> B -> C (A depends on B, B on C)
        final List<Object> in = List.of(
                type("A", "B"),
                type("B", "C"),
                type("C"));
        final List<String> warnings = new ArrayList<>();
        final List<Object> out = DepSort.apply(in, def("typeName", List.of("fields.typeName")), warnings);
        assertEquals(names(out), List.of("C", "B", "A"), "POST+ASC: independent (depth 0) first");
        assertTrue(warnings.isEmpty());
    }

    @Test
    public void preEmitsNodeBeforeItsDependencies() {
        final List<Object> in = List.of(
                type("A", "B"),
                type("B", "C"),
                type("C"));
        final SetDefNode d = def("typeName", List.of("fields.typeName"));
        d.setTraversal(DepTraversal.PRE);
        final List<Object> out = DepSort.apply(in, d, new ArrayList<>());
        assertEquals(names(out), List.of("A", "B", "C"), "PRE: node before its deps");
    }

    @Test
    public void siblingsAreOrderedByDepthPerSortMode() {
        // A depends on B (depth 1) and C (depth 0); PRE makes the sibling order visible in the output
        final List<Object> in = List.of(
                type("A", "B", "C"),
                type("B", "C"),
                type("C"));
        final SetDefNode asc = def("typeName", List.of("fields.typeName"));
        asc.setTraversal(DepTraversal.PRE);
        assertEquals(names(DepSort.apply(in, asc, new ArrayList<>())), List.of("A", "C", "B"),
                "PRE+ASC: depth-0 sibling C before depth-1 sibling B");
        final SetDefNode desc = def("typeName", List.of("fields.typeName"));
        desc.setTraversal(DepTraversal.PRE);
        desc.setSortMode(SortMode.DESC);
        assertEquals(names(DepSort.apply(in, desc, new ArrayList<>())), List.of("A", "B", "C"),
                "PRE+DESC: deepest sibling B before C");
    }

    @Test
    public void constructorParamsAreAdditiveDependencies() {
        final JsonTypeDescriptor a = type("A");
        a.addConstructorParam(new JsonFieldDescriptor("bParam", "B"));
        final List<Object> in = List.of(a, type("B"));
        final SetDefNode d = def("typeName", List.of("fields.typeName", "constructorParams.typeName"));
        assertEquals(names(DepSort.apply(in, d, new ArrayList<>())), List.of("B", "A"),
                "constructorParams.typeName adds the edge A -> B");
    }

    @Test
    public void depNamesOutsideTheSetAreDropped() {
        // field type EXTERNAL (not in the input set) must not create an edge nor fail
        final List<Object> in = List.of(type("A", "com.external.Thing"), type("B"));
        final List<Object> out = DepSort.apply(in, def("typeName", List.of("fields.typeName")), new ArrayList<>());
        assertEquals(names(out), List.of("A", "B"), "no external hit: input order kept");
    }

    /** bean for the searchGetter path test: key = last tag, dependency = first tag. */
    public static class Box {
        private final List<String> tags;

        public Box(String... tags) {
            this.tags = List.of(tags);
        }

        public List<String> getTags() {
            return tags;
        }
    }

    @Test
    public void searchGetterSupportsNestedPathAndIndexSuffix() {
        // key = tags[-1] (last), dep = tags[0] (first): x(tags=["Y","X"]) depends on y(tags=["?","Y"])
        final Box x = new Box("Y", "X");
        final Box y = new Box("?", "Y");
        final SetDefNode d = new SetDefNode();
        d.setName("sortedBoxes");
        d.setSource("src");
        d.setOp(SetOp.DEPSORT);
        d.setSearchGetter("tags[-1]");
        d.setDependencies(List.of("tags[0]"));
        final List<Object> out = DepSort.apply(List.of(x, y), d, new ArrayList<>());
        assertEquals(out, List.of(y, x), "tags[-1] as key and tags[0] as dependency: y before x");

        final SetDefNode noIndex = new SetDefNode();
        noIndex.setName("s");
        noIndex.setSource("src");
        noIndex.setOp(SetOp.DEPSORT);
        noIndex.setSearchGetter("tags"); // lands on a collection — must be rejected
        noIndex.setDependencies(List.of("tags[0]"));
        assertThrows(GenException.class, () -> DepSort.apply(List.of(x), noIndex, new ArrayList<>()));
    }

    @Test
    public void blankSearchGetterUsesTheElementItself() {
        final SetDefNode d = def(null, List.of());
        final List<Object> out = DepSort.apply(List.of("b", "a"), d, new ArrayList<>());
        assertEquals(out, List.of("b", "a"), "element itself as key, input order kept");
    }

    @Test
    public void cycleFailsByDefaultAndIsCutWithWarningOnIgnore() {
        final List<Object> in = List.of(type("A", "B"), type("B", "A"));
        final SetDefNode err = def("typeName", List.of("fields.typeName"));
        assertThrows(GenException.class, () -> DepSort.apply(in, err, new ArrayList<>()));
        final SetDefNode ign = def("typeName", List.of("fields.typeName"));
        ign.setOnCycle(OnCycle.IGNORE);
        final List<String> warnings = new ArrayList<>();
        final List<Object> out = DepSort.apply(in, ign, warnings);
        assertEquals(out.size(), 2, "IGNORE still emits every element exactly once");
        assertEquals(warnings.size(), 1, "IGNORE records one warning per cycle");
        assertTrue(warnings.get(0).contains("cycle"), "warning names the cycle: " + warnings.get(0));
    }

    @Test
    public void duplicateElementNameFails() {
        final SetDefNode d = def("typeName", List.of("fields.typeName"));
        assertThrows(GenException.class,
                () -> DepSort.apply(List.of(type("A"), type("A")), d, new ArrayList<>()));
    }

    @Test
    public void engineBindsSortedSetAndForEachIteratesItInDependencyOrder() {
        // model: X implements A, B, C (in this order); A -> B -> C via field type names
        final JsonModel m = new JsonModel("depSortEngineTest");
        m.addBasicModel();
        final JsonClass x = m.newJsonReflectIndividually(X.class, "de.jare.demo.X");
        x.addField("title", m.getJsonClass("String"));
        final JsonModelDescriptor d = m.describe();
        final JsonTypeDescriptor tdX = d.getType("de.jare.demo.X");
        tdX.addImplementor(type("A", "B"));
        tdX.addImplementor(type("B", "C"));
        tdX.addImplementor(type("C"));

        final SetDefNode setDef = new SetDefNode();
        setDef.setName("sorted");
        setDef.setSource("implementors");
        setDef.setOp(SetOp.DEPSORT);
        setDef.setElementType(JsonTypeDescriptor.class.getName());
        setDef.setSearchGetter("typeName");
        setDef.setDependencies(List.of("fields.typeName"));

        final ForEachNode loop = new ForEachNode();
        loop.setPath("sorted");
        loop.setBody(List.of(new EmitNode("  // ${type.typeName}")));
        final Generator gen = new Generator();
        gen.setName("body");
        gen.setBody(loop);
        final GeneratorRule rule = new GeneratorRule();
        rule.setKind(TemplateKinds.CLASS);
        rule.setSets(List.of(setDef));
        rule.setGenerators(new ArrayList<>(List.of(gen)));
        final GeneratorSet set = new GeneratorSet();
        set.setName("demo");
        set.setRules(List.of(rule));

        final GeneratorEngine engine = new GeneratorEngine();
        final List<GenArtifact> artifacts = engine.generate(d, set);
        final GenArtifact xArt = artifacts.stream()
                .filter(a -> a.getRelativePath().endsWith("de/jare/demo/X.java")).findFirst()
                .orElseThrow(() -> new AssertionError("no X artifact in " + artifacts));
        final String body = xArt.getContent();
        final int ia = body.indexOf("// C");
        final int ib = body.indexOf("// B");
        final int ic = body.indexOf("// A");
        assertTrue(ia >= 0 && ib > ia && ic > ib,
                "sorted set iterated dependency-first (C,B,A):\n" + body);
        assertTrue(engine.getSetWarnings().isEmpty());
    }

    @Test
    public void postOrderNeverReaddsAlreadyEmittedNodes() {
        // A,B,C already in the result; then POSTORDER of G -> H -> {B,C,D}:
        // B,C are already in -> skipped, then new D, then H, then G  =>  [A, B, C, D, H, G]
        final List<Object> in = List.of(
                type("A"),
                type("B"),
                type("C"),
                type("G", "H"),
                type("H", "B", "C", "D"),
                type("D"));
        final List<Object> out = DepSort.apply(in, def("typeName", List.of("fields.typeName")), new ArrayList<>());
        assertEquals(names(out), List.of("A", "B", "C", "D", "H", "G"),
                "POST uniqueness: B,C not re-added, then D, then H, then G");
    }

    @Test
    public void validatorFlagsDepsortMisuse() {
        final SetDefNode noDeps = new SetDefNode();
        noDeps.setName("s1");
        noDeps.setSource("fields");
        noDeps.setOp(SetOp.DEPSORT);
        final SetDefNode withQuery = new SetDefNode();
        withQuery.setName("s2");
        withQuery.setSource("fields");
        withQuery.setOp(SetOp.DEPSORT);
        withQuery.setQuery("WHERE x");
        withQuery.setDependencies(List.of("fields.typeName"));
        final SetDefNode badGetter = new SetDefNode();
        badGetter.setName("s3");
        badGetter.setSource("fields");
        badGetter.setOp(SetOp.DEPSORT);
        badGetter.setDependencies(List.of("fields.typeName"));
        badGetter.setSearchGetter("not a path!!");

        final GeneratorRule rule = new GeneratorRule();
        rule.setKind(TemplateKinds.CLASS);
        rule.setSets(List.of(noDeps, withQuery, badGetter));
        rule.setGenerators(new ArrayList<>(List.of(new Generator())));
        final GeneratorSet set = new GeneratorSet();
        set.setName("v");
        set.setRules(List.of(rule));

        final List<String> problems = GenSetValidator.validate(set);
        assertTrue(problems.stream().anyMatch(p -> p.contains("s1") && p.contains("dependencies")),
                "missing dependencies flagged: " + problems);
        assertTrue(problems.stream().anyMatch(p -> p.contains("s2") && p.contains("query")),
                "query misuse flagged: " + problems);
        assertTrue(problems.stream().anyMatch(p -> p.contains("s3") && p.contains("searchGetter")),
                "bad searchGetter flagged: " + problems);
    }

    public static class X {
        public String title;
    }
}
