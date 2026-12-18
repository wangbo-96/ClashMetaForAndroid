package com.github.kr328.clash.common.util

private const val REDACTED_PLACEHOLDER = "***"

// 匹配文本中的 URL（scheme://...），遇到空白、引号或括号分隔符时停止
private val URL_REGEX = Regex("""[a-zA-Z][a-zA-Z0-9+.-]*://[^\s"'<>()\[\]{}]+""")

// 匹配 age 私钥（Bech32 编码）
private val AGE_SECRET_KEY_REGEX = Regex("""AGE-SECRET-KEY-[A-Za-z0-9]+""", RegexOption.IGNORE_CASE)

// 匹配 HTTP Authorization / Proxy-Authorization 凭据头
private val AUTHORIZATION_HEADER_REGEX = Regex(
    """(?i)(["']?(?:proxy-)?authorization["']?\s*[:=]\s*["']?(?:(?:bearer|basic|token|digest)\s+)?)([^\s,;'"}\])>]+)"""
)

// 匹配独立出现的 Bearer Token（避免误伤普通英文短语，要求令牌长度至少 8 位）
private val BEARER_TOKEN_REGEX = Regex("""(?i)\b(bearer\s+)([A-Za-z0-9._~+/=-]{8,})""")

// 匹配带引号的敏感键值片段（如 "password": "xxx"、secret="xxx"）
private val QUOTED_CREDENTIAL_REGEX = Regex(
    """(?i)(["']?(?:[a-z0-9_-]*(?:secret(?:[-_]?key)?|password|passwd|pwd|token|api[-_]?key|private[-_]?key))["']?\s*[:=]\s*)(["'])([^"'\r\n]+)\2"""
)

// 匹配不带引号的敏感键值片段（如 password=xxx、secret: xxx、ageSecretKey=xxx）
private val UNQUOTED_CREDENTIAL_REGEX = Regex(
    """(?i)(["']?(?:[a-z0-9_-]*(?:secret(?:[-_]?key)?|password|passwd|pwd|token|api[-_]?key|private[-_]?key))["']?\s*[:=]\s*)([^\s&,;'"}\])>]+)"""
)

/**
 * 对错误消息、通知文本、日志与崩溃报告中的敏感信息进行统一脱敏。
 *
 * 处理范围：
 * 1. URL 中的 userinfo（如 user:pass@）与 query 参数值（保留参数名，参数值替换为 ***）；
 * 2. age 私钥（AGE-SECRET-KEY-...）；
 * 3. 常见的 Authorization / Bearer / secret / password / token / api_key 等凭据片段。
 *
 * 不包含敏感信息的普通文本将原样返回。
 */
fun redactSensitiveText(text: String): String {
    if (text.isEmpty()) {
        return text
    }

    val urlMatches = URL_REGEX.findAll(text).toList()
    if (urlMatches.isEmpty()) {
        return redactNonUrlCredentials(text)
    }

    // 将 URL 片段与普通文本分段处理，避免非 URL 的键值正则误吞 URL 中的 & 或 #fragment
    val builder = StringBuilder(text.length)
    var cursor = 0
    for (match in urlMatches) {
        if (match.range.first > cursor) {
            builder.append(redactNonUrlCredentials(text.substring(cursor, match.range.first)))
        }
        builder.append(redactUrlMatch(match.value))
        cursor = match.range.last + 1
    }
    if (cursor < text.length) {
        builder.append(redactNonUrlCredentials(text.substring(cursor)))
    }

    return builder.toString()
}

/**
 * 对非 URL 普通文本中的私钥、Authorization 凭据头及敏感键值进行脱敏。
 */
private fun redactNonUrlCredentials(text: String): String {
    if (text.isEmpty()) {
        return text
    }

    var result = AGE_SECRET_KEY_REGEX.replace(text, "AGE-SECRET-KEY-$REDACTED_PLACEHOLDER")
    result = AUTHORIZATION_HEADER_REGEX.replace(result) { match ->
        "${match.groupValues[1]}$REDACTED_PLACEHOLDER"
    }
    result = BEARER_TOKEN_REGEX.replace(result) { match ->
        "${match.groupValues[1]}$REDACTED_PLACEHOLDER"
    }
    result = QUOTED_CREDENTIAL_REGEX.replace(result) { match ->
        val prefix = match.groupValues[1]
        val quote = match.groupValues[2]
        "$prefix$quote$REDACTED_PLACEHOLDER$quote"
    }
    result = UNQUOTED_CREDENTIAL_REGEX.replace(result) { match ->
        val prefix = match.groupValues[1]
        val value = match.groupValues[2]
        if (value == REDACTED_PLACEHOLDER || value.equals("null", ignoreCase = true)) {
            match.value
        } else {
            "$prefix$REDACTED_PLACEHOLDER"
        }
    }

    return result
}

/**
 * 对匹配到的单段 URL 执行脱敏，保留结尾可能紧跟的句子标点（如逗号、句号、冒号、分号）。
 */
private fun redactUrlMatch(rawMatch: String): String {
    var endIndex = rawMatch.length
    while (endIndex > 0 && rawMatch[endIndex - 1] in ",;.:") {
        endIndex--
    }

    val coreUrl = rawMatch.substring(0, endIndex)
    val trailingPunctuation = rawMatch.substring(endIndex)
    return redactSingleUrl(coreUrl) + trailingPunctuation
}

/**
 * 脱敏单个 URL 的 userinfo 与 query 参数值，保留 scheme、host、path 与 fragment 结构。
 */
private fun redactSingleUrl(url: String): String {
    val schemeIndex = url.indexOf("://")
    if (schemeIndex < 0) {
        return redactNonUrlCredentials(url)
    }

    val schemePrefix = url.substring(0, schemeIndex + 3)
    val remainder = url.substring(schemeIndex + 3)

    val fragmentIndex = remainder.indexOf('#')
    val beforeFragment = if (fragmentIndex >= 0) remainder.substring(0, fragmentIndex) else remainder
    val fragmentPart = if (fragmentIndex >= 0) {
        "#" + redactNonUrlCredentials(remainder.substring(fragmentIndex + 1))
    } else {
        ""
    }

    val queryIndex = beforeFragment.indexOf('?')
    val authorityAndPath = if (queryIndex >= 0) beforeFragment.substring(0, queryIndex) else beforeFragment
    val query = if (queryIndex >= 0) beforeFragment.substring(queryIndex + 1) else null

    val pathStart = authorityAndPath.indexOf('/')
    val authority = if (pathStart >= 0) authorityAndPath.substring(0, pathStart) else authorityAndPath
    val rawPath = if (pathStart >= 0) authorityAndPath.substring(pathStart) else ""
    val safePath = AGE_SECRET_KEY_REGEX.replace(rawPath, "AGE-SECRET-KEY-$REDACTED_PLACEHOLDER")

    val atIndex = authority.lastIndexOf('@')
    val safeAuthority = if (atIndex >= 0) {
        "$REDACTED_PLACEHOLDER@${authority.substring(atIndex + 1)}"
    } else {
        authority
    }

    val safeQueryPart = if (query == null) {
        ""
    } else {
        "?${redactQueryString(query)}"
    }

    return "$schemePrefix$safeAuthority$safePath$safeQueryPart$fragmentPart"
}

/**
 * 对 URL 查询字符串按 & 拆分并遮罩各参数值；没有等号的裸参数直接整体遮罩。
 */
private fun redactQueryString(query: String): String {
    if (query.isEmpty()) {
        return query
    }

    return query.split('&').joinToString("&") { part ->
        if (part.isEmpty()) {
            return@joinToString ""
        }

        val eqIndex = part.indexOf('=')
        if (eqIndex < 0) {
            return@joinToString REDACTED_PLACEHOLDER
        }

        val key = part.substring(0, eqIndex)
        val value = part.substring(eqIndex + 1)
        if (value.isEmpty()) {
            "$key="
        } else {
            "$key=$REDACTED_PLACEHOLDER"
        }
    }
}
