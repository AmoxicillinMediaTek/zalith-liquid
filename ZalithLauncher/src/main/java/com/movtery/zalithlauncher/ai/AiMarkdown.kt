/*
 * Zalith Launcher 2
 * Copyright (C) 2025-2026 MovTery <movtery228@qq.com> and contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.
 * See the GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/gpl-3.0.txt>.
 */

package com.movtery.zalithlauncher.ai

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.movtery.zalithlauncher.R
import com.movtery.zalithlauncher.utils.copyText

private sealed interface MarkdownBlock {
    data class Code(val language: String, val code: String) : MarkdownBlock
    data class TextBlock(val lines: List<String>) : MarkdownBlock
}

/**
 * 轻量 Markdown 渲染：代码围栏、行内代码、粗体、斜体、标题、列表、
 * 以及不可点击的链接。
 */
@Composable
fun AiMarkdownText(
    text: String,
    modifier: Modifier = Modifier
) {
    val blocks = remember(text) { parseBlocks(text) }
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        blocks.forEach { block ->
            when (block) {
                is MarkdownBlock.Code -> CodeBlock(block.language, block.code)
                is MarkdownBlock.TextBlock -> block.lines.forEach { line ->
                    MarkdownLine(line)
                }
            }
        }
    }
}

@Composable
private fun CodeBlock(language: String, code: String) {
    val context = LocalContext.current
    val lines = remember(code) { code.lines() }
    var expanded by remember(code) { mutableStateOf(false) }
    val shown = if (expanded || lines.size <= 40) lines else lines.take(40)

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant
    ) {
        Column(modifier = Modifier.padding(all = 10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically
            ) {
                Text(
                    text = language.ifBlank { "code" },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f)
                )
                IconButton(
                    modifier = Modifier.size(28.dp),
                    onClick = {
                        copyText(null, code, context)
                    }
                ) {
                    Icon(
                        modifier = Modifier.size(16.dp),
                        painter = painterResource(R.drawable.ic_content_copy_filled),
                        contentDescription = stringResource(R.string.ai_copy)
                    )
                }
            }
            Text(
                text = shown.joinToString("\n"),
                style = MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Monospace
            )
            if (lines.size > 40) {
                TextButton(onClick = { expanded = !expanded }) {
                    Text(
                        stringResource(
                            if (expanded) R.string.ai_show_less else R.string.ai_show_more
                        )
                    )
                }
            }
        }
    }
}

@Composable
private fun MarkdownLine(raw: String) {
    val style = MaterialTheme.typography.bodyMedium
    when {
        raw.startsWith("### ") -> Text(
            text = inlineMarkdown(raw.drop(4)),
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold
        )

        raw.startsWith("## ") -> Text(
            text = inlineMarkdown(raw.drop(3)),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold
        )

        raw.startsWith("# ") -> Text(
            text = inlineMarkdown(raw.drop(2)),
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.SemiBold
        )

        raw.startsWith("- ") || raw.startsWith("* ") -> Text(
            text = inlineMarkdown("• " + raw.drop(2)),
            style = style
        )

        raw.isBlank() -> Spacer(modifier = Modifier.height(2.dp))
        else -> Text(text = inlineMarkdown(raw), style = style)
    }
}

private val inlineRegex = Regex(
    "(\\*\\*[^*]+\\*\\*)|(`[^`]+`)|(\\*[^*]+\\*)|(_[^_]+_)|(\\[[^\\]]+\\]\\([^)]+\\))"
)

@Composable
private fun inlineMarkdown(text: String): AnnotatedString {
    val primary = MaterialTheme.colorScheme.primary
    val codeBackground = MaterialTheme.colorScheme.surfaceVariant
    val codeColor = MaterialTheme.colorScheme.onSurfaceVariant
    val codeFont = FontFamily.Monospace

    return buildAnnotatedString {
        var last = 0
        inlineRegex.findAll(text).forEach { match ->
            if (match.range.first > last) {
                append(text.substring(last, match.range.first))
            }
            val token = match.value
            when {
                token.startsWith("**") -> withStyle(SpanStyle(fontWeight = FontWeight.Bold)) {
                    append(token.removeSurrounding("**"))
                }

                token.startsWith("`") -> withStyle(
                    SpanStyle(
                        fontFamily = codeFont,
                        background = codeBackground,
                        color = codeColor
                    )
                ) {
                    append(token.removeSurrounding("`"))
                }

                token.startsWith("[") -> {
                    val label = token.substringAfter("[").substringBefore("]")
                    withStyle(
                        SpanStyle(color = primary, textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline)
                    ) {
                        append(label)
                    }
                }

                else -> withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                    append(token.trim('*', '_'))
                }
            }
            last = match.range.last + 1
        }
        if (last < text.length) {
            append(text.substring(last))
        }
    }
}

private fun parseBlocks(text: String): List<MarkdownBlock> {
    val blocks = mutableListOf<MarkdownBlock>()
    val lines = text.lines()
    val textBuffer = mutableListOf<String>()
    var index = 0

    fun flushText() {
        if (textBuffer.isNotEmpty()) {
            blocks.add(MarkdownBlock.TextBlock(textBuffer.toList()))
            textBuffer.clear()
        }
    }

    while (index < lines.size) {
        val line = lines[index]
        if (line.trimStart().startsWith("```")) {
            flushText()
            val language = line.trim().removePrefix("```").trim()
            val code = StringBuilder()
            index++
            while (index < lines.size && !lines[index].trimStart().startsWith("```")) {
                code.append(lines[index]).append('\n')
                index++
            }
            blocks.add(MarkdownBlock.Code(language, code.toString().trimEnd('\n')))
            index++
        } else {
            textBuffer.add(line)
            index++
        }
    }
    flushText()
    return blocks
}
