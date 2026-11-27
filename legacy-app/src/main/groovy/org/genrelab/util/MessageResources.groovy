package org.genrelab.util

import org.genrelab.AppContext
import groovy.util.logging.Slf4j;
import java.text.MessageFormat

import static org.genrelab.AppContext.getContext

/**
 * This class handles the internationalisation of message. Supported languages are German and English. If an unsupported
 * locale found, the default locale is English. Use: MessageResources.get("key");
 */
@Slf4j
final class MessageResources implements Serializable {

  /**
   * 
   */
  private final Class<?> cls
  private transient ResourceBundle bundle
  private static MessageResources messages = new MessageResources(MessageResources.class)
  private static Map<String,Properties> fallbackProperties = [:]

  /**
   * Gets the message for the given key
   * @param key the key to get the message
   * @return the message
   */
  static String get(String key, Locale locale = Locale.getDefault()) {
      return messages.getMessage(key, locale) ?: key
  }

  /**
   * Gets the message for the given key and arguments
   * @param key the key to get the message
   * @param args the arguments to set
   * @return the message
   */
  static String get(final String key, Locale locale = Locale.getDefault(), Object... args) {
    return messages.getMessage(key, locale, args)
  }

  /**
   * Creates an instance of this
   * @param cls the class to get the message resource file for
   */
  private MessageResources(Class<?> cls) {
    this.cls = cls
  }

  /**
   * Gets the message for the given key
   * @param key the key to get the message
   * @return the message
   */
  private String getMessage(final String key, Locale locale = Locale.getDefault()) {
    try {
      bundle = getBundle(cls, locale)
    }
    catch(MissingResourceException ex) {
      if (!locale) {
        locale = Locale.getDefault()
      }

      if(!fallbackProperties[locale.language]) {
        log.info("Loading '${context.resourcePath}/org.genrelab.util/messages_${locale.language}.properties'")
        fallbackProperties[locale.language] = new Properties()
        new File("${context.resourcePath}/org.genrelab.util/messages_${locale.language}.properties").withInputStream {
          fallbackProperties[locale.language].load(it)
        }
      }
      return fallbackProperties[locale.language].get(key)
    }

    return bundle.getString(key)
  }

  /**
   * Gets the message for the given key and arguments
   * @param key the key to get the message
   * @param args the arguments to set
   * @return the message
   */
  private String getMessage(final String key, Locale locale = Locale.getDefault(), Object... args) {
    return MessageFormat.format(get(key, locale), args)
  }

  /**
   * Gets the messages resource name of file in package of given class
   * @param cls the class
   * @return the name of messages resource
   */
  private static String getBundleName(Class<?> cls) {
    return cls.getPackage().getName() + ".messages"
  }

  /**
   * Gets the messages resource in package of given class
   * @param cls the class
   * @param locale the locale
   * @return the name of messages resource
   */
  private static ResourceBundle getBundle(Class<?> cls, Locale locale) {
    return ResourceBundle.getBundle(getBundleName(cls), locale)
  }
}
