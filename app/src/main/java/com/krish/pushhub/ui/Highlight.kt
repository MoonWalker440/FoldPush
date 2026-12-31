package com.krish.pushhub.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle

/** Colours for the code viewer. */
class CodeColors(val keyword: Color, val string: Color, val comment: Color, val number: Color) {
    companion object {
        val Dark = CodeColors(Color(0xFFFF7B72), Color(0xFFA5D6FF), Color(0xFF8B949E), Color(0xFF79C0FF))
        val Light = CodeColors(Color(0xFFCF222E), Color(0xFF0A3069), Color(0xFF6E7781), Color(0xFF0550AE))
    }
}

private val KEYWORDS = (
    "abstract as async await break case catch class const continue data def default defer del do elif else enum " +
        "except export extends extern false final finally fn for from fun func function go if impl implements import in " +
        "interface is lambda let match mod module new nil none null object of open operator override package pass " +
        "private protected pub public raise return sealed self static struct super switch this throw trait true try " +
        "type typealias typeof union unsafe use val var void when where while with yield"
    ).split(' ')

private val KEYWORD_RE = "\\b(?:${KEYWORDS.joinToString("|")})\\b"
private const val STRING_RE = "\"(?:\\\\.|[^\"\\\\\\n])*\"|'(?:\\\\.|[^'\\\\\\n])*'"
private const val NUMBER_RE = "\\b\\d+(?:\\.\\d+)?\\b"

private val HASH_EXT = setOf("py", "sh", "bash", "zsh", "yml", "yaml", "toml", "rb", "properties", "conf", "ini", "gitignore", "mk", "r", "pl", "dockerfile", "txt")
private val DASH_EXT = setOf("sql", "lua", "hs")
private val MARKUP_EXT = setOf("html", "htm", "xml", "svg", "xhtml")
private val JSON_EXT = setOf("json")
private val PLAIN_EXT = setOf("txt", "log", "csv", "md", "markdown")

private val cache = HashMap<String, Regex>()

private fun regexFor(ext: String): Regex = synchronized(cache) {
    cache.getOrPut(
        when {
            ext in HASH_EXT -> "hash"
            ext in DASH_EXT -> "dash"
            ext in MARKUP_EXT -> "markup"
            ext in JSON_EXT -> "json"
            else -> "c"
        },
    ) {
        val comment = when {
            ext in HASH_EXT -> "#[^\\n]*"
            ext in DASH_EXT -> "--[^\\n]*|/\\*[\\s\\S]*?\\*/"
            ext in MARKUP_EXT -> "<!--[\\s\\S]*?-->"
            ext in JSON_EXT -> null
            else -> "//[^\\n]*|/\\*[\\s\\S]*?\\*/"
        }
        val tag = if (ext in MARKUP_EXT) "</?[A-Za-z][\\w:.-]*" else null
        val parts = listOfNotNull(
            comment?.let { "(?<c>$it)" },
            "(?<s>$STRING_RE)",
            tag?.let { "(?<k>$it)" },
            if (tag == null) "(?<k>$KEYWORD_RE)" else null,
            "(?<n>$NUMBER_RE)",
        )
        Regex(parts.joinToString("|"))
    }
}

/** A small, forgiving highlighter. It tints comments, strings, numbers and common keywords for most languages. */
fun highlight(text: String, ext: String, colors: CodeColors): AnnotatedString {
    val e = ext.lowercase()
    if (e in PLAIN_EXT || text.length > 200_000) return AnnotatedString(text)
    val re = regexFor(e)
    return buildAnnotatedString {
        append(text)
        for (m in re.findAll(text)) {
            val style = when {
                m.has("c") -> SpanStyle(color = colors.comment, fontStyle = FontStyle.Italic)
                m.has("s") -> SpanStyle(color = colors.string)
                m.has("k") -> SpanStyle(color = colors.keyword)
                else -> SpanStyle(color = colors.number)
            }
            addStyle(style, m.range.first, m.range.last + 1)
        }
    }
}

/** True when the named group took part in this match. Groups that aren't in the pattern count as no. */
private fun MatchResult.has(name: String): Boolean = try {
    groups[name] != null
} catch (e: IllegalArgumentException) {
    false
}
