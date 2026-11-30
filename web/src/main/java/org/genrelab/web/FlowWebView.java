package org.genrelab.web;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.ArrayList;
import java.util.Collection;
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
 * system lists the entities it carries, and each entity opens (a native {@code <details>},
 * no script) to its attributes.
 *
 * <p>Transfer modes label the forks, not the boxes. A mode is worded from the documented
 * system's side -- "Inbound" -- so as a heading inside the KIS it read as a property of the
 * KIS. On the fork that ends in the arrowhead at the documented system it reads as it does
 * on the diagram's arrows. What the boxes keep of the modes is the origin mark on an
 * attribute that comes into existence in that system.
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
            /** The transfer modes on the inbound fork, labelling it. */
            List<Ref> inModes,
            /** The transfer modes on the outbound fork. */
            List<Ref> outModes,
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

        @JsonProperty
        public boolean hasInModes() {
            return !inModes.isEmpty();
        }

        @JsonProperty
        public boolean hasOutModes() {
            return !outModes.isEmpty();
        }
    }

    /** The documented system, with what comes into existence in it. */
    public record Hub(Ref system, int count, List<EntityGroup> entities) {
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
    public record Node(Ref system, List<Ref> via, boolean transfers, int count, List<EntityGroup> entities) {
        @JsonProperty
        public boolean hasVia() {
            return !via.isEmpty();
        }
    }

    /**
     * An entity's attributes in one system. An attribute whose flow resolves to none of its
     * entities -- broken data, flagged by the validator -- is listed under a group with no
     * entity id, so every attribute a count includes is one the reader can find.
     *
     * @param open drawn expanded: when the reader ticked this system, the attributes are what
     *     they asked to see
     */
    public record EntityGroup(Ref entity, boolean open, List<Attr> items) {
        @JsonProperty
        public int count() {
            return items.size();
        }
    }

    /**
     * One attribute in one system.
     *
     * @param modes every mode it has in that system, for a JSON reader; the page shows only
     *     the origins, the transfers being on the fork
     * @param origins the modes among them by which a value comes into existence here
     */
    public record Attr(String id, String label, String href, List<Ref> modes, List<Ref> origins) {
        @JsonProperty
        public boolean hasOrigin() {
            return !origins.isEmpty();
        }

        /** The origin modes' labels, for the mark's tooltip. */
        @JsonProperty
        public String originLabel() {
            return String.join(", ", origins.stream().map(Ref::label).toList());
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
                        if (mode != null) {
                            node.transferModes.add(flow.mode());
                        }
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
        var hubEntities = hub.entities(model, open && asked.contains(central), lang);
        var empty = in.isEmpty() && out.isEmpty() && hubEntities.isEmpty();

        var content = new Content(
                Chrome.views(t, q.href(), q.asDiagram(true).href(), false),
                FlowView.systems(model, q, lang),
                FlowView.modes(model, q, lang),
                !asked.isEmpty(),
                q.noSystems().href(),
                new Hub(model.system(central, lang), hub.items.size(), hubEntities),
                in,
                out,
                forkModes(model, inbound.values(), lang),
                forkModes(model, outbound.values(), lang),
                empty,
                empty ? t.get("noFlows") : t.get("flowWebIntro"));

        var title = t.get("navFlow") + " - " + model.text(model.domain().label(), lang, model.domain().id());
        return new Page("flowweb", title, Chrome.of(model, lang, "flow"), content);
    }

    /** Nodes in the domain's system order, then any system the domain does not declare. */
    private static List<Node> nodes(AppModel model, Map<String, NodeBuilder> builders, boolean open, String lang) {
        var order = model.domain().systems().stream().map(s -> s.id()).toList();
        var out = new ArrayList<Node>();
        for (var id : ordered(order, builders.keySet())) {
            var b = builders.get(id);
            out.add(new Node(
                    model.system(id, lang),
                    b.via.stream().map(edge -> model.edgeType(edge, lang)).toList(),
                    b.transfers,
                    b.items.size(),
                    b.entities(model, open, lang)));
        }
        return List.copyOf(out);
    }

    /**
     * The transfer modes a side's systems carry, in the domain's order. Origins are left out:
     * they are on no wire, which is why a system with only origins has a dashed one.
     */
    private static List<Ref> forkModes(AppModel model, Collection<NodeBuilder> nodes, String lang) {
        var used = new LinkedHashSet<String>();
        nodes.forEach(node -> used.addAll(node.transferModes));
        var order = model.domain().transferModes().stream().map(m -> m.id()).toList();
        return ordered(order, used).stream().map(id -> model.transferMode(id, lang)).toList();
    }

    /** {@code ids} in the order {@code order} gives, then any it does not name, as found. */
    private static List<String> ordered(List<String> order, Collection<String> ids) {
        var out = new ArrayList<>(ids);
        out.sort(Comparator.comparingInt(id -> {
            var at = order.indexOf(id);
            return at < 0 ? Integer.MAX_VALUE : at;
        }));
        return out;
    }

    /** The key for attributes a flow assigns to no entity; sorts last. */
    private static final String NO_ENTITY = "";

    private static final class NodeBuilder {
        final String system;
        final Set<String> via = new LinkedHashSet<>();
        final Set<String> items = new LinkedHashSet<>();
        /** Modes on a wire, for the fork's label. */
        final Set<String> transferModes = new LinkedHashSet<>();
        /** entity id -> attribute -> its mode ids in this system. */
        final Map<String, Map<Catalog.Item, Set<String>>> entities = new LinkedHashMap<>();
        boolean transfers;

        NodeBuilder(String system) {
            this.system = system;
        }

        void add(Catalog.Flow flow, Catalog.Item item) {
            items.add(item.id());
            var resolved = Flows.resolvedEntities(flow, item);
            for (var entity : resolved.isEmpty() ? List.of(NO_ENTITY) : resolved) {
                entities.computeIfAbsent(entity, k -> new LinkedHashMap<>())
                        .computeIfAbsent(item, k -> new LinkedHashSet<>())
                        .add(flow.mode());
            }
        }

        /** Entities in the domain's order, attributes by label, modes in the domain's order. */
        List<EntityGroup> entities(AppModel model, boolean open, String lang) {
            var entityOrder = model.domain().entities().stream().map(e -> e.id()).toList();
            var modeOrder = model.domain().transferModes().stream().map(m -> m.id()).toList();
            // Everything in the documented system comes into existence there.
            var central = system.equals(model.domain().centralSystem());
            var out = new ArrayList<EntityGroup>();
            for (var entity : ordered(entityOrder, entities.keySet())) {
                var attrs = new ArrayList<Attr>();
                entities.get(entity).forEach((item, modeIds) -> {
                    var modes = ordered(modeOrder, modeIds).stream()
                            .map(id -> model.transferMode(id, lang))
                            .toList();
                    var origins = modes.stream().filter(m -> {
                        var def = model.index().transferModes().get(m.id());
                        return central || (def != null && def.origin());
                    }).toList();
                    attrs.add(new Attr(item.id(), model.text(item.label(), lang, item.id()),
                            Links.item(item.id(), lang), modes, origins));
                });
                attrs.sort(Comparator.comparing(Attr::label, String.CASE_INSENSITIVE_ORDER));
                out.add(new EntityGroup(entity.equals(NO_ENTITY)
                        ? Ref.of(NO_ENTITY, Messages.forLang(lang).get("noEntity"))
                        : model.entity(entity, lang), open, List.copyOf(attrs)));
            }
            return List.copyOf(out);
        }
    }

    private FlowWebView() {}
}
