package org.genrelab.web;

import java.util.Comparator;
import java.util.List;
import java.util.regex.Pattern;
import org.genrelab.model.Finding;
import org.genrelab.model.Rules;

/**
 * Every validation finding for the loaded data, each linked to the attribute it is about.
 *
 * <p>The banner on every page used to say "3 warnings in the loaded data" and stop there:
 * no way to see which, or where. A finding nobody can find does not get fixed, and a count
 * that never goes down teaches people to ignore the banner -- including the day it says
 * "error".
 */
public final class FindingsView {

    /** Validator paths into the catalog start with the item's position, e.g. {@code items[75].label.en}. */
    private static final Pattern ITEM_PATH = Pattern.compile("^items\\[(\\d+)]");

    public record Content(List<Row> errors, List<Row> warnings) {
        public boolean hasErrors() {
            return !errors.isEmpty();
        }

        public boolean hasWarnings() {
            return !warnings.isEmpty();
        }

        public int errorCount() {
            return errors.size();
        }

        public int warningCount() {
            return warnings.size();
        }

        public boolean clean() {
            return errors.isEmpty() && warnings.isEmpty();
        }
    }

    /**
     * One finding.
     *
     * @param rule what the rule asks for, from {@link Rules}
     * @param item the attribute it is about, or null for a finding about the domain or file
     */
    public record Row(String code, String rule, String path, String message, Ref item, String editHref) {
        public boolean hasItem() {
            return item != null;
        }
    }

    public static Page build(AppModel model, String lang) {
        var resolved = model.resolveLang(lang);
        var t = Messages.forLang(resolved);
        var content = new Content(
                rows(model, model.validation().errors(), resolved),
                rows(model, model.validation().warnings(), resolved));
        var title = t.get("findingsTitle") + " - " + model.text(model.domain().label(), resolved, model.domain().id());
        return new Page("findings", title, Chrome.of(model, resolved, "findings"), content);
    }

    private static List<Row> rows(AppModel model, List<Finding> findings, String lang) {
        var items = model.catalog().items();
        return findings.stream()
                // By item position as a number, or items[10] sorts before items[9].
                .sorted(Comparator.comparing((Finding f) -> rank(f.code()))
                        .thenComparingInt(FindingsView::itemIndex)
                        .thenComparing(f -> f.path() == null ? "" : f.path()))
                .map(finding -> {
                    Ref item = null;
                    String edit = null;
                    var match = ITEM_PATH.matcher(finding.path() == null ? "" : finding.path());
                    if (match.find()) {
                        var index = Integer.parseInt(match.group(1));
                        if (index < items.size()) {
                            var found = items.get(index);
                            item = Ref.of(found.id(), model.text(found.label(), lang, found.id()))
                                    .withHref(Links.item(found.id(), lang));
                            edit = Links.edit(found.id(), lang);
                        }
                    }
                    return new Row(finding.code(), Rules.text(finding.code()), finding.path(),
                            finding.message(), item, edit);
                })
                .toList();
    }

    /** The catalog position a finding's path names, or -1 for one about the domain or file. */
    private static int itemIndex(Finding finding) {
        var match = ITEM_PATH.matcher(finding.path() == null ? "" : finding.path());
        return match.find() ? Integer.parseInt(match.group(1)) : -1;
    }

    /** C2 before C10: by letter, then number, the way the rule table reads. */
    private static String rank(String code) {
        if (code == null || code.length() < 2) {
            return String.valueOf(code);
        }
        var digits = code.substring(1).replaceAll("\\D", "");
        return code.charAt(0) + (digits.isEmpty() ? code.substring(1) : "%05d".formatted(Integer.parseInt(digits)));
    }

    private FindingsView() {}
}
