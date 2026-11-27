package org.genrelab.frontend

import groovy.util.logging.Slf4j
import org.eclipse.jetty.ee8.servlet.ServletContextHandler
import org.eclipse.jetty.ee8.servlet.ServletHolder
import org.eclipse.jetty.server.Connector
import org.eclipse.jetty.server.Server
import org.eclipse.jetty.server.ServerConnector

import static org.genrelab.AppContext.getContext

@Slf4j
class DocGenWebContainer {

    Server webServer
    ServletHolder servletHolder

    DocGenWebContainer() {
        webServer = new Server()
        Connector connector = new ServerConnector(webServer)
        connector.setHost(context.webContainerHost)
        connector.setPort(context.webContainerPort as int)
        webServer.addConnector(connector)


        ServletContextHandler servletContext = new ServletContextHandler()
        servletContext.setContextPath("/")

        webServer.setHandler(servletContext)
        servletHolder = servletContext.addServlet(DocGenServlet.class, "/doc-gen/index")
        servletHolder = servletContext.addServlet(ResourceServlet.class, "/doc-gen/res/*")
        servletHolder = servletContext.addServlet(DataNodeServlet.class, "/doc-gen/node")
        servletHolder = servletContext.addServlet(TagServlet.class, "/doc-gen/tag")
        servletHolder = servletContext.addServlet(AttributeDocServlet.class, "/doc-gen/doc")

    }

    void start() {
        log.debug("Starting doc-gen web container")
        webServer.start()
    }

    void stop() {
        webServer.stop()
    }
}
