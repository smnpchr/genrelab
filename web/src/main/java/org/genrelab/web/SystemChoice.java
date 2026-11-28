package org.genrelab.web;

/**
 * One system in a sidebar that lets the reader pick several.
 *
 * <p>{@code href} toggles this system and keeps every other choice, so picking is a plain
 * link per system -- no script, and each state of the page has a URL that can be shared.
 *
 * @param system the system, with its declared colour
 * @param marker the colour its marker is drawn in, which differs from the declared colour
 *     for pastels; see {@link org.genrelab.diagram.Colors#marker}
 * @param count attributes that move to or from it, in the current selection
 * @param central whether it is the documented system, which the page labels as such
 */
public record SystemChoice(
        Ref system, String marker, int count, boolean selected, String href, boolean central) {}
