package com.ftfiles.app.feature.office

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AssistChip
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.ftfiles.app.data.AppGraph
import com.ftfiles.app.ui.common.FileIntents
import com.ftfiles.app.ui.common.FtSubHeader
import com.ftfiles.core.model.FileEntry
import com.ftfiles.designsystem.components.FtCard
import com.ftfiles.designsystem.components.FtCircleIconButton
import com.ftfiles.designsystem.components.FtEmptyState
import com.ftfiles.designsystem.icons.FtIcons
import com.ftfiles.designsystem.theme.FtRadii
import com.ftfiles.designsystem.theme.FtSpacing
import com.ftfiles.engines.office.OfficeContent
import com.ftfiles.engines.office.OfficeParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Built-in office document viewer (read-only): Word-style text layout,
 * spreadsheet grids with sheet switching, and swipeable slides — rendered
 * from the package XML by :engines:office. Formatting fidelity is basic
 * by design (see docs/office/LIBREOFFICE.md for the full-engine roadmap).
 */
@Composable
fun OfficeViewerScreen(
    graph: AppGraph,
    locator: String,
    providerId: String,
    name: String,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scheme = MaterialTheme.colorScheme
    var shareError by remember(locator) { mutableStateOf<String?>(null) }

    val parseState = produceState<Result<OfficeContent>?>(initialValue = null, locator) {
        value = withContext(Dispatchers.IO) {
            runCatching {
                val stream = graph.providerFor(providerId).openRead(locator).valueOrNull()
                    ?: throw IllegalStateException("Could not open this document")
                stream.use { input -> OfficeParser.parseBest(input) }
            }
        }
    }
    val result = parseState.value

    Column(modifier = Modifier.fillMaxSize()) {
        FtSubHeader(
            title = name,
            subtitle = result?.getOrNull()?.let { content ->
                when (content) {
                    is OfficeContent.Word -> "Word document · ${content.doc.blocks.size} block(s)"
                    is OfficeContent.Sheet -> "Spreadsheet · ${content.doc.sheets.size} sheet(s)"
                    is OfficeContent.Slides -> "Presentation · ${content.doc.slides.size} slide(s)"
                    is OfficeContent.Text -> "Document"
                }
            } ?: "Office document",
            onBack = onBack,
            actions = {
                FtCircleIconButton(
                    icon = FtIcons.Share,
                    contentDescription = "Share document",
                    onClick = {
                        val entry = FileEntry(name = name, locator = locator, isDirectory = false, providerId = providerId)
                        FileIntents.share(context, entry, null) { shareError = it }
                    },
                )
            },
        )

        when {
            result == null -> Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator(color = scheme.primary)
                    Spacer(Modifier.height(FtSpacing.md))
                    Text("Rendering document…", style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                }
            }
            result.isFailure -> Box(modifier = Modifier.fillMaxSize().padding(FtSpacing.md), contentAlignment = Alignment.Center) {
                FtEmptyState(
                    icon = FtIcons.Warning,
                    title = "Couldn't render this document",
                    message = result.exceptionOrNull()?.message ?: "Unsupported or damaged file. Legacy binary formats (.doc/.xls/.ppt) are not renderable — open it in a compatible app instead.",
                    actionLabel = "Go back",
                    onAction = onBack,
                )
            }
            else -> {
                val content = result.getOrThrow()
                when (content) {
                    is OfficeContent.Word -> WordView(content)
                    is OfficeContent.Text -> TextView(content)
                    is OfficeContent.Sheet -> SheetView(content)
                    is OfficeContent.Slides -> SlidesView(content)
                }
            }
        }
    }

    val shareErrorSnapshot = shareError
    if (shareErrorSnapshot != null) {
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { shareError = null },
            title = { Text("Could not share") },
            text = { Text(shareErrorSnapshot) },
            confirmButton = {
                androidx.compose.material3.TextButton(onClick = { shareError = null }) { Text("OK") }
            },
        )
    }
}

@Composable
private fun WordView(content: OfficeContent.Word) {
    val scheme = MaterialTheme.colorScheme
    LazyColumn(
        contentPadding = PaddingValues(FtSpacing.md),
        verticalArrangement = Arrangement.spacedBy(FtSpacing.sm),
        modifier = Modifier.fillMaxSize(),
    ) {
        items(content.doc.blocks) { block ->
            Text(
                text = block.text.ifBlank { " " },
                style = when (block.headingLevel) {
                    1 -> MaterialTheme.typography.headlineSmall
                    2 -> MaterialTheme.typography.titleLarge
                    3 -> MaterialTheme.typography.titleMedium
                    else -> MaterialTheme.typography.bodyLarge
                },
                color = scheme.onSurface,
            )
        }
        if (content.doc.truncated) {
            item {
                Text(
                    "Preview truncated for safety on very large documents.",
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun TextView(content: OfficeContent.Text) {
    val scheme = MaterialTheme.colorScheme
    LazyColumn(
        contentPadding = PaddingValues(FtSpacing.md),
        verticalArrangement = Arrangement.spacedBy(FtSpacing.sm),
        modifier = Modifier.fillMaxSize(),
    ) {
        items(content.blocks) { block ->
            Text(
                text = block.text,
                style = if (block.headingLevel > 0) MaterialTheme.typography.titleLarge else MaterialTheme.typography.bodyLarge,
                color = scheme.onSurface,
            )
        }
    }
}

@Composable
private fun SheetView(content: OfficeContent.Sheet) {
    val scheme = MaterialTheme.colorScheme
    var selectedSheet by remember { mutableIntStateOf(0) }
    val sheet = content.doc.sheets.getOrNull(selectedSheet) ?: content.doc.sheets.firstOrNull()
    Column(modifier = Modifier.fillMaxSize()) {
        if (content.doc.sheets.size > 1) {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = FtSpacing.md, vertical = FtSpacing.sm),
                horizontalArrangement = Arrangement.spacedBy(FtSpacing.xs),
            ) {
                content.doc.sheets.forEachIndexed { index, sheetData ->
                    AssistChip(
                        onClick = { selectedSheet = index },
                        label = { Text(sheetData.name) },
                        leadingIcon = if (index == selectedSheet) {
                            { Icon(FtIcons.Check, contentDescription = null, modifier = Modifier.size(15.dp)) }
                        } else null,
                    )
                }
            }
        }
        if (sheet == null || sheet.rows.isEmpty()) {
            Box(modifier = Modifier.fillMaxSize().padding(FtSpacing.md), contentAlignment = Alignment.Center) {
                FtEmptyState(
                    icon = FtIcons.Document,
                    title = "No cell data",
                    message = "This sheet contains no readable cell values.",
                )
            }
            return@Column
        }
        LazyColumn(
            contentPadding = PaddingValues(FtSpacing.md),
            modifier = Modifier.fillMaxSize(),
        ) {
            items(sheet.rows.withIndex().toList()) { (rowIndex, row) ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .background(if (rowIndex == 0) scheme.primary.copy(alpha = 0.10f) else Color.Transparent),
                ) {
                    row.forEachIndexed { colIndex, cell ->
                        Box(
                            modifier = Modifier
                                .width(132.dp)
                                .border(width = 0.5.dp, color = scheme.outlineVariant.copy(alpha = 0.7f))
                                .padding(horizontal = FtSpacing.xs, vertical = FtSpacing.xxs),
                        ) {
                            Text(
                                text = cell,
                                style = MaterialTheme.typography.bodySmall,
                                color = scheme.onSurface,
                                maxLines = 2,
                            )
                        }
                        @Suppress("UNUSED_EXPRESSION")
                        colIndex
                    }
                }
            }
            if (sheet.truncated) {
                item {
                    Text(
                        "Showing the first rows only (preview limit).",
                        style = MaterialTheme.typography.bodySmall,
                        color = scheme.onSurfaceVariant,
                        modifier = Modifier.padding(FtSpacing.sm),
                    )
                }
            }
        }
    }
}

@Composable
private fun SlidesView(content: OfficeContent.Slides) {
    val scheme = MaterialTheme.colorScheme
    if (content.doc.slides.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize().padding(FtSpacing.md), contentAlignment = Alignment.Center) {
            FtEmptyState(
                icon = FtIcons.Document,
                title = "No slides found",
                message = "This presentation has no readable slide text.",
            )
        }
        return
    }
    val pagerState = rememberPagerState(pageCount = { content.doc.slides.size })
    val pagerScope = androidx.compose.runtime.rememberCoroutineScope()
    Column(modifier = Modifier.fillMaxSize()) {
        HorizontalPager(
            state = pagerState,
            modifier = Modifier.weight(1f).padding(FtSpacing.md),
            beyondViewportPageCount = 1,
        ) { page ->
            val slide = content.doc.slides[page]
            FtCard(modifier = Modifier.fillMaxSize(), cornerRadius = FtRadii.large, contentPadding = FtSpacing.xl) {
                Column(verticalArrangement = Arrangement.Center) {
                    slide.texts.forEachIndexed { index, text ->
                        Text(
                            text = text,
                            style = if (index == 0) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.bodyLarge,
                            color = scheme.onSurface,
                        )
                        Spacer(Modifier.height(FtSpacing.sm))
                    }
                    if (slide.texts.isEmpty()) {
                        Text("(slide has no text)", style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                    }
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = FtSpacing.md, vertical = FtSpacing.sm),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                "Slide ${pagerState.currentPage + 1} of ${content.doc.slides.size} · swipe sideways",
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            FtCircleIconButton(
                icon = FtIcons.Back,
                contentDescription = "Previous slide",
                onClick = {
                    val target = (pagerState.currentPage - 1).coerceAtLeast(0)
                    pagerScope.launch { pagerState.animateScrollToPage(target) }
                },
                containerColor = scheme.surfaceVariant.copy(alpha = 0.6f),
            )
            Spacer(Modifier.width(FtSpacing.xs))
            FtCircleIconButton(
                icon = FtIcons.ChevronRight,
                contentDescription = "Next slide",
                onClick = {
                    val target = (pagerState.currentPage + 1).coerceAtMost(content.doc.slides.size - 1)
                    pagerScope.launch { pagerState.animateScrollToPage(target) }
                },
                containerColor = scheme.surfaceVariant.copy(alpha = 0.6f),
            )
        }
    }
}
