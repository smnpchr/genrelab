package org.genrelab.web;

import java.util.List;

/**
 * One filter dimension and its choices.
 *
 * <p>Facets are built by iterating what the domain declares, never by naming concepts. That is
 * what lets a new entity, system or tag appear in the UI with no code change -- the rule in
 * CLAUDE.md that keeps this from drifting back into 1.x, which mixed a generic loop over
 * {@code DataEntity.values()} with hardcoded constants like
 * {@code KEY_ITEM_ENTITY_CHECKBOX_PATIENT}.
 */
public record Facet(String key, String label, List<Option> options) {

    public record Option(Ref ref, int count, boolean selected, String href) {
        /** Mustache convenience. */
        public boolean hasIcon() {
            return ref.hasIcon();
        }
    }

    public boolean hasOptions() {
        return !options.isEmpty();
    }
}
