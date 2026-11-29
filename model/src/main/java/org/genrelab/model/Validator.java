package org.genrelab.model;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Cross-reference and consistency rules that binding a document cannot express, because they
 * span documents (a catalog referring to a domain) or whole collections (uniqueness, cycles).
 *
 * <p>Everything is collected rather than thrown, so one run reports every problem in a file
 * instead of dying on the first -- which matters when fixing a freshly migrated catalog.
 *
 * <p>See docs/METAMODEL.md for the rule table and {@link Rules} for the codes.
 */
public final class Validator {

    public static ValidationResult validate(Domain domain, Catalog catalog) {
        return validateDomain(domain).merge(validateCatalog(catalog, domain));
    }

    public static ValidationResult validateDomain(Domain domain) {
        var found = new ValidationResult.Collector();
        var index = DomainIndex.of(domain);

        // D1 -- uniqueness per kind. Ids may repeat *across* kinds (the biobank domain
        // legitimately has MANUAL_IN as both a transfer mode and an edge type), so each kind
        // is checked on its own.
        duplicates(found, "entities", domain.entities().stream().map(Domain.EntityDef::id).toList());
        duplicates(found, "transferModes", domain.transferModes().stream().map(Domain.TransferModeDef::id).toList());
        duplicates(found, "edgeTypes", domain.edgeTypes().stream().map(Domain.EdgeTypeDef::id).toList());
        duplicates(found, "systems", domain.systems().stream().map(Domain.SystemDef::id).toList());
        duplicates(found, "tags", domain.tags().stream().map(Domain.TagDef::id).toList());
        duplicates(found, "docTypes", domain.docTypes().stream().map(Domain.DocTypeDef::id).toList());

        // D7 -- concept id shape, across every kind.
        conceptIds(found, "entities", domain.entities().stream().map(Domain.EntityDef::id).toList());
        conceptIds(found, "transferModes", domain.transferModes().stream().map(Domain.TransferModeDef::id).toList());
        conceptIds(found, "edgeTypes", domain.edgeTypes().stream().map(Domain.EdgeTypeDef::id).toList());
        conceptIds(found, "systems", domain.systems().stream().map(Domain.SystemDef::id).toList());
        conceptIds(found, "tags", domain.tags().stream().map(Domain.TagDef::id).toList());
        conceptIds(found, "docTypes", domain.docTypes().stream().map(Domain.DocTypeDef::id).toList());
        if (!matches(Ids.CONCEPT, domain.id())) {
            found.error("D7", "id", "'%s' is not UPPER_SNAKE_CASE".formatted(domain.id()));
        }

        // D9 -- language codes.
        for (var i = 0; i < domain.languages().size(); i++) {
            var lang = domain.languages().get(i);
            if (!matches(Ids.LANG, lang)) {
                found.error("D9", "languages[%d]".formatted(i), "'%s' is not a language code".formatted(lang));
            }
        }

        // D2 -- parents resolve.
        for (var i = 0; i < domain.entities().size(); i++) {
            var entity = domain.entities().get(i);
            for (var j = 0; j < entity.parents().size(); j++) {
                var parent = entity.parents().get(j);
                if (!index.entities().containsKey(parent)) {
                    found.error("D2", "entities[%d].parents[%d]".formatted(i, j),
                            "entity '%s' names an unknown parent '%s'".formatted(entity.id(), parent));
                }
            }
        }

        // D3 -- no cycles, reported once at the edge that closes each one.
        var state = new java.util.HashMap<String, String>();
        for (var entity : domain.entities()) {
            walk(entity.id(), new ArrayList<>(), index, state, found);
        }

        // D4 / D8 -- system defaults and colour.
        for (var i = 0; i < domain.systems().size(); i++) {
            var system = domain.systems().get(i);
            if (!matches(Ids.HEX_COLOR, system.color())) {
                found.error("D8", "systems[%d].color".formatted(i),
                        "'%s' is not a 6-digit hex colour (e.g. #BA55D3)".formatted(system.color()));
            }
            for (var entry : system.defaultEdges().entrySet()) {
                if (!index.transferModes().containsKey(entry.getKey())) {
                    found.error("D4", "systems[%d].defaultEdges".formatted(i),
                            "system '%s' has a default for an unknown transfer mode '%s'".formatted(
                                    system.id(), entry.getKey()));
                }
                if (!index.edgeTypes().containsKey(entry.getValue())) {
                    found.error("D4", "systems[%d].defaultEdges.%s".formatted(i, entry.getKey()),
                            "system '%s' defaults %s to an unknown edge type '%s'".formatted(
                                    system.id(), entry.getKey(), entry.getValue()));
                }
            }
        }

        // D5 -- every domain label covers every declared language. Domain concepts are few and
        // hand-curated, so a gap is a mistake rather than work in progress (contrast C8).
        labelCoverage(found, domain, "label", domain.id(), domain.label());
        for (var i = 0; i < domain.entities().size(); i++) {
            var def = domain.entities().get(i);
            labelCoverage(found, domain, "entities[%d].label".formatted(i), def.id(), def.label());
        }
        for (var i = 0; i < domain.transferModes().size(); i++) {
            var def = domain.transferModes().get(i);
            labelCoverage(found, domain, "transferModes[%d].label".formatted(i), def.id(), def.label());
        }
        for (var i = 0; i < domain.edgeTypes().size(); i++) {
            var def = domain.edgeTypes().get(i);
            labelCoverage(found, domain, "edgeTypes[%d].label".formatted(i), def.id(), def.label());
        }
        for (var i = 0; i < domain.systems().size(); i++) {
            var def = domain.systems().get(i);
            labelCoverage(found, domain, "systems[%d].label".formatted(i), def.id(), def.label());
        }
        for (var i = 0; i < domain.tags().size(); i++) {
            var def = domain.tags().get(i);
            labelCoverage(found, domain, "tags[%d].label".formatted(i), def.id(), def.label());
        }
        for (var i = 0; i < domain.docTypes().size(); i++) {
            var def = domain.docTypes().get(i);
            labelCoverage(found, domain, "docTypes[%d].label".formatted(i), def.id(), def.label());
        }

        // D10 -- the documented system must exist, or IN/OUT have no referent.
        if (!index.systems().containsKey(domain.centralSystem())) {
            found.error("D10", "centralSystem",
                    "'%s' is not a declared system".formatted(domain.centralSystem()));
        }

        // D6 -- the fallback language has to be one we actually have.
        if (!domain.languages().contains(domain.defaultLanguage())) {
            found.error("D6", "defaultLanguage",
                    "'%s' is not in languages [%s]"
                            .formatted(domain.defaultLanguage(), String.join(", ", domain.languages())));
        }

        return found.result();
    }

    public static ValidationResult validateCatalog(Catalog catalog, Domain domain) {
        var found = new ValidationResult.Collector();
        var index = DomainIndex.of(domain);

        // C7 -- the catalog must be written against this domain.
        if (!domain.id().equals(catalog.domain())) {
            found.error("C7", "domain",
                    "catalog targets domain '%s' but '%s' was loaded".formatted(catalog.domain(), domain.id()));
        }

        // C1 -- item ids are the cross-reference key for the whole UI; duplicates shadow.
        duplicates(found, "C1", "items", catalog.items().stream().map(Catalog.Item::id).toList(), "item id");

        for (var i = 0; i < catalog.items().size(); i++) {
            var item = catalog.items().get(i);
            var at = "items[%d]".formatted(i);

            // C10 -- item id shape.
            if (!matches(Ids.ITEM, item.id())) {
                found.error("C10", at + ".id", "'%s' is not a usable item id".formatted(item.id()));
            }

            // C12 -- an item with no entity can never be displayed.
            if (item.entities().isEmpty()) {
                found.error("C12", at + ".entities", "item '%s' declares no entities".formatted(item.id()));
            }

            // C2 -- entities resolve.
            for (var j = 0; j < item.entities().size(); j++) {
                var entity = item.entities().get(j);
                if (!index.entities().containsKey(entity)) {
                    found.error("C2", "%s.entities[%d]".formatted(at, j),
                            "unknown entity '%s' on item '%s'".formatted(entity, item.id()));
                }
            }

            // C3 -- tags resolve.
            for (var j = 0; j < item.tags().size(); j++) {
                var tag = item.tags().get(j);
                if (!index.tags().containsKey(tag)) {
                    found.error("C3", "%s.tags[%d]".formatted(at, j),
                            "unknown tag '%s' on item '%s'".formatted(tag, item.id()));
                }
            }

            // C8 -- missing translations warn rather than fail: a catalog is curated over time,
            // and blocking CI on an untranslated attribute makes the tool hostile to use.
            for (var lang : domain.languages()) {
                if (!item.label().has(lang)) {
                    found.warn("C8", "%s.label.%s".formatted(at, lang),
                            "item '%s' has no '%s' label".formatted(item.id(), lang));
                }
            }

            var declared = new HashSet<>(item.entities());
            validateFlows(found, item, at, index, declared, domain);
            validateDocumentation(found, item, at, index, declared, domain);
        }

        return found.result();
    }

    private static void validateFlows(
            ValidationResult.Collector found,
            Catalog.Item item,
            String at,
            DomainIndex index,
            Set<String> declared,
            Domain domain) {

        for (var j = 0; j < item.flows().size(); j++) {
            var flow = item.flows().get(j);
            var flowAt = "%s.flows[%d]".formatted(at, j);

            // C4 -- every reference on the flow resolves.
            if (!index.transferModes().containsKey(flow.mode())) {
                found.error("C4", flowAt + ".mode", "unknown transfer mode '%s'".formatted(flow.mode()));
            }
            if (!index.systems().containsKey(flow.system())) {
                found.error("C4", flowAt + ".system", "unknown system '%s'".formatted(flow.system()));
            }
            if (flow.from() != null && !index.edgeTypes().containsKey(flow.from())) {
                found.error("C4", flowAt + ".from", "unknown edge type '%s'".formatted(flow.from()));
            }
            if (flow.to() != null && !index.edgeTypes().containsKey(flow.to())) {
                found.error("C4", flowAt + ".to", "unknown edge type '%s'".formatted(flow.to()));
            }

            // C5 -- a flow scoped to an entity the item does not declare can never match, so it
            // silently never renders anywhere. Empty stays legal: it means "all of them".
            for (var k = 0; k < flow.entities().size(); k++) {
                var entity = flow.entities().get(k);
                if (!index.entities().containsKey(entity)) {
                    found.error("C4", "%s.entities[%d]".formatted(flowAt, k),
                            "unknown entity '%s'".formatted(entity));
                } else if (!declared.contains(entity)) {
                    found.error("C5", "%s.entities[%d]".formatted(flowAt, k),
                            ("flow is scoped to '%s', which item '%s' does not declare "
                                     + "(declares: %s) -- this flow can never render")
                                    .formatted(entity, item.id(), String.join(", ", item.entities())));
                }
            }
        }

        // C13 -- a value typed into or computed in another system, which then never reaches the
        // documented system, is documented as originating somewhere it has no route from.
        // Usually the inbound flow has not been entered yet: incomplete, so a warning.
        //
        // Checked per entity: an origin for the specimen is not completed by an inbound flow
        // scoped to the aliquot. And the inbound flow may come from any system, not only the
        // one the value originates in: the catalog records flows relative to the documented
        // system, so "typed into the KIS, sent on through the DIZ" is stored as an inbound flow
        // from the DIZ, and nothing ties it back to the KIS. Demanding a direct one warned on
        // correct data and could only be silenced by documenting a flow that does not exist.
        var arriving = new LinkedHashSet<String>();
        for (var flow : item.flows()) {
            if (Flows.bringsIn(index.transferModes().get(flow.mode()))) {
                arriving.addAll(Flows.resolvedEntities(flow, item));
            }
        }
        for (var j = 0; j < item.flows().size(); j++) {
            var flow = item.flows().get(j);
            var mode = index.transferModes().get(flow.mode());
            if (mode == null || !mode.origin() || flow.system().equals(domain.centralSystem())) {
                continue;
            }
            var missing = Flows.resolvedEntities(flow, item).stream()
                    .filter(entity -> !arriving.contains(entity))
                    .toList();
            if (!missing.isEmpty()) {
                found.warn("C13", "%s.flows[%d]".formatted(at, j),
                        "item '%s' originates in '%s' (%s) but no inbound flow brings it in for %s"
                                .formatted(item.id(), flow.system(), flow.mode(), String.join(", ", missing)));
            }
        }

        // C9 -- two flows for one mode+system make the edge type ambiguous. 1.x merged them on
        // load (DataItem.dataNodeMergeHelper), which hid conflicting from/to values.
        var seen = new LinkedHashSet<String>();
        var reported = new LinkedHashSet<String>();
        for (var flow : item.flows()) {
            var key = flow.mode() + "/" + flow.system();
            if (!seen.add(key) && reported.add(key)) {
                found.error("C9", at + ".flows",
                        "item '%s' has more than one flow for '%s'".formatted(item.id(), key));
            }
        }
    }

    private static void validateDocumentation(
            ValidationResult.Collector found,
            Catalog.Item item,
            String at,
            DomainIndex index,
            Set<String> declared,
            Domain domain) {

        for (var j = 0; j < item.documentation().size(); j++) {
            var doc = item.documentation().get(j);
            var docAt = "%s.documentation[%d]".formatted(at, j);

            // C6 -- doc type, language and entity scope all resolve.
            if (!index.docTypes().containsKey(doc.type())) {
                found.error("C6", docAt + ".type", "unknown documentation type '%s'".formatted(doc.type()));
            }
            if (!domain.languages().contains(doc.lang())) {
                found.error("C6", docAt + ".lang",
                        "language '%s' is not declared by the domain [%s]"
                                .formatted(doc.lang(), String.join(", ", domain.languages())));
            }
            if (doc.entity() != null) {
                if (!index.entities().containsKey(doc.entity())) {
                    found.error("C6", docAt + ".entity", "unknown entity '%s'".formatted(doc.entity()));
                } else if (!declared.contains(doc.entity())) {
                    found.error("C6", docAt + ".entity",
                            ("documentation is scoped to '%s', which item '%s' does not declare "
                                     + "-- it will never be shown")
                                    .formatted(doc.entity(), item.id()));
                }
            }

            // C11 -- an entry with no text is noise in the UI.
            if (doc.value() == null || doc.value().isBlank()) {
                found.error("C11", docAt + ".value", "documentation entry has no text");
            }

            // C3 -- tags on a doc entry resolve too.
            for (var k = 0; k < doc.tags().size(); k++) {
                var tag = doc.tags().get(k);
                if (!index.tags().containsKey(tag)) {
                    found.error("C3", "%s.tags[%d]".formatted(docAt, k), "unknown tag '%s'".formatted(tag));
                }
            }
        }
    }

    /** Iterative-in-spirit DFS with three-colour marking; each cycle reported once. */
    private static void walk(
            String id,
            List<String> trail,
            DomainIndex index,
            java.util.Map<String, String> state,
            ValidationResult.Collector found) {

        var mark = state.get(id);
        if ("done".equals(mark)) {
            return;
        }
        if ("open".equals(mark)) {
            var from = trail.indexOf(id);
            var cycle = new ArrayList<>(trail.subList(from < 0 ? 0 : from, trail.size()));
            cycle.add(id);
            found.error("D3", "entities", "cycle: " + String.join(" -> ", cycle));
            return;
        }
        state.put(id, "open");
        var entity = index.entities().get(id);
        if (entity != null) {
            for (var parent : entity.parents()) {
                if (index.entities().containsKey(parent)) {
                    var next = new ArrayList<>(trail);
                    next.add(id);
                    walk(parent, next, index, state, found);
                }
            }
        }
        state.put(id, "done");
    }

    private static void labelCoverage(
            ValidationResult.Collector found, Domain domain, String path, String id, Localized label) {
        // A warning, not an error: a missing translation is incomplete data, not data that
        // cannot work (CLAUDE.md rule 2) -- a label falls back to another language. As an
        // error it made adding a language impossible from the editor: the new language
        // declared, every definition lacked a label in it, and nothing could be saved.
        for (var lang : domain.languages()) {
            if (!label.has(lang)) {
                found.warn("D5", path + "." + lang, "'%s' has no '%s' label".formatted(id, lang));
            }
        }
    }

    private static void duplicates(ValidationResult.Collector found, String kind, List<String> ids) {
        duplicates(found, "D1", kind, ids, "id");
    }

    private static void duplicates(
            ValidationResult.Collector found, String code, String path, List<String> ids, String what) {
        var seen = new LinkedHashSet<String>();
        var reported = new LinkedHashSet<String>();
        for (var id : ids) {
            if (!seen.add(id) && reported.add(id)) {
                found.error(code, path, "duplicate %s '%s'".formatted(what, id));
            }
        }
    }

    private static void conceptIds(ValidationResult.Collector found, String kind, List<String> ids) {
        for (var i = 0; i < ids.size(); i++) {
            if (!matches(Ids.CONCEPT, ids.get(i))) {
                found.error("D7", "%s[%d].id".formatted(kind, i),
                        "'%s' is not UPPER_SNAKE_CASE".formatted(ids.get(i)));
            }
        }
    }

    private static boolean matches(Pattern pattern, String value) {
        return value != null && pattern.matcher(value).matches();
    }

    private Validator() {}
}
