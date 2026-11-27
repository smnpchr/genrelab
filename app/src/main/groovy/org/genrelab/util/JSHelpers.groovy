package org.genrelab.util

import org.genrelab.model.DataItem

class JSHelpers {

    static String generateItemsDescMap(List<DataItem> dataItems) {
        StringBuilder descMapBuilder = new StringBuilder()

        dataItems.each { DataItem item ->
            descMapBuilder.append("[\"${item.name}\", ${item.descOnlyJson()}],")
        }

        //Drop last comma
        String mapContent = (descMapBuilder.length() > 0) ?
                descMapBuilder.dropRight(1).toString() : descMapBuilder.toString()

        return "new Map([${mapContent}])"
    }
}
