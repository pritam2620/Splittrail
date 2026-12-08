package com.example.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PieChart
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.material.icons.filled.ViewList
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.domain.AccountAnalyticsCalculator
import com.example.domain.AnalyticsPeriod
import com.example.domain.ExpenseSourceFilter
import com.example.model.ExpenseGroup
import com.example.model.GroupExpense
import com.example.model.PersonalExpense
import com.example.model.formatCurrency
import com.example.ui.components.CategorySpendSlice
import com.example.ui.components.ExpenseTypesRankedBarCard
import com.example.ui.components.PersonalVsGroupBarChartCard
import com.example.ui.components.SpendingDonutChart
import com.example.ui.components.SpendingTrendLineChartCard
import java.util.Calendar

private enum class DashboardChartType(val label: String, val icon: ImageVector) {
    ALL("All Charts", Icons.Default.BarChart),
    BAR("Bar", Icons.Default.BarChart),
    LINE("Line", Icons.Default.ShowChart),
    DONUT("Donut", Icons.Default.PieChart),
    TYPES("By Type", Icons.Default.ViewList)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AccountDashboardSection(
    personalExpenses: List<PersonalExpense>,
    groupExpenses: List<GroupExpense>,
    groups: List<ExpenseGroup>,
    currentUserId: String,
    currencyCode: String
) {
    val now = remember { Calendar.getInstance() }
    var period by remember { mutableStateOf(AnalyticsPeriod.MONTHLY) }
    var selectedYear by remember { mutableIntStateOf(now.get(Calendar.YEAR)) }
    var selectedMonth by remember { mutableIntStateOf(now.get(Calendar.MONTH)) }
    var sourceFilter by remember { mutableStateOf(ExpenseSourceFilter.ALL) }
    var chartType by remember { mutableStateOf(DashboardChartType.ALL) }

    val summary = remember(
        personalExpenses,
        groupExpenses,
        groups,
        currentUserId,
        period,
        selectedYear,
        selectedMonth,
        sourceFilter
    ) {
        AccountAnalyticsCalculator.computeDashboardSummary(
            personalExpenses = personalExpenses,
            groupExpenses = groupExpenses,
            groups = groups,
            currentUserId = currentUserId,
            period = period,
            year = selectedYear,
            monthZeroBased = selectedMonth,
            sourceFilter = sourceFilter
        )
    }

    val donutSlices = remember(summary, sourceFilter) {
        summary.categoryBreakdown.mapNotNull { item ->
            val cents = item.amountFor(sourceFilter)
            if (cents > 0L) CategorySpendSlice(item.category, cents) else null
        }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Controls Card: Monthly/Yearly + Period Stepper + Source & Chart Type filters
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Spending Analytics Dashboard",
                    style = MaterialTheme.typography.titleMedium
                )

                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    AnalyticsPeriod.entries.forEachIndexed { index, item ->
                        SegmentedButton(
                            selected = period == item,
                            onClick = { period = item },
                            shape = SegmentedButtonDefaults.itemShape(
                                index = index,
                                count = AnalyticsPeriod.entries.size
                            ),
                            modifier = Modifier.testTag("period_${item.name.lowercase()}_button")
                        ) {
                            Text(item.label)
                        }
                    }
                }

                // Period navigation row
                Surface(
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp, vertical = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = {
                                if (period == AnalyticsPeriod.MONTHLY) {
                                    if (selectedMonth == 0) {
                                        selectedMonth = 11
                                        selectedYear -= 1
                                    } else {
                                        selectedMonth -= 1
                                    }
                                } else {
                                    selectedYear -= 1
                                }
                            },
                            modifier = Modifier.testTag("period_prev_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                                contentDescription = "Previous ${period.label.lowercase()}"
                            )
                        }

                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(
                                text = summary.periodLabel,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "${summary.filteredCount} expenses",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        IconButton(
                            onClick = {
                                if (period == AnalyticsPeriod.MONTHLY) {
                                    if (selectedMonth == 11) {
                                        selectedMonth = 0
                                        selectedYear += 1
                                    } else {
                                        selectedMonth += 1
                                    }
                                } else {
                                    selectedYear += 1
                                }
                            },
                            modifier = Modifier.testTag("period_next_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                                contentDescription = "Next ${period.label.lowercase()}"
                            )
                        }
                    }
                }

                // Source Filter Chips: All / Personal / Group
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ExpenseSourceFilter.entries.forEach { src ->
                        FilterChip(
                            selected = sourceFilter == src,
                            onClick = { sourceFilter = src },
                            label = { Text(src.label) },
                            modifier = Modifier.testTag("source_${src.name.lowercase()}_chip")
                        )
                    }
                }

                // Chart View Selector Chips
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DashboardChartType.entries.forEach { type ->
                        FilterChip(
                            selected = chartType == type,
                            onClick = { chartType = type },
                            leadingIcon = {
                                Icon(
                                    imageVector = type.icon,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            label = { Text(type.label) },
                            modifier = Modifier.testTag("chart_type_${type.name.lowercase()}_chip")
                        )
                    }
                }
            }
        }

        // KPI Summary Cards: Total, Personal, Group Share
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            MetricSummaryCard(
                label = "Total (${period.label})",
                amountText = formatCurrency(summary.combinedTotalCents, currencyCode),
                subtitle = "${summary.personalCount + summary.groupCount} total",
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                icon = null,
                modifier = Modifier.weight(1f)
            )
            MetricSummaryCard(
                label = "Personal",
                amountText = formatCurrency(summary.personalTotalCents, currencyCode),
                subtitle = "${summary.personalCount} logs",
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.primary,
                icon = Icons.Default.Person,
                modifier = Modifier.weight(1f)
            )
            MetricSummaryCard(
                label = "Group Share",
                amountText = formatCurrency(summary.groupTotalCents, currencyCode),
                subtitle = "${summary.groupCount} shared",
                containerColor = MaterialTheme.colorScheme.surface,
                contentColor = MaterialTheme.colorScheme.tertiary,
                icon = Icons.Default.Groups,
                modifier = Modifier.weight(1f)
            )
        }

        if (chartType == DashboardChartType.ALL || chartType == DashboardChartType.BAR) {
            PersonalVsGroupBarChartCard(
                buckets = summary.timeBuckets,
                period = period,
                sourceFilter = sourceFilter,
                currencyCode = currencyCode
            )
        }

        if (chartType == DashboardChartType.ALL || chartType == DashboardChartType.LINE) {
            SpendingTrendLineChartCard(
                buckets = summary.timeBuckets,
                period = period,
                sourceFilter = sourceFilter,
                currencyCode = currencyCode
            )
        }

        if (chartType == DashboardChartType.ALL || chartType == DashboardChartType.DONUT) {
            if (donutSlices.isNotEmpty()) {
                SpendingDonutChart(
                    slices = donutSlices,
                    currencyCode = currencyCode,
                    title = "Expense Types Donut Chart"
                )
            } else {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(
                            text = "Expense Types Donut Chart",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = "No expense categories recorded for ${summary.periodLabel}.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        }

        if (chartType == DashboardChartType.ALL || chartType == DashboardChartType.TYPES) {
            ExpenseTypesRankedBarCard(
                items = summary.categoryBreakdown,
                sourceFilter = sourceFilter,
                currencyCode = currencyCode
            )
        }
    }
}

@Composable
private fun MetricSummaryCard(
    label: String,
    amountText: String,
    subtitle: String,
    containerColor: androidx.compose.ui.graphics.Color,
    contentColor: androidx.compose.ui.graphics.Color,
    icon: ImageVector?,
    modifier: Modifier = Modifier
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = containerColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (icon != null) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = contentColor,
                        modifier = Modifier.size(14.dp)
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                }
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = amountText,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = contentColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}
