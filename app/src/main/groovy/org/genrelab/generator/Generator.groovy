package org.genrelab.generator

import org.genrelab.model.DataCatalog
import org.genrelab.model.DataEntity
import org.genrelab.model.DataItem
import org.genrelab.model.DataNode
import org.genrelab.model.DataNode.TransferMode
import org.genrelab.model.DiagramType
import org.genrelab.model.Tag
import groovy.util.logging.Slf4j
import net.sourceforge.plantuml.FileFormat
import net.sourceforge.plantuml.FileFormatOption
import net.sourceforge.plantuml.SourceStringReader

@Slf4j
abstract class Generator {

    static final ROOT_NODE_COMMON_STYLE =
    """
        rootNode {
            FontStyle bold
            FontSize 16
        }
    """

    static boolean entityHasDataNode(DataEntity entity,
                                     DataNode.Type nodeType,
                                     TransferMode transferMode,
                                     Map<DataEntity,List<DataItem>> entityMap) {
        return entityMap.get(entity)?.find { DataItem item ->
            item.hasDataNode(nodeType, entity, transferMode)
        }
    }

    static String getDataNodeStyleSheet(String additional = "") {

        StringBuilder styleSheetBuilder = new StringBuilder()
        styleSheetBuilder.append("<style>")

        DataNode.Type.values().each {
            styleSheetBuilder.append("\n.${it.name()} { BackGroundColor ${it.color} }")
        }
        if (additional) {
            styleSheetBuilder.append(additional)
        }
        styleSheetBuilder.append("\n</style>\n\n")

        return styleSheetBuilder.toString()
    }

    static String nodeColor(DataItem item, DataNode.Type nodeType, DataEntity entity, TransferMode transferMode) {
        if (!nodeType) {
            return ""
        }

        if (item.hasDataNode(nodeType, entity, transferMode)) {
            return nodeType ? "<<${nodeType.name()}>>" : ""
        }
        return ""
    }

    abstract void generate(DataCatalog data, Locale locale = Locale.GERMAN)

    abstract String generateEntitySource(DataCatalog data,
                                         DataEntity entity,
                                         Collection<Tag> tagFilter = [],
                                         String lang = Locale.GERMAN.language,
                                         DataNode.Type nodeType,
                                         TransferMode transferMode)

    abstract DiagramType getDiagramType()

    void createEntityDiagram(
            DataCatalog data,
            DataEntity entity,
            Collection<Tag> tagFilter = [],
            String lang,
            DataNode.Type nodeType = null,
            TransferMode transferMode) {

        if (entity.parentReference) {
            //Findings are integrated in the image of their referenced entity
            return
        }

        String source = generateEntitySource(data, entity, tagFilter, lang, nodeType, transferMode)
        SourceStringReader reader =
                new SourceStringReader(source)
        new File(entity.imageGenPath(nodeType, transferMode, getDiagramType(), tagFilter, lang)).withOutputStream {
            reader.outputImage(it, new FileFormatOption(FileFormat.SVG))
        }
    }

    static String nextHierarchyPrefix(String hierarchyString) {
        if (!hierarchyString) {
            return ""
        }

        return new StringBuilder(hierarchyString).append(hierarchyString.charAt(0)).toString()
    }

    static Generator of(DiagramType diagramType) {
        switch (diagramType) {
            case DiagramType.JSON: return new JsonGenerator()
            case DiagramType.MINDMAP: return new MindMapGenerator()
            case DiagramType.WBS: return new WbsGenerator()
            case DiagramType.DATANODE: return new DataNodeGenerator()
        }
        return null
    }

    static String checkAndCreateEntityDiagram(DataCatalog data,
                                     DataEntity entity,
                                     DataNode.Type nodeType,
                                     TransferMode transferMode,
                                     DiagramType diagramType,
                                     Collection<Tag> selectedTags,
                                     String lang) {
        String imagePath = entity.imageGenPath(nodeType, transferMode, diagramType, selectedTags, lang)
        if (!new File(imagePath).exists()) {
            log.info("Creating image ${imagePath}")
            of(diagramType).createEntityDiagram(data, entity, selectedTags, lang, nodeType, transferMode)
        }
        return entity.imageResourcePath(nodeType, transferMode, diagramType, selectedTags, lang)
    }
}