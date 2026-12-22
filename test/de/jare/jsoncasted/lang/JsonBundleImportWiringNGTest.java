package de.jare.jsoncasted.lang;

import de.jare.debug.JsonDebugLevel;
import de.jare.jsoncasted.io.JsonParseException;
import de.jare.jsoncasted.project.BundleDescriptor;
import de.jare.jsoncasted.project.BundleImport;
import de.jare.jsoncasted.project.BundleImportResolver;
import de.jare.jsoncasted.project.BundleResolver;
import de.jare.jsoncasted.project.ProjectFileService;
import de.jare.jsoncasted.project.ResolvedBundle;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Comparator;
import static org.testng.Assert.*;
import org.testng.annotations.AfterMethod;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Test;

/**
 * Regression tests of the import wiring at bundle open (concept WoodJsonJack
 * project-imports.md, plan-project-imports.md phase 1): {@link JsonBundle#open(File,
 * BundleResolver, JsonDebugLevel)} reads the enclosing descriptor's imports, resolves them
 * through the {@link BundleResolver}, registers the imported bundle's item under its namespace
 * and wires both namespaces - so {@code bundleName::id} links resolve in the combined scope.
 * Unresolved imports stay soft (warning, dangling link, load not blocked); a Wood ID collision
 * across wired namespaces is refused hard (RerollID is the remedy).
 *
 * @author Janusch Rentenatus
 */
public class JsonBundleImportWiringNGTest {

    private static final JsonDebugLevel DEBUG = JsonDebugLevel.SIMPLE;
    private static final ProjectFileService SERVICE = new ProjectFileService();

    private Path tempRoot;
    private File projectRoot;
    private File repositoryRoot;
    private BundleResolver resolver;
    private JsonBundle bundle;

    @BeforeMethod
    public void setUp() throws IOException {
        tempRoot = Files.createTempDirectory("jsonbundle-imports");
        projectRoot = tempRoot.resolve("myproject").toFile();
        repositoryRoot = tempRoot.resolve("repository").toFile();
        assertTrue(projectRoot.mkdirs());
        assertTrue(repositoryRoot.mkdirs());
        write("myproject/.wood/project.json", "{\n  \"name\": \"myproject\",\n  \"roots\": [\n"
                + "    { \"name\": \"profiles\", \"type\": \"json\", \"path\": \"./json/profiles\" }\n"
                + "  ]\n}\n");
        resolver = new BundleImportResolver(repositoryRoot).forProject(projectRoot);
    }

    @AfterMethod
    public void tearDown() throws IOException {
        if (bundle != null) {
            bundle.close();
            bundle = null;
        }
        if (tempRoot != null) {
            Files.walk(tempRoot).sorted(Comparator.reverseOrder())
                    .forEach(p -> p.toFile().delete());
        }
    }

    /**
     * The core wiring: the import of the descriptor resolves through the resolver, the imported
     * bundle's main registers under the imported namespace answering to the bundle name, both
     * namespaces wire, and the cross-bundle link {@code base::7} resolves in the asking bundle's
     * system scope.
     */
    @Test
    public void testResolverOpenWiresImportAndResolvesCrossBundleLink() throws Exception {
        newBundle("myproject/json/profiles/base", "base", null, "base.json", "{\"shared\": {\"_woodObjectId\": \"7\", \"text\": \"B\"}}");
        final File app = newBundle("myproject/json/profiles/app", "app", new BundleImport("base", null, "json/profiles/base", null), "app.json", "{\"_woodObjectId\": \"1\", \"ref\": {\"_woodLink\": \"base::7\"}}");

        bundle = JsonBundle.open(new File(app, "app.json"), resolver, DEBUG);

        assertEquals(bundle.getMainResource().getNamespace(), "app",
                "the main carries its bundle's namespace label");
        final JsonResource imported = bundle.findBySynonym("base", "base");
        assertNotNull(imported, "the imported main answers to the bundle name in its namespace");
        assertTrue(bundle.getWarnings().isEmpty(), "no warnings on a clean wiring: " + bundle.getWarnings());

        final JsonSystem sys = bundle.toSystem(bundle.getMainResource());
        assertTrue(sys.getResources().contains(imported),
                "the import-wired resource enters the asking bundle's system scope");
        assertTrue(bundle.getMainResource().getLinkingSet() != null, "the main keeps its linking set");
    }

    /**
     * Unresolved stays soft (concept section 6): the load succeeds, the entry lands as a warning
     * with guidance, the link stays dangling - nothing is destroyed.
     */
    @Test
    public void testUnresolvedImportStaysSoft() throws Exception {
        final File app = newBundle("myproject/json/profiles/app", "app", new BundleImport("ghost", null, null, "9.9"), "app.json", "{\"_woodObjectId\": \"1\", \"ref\": {\"_woodLink\": \"ghost::7\"}}");

        bundle = JsonBundle.open(new File(app, "app.json"), resolver, DEBUG);

        assertNull(bundle.findBySynonym("ghost", "ghost"), "nothing registered for the ghost");
        assertEquals(bundle.getWarnings().size(), 1, "exactly the unresolved warning");
        assertTrue(bundle.getWarnings().get(0).contains("Unresolved import 'ghost'"),
                bundle.getWarnings().get(0));
        assertTrue(bundle.getWarnings().get(0).contains("9.9"),
                "the guidance carries the version: " + bundle.getWarnings().get(0));
    }

    /**
     * The item field selects a non-main resource of the imported bundle: it registers under its
     * file base name in the imported namespace, and links address it as {@code extra::8}.
     */
    @Test
    public void testItemImportSelectsNonMainResource() throws Exception {
        newBundle("myproject/json/profiles/base", "base", null, "base.json", "{\"shared\": {\"_woodObjectId\": \"7\", \"text\": \"B\"}}",
                "extra.json", "{\"note\": {\"_woodObjectId\": \"8\", \"text\": \"E\"}}");
        final File app = newBundle("myproject/json/profiles/app", "app", new BundleImport("base", "extra.json", "json/profiles/base", null), "app.json", "{\"_woodObjectId\": \"1\", \"ref\": {\"_woodLink\": \"extra::8\"}}");

        bundle = JsonBundle.open(new File(app, "app.json"), resolver, DEBUG);

        assertNotNull(bundle.findBySynonym("base", "extra"),
                "the item answers to its base name in the imported namespace");
        assertNull(bundle.findBySynonym("base", "base"),
                "the main was not loaded - the item selected extra.json");
        assertTrue(bundle.getWarnings().isEmpty(), "clean wiring: " + bundle.getWarnings());
        final JsonSystem sys = bundle.toSystem(bundle.getMainResource());
        assertTrue(sys.getResources().contains(bundle.findBySynonym("base", "extra")),
                "the imported item is in the resolution scope");
    }

    /**
     * An unknown item (not in the imported descriptor's files) is unresolved-soft: warning with
     * the file list as guidance, no wiring, no load failure.
     */
    @Test
    public void testUnknownItemWarnsWithGuidance() throws Exception {
        newBundle("myproject/json/profiles/base", "base", null, "base.json", "{\"shared\": {\"_woodObjectId\": \"7\"}}");
        final File app = newBundle("myproject/json/profiles/app", "app", new BundleImport("base", "nope.json", "json/profiles/base", null), "app.json", "{\"_woodObjectId\": \"1\"}");

        bundle = JsonBundle.open(new File(app, "app.json"), resolver, DEBUG);

        assertEquals(bundle.getWarnings().size(), 1);
        assertTrue(bundle.getWarnings().get(0).contains("nope.json"), bundle.getWarnings().get(0));
        assertTrue(bundle.getWarnings().get(0).contains("base.json"),
                "the guidance names the real files: " + bundle.getWarnings().get(0));
    }

    /**
     * The strictness of the wire (concept section 2/7.1): a Wood ID collision across the wired
     * namespaces refuses the open - the explicit RerollID preparation is the remedy, never a
     * silent overwrite.
     */
    @Test
    public void testIdCollisionAcrossWiredNamespacesRefused() throws Exception {
        // base carries shared.json with the Wood ID 7 - the imported item registers as shared::7
        newBundle("myproject/json/profiles/base", "base", null, "base.json",
                "{\"shared\": {\"_woodObjectId\": \"9\"}}",
                "shared.json", "{\"_woodObjectId\": \"7\", \"text\": \"B\"}");
        // app owns the SAME qualified key in its own namespace: shared::7 via its provider file
        final File app = newBundle("myproject/json/profiles/app", "app",
                new BundleImport("base", "shared.json", "json/profiles/base", null), "app.json",
                "{\"_woodProviders\": [{\"synonym\": \"shared\", \"filename\": \"shared.json\"}]}",
                "shared.json", "{\"_woodObjectId\": \"7\", \"text\": \"A\"}");

        try {
            bundle = JsonBundle.open(new File(app, "app.json"), resolver, DEBUG);
            fail("Expected a JsonParseException - both namespaces own the qualified key shared::7");
        } catch (JsonParseException expected) {
            assertTrue(expected.getMessage().contains("collision"), expected.getMessage());
            assertTrue(expected.getMessage().contains("shared::7"), expected.getMessage());
        } finally {
            if (bundle != null) {
                bundle.close();
                bundle = null;
            }
        }
    }

    /**
     * A main file without an enclosing bundle opens in the legacy lane even when a resolver is
     * given: no namespace label, byte-identical behavior, no imports read.
     */
    @Test
    public void testLooseFileOpensLegacyLane() throws Exception {
        write("loose/main.json", "{\"_woodObjectId\": \"1\"}");

        bundle = JsonBundle.open(tempRoot.resolve("loose/main.json").toFile(), resolver, DEBUG);

        assertNull(bundle.getMainResource().getNamespace(), "no namespace label in the legacy lane");
        assertTrue(bundle.getWarnings().isEmpty());
    }

    /**
     * The resolver adapter (concept section 3): resolve() carries the channel, findBundleByName()
     * scans the live partitions only.
     */
    @Test
    public void testResolverAdapterChannelsAndNameSearch() throws Exception {
        newBundle("myproject/json/profiles/base", "base", null, "base.json", "{\"shared\": {\"_woodObjectId\": \"7\"}}");

        final ResolvedBundle resolved = resolver.resolve(new BundleImport("base", null, "json/profiles/base", null));
        assertTrue(resolved.isResolved());
        assertEquals(resolved.channel(), BundleImportResolver.Channel.PATH);
        assertEquals(resolved.bundleFolder().getCanonicalPath(),
                new File(projectRoot, "json/profiles/base").getCanonicalPath());

        final ResolvedBundle local = resolver.resolve(new BundleImport("base", null, null, "1.0"));
        assertEquals(local.channel(), BundleImportResolver.Channel.PROJECT_LOCAL);

        assertTrue(resolver.findBundleByName("base").isPresent(), "live name search finds base");
        assertTrue(resolver.findBundleByName("ghost").isEmpty(), "no live bundle named ghost");
    }

    /**
     * Round-trip: the item field survives the descriptor save/load through the model (the
     * WoodProjectDefinition bundle-import class declares it).
     */
    @Test
    public void testDescriptorRoundTripKeepsItem() throws Exception {
        final File folder = new File(projectRoot, "json/profiles/app");
        assertTrue(folder.mkdirs());
        final BundleDescriptor descriptor = new BundleDescriptor("app", "app.json");
        descriptor.getImports().add(new BundleImport("base", "extra.json", "json/profiles/base", null));
        SERVICE.saveBundleDescriptor(folder, descriptor);

        final BundleDescriptor loaded = SERVICE.loadBundleDescriptor(folder);
        assertEquals(loaded.getImports().size(), 1);
        assertEquals(loaded.getImports().get(0).getBundle(), "base");
        assertEquals(loaded.getImports().get(0).getItem(), "extra.json",
                "the item survives the model-driven round-trip");
        assertEquals(loaded.getImports().get(0).effectiveItem("base.json"), "extra.json");
        assertEquals(new BundleImport("base", null, "x", null).effectiveItem("base.json"), "base.json",
                "no item defaults to the imported main");
    }

    //
    // helpers
    //

    /**
     * A bundle folder with a descriptor and the given files (name/content pairs, main first).
     */
    /**
     * The import key aliases the link namespace: with {@code key} set, the imported bundle answers
     * to {@code key::id} (not {@code bundleName::id}), the key is persisted in the descriptor, and
     * the wiring is otherwise unchanged.
     */
    @Test
    public void testImportKeyAliasesTheLinkNamespace() throws Exception {
        newBundle("myproject/json/profiles/base", "base", null, "base.json",
                "{\"shared\": {\"_woodObjectId\": \"7\", \"text\": \"B\"}}");
        final File app = newBundle("myproject/json/profiles/app", "app",
                new BundleImport("base", null, "json/profiles/base", null, "alias"),
                "app.json", "{\"_woodObjectId\": \"1\", \"ref\": {\"_woodLink\": \"alias::7\"}}");

        bundle = JsonBundle.open(new File(app, "app.json"), resolver, DEBUG);

        assertNotNull(bundle.findBySynonym("alias", "alias"), "the import answers under the key");
        assertNull(bundle.findBySynonym("base", "base"), "the bundle name is NOT the namespace when a key is set");
        assertTrue(bundle.getWarnings().isEmpty(), "no warnings on a clean keyed wiring: " + bundle.getWarnings());
        assertTrue(Files.readString(new File(app, ".woodbundle.json").toPath()).contains("\"key\""),
                "the key is persisted in .woodbundle.json");
    }

    /**
     * Two bundles with the SAME descriptor name imported side by side under different keys — the
     * case the key exists for (dual version). The namespaces are the keys; the Wood ID collision
     * rule is untouched (distinct ids per namespace, RerollID as remedy).
     */
    @Test
    public void testSameBundleNameImportedTwiceUnderDifferentKeys() throws Exception {
        newBundle("myproject/json/profiles/basev1", "base", null, "base.json",
                "{\"shared\": {\"_woodObjectId\": \"7\", \"text\": \"V1\"}}");
        newBundle("myproject/json/profiles/basev2", "base", null, "base.json",
                "{\"shared\": {\"_woodObjectId\": \"8\", \"text\": \"V2\"}}");
        final File app = newBundleWithImports("myproject/json/profiles/app", "app",
                java.util.List.of(
                        new BundleImport("base", null, "json/profiles/basev1", null, "v1"),
                        new BundleImport("base", null, "json/profiles/basev2", null, "v2")),
                "app.json", "{\"_woodObjectId\": \"1\", \"r1\": {\"_woodLink\": \"v1::7\"}, \"r2\": {\"_woodLink\": \"v2::8\"}}");

        bundle = JsonBundle.open(new File(app, "app.json"), resolver, DEBUG);

        assertNotNull(bundle.findBySynonym("v1", "v1"), "first import under key v1");
        assertNotNull(bundle.findBySynonym("v2", "v2"), "second import under key v2");
        assertTrue(bundle.getWarnings().isEmpty(), "no warnings: " + bundle.getWarnings());
        final JsonSystem sys = bundle.toSystem(bundle.getMainResource());
        assertTrue(sys.getResources().contains(bundle.findBySynonym("v1", "v1")));
        assertTrue(sys.getResources().contains(bundle.findBySynonym("v2", "v2")));
    }

    private File newBundle(String relativePath, String name, BundleImport importEntry,
            String mainFile, String mainContent, String... moreFiles) throws IOException {
        return newBundleWithImports(relativePath, name,
                importEntry == null ? java.util.List.of() : java.util.List.of(importEntry),
                mainFile, mainContent, moreFiles);
    }

    private File newBundleWithImports(String relativePath, String name, java.util.List<BundleImport> importEntries,
            String mainFile, String mainContent, String... moreFiles) throws IOException {
        final File folder = tempRoot.resolve(relativePath).toFile();
        assertTrue(folder.mkdirs(), "fixture folder: " + relativePath);
        write(relativePath + "/" + mainFile, mainContent);
        final BundleDescriptor descriptor = new BundleDescriptor(name, mainFile);
        descriptor.getImports().addAll(importEntries);
        for (int i = 0; i + 1 < moreFiles.length; i += 2) {
            write(relativePath + "/" + moreFiles[i], moreFiles[i + 1]);
            descriptor.getFiles().add(moreFiles[i]);
        }
        try {
            SERVICE.saveBundleDescriptor(folder, descriptor);
        } catch (Exception e) {
            throw new IOException("fixture failed: " + e.getMessage(), e);
        }
        return folder;
    }

    private void write(String relative, String content) throws IOException {
        final Path file = tempRoot.resolve(relative);
        Files.createDirectories(file.getParent());
        Files.write(file, content.getBytes(StandardCharsets.UTF_8));
    }

}
