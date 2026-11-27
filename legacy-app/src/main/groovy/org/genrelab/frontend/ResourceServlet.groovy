package org.genrelab.frontend

import org.genrelab.AppContext
import groovy.util.logging.Slf4j

import javax.servlet.ServletException
import javax.servlet.http.HttpServlet
import javax.servlet.http.HttpServletRequest
import javax.servlet.http.HttpServletResponse

@Slf4j
class ResourceServlet extends HttpServlet {

    private static String loadResource(String resName) {
        StringBuilder stringBuilder = new StringBuilder()

        try {
            new File("${AppContext.context.resourcePath}${resName}").withReader {
                it.eachLine { String line ->
                    stringBuilder.append(line)
                }
            }
            return stringBuilder.toString()
        } catch (IOException ioe) {
            return "Exception occurred: ${ioe.toString()}"
        }
    }

    static String getMimeType(String resName) {
        if (resName.startsWith("/css")) {
            return FrontendConstants.CONTENT_TYPE_TEXT_CSS
        }

        if (resName.startsWith("/js")) {
            return FrontendConstants.CONTENT_TYPE_APP_JS
        }

        if(resName.startsWith("/svg")) {
            return FrontendConstants.CONTENT_TYPE_IMG_SVG
        }

        return FrontendConstants.CONTENT_TYPE_UNKNOWN
    }

    void doGet(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {

        response.setContentType(getMimeType(request.pathInfo))
        response.getWriter().print(loadResource(request.pathInfo))
    }
}
