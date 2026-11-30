package org.genrelab.web;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.genrelab.model.CatalogFilter;

/** Building the application's own URLs, with query values encoded exactly once. */
public final class Links {

    public static String catalog(CatalogFilter filter, String lang) {
        var params = new ArrayList<String[]>();
        add(params, "q", filter.text());
        add(params, "entity", filter.entity());
        add(params, "system", filter.system());
        add(params, "mode", filter.mode());
        for (var tag : filter.tags().stream().sorted().toList()) {
            params.add(new String[] {"tag", tag});
        }
        add(params, "lang", lang);
        return "/catalog" + query(params);
    }

    public static String item(String id, String lang) {
        return "/items/" + encode(id) + query(List.<String[]>of(new String[] {"lang", lang}));
    }

    public static String edit(String id, String lang) {
        return "/items/" + encode(id) + "/edit" + query(List.<String[]>of(new String[] {"lang", lang}));
    }

    /** The attribute diagrams: the Attributes tab's diagram view. */
    public static String diagrams(String lang) {
        return DiagramQuery.initial(lang).href();
    }

    /** The data-flow tab's web view with nothing picked yet: every system. */
    public static String flow(String lang) {
        return FlowQuery.initial(lang).href();
    }

    public static String findings(String lang) {
        return "/findings" + query(List.<String[]>of(new String[] {"lang", lang}));
    }

    /** The form for a definition: {@code /domain/systems/KIS/edit}. */
    public static String domainEdit(org.genrelab.model.DomainEdit.Kind kind, String id, String lang) {
        return "/domain/" + kind.key() + "/" + encode(id) + "/edit" + query(List.<String[]>of(new String[] {"lang", lang}));
    }

    /** The form for a new definition of a kind: {@code /domain/tags/new}. */
    public static String domainNew(org.genrelab.model.DomainEdit.Kind kind, String lang) {
        return "/domain/" + kind.key() + "/new" + query(List.<String[]>of(new String[] {"lang", lang}));
    }

    /** The form for the domain's own fields. */
    public static String domainHeaderEdit(String lang) {
        return "/domain/edit" + query(List.<String[]>of(new String[] {"lang", lang}));
    }

    /**
     * Where a form posts: the definition ({@code /domain/systems/KIS}), the kind for a new one
     * ({@code /domain/systems}), or {@code /domain} for the domain's own fields.
     */
    public static String domainSave(org.genrelab.model.DomainEdit.Kind kind, String id, String lang) {
        var path = kind == null ? "/domain" : "/domain/" + kind.key() + (id == null ? "" : "/" + encode(id));
        return path + query(List.<String[]>of(new String[] {"lang", lang}));
    }

    /** The message key heading a kind's section: {@code systemsHeading}. */
    static String domainKindHeading(org.genrelab.model.DomainEdit.Kind kind) {
        return kind.key() + "Heading";
    }

    public static String domain(String lang) {
        return "/domain" + query(List.<String[]>of(new String[] {"lang", lang}));
    }

    /** Append one parameter to a URL that may or may not already have a query string. */
    public static String withParam(String url, String key, String value) {
        return url + (url.contains("?") ? "&" : "?") + encode(key) + "=" + encode(value);
    }

    static void add(List<String[]> params, String key, String value) {
        if (value != null && !value.isBlank()) {
            params.add(new String[] {key, value});
        }
    }

    static String query(List<String[]> params) {
        if (params.isEmpty()) {
            return "";
        }
        var builder = new StringBuilder("?");
        for (var i = 0; i < params.size(); i++) {
            if (i > 0) {
                builder.append('&');
            }
            builder.append(encode(params.get(i)[0])).append('=').append(encode(params.get(i)[1]));
        }
        return builder.toString();
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8);
    }

    /** A diagram download, dark. Its link always has a query already: the kind, at least. */
    static String dark(String exportHref) {
        return exportHref + "&theme=dark";
    }

    private Links() {}
}
