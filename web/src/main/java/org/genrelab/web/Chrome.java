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

    public static Chrome of(AppModel model, String lang, String current) {
        var resolved = model.resolveLang(lang);

        var languages = model.domain().languages().stream()
                .map(code -> new NavItem(
                        code,
                        code.toUpperCase(java.util.Locale.ROOT),
                        Links.catalog(CatalogFilter.NONE, code),
                        code.equals(resolved)))
                .toList();

        var nav = List.of(
                new NavItem("catalog", "de".equals(resolved) ? "Attribute" : "Attributes",
                        Links.catalog(CatalogFilter.NONE, resolved), "catalog".equals(current)),
                new NavItem("diagrams", Messages.forLang(resolved).get("diagrams"),
                        Links.diagram("/diagrams", null, null, CatalogFilter.NONE, resolved, null, null),
                        "diagrams".equals(current)),
                new NavItem("domain", "de".equals(resolved) ? "Modell" : "Model",
                        Links.domain(resolved), "domain".equals(current)));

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
                model.validation().warnings().size(),
                null,
                false);
    }
}
