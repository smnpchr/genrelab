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

    /** The diagram page, or one of its export endpoints when {@code path} differs. */
    public static String diagram(
            String path,
            String kind,
            String entity,
            CatalogFilter filter,
            String lang,
            String highlightSystem,
            String highlightMode) {

        var params = new ArrayList<String[]>();
        add(params, "kind", kind);
        add(params, "entity", entity);
        add(params, "q", filter.text());
        add(params, "fentity", filter.entity());
        add(params, "system", filter.system());
        add(params, "mode", filter.mode());
        for (var tag : filter.tags().stream().sorted().toList()) {
            params.add(new String[] {"tag", tag});
        }
        add(params, "hs", highlightSystem);
        add(params, "hm", highlightMode);
        add(params, "lang", lang);
        return path + query(params);
    }

    public static String domain(String lang) {
        return "/domain" + query(List.<String[]>of(new String[] {"lang", lang}));
    }

    /** Append one parameter to a URL that may or may not already have a query string. */
    public static String withParam(String url, String key, String value) {
        return url + (url.contains("?") ? "&" : "?") + encode(key) + "=" + encode(value);
    }

    private static void add(List<String[]> params, String key, String value) {
        if (value != null && !value.isBlank()) {
            params.add(new String[] {key, value});
        }
    }

    private static String query(List<String[]> params) {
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

    private Links() {}
}
