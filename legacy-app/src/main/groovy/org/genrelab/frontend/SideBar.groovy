package org.genrelab.frontend

import org.genrelab.model.DataCatalog
import org.genrelab.model.DataNode
import org.genrelab.model.DiagramType
import org.genrelab.model.Tag
import groovy.xml.MarkupBuilder

import java.util.function.BiFunction
import java.util.function.BiPredicate
import java.util.function.Function
import java.util.function.Predicate

import static Common.hrefBuilder
import static Common.nodeCellBgColor
import static Common.nodeCellBorderColor
import static org.genrelab.util.MessageResources.get

class SideBar {

    static String createLeft(MarkupBuilder page,
                             DataCatalog catalog,
                             DataNode.Type node = null,
                             DiagramType diagram = null,
                             DataNode.TransferMode mode = null,
                             Set<Tag> tagsSelected = [],
                             ServletType selectedPage = null,
                             String lang = "de") {
        return page.div ('id':"theSideBar", 'class':"sideBarLeft") {
            navPanel(page, node, mode, diagram, tagsSelected, selectedPage, lang)
            if (selectedPage != ServletType.TAG) {
                if (selectedPage == ServletType.DATA_NODE) {
                    labelAttributePanel(page, node, mode, diagram, tagsSelected, lang)
                } else {
                    colorPanel(page, catalog, node, mode, diagram, tagsSelected, lang)
                }
            }
        }
    }

    static String createRight(MarkupBuilder page,
                              DataCatalog catalog,
                              DataNode.Type node = null,
                              DiagramType diagram = null,
                              DataNode.TransferMode mode = null,
                              Set<Tag> tagsSelected = [],
                              ServletType selectedPage = null,
                              String lang = "de") {
        return page.div ('id':"theRightSideBar", 'class':"sideBarRight") {
            tagPanel(page, node, mode, diagram, tagsSelected, selectedPage, lang)
        }
    }

    static String dataNodeTarget(MarkupBuilder page, DataNode.Type nodeType) {
       return page.a('href': "node?dataNodeType=${nodeType.name()}", "${nodeType.name()}")
    }

    static String navPanel(MarkupBuilder page,
                           DataNode.Type node = null,
                           DataNode.TransferMode mode = null,
                           DiagramType diagram = null,
                           Set<Tag> tagsSelected = [],
                           ServletType selectedPage = null,
                           String lang = "de") {
        Locale locale = Locale.forLanguageTag(lang)
        return page.div ('class': "menuPanel") {
            h2(get("sidebar.navigation", locale))
            ul {
                ServletType.values().each { ServletType servlet ->
                    li {
                        span('class': (selectedPage != servlet) ? "menuItem" : "menuItemSelected") {
                            a('href': hrefBuilder(servlet.targetRef, node, mode, diagram, tagsSelected, lang),
                              'class':"menuLink",
                              servlet.getDisplayName(lang))
                        }
                    }
                }
            }
        }
    }

    private static String nodePanel(MarkupBuilder page,
                                    String title,
                                    DataNode.Type selectedNode = null,
                                    DataNode.TransferMode selectedMode = null,
                                    List<DataNode.Type> colorableNodes,
                                    DiagramType diagram = null,
                                    Set<Tag> tagsSelected = [],
                                    String lang,
                                    BiPredicate<DataNode.Type, DataNode.TransferMode> modeSelect = (t, m) -> true) {

        Locale locale = Locale.forLanguageTag(lang)

        return page.div ('class': "menuPanel") {
            h2(title)
            ul {
                colorableNodes.each { DataNode.Type nodeType ->
                    boolean isSelected = (nodeType == selectedNode)
                    li {
                        span('class': "panelDropdown",
                             'style': "background-color:${nodeCellBgColor(isSelected, nodeType)}; " +
                                      "border-color: ${nodeCellBorderColor(isSelected, nodeType)};") {
                            a('href': "${hrefBuilder("?", nodeType, null, diagram, tagsSelected, lang)}",
                              'class':"menuLink", nodeType.displayName)
                            span('class': "dropdown-content") {
                                List<DataNode.TransferMode> modesToDisplay =
                                        DataNode.TransferMode.values().findAll { modeSelect(nodeType, it) }
                                modesToDisplay.each { DataNode.TransferMode transferMode ->
                                    boolean isModeSelected = isSelected && (!selectedMode || selectedMode == transferMode)
                                    span('class': "navi",
                                         'style': "background-color:${nodeCellBgColor(isModeSelected, nodeType)}; " +
                                                  "border-color: ${nodeCellBorderColor(isModeSelected, nodeType)};") {
                                        a('href': "${hrefBuilder("?", nodeType, transferMode, diagram, tagsSelected, lang)}", get(transferMode.name(), locale))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private static String genericNodePanel(MarkupBuilder page,
                                           String title,
                                           DataCatalog catalog,
                                           DataNode.Type selectedNode = null,
                                           DataNode.TransferMode selectedMode = null,
                                           List<DataNode.Type> colorableNodes,
                                           DiagramType diagram = null,
                                           Set<Tag> tagsSelected = [],
                                           String lang,
                                           Function<DataNode.Type, String> nodeCellRenderer,
                                           BiPredicate<DataNode.Type, DataNode.TransferMode> modeSelect,
                                           BiFunction<DataNode.Type, DataNode.TransferMode,String> transferModeCellRenderer,
                                           Predicate<DataNode.Type> transferModeRowSwitch = null) {
        int numTransferModes = DataNode.TransferMode.values().length

        return page.div ('class': "menuPanel") {
            h2(title)
            table ('id':"colorTable") {
                colorableNodes.each { DataNode.Type nodeType ->
                    tr {
                        boolean isSelected = (nodeType == selectedNode)
                        td('class': "node-cell",
                                'style': "background-color:${nodeCellBgColor(isSelected, nodeType)}; " +
                                        "border-color: ${nodeCellBorderColor(isSelected, nodeType)};",
                                'colspan': "${numTransferModes}") {
                            nodeCellRenderer(nodeType)
                        }
                    }

                    if (!transferModeRowSwitch || transferModeRowSwitch.test(nodeType)) {
                        tr {
                            List<DataNode.TransferMode> modesToDisplay = DataNode.TransferMode.values().findAll { modeSelect(nodeType, it) }
                            int numDisplayedModes = modesToDisplay.size()
                            int colSpans = Math.floorDiv(numTransferModes, numDisplayedModes)
                            int colSpanLast = (numTransferModes % numDisplayedModes) ?: colSpans
                            modesToDisplay.eachWithIndex { DataNode.TransferMode transferMode, int i ->
                                boolean isSelected = (nodeType == selectedNode) && (!selectedMode || selectedMode == transferMode)
                                int colSpan = (i == numDisplayedModes - 1) ? colSpanLast : colSpans
                                td('class': "node-cell", 'style': "background-color: ${nodeCellBgColor(isSelected, nodeType)};" +
                                        "border-color: ${nodeCellBorderColor(isSelected, nodeType)};", 'colspan': "${colSpan}") {
                                    transferModeCellRenderer(nodeType, transferMode)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    static String colorPanel(MarkupBuilder page,
                             DataCatalog catalog,
                             DataNode.Type dataNode = null,
                             DataNode.TransferMode mode = null,
                             DiagramType diagram = null,
                             Set<Tag> tagsSelected = [],
                             String lang) {

        String title = get("sidebar.colorAttributes", Locale.forLanguageTag(lang))
        List<DataNode.Type> colorableNodes =
            DataNode.Type.values().findAll { DataNode.Type type ->
                !DataNode.TransferMode.values().findAll { catalog.nodeHasAnyItems(type, it) }.isEmpty()
            }

        return nodePanel(page, title, dataNode, mode, colorableNodes, diagram, tagsSelected, lang,
                (node, transferMode) -> catalog.nodeHasAnyItems(node, transferMode))

        /*return genericNodePanel(
                page,
                get("sidebar.colorAttributes", locale),
                catalog,
                node,
                mode,
                colorableNodes,
                diagram,
                tagsSelected,
                lang,
                nodeType ->
                page.a('href': "?dataNodeType=${nodeType.name()}", nodeType.displayName),
                (nodeType, transferMode) ->
                        catalog.nodeHasAnyItems(nodeType, transferMode),
                (nodeType, transferMode) ->
                        page.a('class': "transferMode",
                                'href': hrefBuilder("?", nodeType, transferMode, diagram, tagsSelected, lang),
                                get(transferMode.name(), locale)),
                (nodeType) ->
                        DataNode.TransferMode.values().findAll {catalog.nodeHasAnyItems(nodeType, it)}.size() > 1)*/
    }

    static String labelAttributePanel(MarkupBuilder page,
                             DataNode.Type node = null,
                             DataNode.TransferMode mode = null,
                             DiagramType diagram = null,
                             Set<Tag> tagsSelected = [],
                             String lang) {

        String title = get("frontend.label.setAttrLabel", Locale.forLanguageTag(lang))
        return nodePanel(page, title , node, mode, Arrays.asList(DataNode.Type.values()), diagram, tagsSelected, lang)

        /*return genericNodePanel(
                page,get("frontend.label.setAttrLabel", locale), catalog, node, mode,
                Arrays.asList(DataNode.Type.values()),
                diagram,
                tagsSelected,
                lang,
                nodeType ->
                        page.a('href': "?dataNodeType=${nodeType.name()}", nodeType.displayName),
                (nodeType, transferMode) -> true,
                (nodeType, transferMode) ->
                                page.a('class': "transferMode",
                                'href': hrefBuilder("?", nodeType, transferMode, diagram, tagsSelected, lang),
                                get(transferMode.name(), locale)))*/
    }

    static String tagPanel(MarkupBuilder page,
                           DataNode.Type node = null,
                           DataNode.TransferMode mode = null,
                           DiagramType diagram = null,
                           Set<Tag> tagsSelected,
                           ServletType selectedPage = null,
                           String lang) {

        Locale locale = Locale.forLanguageTag(lang)
        String target = selectedPage?.getTargetRef() ?: ""

        return page.div('id': "tagPanel", 'class': "menuPanel") {
            h2(get("sidebar.tags", locale))
            ul {
                Tag.values().each { Tag tag ->
                    Set<Tag> singleSelect = [tag]
                    if (tagsSelected.contains(tag)) {
                        Set<Tag> targetTags = tagsSelected.findAll { it != tag }
                        li {
                            span('class': "panelDropdown menuItemSelected") {
                                a('href': hrefBuilder("${target}", node, mode, diagram, singleSelect, lang),
                                        'class':"menuLink",
                                        tag.getDisplayName(lang))
                                span('class': "dropdown-content") {
                                    a('href': hrefBuilder("${target}", node, mode, diagram, targetTags, lang)) {
                                        i('class': "fa fa-minus-square-o", 'style': "font-size:30px;", "")
                                    }
                                }
                            }
                        }
                    } else {
                        li {
                            Set<Tag> targetTags = tagsSelected.toSet()
                            targetTags.add(tag)
                            span('class': "panelDropdown menuItem") {
                                a('href': hrefBuilder("${target}", node, mode, diagram, singleSelect, lang),
                                        'class':"menuLink",
                                        tag.getDisplayName(lang))
                                span('class': "dropdown-content") {
                                    a('href': hrefBuilder("${target}", node, mode, diagram, targetTags, lang)) {
                                        i('class': "fa fa-plus-square-o", 'style': "font-size:30px;", "")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        /*return page.div('id': "tagPanel", 'class': "menuPanel") {
            h2(get("sidebar.tags", locale))
            ul {
                Tag.values().each { Tag tag ->
                    Set<Tag> singleSelect = [tag]
                    if (tagsSelected.contains(tag)) {
                        Set<Tag> targetTags = tagsSelected.findAll { it != tag }
                        li {
                            span('class':"multiSelected") {
                                a('href': hrefBuilder("${target}", node, mode, diagram, targetTags, lang), "-")
                            }
                            span('class':"singleSelected") {
                                a('href': hrefBuilder("${target}", node, mode, diagram, singleSelect, lang),
                                        tag.getDisplayName(lang))
                            }
                        }
                    } else {
                        li {
                            Set<Tag> targetTags = tagsSelected.toSet()
                            targetTags.add(tag)
                            span('class':"multiSelection") {
                                a('href': hrefBuilder("${target}", node, mode, diagram, targetTags, lang), "+")
                            }
                            span('class':"singleSelection") {
                                a('href': hrefBuilder("${target}", node, mode, diagram, singleSelect, lang),
                                        tag.getDisplayName(lang))
                            }
                        }
                    }
                }
            }
            if (!tagsSelected.isEmpty()) {
                a('href': hrefBuilder(ServletType.TAG.targetRef, null, null, null, tagsSelected, lang),
                        get("frontend.link.tag", locale))
            }
        }*/
    }
}
