package com.example.ui.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.AnalyticsPeriod
import com.example.domain.CategoryBreakdownItem
import com.example.domain.ExpenseSourceFilter
import com.example.domain.TimeBucketSpend
import com.example.model.formatCurrency
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun PersonalVsGroupBarChartCard(
    buckets: List<TimeBucketSpend>,
    period: AnalyticsPeriod,
    sourceFilter: ExpenseSourceFilter,
    currencyCode: String,
    modifier: Modifier = Modifier
) {
    val personalColor = MaterialTheme.colorScheme.primary
    val groupColor = MaterialTheme.colorScheme.tertiary
    val gridColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)
    val animatedScale by animateFloatAsState(
        targetValue = 1f,
        animationSpec = spring(stiffness = Spring.StiffnessLow),
        label = "barReveal"
    )

    val maxBucketCents = remember(buckets, sourceFilter) {
        buckets.maxOfOrNull { it.amountFor(sourceFilter) }?.coerceAtLeast(1L) ?: 1L
    }
    val hasAnyData = buckets.any { it.amountFor(sourceFilter) > 0L }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("bar_chart_card"),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (period == AnalyticsPeriod.MONTHLY) {
                            "Weekly Spend Bar Chart"
                        } else {
                            "Monthly Spend Bar Chart"
                        },
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = when (sourceFilter) {
                            ExpenseSourceFilter.ALL -> "Personal vs. Group share"
                            ExpenseSourceFilter.PERSONAL -> "Personal expenses"
                            ExpenseSourceFilter.GROUP -> "Group expense shares"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (hasAnyData) {
                    Text(
                        text = "Peak ${formatCurrency(maxBucketCents, currencyCode)}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            if (!hasAnyData) {
                EmptyChartNotice("No expenses recorded in this period yet.")
            } else {
                // Legend
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    if (sourceFilter != ExpenseSourceFilter.GROUP) {
                        LegendDot(color = personalColor, label = "Personal")
                    }
                    if (sourceFilter != ExpenseSourceFilter.PERSONAL) {
                        LegendDot(color = groupColor, label = "Group")
                    }
                }

                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(160.dp)
                ) {
                    val count = buckets.size.coerceAtLeast(1)
                    val topPad = 8.dp.toPx()
                    val chartHeight = (size.height - topPad).coerceAtLeast(1f)

                    // Subtle horizontal gridlines
                    for (step in 0..3) {
                        val y = topPad + chartHeight * (step / 3f)
                        drawLine(
                            color = gridColor,
                            start = Offset(0f, y),
                            end = Offset(size.width, y),
                            strokeWidth = 1.dp.toPx()
                        )
                    }

                    val slotWidth = size.width / count
                    val barWidth = (slotWidth * 0.56f).coerceIn(8.dp.toPx(), 28.dp.toPx())
                    val radius = CornerRadius(5.dp.toPx(), 5.dp.toPx())

                    buckets.forEachIndexed { index, bucket ->
                        val pAmount = if (sourceFilter == ExpenseSourceFilter.GROUP) 0L else bucket.personalCents
                        val gAmount = if (sourceFilter == ExpenseSourceFilter.PERSONAL) 0L else bucket.groupCents
                        val total = (pAmount + gAmount).coerceAtLeast(0L)
                        val x = index * slotWidth + (slotWidth - barWidth) / 2f

                        if (total > 0L) {
                            val totalH = (total.toFloat() / maxBucketCents.toFloat()) * chartHeight * animatedScale
                            val pHeight = if (pAmount > 0L) {
                                ((pAmount.toFloat() / total.toFloat()) * totalH).coerceAtLeast(3.dp.toPx())
                            } else 0f
                            val gHeight = if (gAmount > 0L) {
                                (totalH - pHeight).coerceAtLeast(3.dp.toPx())
                            } else 0f

                            var bottomY = size.height
                            if (pHeight > 0f) {
                                drawRoundRect(
                                    color = personalColor,
                                    topLeft = Offset(x, bottomY - pHeight),
                                    size = Size(barWidth, pHeight),
                                    cornerRadius = if (gHeight == 0f) radius else CornerRadius(3.dp.toPx(), 3.dp.toPx())
                                )
                                bottomY -= pHeight + if (gHeight > 0f) 2.dp.toPx() else 0f
                            }
                            if (gHeight > 0f) {
                                drawRoundRect(
                                    color = groupColor,
                                    topLeft = Offset(x, (bottomY - gHeight).coerceAtLeast(topPad)),
                                    size = Size(barWidth, gHeight),
                                    cornerRadius = radius
                                )
                            }
                        } else {
                            // Subtle baseline tick for empty bucket
                            drawRoundRect(
                                color = gridColor,
                                topLeft = Offset(x, size.height - 3.dp.toPx()),
                                size = Size(barWidth, 3.dp.toPx()),
                                cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
                            )
                        }
                    }
                }

                Row(modifier = Modifier.fillMaxWidth()) {
                    buckets.forEach { bucket ->
                        Text(
                            text = bucket.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun SpendingTrendLineChartCard(
    buckets: List<TimeBucketSpend>,
    period: AnalyticsPeriod,
    sourceFilter: ExpenseSourceFilter,
    currencyCode: String,
    modifier: Modifier = Modifier
) {
    var cumulativeMode by remember { mutableStateOf(false) }
    val lineColor = when (sourceFilter) {
        ExpenseSourceFilter.GROUP -> MaterialTheme.colorScheme.tertiary
        else -> MaterialTheme.colorScheme.primary
    }
    val surfaceColor = MaterialTheme.colorScheme.surface
    val gridColor = MaterialTheme.colorScheme.outline.copy(alpha = 0.25f)

    val seriesValues = remember(buckets, sourceFilter, cumulativeMode) {
        val raw = buckets.map { it.amountFor(sourceFilter) }
        if (!cumulativeMode) {
            raw
        } else {
            var running = 0L
            raw.map {
                running += it
                running
            }
        }
    }
    val maxVal = (seriesValues.maxOrNull() ?: 0L).coerceAtLeast(1L)
    val hasAnyData = seriesValues.any { it > 0L }

    val animatedProgress by animateFloatAsState(
        targetValue = 1f,
        animationSpec = spring(stiffness = Spring.StiffnessLow),
        label = "lineReveal"
    )

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("line_chart_card"),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (period == AnalyticsPeriod.MONTHLY) {
                            "Monthly Spending Trend"
                        } else {
                            "Yearly Spending Trend"
                        },
                        style = MaterialTheme.typography.titleMedium
                    )
                    Text(
                        text = if (cumulativeMode) "Cumulative curve" else "Per-interval curve",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                        selected = !cumulativeMode,
                        onClick = { cumulativeMode = false },
                        label = { Text("Period") },
                        modifier = Modifier.testTag("trend_period_chip")
                    )
                    FilterChip(
                        selected = cumulativeMode,
                        onClick = { cumulativeMode = true },
                        label = { Text("Total") },
                        modifier = Modifier.testTag("trend_cumulative_chip")
                    )
                }
            }

            if (!hasAnyData) {
                EmptyChartNotice("Add expenses in this timeframe to see the spending curve.")
            } else {
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(150.dp)
                ) {
                    val count = seriesValues.size.coerceAtLeast(1)
                    val hPad = 14.dp.toPx()
                    val vPad = 12.dp.toPx()
                    val usableWidth = (size.width - hPad * 2f).coerceAtLeast(1f)
                    val usableHeight = (size.height - vPad * 2f).coerceAtLeast(1f)

                    for (step in 0..3) {
                        val y = vPad + usableHeight * (step / 3f)
                        drawLine(
                            color = gridColor,
                            start = Offset(0f, y),
                            end = Offset(size.width, y),
                            strokeWidth = 1.dp.toPx()
                        )
                    }

                    val points = seriesValues.mapIndexed { index, value ->
                        val x = if (count == 1) {
                            size.width / 2f
                        } else {
                            hPad + (index.toFloat() / (count - 1).toFloat()) * usableWidth
                        }
                        val fraction = (value.toFloat() / maxVal.toFloat()) * animatedProgress
                        val y = vPad + usableHeight * (1f - fraction)
                        Offset(x, y)
                    }

                    if (points.size >= 2) {
                        val linePath = Path().apply {
                            moveTo(points.first().x, points.first().y)
                            for (i in 1 until points.size) {
                                val prev = points[i - 1]
                                val curr = points[i]
                                val midX = (prev.x + curr.x) / 2f
                                cubicTo(midX, prev.y, midX, curr.y, curr.x, curr.y)
                            }
                        }

                        val fillPath = Path().apply {
                            addPath(linePath)
                            lineTo(points.last().x, size.height - vPad)
                            lineTo(points.first().x, size.height - vPad)
                            close()
                        }

                        drawPath(
                            path = fillPath,
                            brush = Brush.verticalGradient(
                                colors = listOf(
                                    lineColor.copy(alpha = 0.28f),
                                    lineColor.copy(alpha = 0.02f)
                                ),
                                startY = vPad,
                                endY = size.height - vPad
                            )
                        )

                        drawPath(
                            path = linePath,
                            color = lineColor,
                            style = Stroke(
                                width = 3.dp.toPx(),
                                cap = StrokeCap.Round,
                                join = StrokeJoin.Round
                            )
                        )
                    }

                    points.forEach { pt ->
                        drawCircle(
                            color = lineColor,
                            radius = 4.5.dp.toPx(),
                            center = pt
                        )
                        drawCircle(
                            color = surfaceColor,
                            radius = 2.dp.toPx(),
                            center = pt
                        )
                    }
                }

                Row(modifier = Modifier.fillMaxWidth()) {
                    buckets.forEach { bucket ->
                        Text(
                            text = bucket.label,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
fun ExpenseTypesRankedBarCard(
    items: List<CategoryBreakdownItem>,
    sourceFilter: ExpenseSourceFilter,
    currencyCode: String,
    modifier: Modifier = Modifier
) {
    val totalFiltered = items.sumOf { it.amountFor(sourceFilter) }.coerceAtLeast(1L)
    val maxCategoryCents = items.maxOfOrNull { it.amountFor(sourceFilter) }?.coerceAtLeast(1L) ?: 1L
    val personalColor = MaterialTheme.colorScheme.primary
    val groupColor = MaterialTheme.colorScheme.tertiary

    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("expense_types_bar_card"),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Text(
                text = "Expense Types Breakdown",
                style = MaterialTheme.typography.titleMedium
            )

            if (items.isEmpty()) {
                EmptyChartNotice("No expense categories to rank in this period.")
            } else {
                items.forEach { item ->
                    val amount = item.amountFor(sourceFilter)
                    val sharePct = ((amount * 100.0) / totalFiltered).roundToInt()
                    val barFraction = (amount.toFloat() / maxCategoryCents.toFloat()).coerceIn(0.03f, 1f)
                    val pFrac = if (sourceFilter == ExpenseSourceFilter.ALL && amount > 0L) {
                        item.personalCents.toFloat() / amount.toFloat()
                    } else if (sourceFilter == ExpenseSourceFilter.PERSONAL) 1f else 0f

                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(10.dp)
                                        .clip(CircleShape)
                                        .background(Color(item.category.colorHex))
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = item.category.label,
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Text(
                                text = "${formatCurrency(amount, currencyCode)} ($sharePct%)",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold
                            )
                        }

                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(10.dp)
                                .clip(RoundedCornerShape(5.dp))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                        ) {
                            if (sourceFilter == ExpenseSourceFilter.ALL) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth(barFraction)
                                        .height(10.dp)
                                ) {
                                    if (item.personalCents > 0L) {
                                        Box(
                                            modifier = Modifier
                                                .weight(pFrac.coerceAtLeast(0.01f))
                                                .height(10.dp)
                                                .background(personalColor)
                                        )
                                    }
                                    if (item.groupCents > 0L) {
                                        Box(
                                            modifier = Modifier
                                                .weight((1f - pFrac).coerceAtLeast(0.01f))
                                                .height(10.dp)
                                                .background(groupColor)
                                        )
                                    }
                                }
                            } else {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(barFraction)
                                        .height(10.dp)
                                        .background(Color(item.category.colorHex))
                                )
                            }
                        }

                        if (sourceFilter == ExpenseSourceFilter.ALL) {
                            val parts = buildList {
                                if (item.personalCents > 0L) {
                                    add("Personal ${formatCurrency(item.personalCents, currencyCode)}")
                                }
                                if (item.groupCents > 0L) {
                                    add("Group ${formatCurrency(item.groupCents, currencyCode)}")
                                }
                            }
                            if (parts.isNotEmpty()) {
                                Text(
                                    text = parts.joinToString("  •  "),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(color)
        )
        Spacer(modifier = Modifier.width(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun EmptyChartNotice(message: String) {
    Text(
        text = message,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(vertical = 12.dp)
    )
}
