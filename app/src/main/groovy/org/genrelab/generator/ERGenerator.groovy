package org.genrelab.generator

import org.genrelab.model.DataCatalog
import org.genrelab.model.DataEntity
import org.genrelab.model.DataItem
import org.genrelab.model.DataNode
import org.genrelab.model.DiagramType
import org.genrelab.model.Tag
import net.sourceforge.plantuml.FileFormat
import net.sourceforge.plantuml.FileFormatOption
import net.sourceforge.plantuml.SourceStringReader

class ERGenerator extends Generator {

    ERGenerator(String[] args) {

    }

    @Override
    void generate(DataCatalog data, Locale locale) {
        Map<DataEntity, List<DataItem>> entityMap = data.dataItemListByEntities()

        String entitiesUmlOut = "@startuml\n"

        entityMap.keySet().each { DataEntity entity ->
            String entityDisplayName = entity.getDescription(locale)
            entitiesUmlOut += "entity ${entityDisplayName} {\n"
            entityMap.get(entity)?.each {
                entitiesUmlOut += "   ${it.getDescription(locale.language)}\n"
            }
            entitiesUmlOut += "}\n"
            entitiesUmlOut += "LIMS -- ${entityDisplayName}\n\n"
        }
        entitiesUmlOut += "@enduml"

        SourceStringReader reader = new SourceStringReader(entitiesUmlOut)
        ByteArrayOutputStream os = new ByteArrayOutputStream()

        new File("er_out.svg").withOutputStream {
            reader.outputImage(it, new FileFormatOption(FileFormat.SVG))
        }
    }

    @Override
    String generateEntitySource(DataCatalog data, DataEntity entity, Collection<Tag> tagFilter, String lang, DataNode.Type nodeType, DataNode.TransferMode transferMode) {
        return null
    }

    @Override
    DiagramType getDiagramType() {
        return null
    }
}
