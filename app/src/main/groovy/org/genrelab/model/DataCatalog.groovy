package org.genrelab.model

import org.genrelab.AppContext
import org.genrelab.frontend.FrontendConstants
import org.genrelab.generator.Generator
import groovy.json.JsonGenerator
import groovy.util.logging.Slf4j

import static org.genrelab.AppContext.getContext

@Slf4j
class DataCatalog {
    List<DataItem> items

    private static JsonGenerator DEFAULT_JSON_GENERATOR =
            new JsonGenerator.Options()
                    .excludeNulls()
                    .disableUnicodeEscaping()
                    .build()

    static DataCatalog fromParseObject(Object parseObject) {

        DataCatalog data = new DataCatalog(items: [])

        parseObject?.items?.each { def itemRaw ->
            data.items.add(DataItem.fromJsonParseObject(itemRaw))
        }

        return data
    }

    void setMinimalItemParams(String name, String desc_de, String desc_en, List<DataEntity> entities) {
        DataItem item = getDataItem(name);
        if (!item) {
            items.add(DataItem.createMinimal(name, desc_de, desc_en, entities))
            return
        }

        item.setDescription(FrontendConstants.LANG_DE, desc_de)
        item.setDescription(FrontendConstants.LANG_EN, desc_en)
        item.entities = entities
    }

    DataItem getDataItem(String typeName) {
        return items.find {
            it.name == typeName
        }
    }

    List<DataItem> itemsByEntity(DataEntity entity, Collection<Tag> tagFilter = []) {
        return items.findAll {
            it.entities.contains(entity) && (!tagFilter || it.tags.containsAll(tagFilter))
        }
    }

    void storeJson(
            String outPath = context.metaDataFilePath,
            JsonGenerator generator = DEFAULT_JSON_GENERATOR) {

        synchronized (this) {
            new File(outPath).withWriter {
                it.write(generator.toJson(this))
            }

            //rebuildResources()
        }
    }

    void rebuildResources() {
        ["de" , "en"].each { String lang ->
            DataNode.Type.values().each { DataNode.Type dataNodeType ->
                DataNode.TransferMode.values().each { DataNode.TransferMode transferMode ->
                    if (nodeHasAnyItems(dataNodeType, transferMode)) {
                        generateDiagrams(lang, dataNodeType, transferMode)
                    }
                }
            }
            //Uncolored graphics
            generateDiagrams(lang, null, null)
        }
    }

    String generateDiagrams(Collection<Tag> tagFilter = [], String lang, DataNode.Type nodeType, DataNode.TransferMode transferMode) {
        Collection<Generator> generators = context.allGenerators()
        DataEntity.values().each { DataEntity entity ->
            generators.each { Generator generator ->
                generator.createEntityDiagram(this, entity, tagFilter, lang, nodeType, transferMode)}
        }
    }

    boolean nodeHasAnyItems(DataNode.Type nodeType, DataNode.TransferMode transferMode) {
        return items.find { DataItem item ->
            item.getEntities().find { DataEntity entity ->
                item.hasDataNode(nodeType, entity, transferMode)
            }
        }
    }

    //Avoid using getter prefix within this class as getters are automatically invoked when writing out json.
    // (... unless this is intended for some reasons)
    Map<DataEntity,List<DataItem>> dataItemListByEntities(List<DataEntity> filter = null) {

        Map<DataEntity, List<DataItem>> entityMap = [:]

        DataEntity.values().each {
            entityMap.put(it, [])
        }

        items.each { DataItem item ->
            item.entities.each { DataEntity entity ->
                if (!filter || filter.contains(entity)) {
                    entityMap.get(entity)?.add(item)
                }
            }
        }

        return entityMap
    }
}


