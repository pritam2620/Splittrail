package com.example.domain

import android.content.Context
import android.net.Uri
import com.example.model.ExpenseCategory
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Locale
import kotlin.math.roundToLong

data class ReceiptLineItem(
    val description: String,
    val amountCents: Long
)

data class ParsedReceiptDraft(
    val merchant: String,
    val title: String,
    val amountCents: Long?,
    val category: ExpenseCategory,
    val occurredAtMillis: Long?,
    val lineItems: List<ReceiptLineItem>,
    val rawText: String
)

object OfflineReceiptParser {

    private val currencyRegex = Regex("""(?:[$€£¥₹]|USD|EUR|GBP|INR)?\s*([0-9]{1,5}(?:,[0-9]{3})*\.[0-9]{2})""")
    private val totalKeywordRegex = Regex("""(?i)\b(grand\s*total|total\s*due|amount\s*due|balance\s*due|total|amount\s*paid)\b""")
    private val ignoreTotalLineRegex = Regex("""(?i)\b(subtotal|sub-total|tax|vat|gst|tip|change|discount|savings)\b""")
    private val datePatterns = listOf(
        Regex("""\b(\d{4}-\d{2}-\d{2})\b""") to "yyyy-MM-dd",
        Regex("""\b(\d{2}/\d{2}/\d{4})\b""") to "MM/dd/yyyy",
        Regex("""\b(\d{2}-\d{2}-\d{4})\b""") to "MM-dd-yyyy",
        Regex("""\b([A-Za-z]{3}\s+\d{1,2},\s+\d{4})\b""") to "MMM dd, yyyy"
    )

    suspend fun scanReceiptFromUri(context: Context, imageUri: Uri): Result<ParsedReceiptDraft> =
        withContext(Dispatchers.Default) {
            try {
                val inputImage = InputImage.fromFilePath(context, imageUri)
                val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
                val result = recognizer.process(inputImage).await()
                val draft = parseReceiptText(result.text)
                Result.success(draft)
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    fun parseReceiptText(rawText: String): ParsedReceiptDraft {
        val lines = rawText
            .lines()
            .map { it.trim() }
            .filter { it.isNotBlank() }

        val merchant = extractMerchant(lines)
        val totalCents = extractTotalCents(lines)
        val dateMillis = extractDateMillis(rawText)
        val category = guessCategory(rawText, merchant)
        val items = extractLineItems(lines)
        val title = if (merchant.isNotBlank()) "$merchant Receipt" else "Scanned Receipt"

        return ParsedReceiptDraft(
            merchant = merchant,
            title = title,
            amountCents = totalCents,
            category = category,
            occurredAtMillis = dateMillis,
            lineItems = items,
            rawText = rawText.trim()
        )
    }

    private fun extractMerchant(lines: List<String>): String {
        val candidate = lines
            .take(5)
            .firstOrNull { line ->
                line.length in 3..42 &&
                    line.any { it.isLetter() } &&
                    !line.contains("receipt", ignoreCase = true) &&
                    !line.contains("invoice", ignoreCase = true) &&
                    !line.contains("welcome", ignoreCase = true) &&
                    !line.matches(Regex("""^[\d\s\-/:.#]+$"""))
            }
        return candidate?.take(60) ?: ""
    }

    private fun extractTotalCents(lines: List<String>): Long? {
        // 1. Prefer lines containing total keywords (excluding subtotal/tax)
        val keywordCandidates = mutableListOf<Long>()
        for (index in lines.indices) {
            val line = lines[index]
            if (totalKeywordRegex.containsMatchIn(line) && !ignoreTotalLineRegex.containsMatchIn(line)) {
                extractAmountsInLine(line).lastOrNull()?.let { keywordCandidates += it }
                if (extractAmountsInLine(line).isEmpty() && index + 1 < lines.size) {
                    extractAmountsInLine(lines[index + 1]).lastOrNull()?.let { keywordCandidates += it }
                }
            }
        }
        if (keywordCandidates.isNotEmpty()) {
            return keywordCandidates.maxOrNull()
        }

        // 2. Fallback: largest currency amount across the bottom 60% of the receipt
        val startIndex = (lines.size * 0.4).toInt().coerceAtMost(lines.lastIndex.coerceAtLeast(0))
        val bottomAmounts = lines.drop(startIndex).flatMap { extractAmountsInLine(it) }
        if (bottomAmounts.isNotEmpty()) {
            return bottomAmounts.maxOrNull()
        }

        // 3. Last resort: any currency amount in the receipt
        return lines.flatMap { extractAmountsInLine(it) }.maxOrNull()
    }

    private fun extractAmountsInLine(line: String): List<Long> =
        currencyRegex.findAll(line).mapNotNull { match ->
            val numeric = match.groupValues.getOrNull(1)?.replace(",", "")?.toDoubleOrNull()
            if (numeric != null && numeric > 0.0 && numeric < 1_000_000.0) {
                (numeric * 100.0).roundToLong()
            } else {
                null
            }
        }.toList()

    private fun extractDateMillis(rawText: String): Long? {
        for ((regex, pattern) in datePatterns) {
            val match = regex.find(rawText)?.groupValues?.getOrNull(1) ?: continue
            try {
                val sdf = SimpleDateFormat(pattern, Locale.US).apply { isLenient = false }
                val parsed = sdf.parse(match)
                if (parsed != null) return parsed.time
            } catch (_: Exception) {
                // Try next date format
            }
        }
        return null
    }

    private fun extractLineItems(lines: List<String>): List<ReceiptLineItem> {
        val items = mutableListOf<ReceiptLineItem>()
        for (line in lines) {
            if (totalKeywordRegex.containsMatchIn(line) || ignoreTotalLineRegex.containsMatchIn(line)) {
                continue
            }
            val match = currencyRegex.findAll(line).lastOrNull() ?: continue
            val amount = match.groupValues.getOrNull(1)?.replace(",", "")?.toDoubleOrNull() ?: continue
            if (amount <= 0.0) continue
            val label = line.substring(0, match.range.first).trim().trimEnd('-', ':', '.')
            if (label.length >= 2 && label.any { it.isLetter() }) {
                items += ReceiptLineItem(
                    description = label.take(48),
                    amountCents = (amount * 100.0).roundToLong()
                )
            }
        }
        return items.take(12)
    }

    private fun guessCategory(rawText: String, merchant: String): ExpenseCategory {
        val text = "$merchant $rawText".lowercase(Locale.ROOT)
        return when {
            listOf("hotel", "inn", "resort", "airbnb", "hostel", "motel", "lodge").any { it in text } ->
                ExpenseCategory.LODGING
            listOf("uber", "lyft", "taxi", "metro", "rail", "airline", "flight", "fuel", "gas", "parking", "train").any { it in text } ->
                ExpenseCategory.TRANSPORT
            listOf("grocery", "supermarket", "whole foods", "trader joe", "produce", "mart", "bakery").any { it in text } ->
                ExpenseCategory.GROCERIES
            listOf("cafe", "coffee", "restaurant", "bistro", "kitchen", "grill", "pizza", "sushi", "bar", "diner", "latte").any { it in text } ->
                ExpenseCategory.FOOD
            listOf("museum", "cinema", "theater", "tickets", "concert", "park", "tour").any { it in text } ->
                ExpenseCategory.ENTERTAINMENT
            listOf("electric", "water", "internet", "utility", "bill").any { it in text } ->
                ExpenseCategory.UTILITIES
            listOf("store", "shop", "mall", "outlet", "apparel", "pharmacy").any { it in text } ->
                ExpenseCategory.SHOPPING
            else -> ExpenseCategory.OTHER
        }
    }
}
