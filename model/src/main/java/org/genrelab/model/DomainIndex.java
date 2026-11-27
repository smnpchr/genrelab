package org.genrelab.model;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Lookup tables over a {@link Domain}, so consumers never rescan the lists. */
public record DomainIndex(
        Map<String, Domain.EntityDef> entities,
        Map<String, Domain.TransferModeDef> transferModes,
        Map<String, Domain.EdgeTypeDef> edgeTypes,
        Map<String, Domain.SystemDef> systems,
        Map<String, Domain.TagDef> tags,
        Map<String, Domain.DocTypeDef> docTypes,
        /** Entity id to the ids of entities that declare it as a parent. */
        Map<String, List<String>> children,
        /** Entities with no parents: the roots that get their own top-level diagram. */
        List<String> roots) {

    public static DomainIndex of(Domain domain) {
        var children = new LinkedHashMap<String, List<String>>();
        for (var entity : domain.entities()) {
            for (var parent : entity.parents()) {
                children.computeIfAbsent(parent, unused -> new ArrayList<>()).add(entity.id());
            }
        }
        children.replaceAll((unused, kids) -> List.copyOf(kids));

        return new DomainIndex(
                byId(domain.entities(), Domain.EntityDef::id),
                byId(domain.transferModes(), Domain.TransferModeDef::id),
                byId(domain.edgeTypes(), Domain.EdgeTypeDef::id),
                byId(domain.systems(), Domain.SystemDef::id),
                byId(domain.tags(), Domain.TagDef::id),
                byId(domain.docTypes(), Domain.DocTypeDef::id),
                Map.copyOf(children),
                domain.entities().stream()
                        .filter(e -> e.parents().isEmpty())
                        .map(Domain.EntityDef::id)
                        .toList());
    }

    /**
     * Keeps the first entry for a duplicated id rather than throwing, so that indexing a domain
     * that violates D1 still works and the validator can report every problem at once instead
     * of dying on the first.
     */
    private static <T> Map<String, T> byId(List<T> values, Function<T, String> id) {
        return values.stream()
                .collect(Collectors.toMap(id, Function.identity(), (first, second) -> first, LinkedHashMap::new));
    }
}
