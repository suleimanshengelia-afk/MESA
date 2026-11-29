package com.shenselstudio.mesa.utils

/**
 * Утилиты для распознавания ссылок в тексте сообщений.
 *
 * Поддерживает:
 *   - https://shensel.com
 *   - http://www.shensel.com/path?q=1#hash
 *   - shensel.com
 *   - shensel.com/path
 *   - www.shensel.com
 */
object UrlUtils {

    /**
     * Регэксп ловит домены с 2+ сегментами и TLD из 2+ букв,
     * с опциональной схемой (http/https) и префиксом www.
     * Путь/query/fragment — опционально, с запретом типичной хвостовой пунктуации.
     *
     * Не ловит:
     *   - 5.5, 192.168.1.1 (последний сегмент не буквы)
     *   - I have 5.5 apples — нечего матчить
     */
    val URL_REGEX = Regex(
        "(?:(?:https?://)?(?:www\\.)?)" +
            "[a-zA-Z0-9\\-]+" +
            "(?:\\.[a-zA-Z0-9\\-]+)*" +
            "\\.[a-zA-Z]{2,}" +
            "(?::\\d{1,5})?" +
            "(?:/[^\\s.,;:!?)\\]}>]*)?" +
            "(?:\\?[^\\s.,;:!?)\\]}>]*)?" +
            "(?:#[^\\s.,;:!?)\\]}>]*)?",
        RegexOption.IGNORE_CASE
    )

    /**
     * Приводит URL к виду со схемой https://.
     */
    fun normalize(url: String): String {
        val trimmed = url.trim()
        if (trimmed.isEmpty()) return trimmed
        return if (trimmed.startsWith("http://", ignoreCase = true) ||
            trimmed.startsWith("https://", ignoreCase = true)
        ) trimmed
        else "https://$trimmed"
    }

    /**
     * Возвращает первую найденную ссылку (в исходном виде, без нормализации).
     */
    fun findFirst(text: String): String? = URL_REGEX.find(text)?.value
}