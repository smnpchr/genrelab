package org.genrelab.generator

import org.genrelab.model.DataCatalog
import org.genrelab.model.DataEntity
import org.genrelab.model.DataItem
import org.genrelab.model.DataNode
import org.genrelab.model.DiagramType
import org.genrelab.model.Tag
import groovy.util.logging.Slf4j

@Slf4j
class WbsGenerator extends Generator {

    final static String HIERARCHY_ROOT = "*"
    final static Map<String, String> INTER_LEVEL_DESC_SUB_ENTITIES = [
            "de":"<:1F4C2:>", //Open folder emoji
            "en":"<:1F4C2:>"
    ]
    final static Map<String, String> INTER_LEVEL_DESC_ATTRIBUTES = [
            "de":"<:1F4DC:>", //Scroll emoji
            "en":"<:1F4DC:>"
    ]

    @Override
    void generate(DataCatalog data, Locale locale) {

    }

    @Override
    String generateEntitySource (DataCatalog data,
                                 DataEntity entity,
                                 Collection<Tag> tagFilter = [],
                                 String lang,
                                 DataNode.Type nodeType,
                                 DataNode.TransferMode transferMode) {
        StringBuilder builder = new StringBuilder("@startwbs\n")
        builder.append(getDataNodeStyleSheet(ROOT_NODE_COMMON_STYLE))
        builder.append("${HIERARCHY_ROOT} ${entity.getDescription(lang)}\n")

        List<DataItem> items = data.itemsByEntity(entity, tagFilter)
        String interHierarchy = nextHierarchyPrefix(HIERARCHY_ROOT)
        String nextLevel = nextHierarchyPrefix(interHierarchy)
        builder.append("${interHierarchy} ${INTER_LEVEL_DESC_ATTRIBUTES[lang]}\n")
        items?.each {
            builder.append("${nextLevel}${createItemEntry(it, nodeType, entity, transferMode, "", lang)}\n")
        }

        List<DataEntity> referencedEntities = entity.getReferencedEntities(data, tagFilter)
        if (referencedEntities) {
            builder.append("${interHierarchy} ${INTER_LEVEL_DESC_SUB_ENTITIES[lang]}\n")
            referencedEntities.each {
                builder.append(createSubWbs(data, it, tagFilter, lang, nodeType, transferMode, nextLevel))
            }
        }

        builder.append("@endwbs\n")
        log.trace("Wbs output: ${builder.toString()}")
        return builder.toString()
    }

    String createSubWbs (DataCatalog data,
                         DataEntity entity,
                         Collection<Tag> tagFilter = [],
                         String lang,
                         DataNode.Type nodeType,
                         DataNode.TransferMode transferMode,
                         String hierarchyPrefix) {

        List<DataItem> items = data.itemsByEntity(entity, tagFilter)
        if (!items) {
            return ""
        }

        StringBuilder stringBuilder = new StringBuilder()
        stringBuilder.append("${hierarchyPrefix} ${entity.getDescription(lang)}\n")
        String nextLevel = nextHierarchyPrefix(hierarchyPrefix)
        items?.eachWithIndex { DataItem it, int i ->
            String direction = (i % 2) ? "" : "<"
            stringBuilder.append("${nextLevel}${createItemEntry(it, nodeType, entity, transferMode, direction, lang)}\n")
        }

        List<DataEntity> referencedEntities = entity.getReferencedEntities(data, tagFilter)
        if (referencedEntities) {
            String interHierarchy = nextLevel
            nextLevel = nextHierarchyPrefix(interHierarchy)
            stringBuilder.append("${interHierarchy} ${INTER_LEVEL_DESC_SUB_ENTITIES[lang]}\n")
            referencedEntities.each {
                stringBuilder.append(createSubWbs(data, it, tagFilter, lang, nodeType, transferMode, nextLevel))
            }
        }

        return stringBuilder.toString()
    }

    private static String createItemEntry(DataItem item,
                                   DataNode.Type nodeType,
                                   DataEntity entity,
                                   DataNode.TransferMode transferMode,
                                   String direction,
                                   String lang) {

        if (!nodeType || !(item.hasDataNode(nodeType, entity, transferMode))) {
            return "_${direction} ${item.getDescription(lang)}"
        }

        return "${direction} ${item.getDescription(lang)} ${nodeColor(item, nodeType, entity, transferMode)}"
    }

    @Override
    DiagramType getDiagramType() {
        return DiagramType.WBS
    }
}
