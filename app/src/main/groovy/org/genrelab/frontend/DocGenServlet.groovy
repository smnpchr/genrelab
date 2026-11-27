package org.genrelab.frontend


import org.genrelab.model.DataCatalog
import org.genrelab.model.DataEntity
import org.genrelab.model.DataItem
import org.genrelab.model.DataNode
import org.genrelab.model.DiagramType
import org.genrelab.model.Tag
import org.genrelab.util.JSHelpers
import groovy.util.logging.Slf4j

import javax.servlet.ServletException
import javax.servlet.http.HttpServlet
import javax.servlet.http.HttpServletRequest
import javax.servlet.http.HttpServletResponse
import groovy.xml.MarkupBuilder

import static org.genrelab.frontend.Common.includeIconButtons
import static org.genrelab.generator.Generator.checkAndCreateEntityDiagram
import static org.genrelab.util.MessageResources.get
import static org.genrelab.AppContext.getContext

@Slf4j
class DocGenServlet extends HttpServlet {

    @Override
    protected void doPost(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {

        String filter = FrontendConstants.KEY_FILTER_ENTITY_CHECKBOX_OFF

        try {
            RequestProperties postReqProps = RequestProperties.fromPostRequest(request)

            log.info("Post request: ${postReqProps}")
            String lang = postReqProps.getProperty(FrontendConstants.KEY_LANG)
            filter = postReqProps.getProperty(FrontendConstants.KEY_FILTER_NAME)

            String itemName = postReqProps.getProperty(FrontendConstants.KEY_ITEM_NAME_TEXT_FIELD)
            String descDe = postReqProps.getProperty(FrontendConstants.KEY_ITEM_DESCRIPTION_DE)
            String descEn = postReqProps.getProperty(FrontendConstants.KEY_ITEM_DESCRIPTION_EN)

            assert itemName && descDe && descEn

            DataCatalog data = context.dataCatalog

            data.setMinimalItemParams(itemName, descDe, descEn, Common.getSelectedEntities(postReqProps))
            context.storeAndClear()

            sendResponse(lang, filter, response)

        } catch (Exception e) {
            sendResponse(FrontendConstants.LANG_DE, filter, response)
            log.info("Exception occured", e)
        }
    }

    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {

        RequestProperties getReqProps = RequestProperties.fromGetRequest(request)
        log.debug("Get props: ${getReqProps}")

        String lang = FrontendConstants.LANG_DE
        String filter = FrontendConstants.KEY_FILTER_ENTITY_CHECKBOX_OFF
        DataNode.Type dataNodeType = getReqProps.getSelectedDataNodeType()
        DataNode.TransferMode transferMode = getReqProps.getSelectedTransferModeType()
        DiagramType diagramType = getReqProps.getSelectedDiagramType() ?: DiagramType.WBS

        if (getReqProps) {
            lang = getReqProps.remove(FrontendConstants.KEY_LANG) ?: FrontendConstants.LANG_DE
            filter = getReqProps.remove(FrontendConstants.KEY_FILTER_NAME) ?:
                    FrontendConstants.KEY_FILTER_ENTITY_CHECKBOX_OFF
        }
        Set<Tag> selectedTags = getReqProps.getSelectedTags()

        sendResponse(lang, filter, dataNodeType, transferMode,  diagramType, selectedTags, response)
    }

    private static List<DataItem> getSelectedItems(List<DataItem> dataItems, String filterValue) {

        DataEntity filterEntity = DataEntity.fromWebFormKey(filterValue)
        log.debug("filterEntity: ${filterEntity}")

        if (!dataItems) {
            return []
        }

        if (!filterEntity) {
            return dataItems
        }

        return dataItems.findAll { DataItem item -> item.entities.find {it == filterEntity } != null }
    }

    private static boolean radioCheck(String radioButton, String filterValue) {
        return (radioButton == filterValue)
    }

    private void sendResponse(
            String lang,
            String filter,
            DataNode.Type selectedNodeType = null,
            DataNode.TransferMode selectedTransferMode = null,
            DiagramType diagramType = DiagramType.WBS,
            Set<Tag> tagsSelected = [],
            Exception exception = null,
            HttpServletResponse response) throws ServletException, IOException {

        PrintWriter out = response.getWriter()

        response.setContentType(FrontendConstants.CONTENT_TYPE_TEXT_HTML)
        response.setCharacterEncoding("UTF-8")

        MarkupBuilder page = new MarkupBuilder(out)
        page.setExpandEmptyElements(true)

        lang ?= FrontendConstants.LANG_DE
        filter ?= FrontendConstants.KEY_FILTER_ENTITY_CHECKBOX_OFF

        DataCatalog catalog = context.dataCatalog
        List<DataItem> selectedItems = getSelectedItems(catalog?.items, filter)

        page.html {
            head {
                meta('http-equiv':'"Content-Type" content="text/html; charset=utf-8"')
                title(get("frontend.title"))
                link('rel':"stylesheet", 'href':"res/css/frontend_style.css")
                script('src':"res/js/_doc.js")
                script ("var allItems = ${ JSHelpers.generateItemsDescMap(selectedItems)};\n" +
                        "var entities = ${ DataEntity.names() }")
                includeIconButtons(page)
            }
            body {
                EntityBar.create(
                        page,
                        lang,
                        entity -> "#img_${entity.name()}",
                        entity -> "#img_${entity.parentReference[0].name()}",
                        "#img_PATIENT")
                SideBar.createLeft(page, catalog, selectedNodeType, diagramType, selectedTransferMode, tagsSelected, ServletType.MAIN, lang)
                SideBar.createRight(page, catalog, selectedNodeType, diagramType, selectedTransferMode, tagsSelected, ServletType.MAIN, lang)

                div(class:"main") {
                    //Common.colorPanel(page, catalog, null, diagramType, tagsSelected, true)
                    //Common.tagPanel(page, selectedNodeType, selectedTransferMode, diagramType, tagsSelected)

                    log.debug("Selected tags bitmask: " + Tag.bits(tagsSelected))
                    log.info("Selected transferMode: " + selectedTransferMode)

                    DataEntity.baseEntities().each { DataEntity entity ->
                        String refPath =
                                checkAndCreateEntityDiagram(context.dataCatalog,
                                        entity,
                                        selectedNodeType,
                                        selectedTransferMode,
                                        diagramType,
                                        tagsSelected,
                                        lang)
                        div {
                            img('class':"entityGraphic", 'id': "img_${entity.name()}", 'src': refPath)
                        }
                    }

                    form('method': "post") {
                        p {
                            table {
                                tbody {
                                    tr {
                                        td(get("frontend.allAttributes"))
                                        td {
                                            select('id': "itemSelector",
                                                    'name': FrontendConstants.KEY_ITEM_NAME,
                                                    'onchange': "selectItem(allItems, entities);") {
                                                option('id': "newItemOpt",
                                                        'label': get("frontend.option.new"),
                                                        'value': 'addItem')
                                                selectedItems.each {
                                                    option('label': it.getDescription(lang), 'value': it.name)
                                                }
                                            }
                                        }
                                    }
                                    tr {
                                        td { label('for': "dataItemName", get("frontend.addItemNameLabel")) }
                                        td {
                                            input('id': "dataItemName",
                                                    'name': FrontendConstants.KEY_ITEM_NAME_TEXT_FIELD,
                                                    'type': "text")
                                        }
                                    }
                                    tr {
                                        td {
                                            label('for': FrontendConstants.KEY_ITEM_DESCRIPTION_DE, FrontendConstants.LANG_DE)
                                        }
                                        td {
                                            input('id': FrontendConstants.KEY_ITEM_DESCRIPTION_DE,
                                                    'name': FrontendConstants.KEY_ITEM_DESCRIPTION_DE,
                                                    'type': "text")
                                        }
                                    }
                                    tr {
                                        td {
                                            label('for': FrontendConstants.KEY_ITEM_DESCRIPTION_EN, FrontendConstants.LANG_EN)
                                        }
                                        td {
                                            input('id': FrontendConstants.KEY_ITEM_DESCRIPTION_EN,
                                                    'name': FrontendConstants.KEY_ITEM_DESCRIPTION_EN,
                                                    'type': "text")
                                        }
                                    }
                                    DataEntity.values().each { DataEntity entity ->
                                        tr {
                                            td {
                                                label('for': checkBoxName(entity), entity.getDescription(lang))
                                            }
                                            td {
                                                input('id': checkBoxName(entity),
                                                        'name': checkBoxName(entity),
                                                        'type': "checkbox")
                                            }
                                        }
                                    }
                                }
                            }
                            input('id': FrontendConstants.KEY_LANG,
                                    'name': FrontendConstants.KEY_LANG,
                                    'type': "hidden",
                                    'value': lang)
                            input('id': FrontendConstants.KEY_FILTER_NAME,
                                    'name': FrontendConstants.KEY_FILTER_NAME,
                                    'type': "hidden",
                                    'value': filter)
                            p {
                                button('type': "submit", get("frontend.button.submit"))
                            }
                            if (exception) {
                                div('class': "error") {
                                    p(get("frontend.error.label"))
                                    p(exception.getMessage())
                                }
                            }
                        }
                        script("selectItem(allItems); radioSelect(\'${filter}\');")
                    }
                }
            }
        }
    }

    final static checkBoxName(DataEntity entity) {
        return "CB_${entity.name()}"
    }
}
