package org.genrelab.frontend

import org.genrelab.model.DataCatalog
import org.genrelab.model.DataEntity
import org.genrelab.model.DataItem
import org.genrelab.model.DataNode
import org.genrelab.model.DiagramType
import org.genrelab.model.Tag
import groovy.util.logging.Slf4j

import javax.servlet.http.HttpServletRequest

import static org.genrelab.util.UnescapeHTML.unescapeHTML

@Slf4j
class RequestProperties extends Properties {

    private RequestProperties(String queryString) {
        log.debug("queryString: ${queryString}")
        queryString.tokenize("&").each { String queryPair ->
            List<String> keyValue = queryPair.tokenize("=")
            if (keyValue.size() != 2) {
                throw new InvalidPropertiesFormatException("Invalid key value pair: ${queryPair}")
            }
            setProperty(keyValue.get(0), keyValue.get(1))
        }
    }

    private void eachReqHashItem(Closure closure) {
        entrySet().each {
            List<String> temp = it.key.toString().tokenize("#")
            if (temp.size() == 2) {
                closure(temp.get(0), temp.get(1))
            }
        }
    }

    List<DataNode.Type> getSelectedGraphicOutNodes() {
        List<DataNode.Type> selectedGraphicOutNodes = []
        eachReqHashItem { String key, String value ->
            if (key == FrontendConstants.GRAPHIC_OUT_NODE_PREFIX) {
                selectedGraphicOutNodes.add(DataNode.Type.valueOf(value))
            }
        }
        return selectedGraphicOutNodes
    }

    Map<DataEntity, List<DataItem>> getEntityDataItemSelectionMap(DataCatalog catalog) {
        Map<DataEntity,List<DataItem>> selectedItems = [:]
        List<String> entityNames = DataEntity.names()
        eachReqHashItem { String key, String value ->
            if (entityNames.contains(key)) {
                DataEntity entity = DataEntity.valueOf(key)
                DataItem item = catalog.getDataItem(value)
                if (item) {
                    List<DataItem> items = selectedItems.computeIfAbsent(entity, _ -> [])
                    items.add(item)
                }
            }
        }
        return selectedItems
    }

    Set<DataItem> getSelectedDataItems(DataCatalog catalog) {
        Set<DataItem> dataItems = []
        getEntityDataItemSelectionMap(catalog).values().each {dataItems.addAll(it) }
        return dataItems
    }

    Set<Tag> getSelectedTags() {
        Set<Tag> selectedTags = []
        eachReqHashItem { String key, String value ->
            if (key == FrontendConstants.TAG_SELECTION_PREFIX) {
                selectedTags.add(Tag.valueOf(value))
            }
        }

        return selectedTags
    }

    DataNode.Type getSelectedDataNodeType() {
        return getSelectedEnumProperty(DataNode.Type.class, FrontendConstants.KEY_DATA_NODE_TYPE)
    }

    DataNode.TransferMode getSelectedTransferModeType() {
        return getSelectedEnumProperty(DataNode.TransferMode.class, FrontendConstants.KEY_TRANSFER_MODE)
    }

    DiagramType getSelectedDiagramType() {
        return getSelectedEnumProperty(DiagramType.class, FrontendConstants.KEY_DIAGRAM_TYPE)
    }

    <E extends Enum<E>> E getSelectedEnumProperty(
            Class<E> enumClass, String propertyName) {

        String nodeTypeValue = getProperty(propertyName) ?: null
        if (nodeTypeValue) {
            try {
                return Enum.valueOf(enumClass, nodeTypeValue.toUpperCase())
            } catch (Exception ignored) {
                //Never mind ...
            }
        }
        return null
    }

    String getLang() {
        return get(FrontendConstants.KEY_LANG) ?: FrontendConstants.LANG_DE
    }

    static RequestProperties fromPostRequest(HttpServletRequest request) {
        StringBuilder reqBuilder = new StringBuilder()
        request.reader.with {
            reqBuilder.append(unescapeHTML(it.readLine() ?: ""))
        }
        return new RequestProperties(reqBuilder.toString())
    }

    static RequestProperties fromGetRequest(HttpServletRequest request) {
        StringBuilder reqBuilder = new StringBuilder()
        reqBuilder.append(unescapeHTML(request.getQueryString() ?: ""))

        return new RequestProperties(reqBuilder.toString())
    }
}
