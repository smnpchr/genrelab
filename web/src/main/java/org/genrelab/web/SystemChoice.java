package org.genrelab.web;

import java.util.Collection;
import org.genrelab.model.Catalog;

/**
 * One system in a sidebar that lets the reader pick several.
 *
 * <p>{@code href} toggles this system and keeps every other choice, so picking is a plain
 * link per system -- no script, and each state of the page has a URL that can be shared.
 *
 * @param system the system, with its declared colour
 * @param marker the colour its marker is drawn in, which differs from the declared colour
 *     for pastels; see {@link org.genrelab.diagram.Colors#marker}
 * @param darkMarker the same for a dark diagram
 * @param count attributes that move to or from it, in the current selection, by the selected
 *     transfer modes if any
 * @param central whether it is the documented system, which the page labels as such
 */
public record SystemChoice(
        Ref system, String marker, String darkMarker, int count, boolean selected, String href, boolean central) {

    /**
     * How many of {@code items} have a flow with {@code systemId} in one of {@code modes}, any
     * mode when none is given. Both diagram pages count with this: the attribute page once
     * counted every mode while the flow page counted the selected ones, so the same tick gave
     * two different numbers for one system.
     */
    static int count(Collection<Catalog.Item> items, String systemId, Collection<String> modes) {
        return (int) items.stream()
                .filter(item -> item.flows().stream().anyMatch(flow -> flow.system().equals(systemId)
                        && (modes.isEmpty() || modes.contains(flow.mode()))))
                .count();
    }
}
