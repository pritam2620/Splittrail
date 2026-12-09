package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.ExpenseCategory
import com.example.model.PersonalExpense
import com.example.model.UserProfile
import com.example.model.formatCurrency
import com.example.ui.components.CategorySpendSlice
import com.example.ui.components.SpendingDonutChart
import com.example.ui.theme.LocalSplitTrailColors
import com.example.viewmodel.UiState
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
fun PersonalScreen(
    profileState: UiState<UserProfile?>,
    expensesState: UiState<List<PersonalExpense>>,
    selectedCategory: ExpenseCategory?,
    searchQuery: String,
    groupCount: Int,
    onSelectCategory: (ExpenseCategory?) -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onEditExpense: (PersonalExpense) -> Unit,
    onDeleteExpense: (String) -> Unit,
    onOpenAddExpense: (openScanner: Boolean) -> Unit,
    onNavigateToGroups: () -> Unit,
    modifier: Modifier = Modifier
) {
    val profile = (profileState as? UiState.Success)?.data
    val currency = profile?.defaultCurrency ?: "USD"
    val budgetCents = profile?.monthlyBudgetCents ?: 150000L

    when (expensesState) {
        is UiState.Loading -> {
            Box(modifier = modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        }

        is UiState.Error -> {
            Box(
                modifier = modifier
                    .fillMaxSize()
                    .padding(24.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = expensesState.message,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyLarge
                )
            }
        }

        is UiState.Success -> {
            val allExpenses = expensesState.data
            val monthStartMillis = remember {
                Calendar.getInstance().apply {
                    set(Calendar.DAY_OF_MONTH, 1)
                    set(Calendar.HOUR_OF_DAY, 0)
                    set(Calendar.MINUTE, 0)
                    set(Calendar.SECOND, 0)
                    set(Calendar.MILLISECOND, 0)
                }.timeInMillis
            }
            val monthlyTotalCents = remember(allExpenses, monthStartMillis) {
                allExpenses.filter { it.occurredAtMillis >= monthStartMillis }.sumOf { it.amountCents }
            }

            val filteredExpenses = remember(allExpenses, selectedCategory, searchQuery) {
                allExpenses.filter { exp ->
                    val matchesCategory = selectedCategory == null || exp.categoryEnum() == selectedCategory
                    val q = searchQuery.trim()
                    val matchesQuery = q.isEmpty() ||
                        exp.title.contains(q, ignoreCase = true) ||
                        exp.merchant.contains(q, ignoreCase = true) ||
                        (exp.notes?.contains(q, ignoreCase = true) == true)
                    matchesCategory && matchesQuery
                }
            }

            val chartSlices = remember(filteredExpenses) {
                filteredExpenses
                    .groupBy { it.categoryEnum() }
                    .map { (cat, list) -> CategorySpendSlice(cat, list.sumOf { it.amountCents }) }
                    .sortedByDescending { it.amountCents }
            }

            LazyColumn(
                modifier = modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, top = 16.dp, end = 16.dp, bottom = 88.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                item {
                    PersonalHeroCard(
                        displayName = profile?.displayName ?: "Traveler",
                        monthlyTotalCents = monthlyTotalCents,
                        budgetCents = budgetCents,
                        currency = currency,
                        groupCount = groupCount,
                        onOpenScanner = { onOpenAddExpense(true) },
                        onNavigateToGroups = onNavigateToGroups
                    )
                }

                if (chartSlices.isNotEmpty()) {
                    item {
                        SpendingDonutChart(
                            slices = chartSlices,
                            currencyCode = currency
                        )
                    }
                }

                item {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = onSearchQueryChange,
                        placeholder = { Text("Search personal expenses or merchants") },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { onSearchQueryChange("") }) {
                                    Icon(Icons.Default.Close, contentDescription = "Clear search")
                                }
                            }
                        },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("personal_search_input")
                    )
                }

                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = selectedCategory == null,
                            onClick = { onSelectCategory(null) },
                            label = { Text("All") },
                            modifier = Modifier.testTag("filter_all")
                        )
                        ExpenseCategory.entries.forEach { category ->
                            FilterChip(
                                selected = selectedCategory == category,
                                onClick = {
                                    onSelectCategory(if (selectedCategory == category) null else category)
                                },
                                label = { Text(category.label) },
                                modifier = Modifier.testTag("filter_${category.name.lowercase()}")
                            )
                        }
                    }
                }

                if (filteredExpenses.isEmpty()) {
                    item {
                        EmptyPersonalState(
                            hasAnyExpenses = allExpenses.isNotEmpty(),
                            onScanClick = { onOpenAddExpense(true) },
                            onManualClick = { onOpenAddExpense(false) }
                        )
                    }
                } else {
                    items(filteredExpenses, key = { it.id }) { expense ->
                        PersonalExpenseCard(
                            expense = expense,
                            currency = currency,
                            onEdit = { onEditExpense(expense) },
                            onDelete = { onDeleteExpense(expense.id) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun PersonalHeroCard(
    displayName: String,
    monthlyTotalCents: Long,
    budgetCents: Long,
    currency: String,
    groupCount: Int,
    onOpenScanner: () -> Unit,
    onNavigateToGroups: () -> Unit
) {
    val extendedColors = LocalSplitTrailColors.current
    val progress = if (budgetCents > 0L) {
        (monthlyTotalCents.toFloat() / budgetCents.toFloat()).coerceIn(0f, 1f)
    } else 0f
    val overBudget = budgetCents > 0L && monthlyTotalCents > budgetCents

    Card(
        shape = MaterialTheme.shapes.large,
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(
                        colors = listOf(
                            MaterialTheme.colorScheme.primary,
                            Color(0xFF0A4938)
                        )
                    )
                )
                .padding(20.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = "Hi $displayName",
                            style = MaterialTheme.typography.labelLarge,
                            color = Color(0xFFD4F2E7)
                        )
                        Text(
                            text = formatCurrency(monthlyTotalCents, currency),
                            style = MaterialTheme.typography.displaySmall,
                            color = Color.White,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Personal spend this month",
                            style = MaterialTheme.typography.bodySmall,
                            color = Color(0xFFD4F2E7)
                        )
                    }

                    Surface(
                        onClick = onOpenScanner,
                        color = Color(0x33FFFFFF),
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.testTag("hero_scan_receipt_button")
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.DocumentScanner,
                                contentDescription = "Scan receipt offline",
                                tint = Color.White
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Offline Scan",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White
                            )
                        }
                    }
                }

                if (budgetCents > 0L) {
                    LinearProgressIndicator(
                        progress = { progress },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(CircleShape),
                        color = if (overBudget) extendedColors.negative else Color(0xFF4FD9AE),
                        trackColor = Color(0x33FFFFFF)
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "Budget ${formatCurrency(budgetCents, currency)}",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color(0xFFD4F2E7)
                        )
                        Surface(
                            onClick = onNavigateToGroups,
                            color = Color(0x22FFFFFF),
                            shape = CircleShape
                        ) {
                            Text(
                                text = "$groupCount Shared Groups →",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color.White,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PersonalExpenseCard(
    expense: PersonalExpense,
    currency: String,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val category = expense.categoryEnum()
    val dateLabel = remember(expense.occurredAtMillis) {
        SimpleDateFormat("MMM d, yyyy", Locale.getDefault()).format(Date(expense.occurredAtMillis))
    }

    Card(
        onClick = onEdit,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("personal_expense_card_${expense.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 14.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(Color(category.colorHex).copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = category.label.take(2).uppercase(),
                    style = MaterialTheme.typography.labelLarge,
                    color = Color(category.colorHex),
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = expense.title,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val subtitle = listOfNotNull(
                    expense.merchant.takeIf { it.isNotBlank() },
                    category.label,
                    dateLabel
                ).joinToString(" • ")
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (!expense.receiptSummary.isNullOrBlank()) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(top = 4.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.ReceiptLong,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = "Offline receipt scanned",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            Text(
                text = formatCurrency(expense.amountCents, currency),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )

            IconButton(
                onClick = onEdit,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("edit_personal_${expense.id}")
            ) {
                Icon(
                    imageVector = Icons.Default.Edit,
                    contentDescription = "Edit expense",
                    tint = MaterialTheme.colorScheme.primary
                )
            }

            IconButton(
                onClick = onDelete,
                modifier = Modifier
                    .size(48.dp)
                    .testTag("delete_personal_${expense.id}")
            ) {
                Icon(
                    imageVector = Icons.Default.DeleteOutline,
                    contentDescription = "Delete expense",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
private fun EmptyPersonalState(
    hasAnyExpenses: Boolean,
    onScanClick: () -> Unit,
    onManualClick: () -> Unit
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_empty_receipts),
                contentDescription = "No expenses yet illustration",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(150.dp)
                    .clip(MaterialTheme.shapes.medium)
            )
            Text(
                text = if (hasAnyExpenses) "No matching expenses" else "Start your spending ledger",
                style = MaterialTheme.typography.titleMedium
            )
            Text(
                text = if (hasAnyExpenses) {
                    "Try clearing your category filter or search text."
                } else {
                    "Scan a paper receipt offline or log an expense manually."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (!hasAnyExpenses) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = onScanClick,
                        modifier = Modifier.testTag("empty_scan_button")
                    ) {
                        Text("Scan Receipt")
                    }
                    Surface(
                        onClick = onManualClick,
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        shape = MaterialTheme.shapes.small,
                        modifier = Modifier.testTag("empty_manual_button")
                    ) {
                        Text(
                            text = "Add Manually",
                            style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                        )
                    }
                }
            }
        }
    }
}
