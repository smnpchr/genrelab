package org.genrelab.frontend


import org.genrelab.model.DataCatalog
import org.genrelab.model.DataItem
import org.genrelab.util.QueryStringParser
import groovy.xml.MarkupBuilder

import javax.servlet.ServletException
import javax.servlet.http.HttpServlet
import javax.servlet.http.HttpServletRequest
import javax.servlet.http.HttpServletResponse
import org.genrelab.util.MessageResources

import static org.genrelab.AppContext.getContext

class DataItemDocServlet extends HttpServlet {


    DataCatalog data;

    @Override
    void init() {
        data = context.dataCatalog
    }

    @Override
    protected void doGet(HttpServletRequest request,
                         HttpServletResponse response) throws ServletException, IOException {
        response.setContentType(FrontendConstants.CONTENT_TYPE_TEXT_HTML)

        PrintWriter out = response.getWriter()

        response.setContentType(FrontendConstants.CONTENT_TYPE_TEXT_HTML);
        MarkupBuilder page = new MarkupBuilder(out)

        page.html {
            head {
                title(MessageResources.get("frontend.editDataItemTitle"))
                link('rel':"stylesheet", 'href':"res/css/frontend_style.css")
            }
            body {
                try {
                    Properties queryProperties = QueryStringParser.getQueryProperties(request.queryString)

                    String dataItemName = queryProperties.get(FrontendConstants.KEY_ITEM_NAME)
                    if (!dataItemName) {
                        throw new NullPointerException("No data item specified")
                    }

                    DataItem item = data.getDataItem(dataItemName)

                    h1(String.format(
                            MessageResources.get("frontend.editDataHeadline"), MessageResources.get(item.name)))

                } catch (Exception e){
                    h1("Error")
                    p(e.getMessage())
                }
            }
        }
    }
}
