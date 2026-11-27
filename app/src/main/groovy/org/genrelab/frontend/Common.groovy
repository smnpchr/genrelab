package org.genrelab.frontend

import org.genrelab.model.DataEntity
import org.genrelab.model.DataItem
import org.genrelab.model.DataNode
import org.genrelab.model.DataNode.TransferMode
import org.genrelab.model.DiagramType
import org.genrelab.model.Tag
import groovy.util.logging.Slf4j
import groovy.xml.MarkupBuilder

import static java.util.Optional.ofNullable

@Slf4j
class Common {

    static String nodeCellBgColor(boolean selected, DataNode.Type type) {
        return selected ? FrontendConstants.KEY_SELECTED_BG_COLOR : type.color
    }

    static String nodeCellBorderColor(boolean selected, DataNode.Type type) {
        return selected ? type.color : "Black";
    }

    static String startBgColor(boolean selected) {
        return selected ? FrontendConstants.KEY_SELECTED_BG_COLOR : FrontendConstants.KEY_MAIN_PAGE_COLOR
    }

    static String includeIconButtons(MarkupBuilder page) {
        return page.link('rel':"stylesheet", 'href':"https://cdnjs.cloudflare.com/ajax/libs/font-awesome/4.7.0/css/font-awesome.min.css")
    }



    static void addParam(StringBuilder builder, String key, String value) {
        if (!builder.isBlank()) {
            builder.append("&")
        }
        builder.append(key).append("=").append(value)
    }

    static String hrefBuilder(String prefix,
                              DataNode.Type node,
                              TransferMode mode,
                              DiagramType diagram,
                              Set<Tag> tagsSelected,
                              String lang) {
        StringBuilder queryBuilder = new StringBuilder()

        queryBuilder.append(singleGenericParamQueryString(prefix, node, mode, diagram))
        queryBuilder.append(tagQueryString(queryBuilder.isBlank() ? "" : "&", tagsSelected))
        queryBuilder.append(queryBuilder.isBlank() ? "" : "&").append("${FrontendConstants.KEY_LANG}=${lang}")

        log.debug("href result: ${queryBuilder}")

        return queryBuilder.toString()
    }

    static String singleGenericParamQueryString(String prefix,
                                                DataNode.Type node,
                                                TransferMode mode,
                                                DiagramType diagram) {
        StringBuilder builder = new StringBuilder()

        ofNullable(node).ifPresent {addParam(builder, FrontendConstants.KEY_DATA_NODE_TYPE, it.name()) }
        ofNullable(mode).ifPresent {addParam(builder, FrontendConstants.KEY_TRANSFER_MODE, it.name()) }
        ofNullable(diagram).ifPresent {addParam(builder, FrontendConstants.KEY_DIAGRAM_TYPE, it.name()) }

        if (prefix) {
            builder.insert(0, prefix)
        }

        return builder.toString()
    }

    static String tagQueryString(String prefix, Set<Tag> tagsSelected) {
        StringBuilder builder = new StringBuilder()
        tagsSelected?.each { Tag tag ->
            if (!builder.isEmpty()) {
                builder.append("&")
            }
            builder.append(tagGetQueryParam(tag, true))
        }

        if (prefix) {
            builder.insert(0, prefix)
        }
        return builder.toString()
    }

    static String hiddenTagSelection(MarkupBuilder page, Set<Tag> tagSelection) {
        Tag.values().each { Tag tag ->
            if (tagSelection.contains(tag)) {
                return page.input('type': "hidden",
                        'name': "${FrontendConstants.TAG_SELECTION_PREFIX}#${tag.name()}",
                        'value': "selected",
                        'id': "${tag.name()}")
            }
        }
        return ""
    }

    static String itemCheckBox(MarkupBuilder page,
                               DataItem item,
                               DataEntity entity,
                               boolean selected) {

        if (selected) {
            return page.input('type': "checkbox",
                    'name': "${entity}#${item.name}",
                    'value': "selected",
                    'id': "${item.name}",
                    'checked':"true") { label('for': "${item.name}", item.getDescription("de")) }
        }

        return page.input('type': "checkbox",
                'name': "${entity}#${item.name}",
                'value': "selected",
                'id': "${item.name}") { label('for': "${item.name}", item.getDescription("de")) }
    }

    static String tagGetQueryParam(Tag tag, boolean selected) {

        StringBuilder builder = new StringBuilder("${FrontendConstants.TAG_SELECTION_PREFIX}${FrontendConstants.QUERY_DELIMITER_ESCAPED}${tag.name()}")
        if (selected) {
            builder.append("=selected")
        }

        return builder.toString()
    }

    static List<DataEntity> getSelectedEntities(RequestProperties properties) {
        List<DataEntity> entities = []
        DataEntity.values().each {
            String checkBoxValue = properties.getProperty(it.toWebFormKey())
            if (checkBoxValue && checkBoxValue == "on") {
                entities.add(it)
            }
        }
        return entities
    }
}
