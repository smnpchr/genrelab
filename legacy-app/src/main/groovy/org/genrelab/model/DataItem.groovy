package org.genrelab.model

import groovy.json.JsonGenerator
import groovy.util.logging.Slf4j

@Slf4j
class DataItem {

    String name
    List<Description> descriptions
    List<String> aliases
    List<DataEntity> entities
    List<Documentation> documentation
    Map<DataNode.TransferMode, List<DataNode>> dataNodes

    Set<Tag> tags

    static DataItem createMinimal(
            String name,
            String descDe,
            String descEn,
            List<DataEntity> entities) {
        return new DataItem(
                name,
                [new Description(lang: "de", desc: descDe), new Description(lang: "en", desc: descEn)],
                entities)
    }

    DataItem(String name) {
        this(name, [], [])
    }

    DataItem(String name,
             descriptions,
             List<DataEntity> entities) {
        this.name = name
        this.descriptions = descriptions
        this.aliases = []
        this.entities = entities
        this.documentation = []
        this.dataNodes = [:]
        this.tags = []

        DataNode.TransferMode.values().each {
            this.dataNodes.put(it, [])
        }
    }

    Documentation.DocItem getShortInfo(String lang) {
        Documentation doc = documentation.find {
            it.lang == lang
        }

        return doc?.docItems?.find {
            log.debug("${it.type}: ${it.value}, ${it.type == Documentation.DocType.DESC_SHORT ? "match" : "no match"}")
            it.type == Documentation.DocType.DESC_SHORT
        }
    }

    static DataItem fromJsonParseObject(def parseObject) {
        assert parseObject.name

        DataItem item = new DataItem(parseObject.name as String)

        parseObject.descriptions?.each { def description ->
            item.descriptions.add(new Description(
                    lang: description.lang,
                    desc: description.desc
            ))
        }

        parseObject.aliases?.each { def alias ->
            item.aliases.add(alias as String)
        }

        parseObject.entities?.each { def entity ->
            item.entities.add(DataEntity.valueOf(entity.toString()))
        }

        parseObject.documentation?.each { def docRaw ->
            item.documentation.add(Documentation.fromJsonParseObject(docRaw))
        }

        parseObject.dataNodes?.each { def modeName, def nodeRaw ->
            DataNode.TransferMode transferMode = DataNode.TransferMode.valueOf(modeName as String)
            dataNodeMergeHelper(nodeRaw, item.dataNodes[transferMode])
        }

        //
        //dataNodeMergeHelper(parseObject.outNodes, item.dataNodes[DataNode.TransferMode.OUT])
        //dataNodeMergeHelper(parseObject.manualInNodes, item.dataNodes[DataNode.TransferMode.MANUAL_IN])

        parseObject.tags?.each { def tag ->
            item.tags.add(Tag.valueOf(tag.toString()))
        }

        return item
    }

    String toString() {
        return descOnlyJson()
    }

    String descOnlyJson() {
        JsonGenerator generator = new JsonGenerator.Options().excludeFieldsByName(
                "aliases", "documentation", "inNodes", "outNodes", "tags").build()
        return generator.toJson(this)
    }

    boolean hasDescriptions() {
        return descriptions
    }

    void setDescription(String lang, String description) {
        Description descNode = descriptions.find {
            it.lang.toLowerCase() == lang.toLowerCase()
        }

        if (!descNode) {
            descriptions.add(new Description(lang: lang, desc: description))
            return
        }
        descNode.desc = description
    }

    String getDescription(String lang) {
        Description description = descriptions.find {
            it.lang.toLowerCase() == lang.toLowerCase()
        }

        return description ? description.desc : name
    }

    private List<DataNode> nodeList(DataNode.TransferMode mode = null) {
        if (mode == null) {
            List<DataNode> allNodes = []
            dataNodes.values().each {allNodes.addAll(it) }
            return allNodes
        }
        return dataNodes.get(mode)
    }


    boolean hasDataNode(DataNode.Type type, DataEntity entity, DataNode.TransferMode mode) {
        return dataNode(type, entity, mode)
    }

    DataNode dataNode(DataNode.Type type, DataEntity entity, DataNode.TransferMode mode) {
        return nodeList(mode).find { DataNode dataNode -> (dataNode.type == type) && dataNode.hasEntity(entity) }
    }

    void selectDataNode(boolean selected, DataNode.Type type, DataNode.TransferMode mode, DataEntity entity) {

        log.debug("${selected ? "Select" : "Unselect"} item ${getName()} of " +
                "entity ${entity.name()} (DataNode '${type.name()}', transfer mode '${mode.name()}')")
        List<DataNode> dataNodes = nodeList(mode)
        DataNode selectedDataNode = dataNodes.find {it.type == type }

        if (!selected) {
            selectedDataNode?.entities?.removeAll {it == entity }
            //Last entity removed -> remove the whole data node for the item
            if (selectedDataNode?.entities?.isEmpty()) {
                dataNodes.removeAll {it.type == type }
            }
            return
        }

        if (selectedDataNode?.hasEntity(entity)) {
            //Already existing
            return
        }

        if (selectedDataNode) {
            selectedDataNode.entities.add(entity)
            return
        }

        DataNode node = new DataNode(type: type, descriptions: [], entities: [entity])
        dataNodes.add(node)
    }

    void updateTags(Set<Tag> selectedTags, boolean add) {
        if (add) {
            tags.addAll(selectedTags)
        } else if (tags.containsAll(selectedTags)) {
            tags.removeAll(selectedTags)
        }
    }

    static void dataNodeMergeHelper(def rawNodeList, List<DataNode> importList) {
        rawNodeList.each { def dataNodeRaw ->
            DataNode node = DataNode.fromJsonParseObject(dataNodeRaw)
            DataNode existingNode = importList.find {it.type == node.type }
            if (existingNode) {
                existingNode.merge(node)
            } else {
                importList.add(node)
            }
        }
    }
}