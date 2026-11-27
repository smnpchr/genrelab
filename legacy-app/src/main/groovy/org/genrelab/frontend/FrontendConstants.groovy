package org.genrelab.frontend

interface FrontendConstants {

    public static String CONTENT_TYPE_TEXT_HTML = "text/html"
    public static String CONTENT_TYPE_TEXT_CSS = "text/css"
    public static String CONTENT_TYPE_APP_JS = "application/javascript"
    public static String CONTENT_TYPE_IMG_SVG = "image/svg+xml"
    public static String CONTENT_TYPE_UNKNOWN = "text/plain"

    public static String KEY_FILTER_NAME = "entityFilter"
    public static String KEY_ITEM_NAME = "itemName"
    public static String KEY_DATA_NODE_TYPE = "dataNodeType"
    public static String KEY_TRANSFER_MODE = "transferMode"
    public static String KEY_DIAGRAM_TYPE = "diagramType"
    public static String KEY_ITEM_NAME_TEXT_FIELD = "itemNameTextField"
    public static String KEY_ITEM_DESCRIPTION_DE = "desc_de"
    public static String KEY_ITEM_DESCRIPTION_EN = "desc_en"
    public static String KEY_ITEM_ENTITY_CHECKBOX_PATIENT = "entity_patient"
    public static String KEY_ITEM_ENTITY_CHECKBOX_PRIMARY_SAMPLE = "entity_primary_sample"
    public static String KEY_ITEM_ENTITY_CHECKBOX_ALIQUOT = "entity_aliquot"
    public static String KEY_ITEM_ENTITY_CHECKBOX_EPISODE = "entity_episode"

    public static String FILTER_CHECKBOX_PREFIX = "CB_"

    public static String KEY_FILTER_ENTITY_CHECKBOX_PATIENT = "filter_patient"
    public static String KEY_FILTER_ENTITY_CHECKBOX_PRIMARY_SAMPLE = "filter_primary_sample"
    public static String KEY_FILTER_ENTITY_CHECKBOX_ALIQUOT = "filter_aliquot"
    public static String KEY_FILTER_ENTITY_CHECKBOX_EPISODE = "filter_episode"
    public static String KEY_FILTER_ENTITY_CHECKBOX_OFF = "filter_off"

    public String KEY_LANG = "lang"

    public static String LANG_DE = Locale.GERMAN.language
    public static String LANG_EN = Locale.ENGLISH.language

    public static String KEY_MAIN_PAGE_COLOR = "LightSteelBlue"
    public static String KEY_SELECTED_BG_COLOR = "GhostWhite"

    final static String KEY_MAIN_PAGE_START = "frontend.mainTitle"
    final static KEY_LAB_PROFILES = "LAB_PROFILES"

    final static KEY_SELECT = "SELECT"
    final static KEY_DESELECT = "DESELECT"

    final static String TAG_SELECTION_PREFIX = "TagSelection"
    final static String QUERY_DELIMITER_ESCAPED = "%23"
    final static String GRAPHIC_OUT_NODE_PREFIX = "GraphicOutNode"
}