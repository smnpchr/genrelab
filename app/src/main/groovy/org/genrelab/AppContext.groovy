package org.genrelab

import org.genrelab.generator.Generator
import org.genrelab.generator.JsonGenerator
import org.genrelab.generator.MindMapGenerator
import org.genrelab.generator.WbsGenerator
import org.genrelab.model.DataCatalog
import org.genrelab.model.DiagramType
import groovy.json.JsonSlurper
import groovy.util.logging.Slf4j

@Slf4j
class AppContext {

    static AppContext singleton

    DataCatalog dataCatalog
    Properties contextProperties

    String resPath
    String metaDataFilePath
    Map<DiagramType, Generator> generators

    private AppContext(Mode mode) {
        metaDataFilePath = "${resourcePath}/metaData.json"
        generators = [
                (DiagramType.JSON) : new JsonGenerator(),
                (DiagramType.MINDMAP) : new MindMapGenerator(),
                (DiagramType.WBS) : new WbsGenerator()
        ]
        loadProperties(mode)
        log.trace("Context properties: ${contextProperties}")
    }

    void loadProperties(Mode mode) {
        contextProperties = new Properties()
        contextProperties.load(new FileReader(
                "${getResourcePath()}${File.separator}context.${mode}.properties"))
    }

    static AppContext getContext(Mode mode = Mode.PROD) {
        if (!singleton) {
            singleton = new AppContext(mode)
        }
        return singleton
    }

    void reloadMetaData(String path = metaDataFilePath) {

        File inFile = new File(path)
        log.info("Using '${path}'")

        JsonSlurper jsonSlurper = new JsonSlurper()

        def dataRaw = jsonSlurper.parse(inFile) as DataCatalog
        dataCatalog = DataCatalog.fromParseObject(dataRaw)
    }

    void deleteSvgResources() {
        File svgDir = new File("${resourcePath}/svg")
        if (!svgDir.exists() || !svgDir.isDirectory()) {
            return
        }

        svgDir.listFiles((FileFilter) (file) -> file.isDirectory()).each { File diagramDir ->
            diagramDir.listFiles().each {it.delete() }
        }
    }

    void storeAndClear() {
        dataCatalog.storeJson()
        deleteSvgResources()
    }

    String getResourcePath() {
        if (!resPath) {
            String classPath = System.properties[ "java.class.path" ] as String
            def classPathEntries = classPath.tokenize(File.pathSeparator)

            resPath = classPathEntries.find {it.contains("resources/main") } ?:
                    classPathEntries.find {it.contains("/lib/") }?.replaceAll("/lib/.*", "") +
                            "/resources"
        }
        log.trace("Resource path: ${resPath}")

        return resPath
    }

    Collection<Generator> allGenerators() {
        return generators.values()
    }

    Generator generatorByType(DiagramType diagramType) {
        return generators[diagramType]
    }

    String propertyMissing(String name) {
        return contextProperties.get(name)
    }

    static enum Mode {
        DEV, PROD

        String toString() {
            return name().toLowerCase()
        }

        static Mode of(String name) {
            return valueOf(name.toUpperCase())
        }
    }
}
