package org.genrelab.diagram;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.genrelab.model.Catalog;
import org.genrelab.model.Direction;
import org.genrelab.model.Flows;

/**
 * Where attributes come from and where they go: the documented system in the middle, the
 * systems the reader picked around it, each holding a folder per mode.
 *
 * <p>Two kinds of folder. A <strong>transfer</strong> folder lists what moves between that
 * system and the documented one, and has the arrow. An <strong>origin</strong> folder (a mode
 * the domain marks {@code origin}, such as manual input) lists what comes into existence in
 * that system -- typed in, computed -- and has no arrow, because nothing moves. Origins sit
 * inside the system they happen in: the documented system's own inside its node, as 1.x drew
 * them, and a KIS's inside the KIS cloud. A value typed into the KIS and sent on therefore
 * appears twice in the KIS, once where it starts and once in the folder it leaves through.
 *
 * <p>This is 1.x's {@code DataNodeGenerator}, with these changes. It emits
 * {@code !pragma layout smetana}, so it needs no native Graphviz install -- without one, 1.x
 * rendered a picture of an apology instead of a diagram, and nothing noticed. The documented
 * system comes from {@code domain.centralSystem} rather than the hardcoded string "LIMS". The
 * attribute list per group is capped, because eighty attributes in one box is not a diagram.
 * And an earlier version of this class reduced the documented system's own origins to a
 * floating note naming the modes, with no attributes in it, placed wherever the layout put it.
 */
final class FlowSource {

    /** Beyond this many attributes in one box the picture stops being readable. */
    private static final int MAX_PER_GROUP = 12;

    static String build(DiagramContext context, DiagramSpec spec) {
        var central = context.domain().centralSystem();
        var grouped = grouped(context, spec);

        var builder = new StringBuilder("@startuml\n");
        // Smetana is PlantUML's own pure-Java port of dot. Without it this diagram type needs
        // a native Graphviz binary, and renders an error image when there is none.
        builder.append("!pragma layout smetana\n");
        builder.append("allowmixing\n\n");
        var theme = spec.theme();
        if (!theme.baseStyle().isEmpty()) {
            builder.append(theme.canvasSetting())
                    .append("<style>\n").append(theme.baseStyle()).append("</style>\n\n");
        }

        var centralLabel = Puml.text(context.systemLabel(central, spec.lang()));
        var own = grouped.get(central);
        if (own == null) {
            builder.append("database \"**%s**\" as CENTRAL %s\n\n".formatted(centralLabel, theme.central));
        } else {
            builder.append("database \"**%s**\" as CENTRAL %s {\n".formatted(centralLabel, theme.central));
            folders(context, spec, "CENTRAL", own, builder);
            builder.append("}\n\n");
        }

        var edges = new StringBuilder();
        // The domain's order, not the order flows happen to appear in the catalog, so the
        // picture does not reshuffle when an attribute is added. A system the domain does not
        // declare (a validation error) follows, uncoloured, rather than being dropped from a
        // picture that isEmpty has already said is not empty.
        var order = new ArrayList<String>();
        context.domain().systems().forEach(system -> order.add(system.id()));
        grouped.keySet().stream().filter(id -> !order.contains(id)).forEach(order::add);
        for (var systemId : order) {
            var modes = grouped.get(systemId);
            if (modes == null || systemId.equals(central)) {
                continue;
            }
            var declared = context.index().systems().get(systemId);
            var alias = Puml.id("SYS", systemId);
            builder.append("cloud \"%s\" as %s%s {\n".formatted(
                    Puml.text(context.systemLabel(systemId, spec.lang())), alias,
                    declared == null ? "" : " " + Colors.box(declared.color(), theme)));
            folders(context, spec, alias, modes, builder);
            builder.append("}\n\n");
            for (var modeId : modes.keySet()) {
                if (!isOrigin(context, modeId)) {
                    edges.append(edge(context, spec, systemId, modeId, Puml.id(alias, modeId)));
                }
            }
        }
        builder.append(edges).append("@enduml\n");
        return builder.toString();
    }

    /** system id -> mode id -> entity id -> attribute labels, for what the spec asks about. */
    private static Map<String, Map<String, Map<String, List<String>>>> grouped(
            DiagramContext context, DiagramSpec spec) {
        var grouped = new LinkedHashMap<String, Map<String, Map<String, List<String>>>>();
        for (var item : spec.filter().apply(context.catalog())) {
            for (var flow : item.flows()) {
                if (!drawn(spec, flow)) {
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
        // Modes in the domain's order inside each system, for the same reason as systems.
        var modeOrder = context.domain().transferModes().stream().map(m -> m.id()).toList();
        grouped.replaceAll((system, modes) -> {
            var sorted = new LinkedHashMap<String, Map<String, List<String>>>();
            modeOrder.stream().filter(modes::containsKey).forEach(m -> sorted.put(m, modes.get(m)));
            modes.forEach(sorted::putIfAbsent);
            return sorted;
        });
        return grouped;
    }

    private static void folders(
            DiagramContext context, DiagramSpec spec, String owner,
            Map<String, Map<String, List<String>>> modes, StringBuilder builder) {
        for (var modeEntry : modes.entrySet()) {
            var modeId = modeEntry.getKey();
            var groupAlias = Puml.id(owner, modeId);
            // Inside the documented system every folder is an origin of some kind: nothing
            // is transferred from a system to itself.
            var background = owner.equals("CENTRAL") || isOrigin(context, modeId)
                    ? spec.theme().origin
                    : spec.theme().transfer;
            builder.append("  folder \"%s\" as %s %s {\n".formatted(
                    Puml.text(context.modeLabel(modeId, spec.lang())), groupAlias, background));
            for (var entityEntry : modeEntry.getValue().entrySet()) {
                builder.append("    json \"**%s**\" as %s {\n".formatted(
                        Puml.text(context.entityLabel(entityEntry.getKey(), spec.lang())),
                        Puml.id(groupAlias, entityEntry.getKey())));
                builder.append("      \"\": [%s]\n".formatted(capped(entityEntry.getValue())));
                builder.append("    }\n");
            }
            builder.append("  }\n");
        }
    }

    private static boolean isOrigin(DiagramContext context, String modeId) {
        var mode = context.index().transferModes().get(modeId);
        return mode != null && mode.origin();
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
        return spec.filter().apply(context.catalog()).stream()
                .flatMap(item -> item.flows().stream())
                .noneMatch(flow -> drawn(spec, flow));
    }

    /**
     * Whether a flow is in the picture: its system and its mode were both asked for. Asking
     * for no system means all of them, which is what the export does when called without a
     * selection; the page asks for a choice first. The documented system is a system like any
     * other here -- asking for it is asking for what originates in it.
     */
    private static boolean drawn(DiagramSpec spec, Catalog.Flow flow) {
        return (spec.systems().isEmpty() || spec.systems().contains(flow.system()))
                && spec.asksMode(flow.mode());
    }

    private FlowSource() {}
}
