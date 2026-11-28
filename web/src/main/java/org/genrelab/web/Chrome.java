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
        /** Findings for the loaded data, shown as a banner rather than hidden in a log. */
        int errorCount,
        int warningCount,
        /** A one-off message after a redirect, e.g. "Saved". Null most of the time. */
        String notice,
        /** Whether this server accepts edits; the UI hides its controls when it does not. */
        boolean writable) {

    public boolean hasNotice() {
        return notice != null && !notice.isEmpty();
    }

    public Chrome withNotice(String value) {
        return new Chrome(lang, languages, homeHref, domain, centralSystem, nav, t,
                errorCount, warningCount, value, writable);
    }

    public Chrome withWritable(boolean value) {
        return new Chrome(lang, languages, homeHref, domain, centralSystem, nav, t,
                errorCount, warningCount, notice, value);
    }

    /** Where the banner's count leads: the list of what it counts. */
    public String findingsHref() {
        return Links.findings(lang);
    }

    public boolean hasFindings() {
        return errorCount > 0 || warningCount > 0;
    }

    public boolean hasErrors() {
        return errorCount > 0;
    }

    public boolean hasWarnings() {
        return warningCount > 0;
    }

    /** A top-level destination, and whether it is the page being shown. */
    public record NavItem(String id, String label, String href, boolean current) {}

    /** Top-level sections and the message key naming each. */
    private static final java.util.Map<String, String> NAV_LABELS = java.util.Map.of(
            "diagrams", "navAttributes",
            "flow", "navFlow",
            "catalog", "navList",
            "domain", "navModel");

    /** The entry page of a section, in a language; the home page for anything else. */
    static String sectionHref(String section, String lang) {
        if (section == null) {
            return Links.diagrams(lang);
        }
        return switch (section) {
            case "flow" -> Links.flow(lang);
            case "catalog" -> Links.catalog(CatalogFilter.NONE, lang);
            case "domain" -> Links.domain(lang);
            case "findings" -> Links.findings(lang);
            default -> Links.diagrams(lang);
        };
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

        var nav = java.util.stream.Stream.of("diagrams", "flow", "catalog", "domain")
                .map(id -> new NavItem(id, t.get(NAV_LABELS.get(id)), sectionHref(id, resolved), id.equals(current)))
                .toList();

        var central = model.system(model.domain().centralSystem(), resolved);

        return new Chrome(
                resolved,
                languages,
                Links.diagrams(resolved),
                Ref.of(model.domain().id(), model.text(model.domain().label(), resolved, model.domain().id())),
                central,
                nav,
                Messages.forLang(resolved),
                model.validation().errors().size(),
                model.validation().warnings().size(),
                null,
                false);
    }
}
