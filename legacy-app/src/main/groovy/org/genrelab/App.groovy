package org.genrelab

import org.genrelab.frontend.DocGenWebContainer

class App {

    final static String LOGBACK_FILE_SYS_PROP = "logback.configurationFile"
    final static String LOGBACK_FILE_DEV_PATH = "build/resources/main/logback-debug.xml"

    static void main(String[] args) {

        AppContext context
        AppContext.Mode mode = AppContext.Mode.PROD
        if (args.length > 0) {
            mode = AppContext.Mode.of(args[0])
            if (mode == AppContext.Mode.DEV) {
                System.setProperty(LOGBACK_FILE_SYS_PROP, LOGBACK_FILE_DEV_PATH)
            }
        }
        context = AppContext.getContext(mode)
        context.reloadMetaData()
        //context.dataCatalog.rebuildResources()

        DocGenWebContainer container = new DocGenWebContainer()
        container.start()
    }
}
