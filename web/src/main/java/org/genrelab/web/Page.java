package org.genrelab.web;

import com.fasterxml.jackson.annotation.JsonIgnore;

/**
 * What a route produces: one view model, rendered either as HTML or as JSON.
 *
 * <p>This shape is what keeps the project's rule honest -- every view serves both. A route
 * cannot return HTML, because it does not return a string; it returns this, and
 * {@link Renderer} decides. Adding an HTML-only endpoint would mean bypassing the type.
 */
public record Page(
        /** Template name under {@code templates/}. Not in the JSON: it is a rendering detail. */
        @JsonIgnore String view,
        String title,
        Chrome chrome,
        Object content) {

    /** A copy with different chrome, so the server can add flash state after a view is built. */
    public Page withChrome(Chrome replacement) {
        return new Page(view, title, replacement, content);
    }
}
