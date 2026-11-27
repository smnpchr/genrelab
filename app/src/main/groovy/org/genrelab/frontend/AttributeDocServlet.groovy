package org.genrelab.frontend

import org.genrelab.model.DataCatalog
import org.genrelab.model.DataEntity
import org.genrelab.model.DataItem
import org.genrelab.model.Tag
import org.genrelab.util.JSHelpers
import groovy.util.logging.Slf4j
import groovy.xml.MarkupBuilder

import javax.servlet.ServletException
import javax.servlet.http.HttpServlet
import javax.servlet.http.HttpServletRequest
import javax.servlet.http.HttpServletResponse

import static org.genrelab.AppContext.getContext
import static org.genrelab.frontend.Common.includeIconButtons
import static org.genrelab.util.MessageResources.get

@Slf4j
class AttributeDocServlet extends HttpServlet {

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
        SideBar sideBar = new SideBar()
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
                sideBar.createLeft(page, catalog, null, null, null, selectedTags, ServletType.TAG)
                div(class: "main") {
                    try {
                        DataEntity.values().each { DataEntity entity ->
                            fieldset {
                                legend(entity.getDescription(Locale.GERMAN))
                                catalog.itemsByEntity(entity, selectedTags).each { DataItem item ->
                                    p(item.getDescription(lang))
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
}
