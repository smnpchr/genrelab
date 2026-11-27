package org.genrelab.model


import org.genrelab.frontend.FrontendConstants

import static org.genrelab.AppContext.getContext

enum DataEntity {
    PATIENT("Patient", "Patient"),
    MASTER_SAMPLE("Stammprobe", "Master sample"),
    ALIQUOT("Aliquot", "Aliquot"),
    EPISODE("Episode", "Episode"),
    DIAGNOSIS("Diagnose", "Diagnosis"),
    CONSENT("Einwilligung", "Consent"),
    TUMOR("Tumor", "Tumor", DIAGNOSIS),
    HISTOLOGY("Histologie", "Histology", TUMOR),
    CLASSIFICATION("Klassifikation", "Classification", TUMOR),
    METASTASIS("Metastase", "Metastasis", TUMOR),
    SARS_COV_2_TESTING("SARS-CoV-2 Tests", "SARS-CoV-2 Tests", MASTER_SAMPLE)

    String descriptionGerman
    String descriptionEnglish
    List<DataEntity> parentReference
    Collection<Tag> tags

    DataEntity(String descriptionGerman,
               String descriptionEnglish,
               DataEntity parentReference) {
        this(descriptionGerman, descriptionEnglish, [parentReference])
    }

    DataEntity(String descriptionGerman,
               String descriptionEnglish,
               List<DataEntity> parentReference = []) {
        this.descriptionGerman = descriptionGerman
        this.descriptionEnglish = descriptionEnglish
        this.parentReference = parentReference
    }

    String getDescription(Locale locale) {
        switch (locale.language) {
            case Locale.GERMAN.language:
                return descriptionGerman
            case Locale.ENGLISH.language:
                return descriptionEnglish
            default:
                return name()
        }
    }

    String getDescription(String language) {
        switch (language) {
            case Locale.GERMAN.language:
                return descriptionGerman
            case Locale.ENGLISH.language:
                return descriptionEnglish
            default:
                return name()
        }
    }

    static DataEntity fromWebFormKey(String webFormKey) {

        if (!webFormKey) {
            return null
        }

        if (!webFormKey.startsWith(FrontendConstants.FILTER_CHECKBOX_PREFIX)) {
            return null
        }

        return valueOf(webFormKey.substring(FrontendConstants.FILTER_CHECKBOX_PREFIX.length()))
    }

    String toWebFormKey() {
        return "${FrontendConstants.FILTER_CHECKBOX_PREFIX}${name()}"
    }

    List<DataEntity> getReferencedEntities() {
        return values().findAll {(it.parentReference.contains(this)) }
    }

    List<DataEntity> getReferencedEntities(DataCatalog catalog, Collection<Tag> tagFilter) {
        return values().findAll {
            (it.parentReference.contains(this)) && !catalog.itemsByEntity(it, tagFilter).isEmpty()}
    }

    static List<DataEntity> baseEntities() {
        return values().findAll {!it.parentReference }
    }

    static List<String> names() {
        return values().collect {it.name() }
    }

    String imageResourcePath(
            DataNode.Type nodeType,
            DataNode.TransferMode transferMode,
            DiagramType diagramType,
            Collection<Tag> selectedTags,
            String lang) {

        return imagePath("res", nodeType, transferMode, diagramType, selectedTags, lang)
    }

    String imageGenPath(
            DataNode.Type nodeType,
            DataNode.TransferMode transferMode,
            DiagramType diagramType,
            Collection<Tag> selectedTags,
            String lang) {
        return imagePath(context.resourcePath, nodeType, transferMode, diagramType, selectedTags, lang)
    }

    String imagePath(
            String prefix,
            DataNode.Type nodeType,
            DataNode.TransferMode transferMode,
            DiagramType diagramType,
            Collection<Tag> selectedTags,
            String lang) {

        String nodeTypeFrag = nodeType ? "_${nodeType.name()}" : ""
        String transferModeFrag = transferMode ? "_${transferMode.name()}" : ""
        BigInteger tagBits = Tag.bits(selectedTags)

        return "${prefix}/svg/${diagramType.name().toLowerCase()}/${name()}${nodeTypeFrag}${transferModeFrag}_${tagBits}_${lang}.svg"
    }
}