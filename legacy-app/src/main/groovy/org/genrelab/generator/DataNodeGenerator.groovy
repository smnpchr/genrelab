package org.genrelab.generator


import org.genrelab.model.DataCatalog
import org.genrelab.model.DataEntity
import org.genrelab.model.DataItem
import org.genrelab.model.DataNode
import org.genrelab.model.DataNode.TransferMode
import org.genrelab.model.DiagramType
import org.genrelab.model.Tag
import org.genrelab.util.MessageResources
import groovy.util.logging.Slf4j
import net.sourceforge.plantuml.FileFormat
import net.sourceforge.plantuml.FileFormatOption
import net.sourceforge.plantuml.SourceStringReader

import static org.genrelab.AppContext.getContext

@Slf4j
class DataNodeGenerator extends Generator {

    final static String LIMS_BG_COLOR = "#WhiteSmoke"
    final static String FOLDER_BG_COLOR = "#LightGrey"

    @Override
    String generateEntitySource(DataCatalog data, DataEntity entity, Collection<Tag> tagFilter, String lang, DataNode.Type nodeType, TransferMode transferMode) {
        return null
    }

    @Override
    DiagramType getDiagramType() {
        return DiagramType.DATANODE
    }

    private static class ItemsWithNodes {
        DataItem item
        List<DataNode.Type> dataNodes
    }

    List<DataNode.Type> selectedDataNodes = []

    DataNodeGenerator(String[] args) {
        args.each {
            selectedDataNodes.add(it as DataNode.Type)
        }
    }

    DataNodeGenerator(List<DataNode.Type> nodes) {
        selectedDataNodes.addAll(nodes)
    }

    Map<DataEntity, List<ItemsWithNodes>> getItemsWithDataNodesByEntity(
            TransferMode transferMode,
            Map<DataEntity, List<DataItem>> entityItemMap) {
        Map<DataEntity,List<ItemsWithNodes>> result = [:]

        entityItemMap.entrySet().each {
            DataEntity entity = it.key
            List<DataItem> items = it.value
            List<ItemsWithNodes> itemsWithNodesList = []
            items.each { DataItem item ->
                List<DataNode.Type> dataNodes = selectedDataNodes.findAll { DataNode.Type dataNodeType ->
                   item.hasDataNode(dataNodeType, entity, transferMode)
                }
                if (!dataNodes.isEmpty()) {
                    itemsWithNodesList.add(new ItemsWithNodes(item: item, dataNodes: dataNodes))
                }
            }
            if (!itemsWithNodesList.isEmpty()) {
                result.put(entity, itemsWithNodesList)
            }
        }
        return result
    }

    static String arrowByTransferMode(TransferMode transferMode, int ix) {
        String dir = {
            switch ( ix % 4) {
                case 0: return "up"
                case 1: return "right"
                case 2: return "down"
                case 3: return "left"
            }
        }()
        dir = ""
        switch (transferMode) {
            case TransferMode.IN:
            case TransferMode.MANUAL_IN:
                return "<-${dir}-"
            case TransferMode.OUT:
                return "-${dir}->"
            default: return "-${dir}-"
        }
    }

    @Override
    void generate(DataCatalog data, Locale locale) {
        Map<DataEntity, List<DataItem>> entityMap = data.dataItemListByEntities()
        generateCentralDbNode(locale, entityMap)
        generateTargetNodes(locale, entityMap)
    }

    private void generateCentralDbNode(Locale locale,
                                       Map<DataEntity, List<DataItem>> entityMap) {

        String dataNodeGen = "@startuml\nallowmixing\n\n"
        dataNodeGen += "database \"**LIMS**\" as LIMS ${LIMS_BG_COLOR} {\n "

        TransferMode.values().each { TransferMode mode ->
            Map<DataEntity, List<ItemsWithNodes>> entityTables = getItemsWithDataNodesByEntity(mode, entityMap)
            if (!entityTables.isEmpty()) {
                dataNodeGen += "folder \"${MessageResources.get(mode.name())}\" ${FOLDER_BG_COLOR} {\n"
                entityTables.entrySet().each {

                    DataEntity entity = it.key
                    List<ItemsWithNodes> itemsWithNodes = it.value
                    dataNodeGen +=
                            "   json \"**${entity.getDescription(locale)}**\" as LIMS_${entity.name()}_${mode.name()} {\n"
                    boolean first0 = true
                    itemsWithNodes.each { ItemsWithNodes itAndNodes ->
                        dataNodeGen += (first0 ? "" : ",\n")
                        first0 = false

                        DataItem item = itAndNodes.item

                        dataNodeGen += "\"${item.getDescription(locale.language)}\": [ \n"
                        boolean first1 = true
                        List<DataNode.Type> outNodesOfItem =
                                selectedDataNodes.findAll { DataNode.Type outNodeType -> item.hasDataNode(outNodeType, entity, mode) }
                        outNodesOfItem.each { DataNode.Type type ->
                            dataNodeGen += (first1 ? "" : ", ") + "\"<back:${type.color}>${type.name()}\""
                            first1 = false
                        }
                        dataNodeGen += "]\n"
                    }
                    dataNodeGen += "\n}\n"
                }
                dataNodeGen += "\n}\n"
            }
        }
        dataNodeGen += "}\n\n@enduml"

        log.info("${dataNodeGen}")
        SourceStringReader reader = new SourceStringReader(dataNodeGen)

        new File("${context.resourcePath}/svg/limsNode.svg").withOutputStream {
            reader.outputImage(it, new FileFormatOption(FileFormat.SVG))
        }
    }

    private void generateTargetNodes(Locale locale,
                                     Map<DataEntity, List<DataItem>> entityMap) {

        String dataNodeGen = "@startuml\nallowmixing\n\n"
        dataNodeGen += "database \"**LIMS**\" as LIMS ${LIMS_BG_COLOR}\n"

        int index = 0
        selectedDataNodes?.each { DataNode.Type dataNodeType ->
            dataNodeGen += "cloud \"${dataNodeType.displayName}\" as ${dataNodeType.name()} #${dataNodeType.color} {\n\n"
            boolean incNextNode = true
            TransferMode.values().each { TransferMode mode ->
                if (context.dataCatalog.nodeHasAnyItems(dataNodeType, mode)) {
                    dataNodeGen += "folder \"${MessageResources.get(mode.name())}\" as ${nodeFolderName(dataNodeType, mode)} ${FOLDER_BG_COLOR} {\n"
                    entityMap.keySet().each { DataEntity entity ->
                        if (entityHasDataNode(entity, dataNodeType, mode, entityMap)) {
                            /*dataNodeGen += "   entity \"**${entity.getDescription(locale.language)}**\" {\n"
                            entityMap.get(entity)?.each { DataItem item ->
                                DataNode outNode = item.dataNode(dataNodeType, entity, mode)
                                if (outNode) {
                                    dataNodeGen += "${item.getDescription(locale.language)}\n"
                                }
                            }
                            dataNodeGen += "   }\n"*/
                            dataNodeGen +=
                                    "   json \"**${entity.getDescription(locale)}**\" as ${dataNodeType.name()}_${entity.name()}_${mode.name()} {\n" +
                                            "\"\": ["
                            boolean first0 = true
                            entityMap.get(entity)?.each { DataItem item ->
                                DataNode node = item.dataNode(dataNodeType, entity, mode)
                                if (node) {
                                    dataNodeGen += (first0 ? "" : ",\n")
                                    first0 = false
                                    dataNodeGen += "\"${item.getDescription(locale.language)}\""
                                }
                            }
                            dataNodeGen += "\n]\n}\n"
                        }
                    }
                    dataNodeGen += "}\n"
                    dataNodeGen += "LIMS ${arrowByTransferMode(mode, index)} ${nodeFolderName(dataNodeType, mode)}: " +
                                    "**${dataNodeType.defaultEdge(mode).getDescription(locale)}**\n"

                    if (incNextNode) {
                        index +=1
                        incNextNode = false
                    }
                }
            }
            dataNodeGen += "}\n"
        }
        dataNodeGen += "@enduml"

        log.info("${dataNodeGen}")
        SourceStringReader reader = new SourceStringReader(dataNodeGen)

        new File("${context.resourcePath}/svg/outNode_out.svg").withOutputStream {
            reader.outputImage(it, new FileFormatOption(FileFormat.SVG))
        }
    }

    static String nodeFolderName(
            DataNode.Type type,
            TransferMode mode) {
        return "${type.name()}_${mode.name()}"
    }
}
