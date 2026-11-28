package org.genrelab.diagram;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import org.genrelab.model.Catalog;
import org.genrelab.model.Direction;
import org.genrelab.model.Flows;

/**
 * Where attributes actually move: the documented system in the middle, the systems the
 * reader picked around it, grouped by transfer mode.
 *
 * <p>This is 1.x's {@code DataNodeGenerator}, with three changes. It emits
 * {@code !pragma layout smetana}, so it no longer needs a native Graphviz install -- without
 * one, 1.x rendered a picture of an apology instead of a diagram, and nothing noticed. The
 * documented system comes from {@code domain.centralSystem} rather than the hardcoded string
 * "LIMS". And the attribute list per group is capped, because a diagram listing eighty
 * attributes in one box is not a diagram.
 */
final class FlowSource {

    /** Beyond this many attributes in one box the picture stops being readable. */
    private static final int MAX_PER_GROUP = 12;

    private static final String CENTRAL_BG = "#WhiteSmoke";
    private static final String GROUP_BG = "#LightGrey";

    static String build(DiagramContext context, DiagramSpec spec) {
        var items = spec.filter().apply(context.catalog());
        var central = context.domain().centralSystem();

        // system id -> mode id -> entity id -> attribute labels
        var grouped = new LinkedHashMap<String, Map<String, Map<String, List<String>>>>();
        var originModes = new LinkedHashSet<String>();

        for (var item : items) {
            for (var flow : item.flows()) {
                if (spec.mode() != null && !flow.mode().equals(spec.mode())) {
                    continue;
                }
                if (flow.system().equals(central)) {
                    // Manual entry or derivation: not a transfer between two systems.
                    originModes.add(flow.mode());
                    continue;
                }
                if (!asked(spec, flow.system())) {
                    continue;
                }
                for (var entity : Flows.resolvedEntities(flow, item)) {
                    grouped.computeIfAbsent(flow.system(), k -> new LinkedHashMap<>())
                            .computeIfAbsent(flow.mode(), k -> new LinkedHashMap<>())
                            .computeIfAbsent(entity, k -> new ArrayList<>())
                            .add(context.itemLabel(item, spec.lang()));
                }
            }
        }

        var builder = new StringBuilder("@startuml\n");
        // Smetana is PlantUML's own pure-Java port of dot. Without it this diagram type needs
        // a native Graphviz binary, and renders an error image when there is none.
        builder.append("!pragma layout smetana\n");
        builder.append("allowmixing\n\n");

        builder.append("database \"**%s**\" as CENTRAL %s\n".formatted(
                Puml.text(context.systemLabel(central, spec.lang())), CENTRAL_BG));

        if (!originModes.isEmpty()) {
            var modes = originModes.stream().map(m -> context.modeLabel(m, spec.lang())).sorted().toList();
            builder.append("note bottom of CENTRAL : %s\n".formatted(Puml.text(String.join(", ", modes))));
        }
        builder.append('\n');

        var edges = new StringBuilder();

        // The domain's order, not the order flows happen to appear in the catalog, so the
        // picture does not reshuffle when an attribute is added.
        var ordered = new ArrayList<Map.Entry<String, Map<String, Map<String, List<String>>>>>();
        for (var system : context.domain().systems()) {
            if (grouped.containsKey(system.id())) {
                ordered.add(Map.entry(system.id(), grouped.get(system.id())));
            }
        }
        for (var systemEntry : ordered) {
            var systemId = systemEntry.getKey();
            var systemDef = context.index().systems().get(systemId);
            var systemAlias = Puml.id("SYS", systemId);

            builder.append("cloud \"%s\" as %s %s {\n".formatted(
                    Puml.text(context.systemLabel(systemId, spec.lang())),
                    systemAlias,
                    systemDef == null ? "" : systemDef.color()));

            for (var modeEntry : systemEntry.getValue().entrySet()) {
                var modeId = modeEntry.getKey();
                var groupAlias = Puml.id(systemAlias, modeId);

                builder.append("  folder \"%s\" as %s %s {\n".formatted(
                        Puml.text(context.modeLabel(modeId, spec.lang())), groupAlias, GROUP_BG));

                for (var entityEntry : modeEntry.getValue().entrySet()) {
                    builder.append("    json \"**%s**\" as %s {\n".formatted(
                            Puml.text(context.entityLabel(entityEntry.getKey(), spec.lang())),
                            Puml.id(groupAlias, entityEntry.getKey())));
                    builder.append("      \"\": [%s]\n".formatted(capped(entityEntry.getValue())));
                    builder.append("    }\n");
                }

                builder.append("  }\n");
                edges.append(edge(context, spec, systemId, modeId, groupAlias));
            }

            builder.append("}\n\n");
        }

        builder.append(edges).append("@enduml\n");
        return builder.toString();
    }

    /** One arrow from the documented system to a group, oriented by the mode's direction. */
    private static String edge(
            DiagramContext context, DiagramSpec spec, String systemId, String modeId, String groupAlias) {

        var modeDef = context.index().transferModes().get(modeId);
        var direction = modeDef == null ? Direction.NONE : modeDef.direction();
        var arrow = switch (direction) {
            case IN -> "<--";
            case OUT -> "-->";
            case NONE -> "--";
        };

        var systemDef = context.index().systems().get(systemId);
        var edgeId = systemDef == null ? null : systemDef.defaultEdges().get(modeId);
        var label = context.edgeLabel(edgeId, spec.lang());

        return label.isEmpty()
                ? "CENTRAL %s %s\n".formatted(arrow, groupAlias)
                : "CENTRAL %s %s : **%s**\n".formatted(arrow, groupAlias, Puml.text(label));
    }

    private static String capped(List<String> labels) {
        var sorted = labels.stream().distinct().sorted().toList();
        var shown = sorted.stream().limit(MAX_PER_GROUP)
                .map(l -> "\"%s\"".formatted(Puml.text(l).replace("\"", "'")))
                .toList();
        var rest = sorted.size() - shown.size();
        var all = new ArrayList<>(shown);
        if (rest > 0) {
            all.add("\"… +%d\"".formatted(rest));
        }
        return String.join(", ", all);
    }

    /** True when there is nothing to draw, so the caller can say so instead of emitting junk. */
    static boolean isEmpty(DiagramContext context, DiagramSpec spec) {
        var central = context.domain().centralSystem();
        return spec.filter().apply(context.catalog()).stream()
                .flatMap(item -> item.flows().stream())
                .noneMatch(flow -> !flow.system().equals(central)
                        && asked(spec, flow.system())
                        && (spec.mode() == null || flow.mode().equals(spec.mode())));
    }

    /**
     * Whether the reader asked for this system. Asking for none means all of them, which is
     * what the export does when called without a selection; the page asks for a choice first.
     */
    private static boolean asked(DiagramSpec spec, String systemId) {
        return spec.systems().isEmpty() || spec.systems().contains(systemId);
    }

    private FlowSource() {}
}
