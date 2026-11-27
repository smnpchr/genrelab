package org.genrelab.frontend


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

import static org.genrelab.AppContext.getContext
import static Common.*
import static org.genrelab.util.MessageResources.get

@Slf4j
class TagServlet extends HttpServlet {

    @Override
    protected void doPost(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {

        RequestProperties postReqProps = RequestProperties.fromPostRequest(request)
        log.info("Post request: ${postReqProps}")

        DataCatalog catalog = context.dataCatalog
        assert catalog

        Set<Tag> selectedTags = postReqProps.getSelectedTags()
        Set<DataItem> selectedItems = postReqProps.getSelectedDataItems(catalog)

        log.info("[POST] selectedItems: ${selectedItems}")

        //Update data catalog according to selection
         catalog.items.each { DataItem item ->
            item.updateTags(selectedTags, selectedItems.contains(item))
        }
        context.storeAndClear()

        log.info("[POST] Selected Tags: ${selectedTags}")

        sendResponse(selectedTags, postReqProps.getLang(),  response)
    }

    @Override
    protected void doGet(HttpServletRequest request,
                         HttpServletResponse response) throws ServletException, IOException {

        RequestProperties getReqProps = RequestProperties.fromGetRequest(request)
        log.info("queryProperties: ${getReqProps}")

        Set<Tag> selectedTags = getReqProps.getSelectedTags()

        log.info("[GET] Selected Tags: ${selectedTags}")

        sendResponse(selectedTags, getReqProps.getLang(), response)
    }

    private static void sendResponse(Set<Tag> selectedTags = [],
                                     String lang,
                                     HttpServletResponse response) throws ServletException, IOException {
        response.setContentType(FrontendConstants.CONTENT_TYPE_TEXT_HTML)

        PrintWriter out = response.getWriter()

        response.setContentType(FrontendConstants.CONTENT_TYPE_TEXT_HTML)
        MarkupBuilder page = new MarkupBuilder(out)

        DataCatalog catalog = context.dataCatalog
        assert catalog

        LinkedList<DataItem> allItems = catalog.items
        Locale locale = Locale.forLanguageTag(lang)

        log.info("Locale ${locale}")

        page.html {
            head {
                title(get("frontend.labelTagTitle"))
                link('rel': "stylesheet", 'href': "res/css/frontend_style.css")
                script('src': "res/js/_doc.js")
                script("var allItems = ${JSHelpers.generateItemsDescMap(allItems)};")
                includeIconButtons(page)
            }
            body {
                EntityBar.create(page, lang, entity -> "#cfs_${entity.name()}",
                        entity -> "#cfs_${entity.name()}",
                        "field_PATIENT")
                SideBar.createLeft(page, catalog, null, null, null, selectedTags, ServletType.TAG)
                SideBar.createRight(page, catalog, null, null, null, selectedTags, ServletType.TAG)
                div(class: "main") {
                    try {
                        if (selectedTags) {
                            form('method': "post") {

                                DataNode.Type.values().each { DataNode.Type type ->
                                    hiddenTagSelection(page, selectedTags)
                                }

                                DataEntity.values().each { DataEntity entity ->
                                    div ('id':"cfs_${entity.name()}", 'class':"checkFieldSection") {
                                        fieldset('id': "field_${entity.name()}") {
                                            legend(entity.getDescription(Locale.GERMAN))
                                            catalog.itemsByEntity(entity).each { DataItem item ->
                                                itemCheckBox(page, item, entity, item.tags.containsAll(selectedTags))
                                            }
                                        }
                                    }
                                }
                                p {
                                    button('type': "submit", get("frontend.button.submit"))
                                }
                            }
                        } else {
                            p ('class':"warning") {
                                i ( 'class':"fa fa-warning", "")
                            }
                            p ('class':"warning", get("tagServlet.message.noTagsSelected", locale))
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
}
