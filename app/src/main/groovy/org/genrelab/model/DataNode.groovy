package org.genrelab.model

class DataNode {

    static final List<Type> STANDARD_OUT_TYPES = [
            Type.FORSCHUNGSNETZ
    ]

    enum TransferMode {
        IN, OUT, MANUAL_IN, IF_GENERATED
    }

    enum Type {
        LIQUID_LIMS("Liquid LIMS", DataEdge.CUSTOM_INTERFACE, DataEdge.NONE, "MediumOrchid"),
        FORSCHUNGSNETZ("NUM", DataEdge.CUSTOM_INTERFACE, DataEdge.CUSTOM_INTERFACE, "MediumSlateBlue"),
        KIS("KIS", DataEdge.PROP_INTERFACE, DataEdge.NONE,"MistyRose")

        String displayName
        DataEdge defaultFrom
        DataEdge defaultTo
        DataEdge defaultManualIn
        DataEdge defaultIfGenerated
        String color

        Type(String displayName, DataEdge defaultFrom, DataEdge defaultTo, String color) {
            this.displayName = displayName
            this.defaultFrom = defaultFrom
            this.defaultTo = defaultTo
            this.defaultManualIn = DataEdge.MANUAL_IN
            this.defaultIfGenerated = DataEdge.IF_GENERATED
            this.color = color
        }

        Type(String displayName,
             DataEdge defaultFrom,
             DataEdge defaultTo,
             DataEdge defaultManualIn,
             DataEdge defaultIfGenerated,
             String color) {

            this.displayName = displayName
            this.defaultFrom = defaultFrom
            this.defaultTo = defaultTo
            this.defaultManualIn = defaultManualIn
            this.defaultIfGenerated = defaultIfGenerated
            this.color = color
        }

        DataEdge defaultEdge(TransferMode mode) {
            switch(mode) {
                case TransferMode.IN: return defaultFrom
                case TransferMode.OUT: return defaultTo
                case TransferMode.MANUAL_IN: return defaultManualIn
                case TransferMode.IF_GENERATED: return defaultIfGenerated
                default: return null
            }
        }
    }

    Type type
    List<Description> descriptions
    List<DataEntity> entities
    DataEdge from
    DataEdge to

    static DataNode fromJsonParseObject(def parseObject) {

        if (!parseObject) {
            return null
        }

        DataNode dataNode = new DataNode(
                type: parseObject.type as Type,
                descriptions: [],
                entities: [],
                from: (parseObject.from as DataEdge),
                to: parseObject.to as DataEdge)

        if (!dataNode.from) {
            dataNode.from = dataNode.type.defaultFrom
        }
        if (!dataNode.to) {
            dataNode.to = dataNode.type.defaultTo
        }

        parseObject.descriptions?.each { def description ->
            dataNode.descriptions.add(new Description(
                    lang: description.lang,
                    desc: description.desc,
            ))
        }

        parseObject.entities?.each { def entityRaw ->
            dataNode.entities.add(entityRaw as DataEntity)
        }

        return dataNode
    }

    boolean hasEntity(DataEntity entity) {
        return entities.isEmpty() || entities.contains(entity)
    }

    boolean merge(DataNode otherNode) {
        if (type != otherNode.type) {
            return false
        }

        otherNode.entities.forEach {
            if (!entities.contains(it)) {
                entities.add(it)
            }
        }
        return true
    }

    String toString() {
        return "${type.toString()} -> ${entities}"
    }
}
