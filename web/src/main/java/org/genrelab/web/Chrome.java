package org.genrelab.web;

import java.util.List;
import org.genrelab.model.CatalogFilter;

/** The frame every page shares: language switch, navigation, and the data's health. */
public record Chrome(
        String lang,
        List<NavItem> languages,
        String homeHref,
        Ref domain,
        Ref centralSystem,
        List<NavItem> nav,
        /** Fixed interface wording for {@link #lang}. */
        java.util.Map<String, String> t,
        /**
         * Errors in the loaded data, shown as a banner rather than hidden in a log. Warnings
         * are not counted: they are reported by {@code validate} and {@code ./gradlew check},
         * where the maintainer works on the data, not to every reader of every page.
         */
        int errorCount,
        /** A one-off message after a redirect, e.g. "Saved". Null most of the time. */
        String notice,
        /** Whether this server accepts edits; the UI hides its controls when it does not. */
        boolean writable,
        /**
         * The catalog revision this page was built from. Every form posts it back, and a save
         * is refused when the catalog changed since: an edit made against what the reader saw,
         * never silently against something newer -- which, with the server reloading changed
         * files on its own, could otherwise overwrite another server's edit to the same
         * attribute.
         */
        String revision) {

    public boolean hasNotice() {
        return notice != null && !notice.isEmpty();
    }

    public Chrome withNotice(String value) {
        return new Chrome(lang, languages, homeHref, domain, centralSystem, nav, t,
                errorCount, value, writable, revision);
    }

    public Chrome withWritable(boolean value) {
        return new Chrome(lang, languages, homeHref, domain, centralSystem, nav, t,
                errorCount, notice, value, revision);
    }

    /** The same chrome for a form re-shown with what was submitted, revision included. */
    public Chrome withRevision(String value) {
        return new Chrome(lang, languages, homeHref, domain, centralSystem, nav, t,
                errorCount, notice, writable, value);
    }

    /** Where the banner's count leads: the list of what it counts. */
    public String findingsHref() {
        return Links.findings(lang);
    }

    public boolean hasErrors() {
        return errorCount > 0;
    }

    /** A top-level destination, and whether it is the page being shown. */
    public record NavItem(String id, String label, String href, boolean current) {}

    /**
     * Top-level tabs and the message key naming each. Attributes and data flow each have a
     * web view and a diagram view, switched inside the tab rather than offered as four tabs.
     */
    private static final java.util.Map<String, String> NAV_LABELS = java.util.Map.of(
            "attributes", "navAttributes",
            "flow", "navFlow",
            "domain", "navModel");

    /** The tab a page belongs to: both views of a tab light it up. */
    static String tabOf(String section) {
        if (section == null) {
            return null;
        }
        return switch (section) {
            case "catalog", "diagrams", "attributes" -> "attributes";
            case "flow", "flowDiagram" -> "flow";
            default -> section;
        };
    }

    /** The entry page of a section, in a language; the home page for anything else. */
    static String sectionHref(String section, String lang) {
        if (section == null) {
            return Links.catalog(CatalogFilter.NONE, lang);
        }
        return switch (section) {
            case "flow" -> Links.flow(lang);
            case "flowDiagram" -> FlowQuery.initial(lang).asDiagram(true).href();
            case "diagrams" -> Links.diagrams(lang);
            case "domain" -> Links.domain(lang);
            case "findings" -> Links.findings(lang);
            default -> Links.catalog(CatalogFilter.NONE, lang);
        };
    }

    /** A tab's switch between its web view and its diagram view. */
    static List<NavItem> views(java.util.Map<String, String> t, String webHref, String diagramHref, boolean diagram) {
        return List.of(
                new NavItem("web", t.get("viewWeb"), webHref, !diagram),
                new NavItem("diagram", t.get("viewDiagram"), diagramHref, diagram));
    }

    public static Chrome of(AppModel model, String lang, String current) {
        var resolved = model.resolveLang(lang);

        var t = Messages.forLang(resolved);

        // Switching language keeps you in the same section rather than dropping you on the
        // home page. Not the same URL -- the chrome does not know it -- but the same place.
        var languages = model.domain().languages().stream()
                .map(code -> new NavItem(
                        code,
                        code.toUpperCase(java.util.Locale.ROOT),
                        sectionHref(current, code),
                        code.equals(resolved)))
                .toList();

        var tab = tabOf(current);
        var nav = java.util.stream.Stream.of("attributes", "flow", "domain")
                .map(id -> new NavItem(id, t.get(NAV_LABELS.get(id)), sectionHref(id, resolved), id.equals(tab)))
                .toList();

        var central = model.system(model.domain().centralSystem(), resolved);

        return new Chrome(
                resolved,
                languages,
                Links.catalog(CatalogFilter.NONE, resolved),
                Ref.of(model.domain().id(), model.text(model.domain().label(), resolved, model.domain().id())),
                central,
                nav,
                Messages.forLang(resolved),
                model.validation().errors().size(),
                null,
                false,
                model.dataRevision());
    }
}
