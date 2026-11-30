package org.genrelab.diagram;

import java.util.List;
import org.genrelab.model.Catalog;
import org.genrelab.model.Domain;
import org.genrelab.model.DomainIndex;
import org.genrelab.model.Flows;
import org.genrelab.model.Localized;

/** The data a generator draws from, plus the label lookups every one of them needs. */
public record DiagramContext(Domain domain, Catalog catalog, DomainIndex index) {

    public static DiagramContext of(Domain domain, Catalog catalog) {
        return new DiagramContext(domain, catalog, DomainIndex.of(domain));
    }

    public String text(Localized label, String lang, String fallback) {
        var resolved = label == null ? null : label.getOrFallback(lang, domain.languages());
        return resolved == null ? fallback : resolved;
    }

    public String entityLabel(String id, String lang) {
        var def = index.entities().get(id);
        return def == null ? id : text(def.label(), lang, id);
    }

    public String systemLabel(String id, String lang) {
        var def = index.systems().get(id);
        return def == null ? id : text(def.label(), lang, id);
    }

    public String modeLabel(String id, String lang) {
        var def = index.transferModes().get(id);
        return def == null ? id : text(def.label(), lang, id);
    }

    public String edgeLabel(String id, String lang) {
        if (id == null) {
            return "";
        }
        var def = index.edgeTypes().get(id);
        return def == null ? id : text(def.label(), lang, id);
    }

    public String itemLabel(Catalog.Item item, String lang) {
        return text(item.label(), lang, item.id());
    }

    /**
     * The asked-about systems an item moves to or from, in the domain's order: those with a
     * flow in one of the asked-about modes, if any were picked, that actually applies to this entity.
     * Empty when nothing was asked about or nothing matches.
     */
    public List<Domain.SystemDef> marks(Catalog.Item item, String entityId, DiagramSpec spec) {
        if (!spec.marks()) {
            return List.of();
        }
        return domain.systems().stream()
                .filter(system -> spec.systems().contains(system.id()))
                .filter(system -> !markingModes(item, entityId, system.id(), spec).isEmpty())
                .toList();
    }

    /**
     * The modes that make {@link #marks} mark an item for one system, for the legend. Both
     * ask here, so the legend cannot name a mode that marked nothing.
     */
    List<String> markingModes(Catalog.Item item, String entityId, String systemId, DiagramSpec spec) {
        return item.flows().stream()
                .filter(flow -> flow.system().equals(systemId)
                        && spec.asksMode(flow.mode())
                        && (entityId == null || Flows.appliesTo(flow, item, entityId)))
                .map(Catalog.Flow::mode)
                .distinct()
                .toList();
    }
}
