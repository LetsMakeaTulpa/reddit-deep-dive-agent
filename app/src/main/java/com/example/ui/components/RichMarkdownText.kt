package com.example.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.example.ui.theme.JetBrainsMonoFamily

private sealed interface MdBlock {
    data class Heading(val level: Int, val text: String) : MdBlock
    data class Paragraph(val text: String) : MdBlock
    data class Blockquote(val text: String) : MdBlock
    data class BulletItem(val marker: String, val text: String) : MdBlock
    data class Table(val headers: List<String>, val rows: List<List<String>>) : MdBlock
    data class CodeBlock(val code: String) : MdBlock
    data object Divider : MdBlock
}

@Composable
fun RichMarkdownText(
    markdown: String,
    modifier: Modifier = Modifier
) {
    val blocks = remember(markdown) { parseMarkdownBlocks(markdown) }

    SelectionContainer(modifier = modifier) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            blocks.forEach { block ->
                when (block) {
                    is MdBlock.Heading -> {
                        val style = when (block.level) {
                            1 -> MaterialTheme.typography.headlineSmall
                            2 -> MaterialTheme.typography.titleLarge
                            else -> MaterialTheme.typography.titleMedium
                        }
                        val topPad = if (block.level <= 2) 6.dp else 2.dp
                        Text(
                            text = parseInlineMarkdown(
                                text = block.text,
                                linkColor = MaterialTheme.colorScheme.primary,
                                codeBg = MaterialTheme.colorScheme.surfaceVariant
                            ),
                            style = style,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(top = topPad)
                        )
                    }

                    is MdBlock.Paragraph -> {
                        Text(
                            text = parseInlineMarkdown(
                                text = block.text,
                                linkColor = MaterialTheme.colorScheme.primary,
                                codeBg = MaterialTheme.colorScheme.surfaceVariant
                            ),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    is MdBlock.Blockquote -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(IntrinsicSize.Min)
                                .clip(RoundedCornerShape(topEnd = 10.dp, bottomEnd = 10.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f))
                        ) {
                            Box(
                                modifier = Modifier
                                    .width(4.dp)
                                    .fillMaxHeight()
                                    .background(MaterialTheme.colorScheme.primary)
                            )
                            Text(
                                text = parseInlineMarkdown(
                                    text = block.text,
                                    linkColor = MaterialTheme.colorScheme.primary,
                                    codeBg = MaterialTheme.colorScheme.surfaceVariant
                                ),
                                style = MaterialTheme.typography.bodyMedium.copy(fontStyle = FontStyle.Italic),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
                            )
                        }
                    }

                    is MdBlock.BulletItem -> {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 4.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = block.marker,
                                style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = parseInlineMarkdown(
                                    text = block.text,
                                    linkColor = MaterialTheme.colorScheme.primary,
                                    codeBg = MaterialTheme.colorScheme.surfaceVariant
                                ),
                                style = MaterialTheme.typography.bodyLarge,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    is MdBlock.Table -> {
                        MarkdownTable(
                            headers = block.headers,
                            rows = block.rows
                        )
                    }

                    is MdBlock.CodeBlock -> {
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = block.code,
                                style = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMonoFamily),
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier
                                    .horizontalScroll(rememberScrollState())
                                    .padding(12.dp)
                            )
                        }
                    }

                    MdBlock.Divider -> {
                        HorizontalDivider(
                            modifier = Modifier.padding(vertical = 4.dp),
                            color = MaterialTheme.colorScheme.outline.copy(alpha = 0.5f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MarkdownTable(
    headers: List<String>,
    rows: List<List<String>>
) {
    val scrollState = rememberScrollState()
    val outlineColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.6f)

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, outlineColor, RoundedCornerShape(12.dp))
    ) {
        Column(
            modifier = Modifier
                .horizontalScroll(scrollState)
                .padding(bottom = 4.dp)
        ) {
            if (headers.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .padding(vertical = 10.dp, horizontal = 8.dp)
                ) {
                    headers.forEach { header ->
                        Text(
                            text = parseInlineMarkdown(
                                text = header,
                                linkColor = MaterialTheme.colorScheme.primary,
                                codeBg = MaterialTheme.colorScheme.surfaceVariant
                            ),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier
                                .width(156.dp)
                                .padding(horizontal = 8.dp)
                        )
                    }
                }
                HorizontalDivider(color = outlineColor)
            }
            rows.forEachIndexed { rowIndex, row ->
                Row(
                    modifier = Modifier
                        .background(
                            if (rowIndex % 2 == 1) {
                                MaterialTheme.colorScheme.surfaceContainer.copy(alpha = 0.55f)
                            } else {
                                Color.Transparent
                            }
                        )
                        .padding(vertical = 8.dp, horizontal = 8.dp)
                ) {
                    val colCount = maxOf(headers.size, row.size)
                    for (c in 0 until colCount) {
                        val cellText = row.getOrElse(c) { "" }
                        Text(
                            text = parseInlineMarkdown(
                                text = cellText,
                                linkColor = MaterialTheme.colorScheme.primary,
                                codeBg = MaterialTheme.colorScheme.surfaceVariant
                            ),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier
                                .width(156.dp)
                                .padding(horizontal = 8.dp)
                        )
                    }
                }
                if (rowIndex < rows.lastIndex) {
                    HorizontalDivider(color = outlineColor.copy(alpha = 0.35f))
                }
            }
        }
    }
}

private fun parseMarkdownBlocks(markdown: String): List<MdBlock> {
    val lines = markdown.lines()
    val blocks = mutableListOf<MdBlock>()
    var i = 0

    while (i < lines.size) {
        val rawLine = lines[i]
        val line = rawLine.trim()

        if (line.isBlank()) {
            i++
            continue
        }

        if (line.startsWith("```")) {
            val codeLines = mutableListOf<String>()
            i++
            while (i < lines.size && !lines[i].trim().startsWith("```")) {
                codeLines.add(lines[i])
                i++
            }
            i++
            blocks.add(MdBlock.CodeBlock(codeLines.joinToString("\n")))
            continue
        }

        if (line == "---" || line == "***" || line == "___") {
            blocks.add(MdBlock.Divider)
            i++
            continue
        }

        val headingMatch = Regex("""^(#{1,4})\s+(.+)$""").find(line)
        if (headingMatch != null) {
            val level = headingMatch.groupValues[1].length
            blocks.add(MdBlock.Heading(level, headingMatch.groupValues[2].trim()))
            i++
            continue
        }

        if (line.startsWith(">")) {
            val quoteLines = mutableListOf<String>()
            while (i < lines.size && lines[i].trim().startsWith(">")) {
                quoteLines.add(lines[i].trim().removePrefix(">").trim())
                i++
            }
            blocks.add(MdBlock.Blockquote(quoteLines.joinToString(" ")))
            continue
        }

        // Table detection: current line has pipes and next line is separator |---|
        if (line.contains("|") && i + 1 < lines.size && isTableSeparator(lines[i + 1])) {
            val headers = splitTableRow(line)
            i += 2
            val rows = mutableListOf<List<String>>()
            while (i < lines.size && lines[i].trim().contains("|") && lines[i].trim().isNotBlank()) {
                rows.add(splitTableRow(lines[i].trim()))
                i++
            }
            blocks.add(MdBlock.Table(headers, rows))
            continue
        }

        val bulletMatch = Regex("""^([-*•])\s+(.+)$""").find(line)
        if (bulletMatch != null) {
            blocks.add(MdBlock.BulletItem("•", bulletMatch.groupValues[2].trim()))
            i++
            continue
        }

        val numberedMatch = Regex("""^(\d+\.)\s+(.+)$""").find(line)
        if (numberedMatch != null) {
            blocks.add(MdBlock.BulletItem(numberedMatch.groupValues[1], numberedMatch.groupValues[2].trim()))
            i++
            continue
        }

        val paraLines = mutableListOf<String>()
        while (i < lines.size) {
            val curr = lines[i].trim()
            if (curr.isBlank() ||
                curr.startsWith("#") ||
                curr.startsWith(">") ||
                curr.startsWith("```") ||
                curr == "---" ||
                curr.matches(Regex("""^([-*•]|\d+\.)\s+.*""")) ||
                (curr.contains("|") && i + 1 < lines.size && isTableSeparator(lines[i + 1]))
            ) {
                break
            }
            paraLines.add(curr)
            i++
        }
        if (paraLines.isNotEmpty()) {
            blocks.add(MdBlock.Paragraph(paraLines.joinToString(" ")))
        }
    }

    return blocks
}

private fun isTableSeparator(line: String): Boolean {
    val trimmed = line.trim()
    return trimmed.contains("|") && trimmed.replace("|", "").replace("-", "").replace(":", "").isBlank()
}

private fun splitTableRow(line: String): List<String> {
    return line.trim()
        .removePrefix("|")
        .removeSuffix("|")
        .split("|")
        .map { it.trim() }
}

private val INLINE_TOKEN_REGEX = Regex(
    """\[([^\]]+)\]\((https?://[^)\s]+)\)|\*\*([^*]+)\*\*|`([^`]+)`|\*([^*]+)\*|(https?://[^\s)\]>]+)"""
)

private fun parseInlineMarkdown(
    text: String,
    linkColor: Color,
    codeBg: Color
): AnnotatedString = buildAnnotatedString {
    var lastIndex = 0
    for (match in INLINE_TOKEN_REGEX.findAll(text)) {
        if (match.range.first > lastIndex) {
            append(text.substring(lastIndex, match.range.first))
        }

        val linkLabel = match.groups[1]?.value
        val linkUrl = match.groups[2]?.value
        val boldText = match.groups[3]?.value
        val codeText = match.groups[4]?.value
        val italicText = match.groups[5]?.value
        val bareUrl = match.groups[6]?.value

        when {
            linkLabel != null && linkUrl != null -> {
                pushLink(
                    LinkAnnotation.Url(
                        url = linkUrl,
                        styles = TextLinkStyles(
                            style = SpanStyle(
                                color = linkColor,
                                fontWeight = FontWeight.SemiBold,
                                textDecoration = TextDecoration.Underline
                            )
                        )
                    )
                )
                append(linkLabel)
                pop()
            }

            boldText != null -> {
                withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                    append(boldText)
                }
            }

            codeText != null -> {
                withStyle(
                    SpanStyle(
                        fontFamily = JetBrainsMonoFamily,
                        background = codeBg,
                        fontWeight = FontWeight.Medium
                    )
                ) {
                    append(" $codeText ")
                }
            }

            italicText != null -> {
                withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                    append(italicText)
                }
            }

            bareUrl != null -> {
                pushLink(
                    LinkAnnotation.Url(
                        url = bareUrl,
                        styles = TextLinkStyles(
                            style = SpanStyle(
                                color = linkColor,
                                textDecoration = TextDecoration.Underline
                            )
                        )
                    )
                )
                append(bareUrl)
                pop()
            }
        }

        lastIndex = match.range.last + 1
    }

    if (lastIndex < text.length) {
        append(text.substring(lastIndex))
    }
}
