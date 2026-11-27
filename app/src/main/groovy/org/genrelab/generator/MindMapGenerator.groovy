package org.genrelab.generator

import org.genrelab.model.DataCatalog
import org.genrelab.model.DataEntity
import org.genrelab.model.DataItem
import org.genrelab.model.DataNode
import org.genrelab.model.DiagramType
import org.genrelab.model.Tag
import groovy.util.logging.Slf4j

@Slf4j
class MindMapGenerator extends Generator {

    final static String HIERARCHY_ROOT = "*"

    MindMapGenerator(String[] args) {

    }

    @Override
    void generate(DataCatalog data, Locale locale) {
    }

    String generateEntitySource(DataCatalog data,
                                DataEntity entity,
                                Collection<Tag> tagFilter = [],
                                String lang,
                                DataNode.Type nodeType,
                                DataNode.TransferMode transferMode) {

        StringBuilder rightSide = new StringBuilder("@startmindmap\n")
        StringBuilder leftSide = new StringBuilder("\nleft side\n\n")
        rightSide.append(getDataNodeStyleSheet(ROOT_NODE_COMMON_STYLE))
        rightSide.append("${HIERARCHY_ROOT} ${entity.getDescription(lang)}\n")

        List<DataItem> items = data.itemsByEntity(entity, tagFilter)
        String nextLevel = nextHierarchyPrefix(HIERARCHY_ROOT)
        items?.each {
            rightSide.append("${nextLevel} ${it.getDescription(lang)} ${nodeColor(it, nodeType, entity, transferMode)}\n")
        }

        entity.getReferencedEntities(data, tagFilter).eachWithIndex { DataEntity it, int i ->
            leftSide.append(createSubMindMap(data, it, tagFilter, lang, nodeType, transferMode, nextLevel))
        }

        rightSide.append(leftSide)
        rightSide.append("@endmindmap\n")
        log.trace("MindMap output: ${rightSide.toString()}")
        return rightSide.toString()
    }

    static String createSubMindMap (DataCatalog data,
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

        items.each {
            stringBuilder.append("${nextLevel} ${it.getDescription(lang)} ${nodeColor(it, nodeType, entity, transferMode)}\n")
        }

        entity.getReferencedEntities().each {
            stringBuilder.append(createSubMindMap(data, it, tagFilter, lang, nodeType, transferMode, nextLevel))
        }

        return stringBuilder.toString()
    }

    @Override
    DiagramType getDiagramType() {
        return DiagramType.MINDMAP
    }
}
