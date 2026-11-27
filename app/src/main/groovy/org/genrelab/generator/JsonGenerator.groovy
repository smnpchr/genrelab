package org.genrelab.generator

import org.genrelab.model.DataCatalog
import org.genrelab.model.DataEntity
import org.genrelab.model.DataItem
import org.genrelab.model.DataNode
import org.genrelab.model.DiagramType
import org.genrelab.model.Tag
import groovy.json.JsonBuilder
import groovy.json.JsonSlurper
import groovy.util.logging.Slf4j

@Slf4j
class JsonGenerator extends Generator {

    private String[] highlightIndices(
            DataCatalog data,
            DataEntity entity,
            DataNode.Type nodeType,
            DataNode.TransferMode transferMode,
            Collection<Tag> tagFilter,
            String lang) {
        List<String> highlightPaths = []

        if (!nodeType) {
            return []
        }

        List<DataItem> dataNodeItems = data.itemsByEntity(entity, tagFilter)

        dataNodeItems.eachWithIndex { DataItem entry, int i ->
            log.debug("${entity.name()}[${i}]: ${entry.getDescription("de")}")
            if (entry.hasDataNode(nodeType, entity, transferMode)) {
                highlightPaths.add("\"${entity.getDescription(lang)}\" / \"${i}\"")
                //log.info("   Highlight index ${i} for ${entry.getDescription("de")}, ${entity.name()}")
            }
        }

        int offset = dataNodeItems.size()

        entity.getReferencedEntities().eachWithIndex{ DataEntity entry, int i ->
            String refEntityHighlightPath = "\"${entity.getDescription(lang)}\" / \"${offset + i}\""
            List<String> highlightSubPath = highlightIndices(data, entry, nodeType, transferMode, tagFilter, lang)
            highlightPaths.addAll(highlightSubPath.collect {"${refEntityHighlightPath} / ${it}" })
        }

        return highlightPaths
    }

    String createJson(DataCatalog data, DataEntity entity, Collection<Tag> tagFilter = [], String lang) {
        List<DataItem> items = data.itemsByEntity(entity, tagFilter)
        if (!items && entity.parentReference) {
            return ""
        }

        def json = new JsonBuilder()
        List<Object> itemDesc = items?.collect {
            it.getDescription(lang)
        }

        //recursively add json text of findings referring to this entity
        entity.getReferencedEntities().each {
            String jsonText = createJson(data, it, tagFilter, lang)
            if (jsonText) {
                itemDesc.add(new JsonSlurper().parseText(jsonText))
            }
        }

        json.call("${entity.getDescription(lang)}": itemDesc)
        return json.toString()
    }

    @Override
    void generate(DataCatalog data, Locale locale) {

    }

    @Override
    String generateEntitySource(DataCatalog data,
                                DataEntity entity,
                                Collection<Tag> tagFilter,
                                String lang,
                                DataNode.Type nodeType,
                                DataNode.TransferMode transferMode) {

        String jsonOut = createJson(data, entity, tagFilter, lang)
        if (!jsonOut) {
            return ""
        }

        List<String> highlightIx = highlightIndices(data, entity, nodeType, transferMode, tagFilter, lang)

        String uml = "@startjson\n" + getDataNodeStyleSheet() + "\n"
        highlightIx.each {
            uml += "#highlight ${it} <<${nodeType.name()}>>\n"
        }
        uml += "${jsonOut}\n@endjson"
        log.trace(uml)

        return uml
    }

    @Override
    DiagramType getDiagramType() {
        return DiagramType.JSON
    }
}
