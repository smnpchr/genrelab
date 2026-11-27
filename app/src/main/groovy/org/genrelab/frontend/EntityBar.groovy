package org.genrelab.frontend

import org.genrelab.model.DataEntity
import groovy.xml.MarkupBuilder
import java.util.function.Function

import static org.genrelab.util.MessageResources.get

class EntityBar {

    static String create(MarkupBuilder page,
                         String lang,
                         Function<DataEntity, String> refBuilderRootEntities,
                         Function<DataEntity, String> refBuilder = refBuilderRootEntities,
                         String topAnchor = null) {
        return page.div('class': "topnav") {
            ul {
                if (topAnchor) {
                    li {
                        span('class': "navi") {
                            a('href': "${topAnchor}") {
                                i('class': "fa fa-arrow-up", 'style': "font-size:22px;", "")
                            }
                        }
                    }
                }
                DataEntity.values().each { DataEntity entity ->
                    if (!entity.parentReference) {
                        li {
                            span('class': "navi") {
                                a('href': "${refBuilderRootEntities.apply(entity)}", entity.getDescription(lang))
                            }
                        }
                    }
                }
                li {
                    span(id: 'entityBarDropdown', 'class': "navi",
                            get(FrontendConstants.KEY_LAB_PROFILES, Locale.forLanguageTag(lang))) {
                        span('class': "dropdown-content") {
                            DataEntity.values().each { DataEntity entity ->
                                if (entity.parentReference) {
                                    span('class': "navi") {
                                        a('href': "${refBuilder.apply(entity)}", entity.getDescription(lang))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
