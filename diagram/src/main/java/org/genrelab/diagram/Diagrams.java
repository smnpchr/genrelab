package org.genrelab.diagram;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Building diagrams, with the results kept in memory.
 *
 * <p>1.x wrote every rendered SVG to {@code resources/svg/} under a filename encoding the
 * entity, node type, transfer mode, a bitmask of selected tags and the language -- and
 * deleted the entire tree on any edit ({@code AppContext.storeAndClear}). That scheme capped
 * tags at the width of the bitmask, made the cache unreadable, and left stale files behind
 * whenever a filename scheme changed.
 *
 * <p>Here the key is the request itself and the cache is a map that dies with the process.
 * Rendering is tens of milliseconds and the data is kilobytes, so there is nothing to gain
 * from persisting it and a good deal of complexity to lose.
 */
public final class Diagrams {

    /** Bounded so a crawler walking every filter combination cannot exhaust the heap. */
    private static final int MAX_ENTRIES = 512;

    private final DiagramContext context;
    private final Map<DiagramSpec, String> cache = new ConcurrentHashMap<>();
    private final AtomicLong hits = new AtomicLong();
    private final AtomicLong misses = new AtomicLong();

    public Diagrams(DiagramContext context) {
        this.context = context;
    }

    public DiagramContext context() {
        return context;
    }

    /** The PlantUML source for a spec. Deterministic, and what the tests assert on. */
    public String source(DiagramSpec spec) {
        return switch (spec.kind()) {
            case WBS -> WbsSource.build(context, spec);
            case MINDMAP -> MindMapSource.build(context, spec);
            case JSON -> JsonSource.build(context, spec);
            case FLOW -> FlowSource.build(context, spec);
        };
    }

    /** True when the spec would draw an empty diagram, which PlantUML treats as an error. */
    public boolean isEmpty(DiagramSpec spec) {
        if (spec.kind() == DiagramKind.FLOW) {
            return FlowSource.isEmpty(context, spec);
        }
        if (spec.entity() == null || !context.index().entities().containsKey(spec.entity())) {
            return true;
        }
        return !EntityTreeSource.hasContent(context, spec.entity(), spec);
    }

    /** Rendered SVG, ready to inline into a page. Cached. */
    public String svg(DiagramSpec spec) {
        var cached = cache.get(spec);
        if (cached != null) {
            hits.incrementAndGet();
            return cached;
        }
        misses.incrementAndGet();

        var svg = PlantUml.forInlining(PlantUml.toSvg(source(spec)));
        if (cache.size() < MAX_ENTRIES) {
            cache.put(spec, svg);
        }
        return svg;
    }

    /** For a status line; not load-bearing. */
    public String stats() {
        return "%d cached, %d hits, %d misses".formatted(cache.size(), hits.get(), misses.get());
    }

    public void clear() {
        cache.clear();
    }
}
