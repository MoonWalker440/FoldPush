@file:OptIn(ExperimentalLayoutApi::class)

package com.krish.pushhub.ui

import androidx.compose.material.icons.filled.ContentCopy
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Spacer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.ClickableText
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.ImageLoader
import coil.compose.AsyncImage
import coil.decode.SvgDecoder

// ---- model -----------------------------------------------------------------

private data class MdImage(val alt: String, val url: String)

private sealed interface MdBlock {
    data class Heading(val level: Int, val text: String) : MdBlock
    data class Para(val text: String) : MdBlock
    data class Code(val code: String) : MdBlock
    data class Quote(val text: String) : MdBlock
    data class ListItem(val depth: Int, val marker: String, val text: String, val checked: Boolean?) : MdBlock
    data class Images(val images: List<MdImage>) : MdBlock
    data class Table(val rows: List<List<String>>) : MdBlock
    data class Details(val summary: String, val blocks: List<MdBlock>) : MdBlock
    data object Rule : MdBlock
}

// ---- parsing ---------------------------------------------------------------

private val HEADING = Regex("^\\s{0,3}(#{1,6})\\s+(.*?)\\s*#*\\s*$")
private val RULE = Regex("^\\s{0,3}([-*_])(\\s*\\1){2,}\\s*$")
private val LIST = Regex("^(\\s*)([-*+]|\\d{1,9}[.)])\\s+(.*)$")
private val TABLE_SEP = Regex("^\\s*\\|?\\s*:?-{2,}:?\\s*(\\|\\s*:?-{2,}:?\\s*)*\\|?\\s*$")
private val MD_IMAGE = Regex("!\\[([^\\]]*)]\\(\\s*<?([^)\\s>]+)>?[^)]*\\)")
private val HTML_IMG = Regex("<img\\b[^>]*?\\bsrc=[\"']([^\"']+)[\"'][^>]*>", RegexOption.IGNORE_CASE)
private val HTML_LINK = Regex(
    "<a\\b[^>]*?href=[\"']([^\"']+)[\"'][^>]*>(.*?)</a>",
    setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
)
private val HTML_BR = Regex("<br\\s*/?>", RegexOption.IGNORE_CASE)
private val HTML_TAG = Regex("</?[a-zA-Z][^>]*>")
private val AUTOLINK = Regex("<(https?://[^>\\s]+)>")
private val EMPTY_LINK = Regex("\\[\\s*]\\([^)]*\\)")
private val DETAILS_OPEN = Regex("<details\\b", RegexOption.IGNORE_CASE)
private val DETAILS_CLOSE = Regex("</details\\s*>", RegexOption.IGNORE_CASE)
private val DETAILS_START = Regex("^\\s*<details[^>]*>", RegexOption.IGNORE_CASE)
private val SUMMARY = Regex("<summary[^>]*>(.*?)</summary>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
private val BADGE_HINTS = listOf("shields.io", "badgen.net", "badge", "codecov", "travis-ci", "img.shields", "visitor", "komarev")
private val COMMENT = Regex("<!--.*?-->", RegexOption.DOT_MATCHES_ALL)

private fun isFence(line: String): Boolean {
    val t = line.trimStart()
    return t.startsWith("```") || t.startsWith("~~~")
}

private fun isTableStart(line: String, next: String?): Boolean =
    next != null && line.contains('|') && TABLE_SEP.matches(next) && next.contains('-')

private fun startsBlock(line: String, next: String?): Boolean =
    line.isBlank() || isFence(line) || HEADING.matches(line) || RULE.matches(line) ||
        LIST.matches(line) || line.trimStart().startsWith(">") || isTableStart(line, next) ||
        line.trimStart().startsWith("<details", ignoreCase = true)

private fun splitRow(line: String): List<String> =
    line.trim().removePrefix("|").removeSuffix("|").split('|').map { it.trim() }

private fun unescapeHtml(s: String): String =
    s.replace("&nbsp;", " ").replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"").replace("&amp;", "&")

/** Splits one paragraph into text plus any images, and strips the HTML that READMEs like to use. */
private fun addParagraph(raw: String, out: MutableList<MdBlock>) {
    val images = mutableListOf<MdImage>()
    var s = HTML_LINK.replace(raw, "[\$2](\$1)")
    s = HTML_IMG.replace(s) { m ->
        images.add(MdImage("", m.groupValues[1]))
        ""
    }
    s = MD_IMAGE.replace(s) { m ->
        images.add(MdImage(m.groupValues[1], m.groupValues[2]))
        ""
    }
    s = EMPTY_LINK.replace(s, "")
    s = HTML_BR.replace(s, "\n")
    s = AUTOLINK.replace(s, "\$1")
    s = HTML_TAG.replace(s, "")
    s = unescapeHtml(s).trim()
    if (s.isNotEmpty()) out.add(MdBlock.Para(s))
    if (images.isNotEmpty()) out.add(MdBlock.Images(images))
}

private fun parseMarkdown(source: String, breaks: Boolean): List<MdBlock> {
    val lines = COMMENT.replace(source, "").replace("\r\n", "\n").replace('\r', '\n').split('\n')
    val out = mutableListOf<MdBlock>()
    var i = 0
    while (i < lines.size) {
        val line = lines[i]
        val next = lines.getOrNull(i + 1)
        when {
            line.isBlank() -> i++

            line.trimStart().startsWith("<details", ignoreCase = true) -> {
                var depth = 0
                val raw = StringBuilder()
                while (i < lines.size) {
                    val l = lines[i]
                    depth += DETAILS_OPEN.findAll(l).count()
                    depth -= DETAILS_CLOSE.findAll(l).count()
                    raw.append(l).append('\n')
                    i++
                    if (depth <= 0) break
                }
                var inner = DETAILS_START.replace(raw.toString(), "")
                val close = inner.lastIndexOf("</details>", ignoreCase = true)
                if (close >= 0) inner = inner.substring(0, close)
                val sm = SUMMARY.find(inner)
                val summary = sm?.let { HTML_TAG.replace(it.groupValues[1], "").trim() }.orEmpty().ifEmpty { "Details" }
                val body = if (sm != null) inner.removeRange(sm.range) else inner
                out.add(MdBlock.Details(summary, parseMarkdown(body, breaks)))
            }

            isFence(line) -> {
                val fence = line.trimStart().take(3)
                val code = StringBuilder()
                i++
                while (i < lines.size && !lines[i].trimStart().startsWith(fence)) {
                    code.append(lines[i]).append('\n')
                    i++
                }
                i++ // closing fence
                out.add(MdBlock.Code(code.toString().trimEnd('\n')))
            }

            HEADING.matches(line) -> {
                val m = HEADING.find(line)!!
                out.add(MdBlock.Heading(m.groupValues[1].length, m.groupValues[2]))
                i++
            }

            RULE.matches(line) -> {
                out.add(MdBlock.Rule)
                i++
            }

            isTableStart(line, next) -> {
                val rows = mutableListOf(splitRow(line))
                i += 2
                while (i < lines.size && lines[i].contains('|') && lines[i].isNotBlank()) {
                    rows.add(splitRow(lines[i]))
                    i++
                }
                val pics = rows.flatten().flatMap { cell ->
                    HTML_IMG.findAll(cell).map { MdImage("", it.groupValues[1]) }.toList() +
                        MD_IMAGE.findAll(cell).map { MdImage(it.groupValues[1], it.groupValues[2]) }.toList()
                }
                if (pics.isNotEmpty()) out.add(MdBlock.Images(pics)) else out.add(MdBlock.Table(rows))
            }

            line.trimStart().startsWith(">") -> {
                val quote = StringBuilder()
                while (i < lines.size && lines[i].trimStart().startsWith(">")) {
                    quote.append(lines[i].trimStart().removePrefix(">").removePrefix(" ")).append('\n')
                    i++
                }
                out.add(MdBlock.Quote(quote.toString().trim()))
            }

            LIST.matches(line) -> {
                val m = LIST.find(line)!!
                val depth = m.groupValues[1].replace("\t", "    ").length / 2
                val marker = m.groupValues[2]
                var text = m.groupValues[3]
                var checked: Boolean? = null
                when {
                    text.startsWith("[ ] ") -> {
                        checked = false
                        text = text.removePrefix("[ ] ")
                    }
                    text.startsWith("[x] ") || text.startsWith("[X] ") -> {
                        checked = true
                        text = text.substring(4)
                    }
                }
                i++
                // Wrapped continuation lines are indented and are not new list items.
                while (i < lines.size && lines[i].isNotBlank() && lines[i].startsWith("  ") && !LIST.matches(lines[i])) {
                    text += " " + lines[i].trim()
                    i++
                }
                val shown = if (marker.first().isDigit()) marker else "•"
                out.add(MdBlock.ListItem(depth, shown, text, checked))
            }

            else -> {
                val para = StringBuilder(line.trim())
                i++
                while (i < lines.size && !startsBlock(lines[i], lines.getOrNull(i + 1))) {
                    para.append(if (breaks) '\n' else ' ').append(lines[i].trim())
                    i++
                }
                addParagraph(para.toString(), out)
            }
        }
    }
    return mergeImages(out)
}

/** README screenshots often sit on separate lines; put neighbouring ones in the same block so they share a row. */
private fun mergeImages(blocks: List<MdBlock>): List<MdBlock> {
    val merged = mutableListOf<MdBlock>()
    for (b in blocks) {
        val last = merged.lastOrNull()
        if (b is MdBlock.Images && last is MdBlock.Images) {
            merged[merged.lastIndex] = MdBlock.Images(last.images + b.images)
        } else {
            merged.add(b)
        }
    }
    return merged
}

// ---- inline text -----------------------------------------------------------

private class InlineStyles(val link: SpanStyle, val code: SpanStyle)

private const val ESCAPABLE = "\\`*_{}[]()#+-.!|~<>"

private fun AnnotatedString.Builder.appendInline(s: String, st: InlineStyles, repo: String?) {
    val n = s.length
    val plain = StringBuilder()

    fun flush() {
        if (plain.isNotEmpty()) {
            append(plain.toString())
            plain.clear()
        }
    }

    /** [formatted] parses the label as Markdown; bare URLs and @mentions are appended as-is (no recursion). */
    fun link(url: String, label: String, formatted: Boolean) {
        flush()
        pushStringAnnotation("URL", url)
        pushStyle(st.link)
        if (formatted) appendInline(label, st, null) else append(label)
        pop()
        pop()
    }

    var i = 0
    while (i < n) {
        val c = s[i]
        val prevWord = i > 0 && s[i - 1].isLetterOrDigit()
        when {
            c == '\\' && i + 1 < n && ESCAPABLE.indexOf(s[i + 1]) >= 0 -> {
                plain.append(s[i + 1])
                i += 2
            }

            c == '`' -> {
                var ticks = 1
                while (i + ticks < n && s[i + ticks] == '`') ticks++
                val fence = "`".repeat(ticks)
                val end = s.indexOf(fence, i + ticks)
                if (end > 0) {
                    flush()
                    pushStyle(st.code)
                    append(" " + s.substring(i + ticks, end).trim() + " ")
                    pop()
                    i = end + ticks
                } else {
                    plain.append(fence)
                    i += ticks
                }
            }

            (c == '*' || c == '_') && s.startsWith("$c$c", i) -> {
                val marker = "$c$c"
                val end = s.indexOf(marker, i + 2)
                if (end > i + 2 && !(c == '_' && prevWord)) {
                    flush()
                    pushStyle(SpanStyle(fontWeight = FontWeight.Bold))
                    appendInline(s.substring(i + 2, end), st, repo)
                    pop()
                    i = end + 2
                } else {
                    plain.append(marker)
                    i += 2
                }
            }

            (c == '*' || c == '_') -> {
                val end = s.indexOf(c, i + 1)
                val nextWord = end >= 0 && end + 1 < n && s[end + 1].isLetterOrDigit()
                val ok = end > i + 1 && s[i + 1] != ' ' && s[end - 1] != ' ' &&
                    !(c == '_' && (prevWord || nextWord))
                if (ok) {
                    flush()
                    pushStyle(SpanStyle(fontStyle = FontStyle.Italic))
                    appendInline(s.substring(i + 1, end), st, repo)
                    pop()
                    i = end + 1
                } else {
                    plain.append(c)
                    i++
                }
            }

            c == '~' && s.startsWith("~~", i) -> {
                val end = s.indexOf("~~", i + 2)
                if (end > i + 2) {
                    flush()
                    pushStyle(SpanStyle(textDecoration = TextDecoration.LineThrough))
                    appendInline(s.substring(i + 2, end), st, repo)
                    pop()
                    i = end + 2
                } else {
                    plain.append("~~")
                    i += 2
                }
            }

            c == '[' -> {
                var depth = 0
                var close = -1
                var k = i
                while (k < n) {
                    if (s[k] == '[') depth++
                    if (s[k] == ']') {
                        depth--
                        if (depth == 0) {
                            close = k
                            break
                        }
                    }
                    k++
                }
                if (close > 0 && close + 1 < n && s[close + 1] == '(') {
                    var parens = 0
                    var end = -1
                    var p = close + 1
                    while (p < n) {
                        if (s[p] == '(') parens++
                        if (s[p] == ')') {
                            parens--
                            if (parens == 0) {
                                end = p
                                break
                            }
                        }
                        p++
                    }
                    if (end > 0) {
                        val url = s.substring(close + 2, end).trim().substringBefore(' ').trim('<', '>')
                        link(url, s.substring(i + 1, close), true)
                        i = end + 1
                    } else {
                        plain.append(c)
                        i++
                    }
                } else {
                    plain.append(c)
                    i++
                }
            }

            (s.startsWith("https://", i) || s.startsWith("http://", i)) && !prevWord -> {
                var end = i
                while (end < n && !s[end].isWhitespace() && s[end] != '<') end++
                var url = s.substring(i, end)
                val trimmed = url.trimEnd('.', ',', ';', ':', '!', '?', ')', ']', '}', '\'', '"')
                end -= url.length - trimmed.length
                url = trimmed
                link(url, url, false)
                i = end
            }

            c == '@' && !prevWord && i + 1 < n && (s[i + 1].isLetterOrDigit()) -> {
                var end = i + 1
                while (end < n && (s[end].isLetterOrDigit() || s[end] == '-')) end++
                val name = s.substring(i + 1, end)
                link("https://github.com/$name", "@$name", false)
                i = end
            }

            c == '#' && repo != null && !prevWord && i + 1 < n && s[i + 1].isDigit() -> {
                var end = i + 1
                while (end < n && s[end].isDigit()) end++
                link("https://github.com/$repo/issues/${s.substring(i + 1, end)}", s.substring(i, end), false)
                i = end
            }

            else -> {
                plain.append(c)
                i++
            }
        }
    }
    flush()
}

// ---- rendering ---------------------------------------------------------------

internal object MdLoader {
    @Volatile
    private var instance: ImageLoader? = null

    fun get(context: Context): ImageLoader = instance ?: synchronized(this) {
        instance ?: ImageLoader.Builder(context.applicationContext)
            .components { add(SvgDecoder.Factory()) }
            .crossfade(true)
            .build()
            .also { instance = it }
    }
}

private fun resolveImageUrl(url: String, rawBase: String?): String = when {
    url.startsWith("http://") || url.startsWith("https://") -> url
    url.startsWith("//") -> "https:$url"
    rawBase != null -> rawBase.trimEnd('/') + "/" + url.removePrefix("./").trimStart('/')
    else -> url
}

@Composable
private fun MdText(
    text: String,
    style: TextStyle,
    repo: String?,
    modifier: Modifier = Modifier,
    onLink: (String) -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val link = cs.primary
    val codeBg = cs.surfaceContainerHigh
    val annotated: AnnotatedString = remember(text, repo, link, codeBg) {
        val st = InlineStyles(
            link = SpanStyle(color = link),
            code = SpanStyle(fontFamily = FontFamily.Monospace, background = codeBg, fontSize = 13.sp),
        )
        buildAnnotatedString { appendInline(text, st, repo) }
    }
    ClickableText(
        text = annotated,
        style = style.copy(color = cs.onSurface),
        modifier = modifier,
        onClick = { offset ->
            annotated.getStringAnnotations("URL", offset, offset).firstOrNull()?.let { onLink(it.item) }
        },
    )
}

/**
 * Renders GitHub-flavoured Markdown: headings, lists, task lists, tables, code, quotes, images, links.
 *
 * @param repo "owner/name", used to turn #123 into a link
 * @param rawBase base URL for relative image paths, e.g. https://raw.githubusercontent.com/owner/name/main/
 * @param breaks true for comments, where a single newline is a line break
 */
@Composable
fun Markdown(
    text: String,
    modifier: Modifier = Modifier,
    repo: String? = null,
    rawBase: String? = null,
    breaks: Boolean = false,
    onLink: (String) -> Unit,
) {
    val blocks = remember(text, breaks) { parseMarkdown(text, breaks) }
    // Long-press to select and copy any text.
    androidx.compose.foundation.text.selection.SelectionContainer {
        MdBlocks(blocks, modifier, repo, rawBase, onLink)
    }
}

@Composable
private fun MdBlocks(
    blocks: List<MdBlock>,
    modifier: Modifier,
    repo: String?,
    rawBase: String?,
    onLink: (String) -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val type = MaterialTheme.typography

    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        blocks.forEach { block ->
            when (block) {
                is MdBlock.Heading -> {
                    val style = when (block.level) {
                        1 -> type.headlineSmall
                        2 -> type.titleLarge
                        3 -> type.titleMedium
                        else -> type.titleSmall
                    }
                    MdText(block.text, style.copy(fontWeight = FontWeight.Bold), repo, onLink = onLink)
                    if (block.level <= 2) HorizontalDivider(color = cs.outlineVariant)
                }

                is MdBlock.Para -> MdText(block.text, type.bodyMedium, repo, onLink = onLink)

                is MdBlock.Code -> Surface(color = cs.surfaceContainerHigh, shape = MaterialTheme.shapes.small) {
                    val clipboard = androidx.compose.ui.platform.LocalClipboardManager.current
                    val ctx = androidx.compose.ui.platform.LocalContext.current
                    Box {
                        Text(
                            block.code,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 13.sp,
                            lineHeight = 19.sp,
                            modifier = Modifier
                                .horizontalScroll(rememberScrollState())
                                .padding(start = 12.dp, top = 12.dp, bottom = 12.dp, end = 44.dp),
                        )
                        androidx.compose.material3.IconButton(
                            onClick = {
                                clipboard.setText(androidx.compose.ui.text.AnnotatedString(block.code))
                                android.widget.Toast.makeText(ctx, "Copied", android.widget.Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier.align(androidx.compose.ui.Alignment.TopEnd).size(40.dp),
                        ) {
                            androidx.compose.material3.Icon(
                                androidx.compose.material.icons.Icons.Filled.ContentCopy,
                                contentDescription = "Copy code",
                                modifier = Modifier.size(18.dp),
                                tint = cs.onSurfaceVariant,
                            )
                        }
                    }
                }

                is MdBlock.Quote -> Row(Modifier.height(IntrinsicSize.Min)) {
                    Box(
                        Modifier
                            .width(3.dp)
                            .fillMaxHeight()
                            .background(cs.outline),
                    )
                    MdText(
                        block.text,
                        type.bodyMedium.copy(color = cs.onSurfaceVariant),
                        repo,
                        modifier = Modifier.padding(start = 12.dp),
                        onLink = onLink,
                    )
                }

                is MdBlock.ListItem -> Row(Modifier.padding(start = (block.depth * 16).dp)) {
                    val bullet = when (block.checked) {
                        true -> "☑"
                        false -> "☐"
                        null -> block.marker
                    }
                    Text(bullet, style = type.bodyMedium, modifier = Modifier.width(24.dp))
                    MdText(block.text, type.bodyMedium, repo, onLink = onLink)
                }

                is MdBlock.Images -> MdImages(block.images.map { it.alt to resolveImageUrl(it.url, rawBase) })

                is MdBlock.Details -> MdDetails(block, repo, rawBase, onLink)

                is MdBlock.Table -> Column(Modifier.horizontalScroll(rememberScrollState())) {
                    block.rows.forEachIndexed { r, cells ->
                        Row {
                            cells.forEach { cell ->
                                Box(
                                    Modifier
                                        .width(140.dp)
                                        .border(0.5.dp, cs.outlineVariant)
                                        .background(if (r == 0) cs.surfaceContainer else cs.surface)
                                        .padding(8.dp),
                                ) {
                                    MdText(
                                        cell,
                                        if (r == 0) type.bodySmall.copy(fontWeight = FontWeight.Bold) else type.bodySmall,
                                        repo,
                                        onLink = onLink,
                                    )
                                }
                            }
                        }
                    }
                }

                MdBlock.Rule -> HorizontalDivider(color = cs.outlineVariant)
            }
        }
    }
}

/** A collapsed <details> section: tap the summary to open it. */
@Composable
private fun MdDetails(block: MdBlock.Details, repo: String?, rawBase: String?, onLink: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Column {
        Row(
            Modifier.fillMaxWidth().clickable { open = !open }.padding(vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                if (open) Icons.Filled.KeyboardArrowDown else Icons.Filled.KeyboardArrowRight,
                contentDescription = null,
            )
            Text(block.summary, style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(start = 4.dp))
        }
        if (open) MdBlocks(block.blocks, Modifier.padding(start = 8.dp, top = 6.dp), repo, rawBase, onLink)
    }
}

private fun isBadge(url: String): Boolean {
    val u = url.lowercase()
    return BADGE_HINTS.any { u.contains(it) }
}

/** Screenshots go three to a row at a modest height and open full screen on tap. Badges keep their natural size. */
@Composable
private fun MdImages(images: List<Pair<String, String>>) {
    val loader = MdLoader.get(LocalContext.current)
    val badges = images.filter { isBadge(it.second) }
    val pictures = images.filterNot { isBadge(it.second) }
    var viewer by remember { mutableStateOf<Int?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (badges.isNotEmpty()) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                badges.forEach { (alt, url) ->
                    AsyncImage(
                        model = url,
                        imageLoader = loader,
                        contentDescription = alt,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.heightIn(max = 28.dp),
                    )
                }
            }
        }
        pictures.chunked(3).forEachIndexed { row, group ->
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                group.forEachIndexed { col, (alt, url) ->
                    val maxHeight = if (pictures.size == 1) 260.dp else 190.dp
                    AsyncImage(
                        model = url,
                        imageLoader = loader,
                        contentDescription = alt,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(max = maxHeight)
                            .clickable { viewer = row * 3 + col },
                    )
                }
                if (pictures.size > 3) repeat(3 - group.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
    viewer?.let { start ->
        ImageViewer(pictures.map { it.second }, start, loader) { viewer = null }
    }
}
