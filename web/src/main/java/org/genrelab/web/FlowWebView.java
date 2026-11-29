package org.genrelab.web;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.genrelab.model.Catalog;
import org.genrelab.model.Flows;

/**
 * The data-flow tab's web view: every system, as HTML, with every attribute reachable.
 *
 * <p>The diagram view draws the same thing with PlantUML, and has to stop somewhere: it caps
 * each box at a dozen attributes and asks for a choice of systems first, because all of them
 * at once is too dense to read. This view has neither limit. The data has a star's shape --
 * every flow runs between the documented system and one other -- so it needs no layout
 * engine: sources in a column on the left, targets on the right, the documented system in
 * the middle, and wires drawn in CSS the way the list draws each attribute's fork. Each
 * system lists its transfer modes, and each mode opens (a native {@code <details>}, no
 * script) to its attributes by entity.
 *
 * <p>Sides follow the list's fork and rule C13: a flow that brings a value in, and an origin
 * in another system (typed into the KIS), are sources; an outbound transfer is a target; an
 * origin in the documented system itself sits in the middle. A system with flows both ways
 * appears on both sides.
 *
 * <p>No system ticked means all of them, unlike the diagram view, which needs a choice to be
 * readable. The documented system's own origins are shown when it is ticked, or when nothing
 * is.
 */
public final class FlowWebView {

    public record Content(
            List<Chrome.NavItem> views,
            List<SystemChoice> systems,
            List<Chrome.NavItem> modes,
            boolean chosen,
            String clearHref,
            Hub hub,
            /** Sources: the systems values come from, and origins outside the documented system. */
            List<Node> inbound,
            /** Targets: the systems values are sent to. */
            List<Node> outbound,
            boolean empty,
            String message) {

        @JsonProperty
        public boolean hasInbound() {
            return !inbound.isEmpty();
        }

        @JsonProperty
        public boolean hasOutbound() {
            return !outbound.isEmpty();
        }
    }

    /** The documented system, with what comes into existence in it. */
    public record Hub(Ref system, int count, List<ModeGroup> origins) {
        @JsonProperty
        public boolean counted() {
            return count > 0;
        }
    }

    /**
     * One system on one side.
     *
     * @param via the interfaces at that system's end, as the list's fork labels its wires
     * @param transfers false when the system only originates values and sends nothing here:
     *     its wire is dashed, as in the fork
     * @param count distinct attributes on this side of this system
     */
    public record Node(Ref system, List<Ref> via, boolean transfers, int count, List<ModeGroup> modes) {
        @JsonProperty
        public boolean hasVia() {
            return !via.isEmpty();
        }
    }

    /**
     * One transfer mode in one system.
     *
     * @param open drawn expanded: when the reader ticked this system, the attributes are what
     *     they asked to see
     */
    public record ModeGroup(Ref mode, boolean origin, int count, boolean open, List<EntityGroup> entities) {}

    /**
     * An entity's attributes inside one mode. An attribute whose flow resolves to none of its
     * entities -- broken data, flagged by the validator -- is listed under a group with no
     * entity id, so every attribute a count includes is one the reader can find.
     */
    public record EntityGroup(Ref entity, List<Ref> items) {
        @JsonProperty
        public int count() {
            return items.size();
        }
    }

    public static Page build(AppModel model, FlowQuery query) {
        var lang = model.resolveLang(query.lang());
        var q = new FlowQuery(query.systems(), query.modes(), false, lang);
        var t = Messages.forLang(lang);
        var central = model.domain().centralSystem();
        var asked = q.systems();

        var inbound = new LinkedHashMap<String, NodeBuilder>();
        var outbound = new LinkedHashMap<String, NodeBuilder>();
        var hub = new NodeBuilder(central);

        for (var item : model.catalog().items()) {
            for (var flow : item.flows()) {
                if (!asked.isEmpty() && !asked.contains(flow.system())) {
                    continue;
                }
                if (!q.modes().isEmpty() && !q.modes().contains(flow.mode())) {
                    continue;
                }
                var mode = model.index().transferModes().get(flow.mode());
                var origin = mode != null && mode.origin();
                NodeBuilder node;
                if (central.equals(flow.system())) {
                    node = hub;
                } else {
                    // The same test the fork and rule C13 use.
                    var out = mode != null && !origin && !Flows.bringsIn(mode);
                    node = (out ? outbound : inbound).computeIfAbsent(flow.system(), NodeBuilder::new);
                    if (!origin) {
                        node.transfers = true;
                        var edge = out
                                ? Flows.effectiveTo(flow, model.index())
                                : Flows.effectiveFrom(flow, model.index());
                        if (edge != null) {
                            node.via.add(edge);
                        }
                    }
                }
                node.add(flow, item);
            }
        }

        var open = !asked.isEmpty();
        var in = nodes(model, inbound, open, lang);
        var out = nodes(model, outbound, open, lang);
        var hubOrigins = hub.modes(model, open && asked.contains(central), lang);
        var empty = in.isEmpty() && out.isEmpty() && hubOrigins.isEmpty();

        var content = new Content(
                Chrome.views(t, q.href(), q.asDiagram(true).href(), false),
                FlowView.systems(model, q, lang),
                FlowView.modes(model, q, lang),
                !asked.isEmpty(),
                q.noSystems().href(),
                new Hub(model.system(central, lang), hub.items.size(), hubOrigins),
                in,
                out,
                empty,
                empty ? t.get("noFlows") : t.get("flowWebIntro"));

        var title = t.get("navFlow") + " - " + model.text(model.domain().label(), lang, model.domain().id());
        return new Page("flowweb", title, Chrome.of(model, lang, "flow"), content);
    }

    /** Nodes in the domain's system order, then any system the domain does not declare. */
    private static List<Node> nodes(AppModel model, Map<String, NodeBuilder> builders, boolean open, String lang) {
        var order = new ArrayList<String>();
        model.domain().systems().forEach(system -> order.add(system.id()));
        builders.keySet().stream().filter(id -> !order.contains(id)).forEach(order::add);
        var out = new ArrayList<Node>();
        for (var id : order) {
            var b = builders.get(id);
            if (b != null) {
                out.add(new Node(
                        model.system(id, lang),
                        b.via.stream().map(edge -> model.edgeType(edge, lang)).toList(),
                        b.transfers,
                        b.items.size(),
                        b.modes(model, open, lang)));
            }
        }
        return List.copyOf(out);
    }

    /** The key for attributes a flow assigns to no entity; sorts last. */
    private static final String NO_ENTITY = "";

    private static final class NodeBuilder {
        final String system;
        final Set<String> via = new LinkedHashSet<>();
        final Set<String> items = new LinkedHashSet<>();
        /** mode id -> entity id -> attributes. */
        final Map<String, Map<String, Set<Catalog.Item>>> modes = new LinkedHashMap<>();
        boolean transfers;

        NodeBuilder(String system) {
            this.system = system;
        }

        void add(Catalog.Flow flow, Catalog.Item item) {
            items.add(item.id());
            var entities = modes.computeIfAbsent(flow.mode(), k -> new LinkedHashMap<>());
            var resolved = Flows.resolvedEntities(flow, item);
            for (var entity : resolved.isEmpty() ? List.of(NO_ENTITY) : resolved) {
                entities.computeIfAbsent(entity, k -> new LinkedHashSet<>()).add(item);
            }
        }

        /** Modes in the domain's order, entities in the domain's order, attributes by label. */
        List<ModeGroup> modes(AppModel model, boolean open, String lang) {
            var modeOrder = new ArrayList<String>();
            model.domain().transferModes().forEach(m -> modeOrder.add(m.id()));
            modes.keySet().stream().filter(id -> !modeOrder.contains(id)).forEach(modeOrder::add);
            var entityOrder = new ArrayList<String>();
            model.domain().entities().forEach(e -> entityOrder.add(e.id()));

            var out = new ArrayList<ModeGroup>();
            for (var modeId : modeOrder) {
                var byEntity = modes.get(modeId);
                if (byEntity == null) {
                    continue;
                }
                var entities = new ArrayList<>(byEntity.keySet());
                entities.sort(Comparator.comparingInt(id -> {
                    var at = entityOrder.indexOf(id);
                    return at < 0 ? Integer.MAX_VALUE : at;
                }));
                var distinct = new LinkedHashSet<String>();
                var groups = new ArrayList<EntityGroup>();
                for (var entity : entities) {
                    var refs = byEntity.get(entity).stream()
                            .map(item -> Ref.of(item.id(), model.text(item.label(), lang, item.id()))
                                    .withHref(Links.item(item.id(), lang)))
                            .sorted(Comparator.comparing(Ref::label, String.CASE_INSENSITIVE_ORDER))
                            .toList();
                    refs.forEach(r -> distinct.add(r.id()));
                    groups.add(new EntityGroup(entity.equals(NO_ENTITY)
                            ? Ref.of(NO_ENTITY, Messages.forLang(lang).get("noEntity"))
                            : model.entity(entity, lang), refs));
                }
                var def = model.index().transferModes().get(modeId);
                var origin = system.equals(model.domain().centralSystem()) || (def != null && def.origin());
                out.add(new ModeGroup(model.transferMode(modeId, lang), origin, distinct.size(), open,
                        List.copyOf(groups)));
            }
            return List.copyOf(out);
        }
    }

    private FlowWebView() {}
}
