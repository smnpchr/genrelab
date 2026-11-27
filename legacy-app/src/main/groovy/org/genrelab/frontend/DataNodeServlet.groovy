package org.genrelab.frontend

import org.genrelab.generator.DataNodeGenerator
import org.genrelab.model.DataCatalog
import org.genrelab.model.DataEntity
import org.genrelab.model.DataItem
import org.genrelab.model.DataNode
import org.genrelab.model.Tag
import org.genrelab.util.JSHelpers
import groovy.util.logging.Slf4j
import groovy.xml.MarkupBuilder

import javax.servlet.ServletException
import javax.servlet.http.HttpServlet
import javax.servlet.http.HttpServletRequest
import javax.servlet.http.HttpServletResponse

import static org.genrelab.frontend.Common.includeIconButtons
import static org.genrelab.util.MessageResources.get
import static org.genrelab.AppContext.getContext

@Slf4j
class DataNodeServlet extends HttpServlet {

    DataCatalog data

    @Override
    void init() {
        data = context.dataCatalog
    }

    @Override
    protected void doPost(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {

        RequestProperties postReqProps = RequestProperties.fromPostRequest(request)
        log.info("Post request: ${postReqProps}")

        String dataNode = postReqProps.remove(FrontendConstants.KEY_DATA_NODE_TYPE)
        if (!dataNode) {
            throw new NullPointerException("No data item specified")
        }

        DataNode.Type dataNodeType = DataNode.Type.valueOf(dataNode.toUpperCase());
        if (!dataNodeType) {
            throw new NullPointerException("No data item specified")
        }

        String transferModeParam = postReqProps.remove(FrontendConstants.KEY_TRANSFER_MODE) as String
        DataNode.TransferMode transferMode = transferModeParam ?
                DataNode.TransferMode.valueOf(transferModeParam.toUpperCase()) : DataNode.TransferMode.OUT

        List<DataNode.Type> selectedGraphicOutNodes = postReqProps.getSelectedGraphicOutNodes()
        Map<DataEntity,List<DataItem>> selectedItems = postReqProps.getEntityDataItemSelectionMap(context.dataCatalog)

        log.info("selectedGraphicOutNodes ${selectedGraphicOutNodes}")
        log.info("selectedItems ${selectedItems}")

        //Update data catalog according to selection
        Map<DataEntity,List<DataItem>> allItems = data.dataItemListByEntities()
        allItems.entrySet().each { Map.Entry<DataEntity, List<DataItem>> allItemsEntry ->
            DataEntity entity = allItemsEntry.key
            allItemsEntry.value.each { DataItem item ->
                boolean selected = selectedItems.get(entity)?.contains(item)
                item.selectDataNode(selected, dataNodeType, transferMode, entity)
            }
        }
        context.storeAndClear()

        sendResponse(dataNodeType,
                transferMode,
                selectedGraphicOutNodes,
                postReqProps.getSelectedTags(),
                postReqProps.getLang(),
                response)
    }

    @Override
    protected void doGet(HttpServletRequest request,
                         HttpServletResponse response) throws ServletException, IOException {

        RequestProperties queryProperties = RequestProperties.fromGetRequest(request)
        log.info("queryProperties: ${queryProperties}")

        String dataNode = queryProperties.remove(FrontendConstants.KEY_DATA_NODE_TYPE)
        DataNode.Type dataNodeType = dataNode ? DataNode.Type.valueOf(dataNode.toUpperCase()) : null

        String transferModeParam = queryProperties.get(FrontendConstants.KEY_TRANSFER_MODE) as String
        DataNode.TransferMode transferMode = transferModeParam ?
                DataNode.TransferMode.valueOf(transferModeParam.toUpperCase()) : DataNode.TransferMode.OUT

        List<DataNode.Type> selectedGraphicOutNodes = queryProperties.getSelectedGraphicOutNodes()
        log.info("Selected GraphicOutNodes: ${selectedGraphicOutNodes}")
        if (!selectedGraphicOutNodes) {
            selectedGraphicOutNodes = dataNodeType ? [dataNodeType] : []
        }

        sendResponse(dataNodeType,
                transferMode,
                selectedGraphicOutNodes,
                queryProperties.getSelectedTags(),
                queryProperties.getLang(),
                response)
    }

    private static void sendResponse(DataNode.Type dataNodeType,
                                     DataNode.TransferMode transferMode = DataNode.TransferMode.OUT,
                                     List<DataNode.Type> graphicOutNodes = [],
                                     Set<Tag> selectedTags = [],
                                     String lang = "de",
                                     HttpServletResponse response) throws ServletException, IOException {
        response.setContentType(FrontendConstants.CONTENT_TYPE_TEXT_HTML)

        PrintWriter out = response.getWriter()

        response.setContentType(FrontendConstants.CONTENT_TYPE_TEXT_HTML)
        MarkupBuilder page = new MarkupBuilder(out)

        DataCatalog catalog = context.dataCatalog
        assert catalog

        Locale locale = Locale.forLanguageTag(lang)

        if (!graphicOutNodes.isEmpty()) {
            DataNodeGenerator outNodeGen = new DataNodeGenerator(graphicOutNodes)
            outNodeGen.generate(catalog, Locale.GERMAN)
        }

        LinkedList<DataItem> allItems = catalog.items

        page.html {
            head {
                title(get("frontend.labelDataNodeTitle", locale))
                link('rel':"stylesheet", 'href':"res/css/frontend_style.css")
                script('src':"res/js/_doc.js")
                script ("var allItems = ${JSHelpers.generateItemsDescMap(allItems)};")
                includeIconButtons(page)
            }
            body {
                EntityBar.create(
                        page,
                        lang,
                        entity -> "#cfs_${entity.name()}",
                        entity -> "#cfs_${entity.name()}",
                        "#topNodeImg")
                SideBar.createLeft(page, catalog, dataNodeType, null, transferMode, selectedTags, ServletType.DATA_NODE, lang)
                SideBar.createRight(page, catalog, dataNodeType, null, transferMode, selectedTags, ServletType.DATA_NODE, lang)
                div(class:"main") {
                    try {
                        //Common.colorPanel(page, catalog, dataNodeType)

                        if (!graphicOutNodes.isEmpty()) {
                            p {
                                img('id':"topNodeImg", 'src': "res/svg/limsNode.svg")
                            }
                            p {
                                img('src': "res/svg/outNode_out.svg")
                            }
                        }

                        form('method': "get") {
                            if (dataNodeType) {
                                input(
                                        'id': FrontendConstants.KEY_DATA_NODE_TYPE,
                                        'name': FrontendConstants.KEY_DATA_NODE_TYPE,
                                        'type': "hidden",
                                        'value': dataNodeType)
                            }
                            input(
                                    'id': FrontendConstants.KEY_TRANSFER_MODE,
                                    'name': FrontendConstants.KEY_TRANSFER_MODE,
                                    'type': "hidden",
                                    'value': transferMode)
                            div ('class':"checkField") {
                                fieldset {
                                    legend(get("frontend.label.dataNodes", locale))
                                    DataNode.Type.values().each { DataNode.Type type ->
                                        displayExportNodes(page, type, graphicOutNodes)
                                    }
                                }
                            }
                            p {
                                button('type': "submit", get("frontend.button.generate", locale))
                            }
                        }

                        h2(get("frontend.label.setAttrLabel", lang))
                        p {
                            b {
                                i("${get(transferMode.name(), locale)}")
                            }
                        }

                        if (dataNodeType) {
                            form('method': "post") {
                                input(
                                        'id': FrontendConstants.KEY_DATA_NODE_TYPE,
                                        'name': FrontendConstants.KEY_DATA_NODE_TYPE,
                                        'type': "hidden",
                                        'value': dataNodeType)
                                input(
                                        'id': FrontendConstants.KEY_TRANSFER_MODE,
                                        'name': FrontendConstants.KEY_TRANSFER_MODE,
                                        'type': "hidden",
                                        'value': transferMode)

                                DataNode.Type.values().each { DataNode.Type type ->
                                    hiddenExportNodes(page, type, graphicOutNodes)
                                }

                                DataEntity.values().each { DataEntity entity ->
                                    div ('id':"cfs_${entity.name()}", 'class':"checkFieldSection") {
                                        fieldset('id': "field_${entity.name()}") {
                                            legend(entity.getDescription(Locale.GERMAN))
                                            catalog.itemsByEntity(entity).each { DataItem item ->
                                                displayItem(page, item, entity, dataNodeType, transferMode)
                                            }
                                        }
                                    }
                                }
                                p {
                                    button('type': "submit",
                                            get("frontend.button.submit", locale))
                                }
                            }
                        }
                    } catch (Exception e) {
                        h1("Error")
                        p(e.getMessage())
                        e.printStackTrace()
                    }
                }
            }
        }
    }

    private static String displayItem(
            MarkupBuilder page,
            DataItem item,
            DataEntity entity,
            DataNode.Type type,
            DataNode.TransferMode mode) {

        return Common.itemCheckBox(page, item, entity, item.hasDataNode(type, entity, mode))
    }

    private static String displayExportNodes(MarkupBuilder page, DataNode.Type nodeType, List<DataNode.Type> typesToDisplay) {
        if (typesToDisplay.contains(nodeType)) {
            return page.input('type': "checkbox",
                    'name': "${FrontendConstants.GRAPHIC_OUT_NODE_PREFIX}#${nodeType.name()}",
                    'value': "selected",
                    'id': "${nodeType.name()}",
                    'checked':"true") { label('for': "${nodeType.name()}", nodeType.name()) }
        }

        return page.input('type': "checkbox",
                'name': "${FrontendConstants.GRAPHIC_OUT_NODE_PREFIX}#${nodeType.name()}",
                'value': "selected",
                'id': "${nodeType.name()}") { label('for': "${nodeType.name()}", nodeType.name()) }
    }

    private static String hiddenExportNodes(MarkupBuilder page, DataNode.Type nodeType, List<DataNode.Type> typesToDisplay) {
        if (typesToDisplay.contains(nodeType)) {
            return page.input('type': "hidden",
                    'name': "${FrontendConstants.GRAPHIC_OUT_NODE_PREFIX}#${nodeType.name()}",
                    'value': "selected",
                    'id': "${nodeType.name()}")
        }
        return ""
    }
}
