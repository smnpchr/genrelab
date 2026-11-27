package org.genrelab.util

import groovy.util.logging.Slf4j

import javax.servlet.http.HttpServletRequest

import static org.genrelab.util.UnescapeHTML.unescapeHTML

@Slf4j
class QueryStringParser {

    static Properties getQueryProperties(String queryString) {

        if (!queryString) {
            return null
        }

        Properties queryProperties = new Properties()
        log.info("queryString: ${queryString}")
        queryString.tokenize("&").each { String queryPair ->
            List<String> keyValue = queryPair.tokenize("=")
            if (keyValue.size() != 2) {
                throw new InvalidPropertiesFormatException("Invalid key value pair: ${queryPair}")
            }
            queryProperties.setProperty(keyValue.get(0), keyValue.get(1))
        }

        return queryProperties
    }

    static Properties getEscapedPostProperties(HttpServletRequest request) {

        StringBuilder reqBuilder = new StringBuilder()
        request.reader.with {
            reqBuilder.append(unescapeHTML(it.readLine() ?: ""))
        }
        return getQueryProperties(reqBuilder.toString())
    }

    static Properties getEscapedGetProperties(HttpServletRequest request) {

        StringBuilder reqBuilder = new StringBuilder()
        reqBuilder.append(unescapeHTML(request.getQueryString() ?: ""))

        return getQueryProperties(reqBuilder.toString())
    }
}
