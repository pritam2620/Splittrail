package com.example.ui.screens

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.ReceiptLong
import androidx.compose.material.icons.filled.TextSnippet
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.example.domain.ParsedReceiptDraft
import com.example.domain.SettlementCalculator
import com.example.domain.YearMonthKey
import com.example.model.ExpenseCategory
import com.example.model.ExpenseGroup
import com.example.model.ExpensePaymentSource
import com.example.model.GROUP_FUND_PAYER_ID
import com.example.model.GroupExpense
import com.example.model.GroupMember
import com.example.model.PersonalExpense
import com.example.model.SplitScope
import com.example.model.SplitType
import com.example.model.formatCurrency
import com.example.model.parseAmountToCents
import com.example.ui.components.OsmLocationPickerDialog
import com.example.viewmodel.GroupDetailUiModel
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddExpenseBottomSheet(
    groups: List<ExpenseGroup>,
    initialGroupId: String?,
    selectedGroupDetail: GroupDetailUiModel? = null,
    editingPersonalExpense: PersonalExpense? = null,
    editingGroupExpense: GroupExpense? = null,
    defaultCurrency: String,
    isScanningReceipt: Boolean,
    scannedDraft: ParsedReceiptDraft?,
    onScanReceiptUri: (Uri) -> Unit,
    onParseReceiptText: (String) -> Unit,
    onClearScannedDraft: () -> Unit,
    onAddMemberToGroup: (ExpenseGroup, String, (GroupMember) -> Unit) -> Unit,
    onShowMessage: (String) -> Unit,
    onSavePersonal: (
        title: String,
        merchant: String,
        amountCents: Long,
        category: ExpenseCategory,
        occurredAtMillis: Long,
        notes: String?,
        receiptSummary: String?
    ) -> Unit,
    onSaveGroup: (
        group: ExpenseGroup,
        title: String,
        merchant: String,
        amountCents: Long,
        category: ExpenseCategory,
        paidByMemberId: String,
        paymentSource: ExpensePaymentSource,
        fundPaidCents: Long?,
        splitScope: SplitScope,
        splitType: SplitType,
        participantIds: List<String>,
        splits: Map<String, Long>,
        latitude: Double?,
        longitude: Double?,
        locationLabel: String?,
        receiptSummary: String?,
        occurredAtMillis: Long
    ) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val isEditingPersonal = editingPersonalExpense != null
    val isEditingGroup = editingGroupExpense != null
    val isEditMode = isEditingPersonal || isEditingGroup
    val editKey = editingPersonalExpense?.id ?: editingGroupExpense?.id ?: "new"

    var isGroupMode by remember(editKey, initialGroupId, groups) {
        mutableStateOf(
            when {
                isEditingGroup -> true
                isEditingPersonal -> false
                else -> initialGroupId != null && groups.isNotEmpty()
            }
        )
    }
    var selectedGroupId by remember(editKey, initialGroupId, groups) {
        mutableStateOf(editingGroupExpense?.groupId ?: initialGroupId ?: groups.firstOrNull()?.id)
    }
    val selectedGroup = groups.firstOrNull { it.id == selectedGroupId } ?: groups.firstOrNull()

    var title by remember(editKey) {
        mutableStateOf(editingPersonalExpense?.title ?: editingGroupExpense?.title ?: "")
    }
    var merchant by remember(editKey) {
        mutableStateOf(editingPersonalExpense?.merchant ?: editingGroupExpense?.merchant ?: "")
    }
    var amountText by remember(editKey) {
        val initialCents = editingPersonalExpense?.amountCents ?: editingGroupExpense?.amountCents
        mutableStateOf(
            if (initialCents != null && initialCents > 0L) {
                String.format(Locale.US, "%.2f", initialCents / 100.0)
            } else {
                ""
            }
        )
    }
    var category by remember(editKey) {
        mutableStateOf(
            editingPersonalExpense?.categoryEnum()
                ?: editingGroupExpense?.categoryEnum()
                ?: ExpenseCategory.FOOD
        )
    }
    var notes by remember(editKey) {
        mutableStateOf(editingPersonalExpense?.notes ?: "")
    }
    var occurredAtMillis by remember(editKey) {
        mutableStateOf(
            editingPersonalExpense?.occurredAtMillis
                ?: editingGroupExpense?.occurredAtMillis
                ?: System.currentTimeMillis()
        )
    }
    var receiptSummary by remember(editKey) {
        mutableStateOf(editingPersonalExpense?.receiptSummary ?: editingGroupExpense?.receiptSummary)
    }

    val matchingGroupDetail = selectedGroupDetail?.takeIf { selectedGroup != null && it.group.id == selectedGroup.id }
    val availableFundForSelectedMonth = remember(matchingGroupDetail, occurredAtMillis, editingGroupExpense) {
        matchingGroupDetail?.let { detail ->
            val monthKey = YearMonthKey.fromMillis(occurredAtMillis)
            val baseAvailable = detail.fundSummary.availableBalanceThroughMonth(
                month = monthKey,
                allContributions = detail.fundContributions,
                allExpenses = detail.expenses
            )
            // If editing an existing fund expense in this same month, add back its old fund draw
            val editedCreditBack = editingGroupExpense?.let { old ->
                if (YearMonthKey.fromMillis(old.occurredAtMillis) <= monthKey) old.resolvedFundPaidCents()
                else 0L
            } ?: 0L
            baseAvailable + editedCreditBack
        }
    }

    // Group splitting state
    var paymentSource by remember(editKey, selectedGroup?.id) {
        val initialSource = editingGroupExpense?.paymentSourceEnum()
            ?: if (availableFundForSelectedMonth != null && availableFundForSelectedMonth > 0L) {
                ExpensePaymentSource.FUND
            } else {
                ExpensePaymentSource.MEMBER
            }
        mutableStateOf(initialSource)
    }
    var paidByMemberId by remember(editKey, selectedGroup?.id) {
        val initialPayer = editingGroupExpense?.paidByMemberId?.takeIf { it.isNotBlank() }
            ?: if (paymentSource == ExpensePaymentSource.FUND) GROUP_FUND_PAYER_ID
            else selectedGroup?.members?.firstOrNull()?.id ?: ""
        mutableStateOf(initialPayer)
    }
    var fundPaidAmountText by remember(editKey, selectedGroup?.id) {
        val initialFund = editingGroupExpense?.resolvedFundPaidCents() ?: 0L
        mutableStateOf(
            if (initialFund > 0L) String.format(Locale.US, "%.2f", initialFund / 100.0) else ""
        )
    }
    var splitScope by remember(editKey) {
        mutableStateOf(editingGroupExpense?.splitScopeEnum() ?: SplitScope.ALL)
    }
    var splitType by remember(editKey) {
        mutableStateOf(editingGroupExpense?.splitTypeEnum() ?: SplitType.EQUAL)
    }
    var selectedParticipantIds by remember(editKey, selectedGroup?.id) {
        mutableStateOf(
            editingGroupExpense?.let { exp ->
                exp.participantIds.ifEmpty { exp.splits.keys.toList() }
            } ?: selectedGroup?.members?.map { it.id } ?: emptyList()
        )
    }
    val exactInputs = remember(editKey, selectedGroup?.id) {
        mutableStateMapOf<String, String>().apply {
            editingGroupExpense?.splits?.forEach { (id, cents) ->
                put(id, String.format(Locale.US, "%.2f", cents / 100.0))
            }
        }
    }
    val percentInputs = remember(editKey, selectedGroup?.id) {
        mutableStateMapOf<String, String>().apply {
            val totalCents = editingGroupExpense?.amountCents ?: 0L
            if (editingGroupExpense != null && totalCents > 0L) {
                editingGroupExpense.splits.forEach { (id, cents) ->
                    val pct = (cents * 100.0) / totalCents
                    put(id, formatPercentInput(pct))
                }
            }
        }
    }

    // Optional OpenStreetMap pin state
    var pinnedLat by remember(editKey) { mutableStateOf(editingGroupExpense?.latitude) }
    var pinnedLon by remember(editKey) { mutableStateOf(editingGroupExpense?.longitude) }
    var pinnedLabel by remember(editKey) { mutableStateOf(editingGroupExpense?.locationLabel) }
    var showMapPicker by remember { mutableStateOf(false) }
    var showPasteTextDialog by remember { mutableStateOf(false) }
    var showDatePicker by remember { mutableStateOf(false) }

    var pendingCameraUri by remember { mutableStateOf<Uri?>(null) }
    var validationError by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(scannedDraft) {
        if (scannedDraft != null) {
            if (scannedDraft.title.isNotBlank()) title = scannedDraft.title
            if (scannedDraft.merchant.isNotBlank()) merchant = scannedDraft.merchant
            scannedDraft.amountCents?.let { cents ->
                amountText = String.format(Locale.US, "%.2f", cents / 100.0)
            }
            category = scannedDraft.category
            scannedDraft.occurredAtMillis?.let { occurredAtMillis = it }
            receiptSummary = scannedDraft.rawText.take(450).ifBlank { null }
        }
    }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            onScanReceiptUri(uri)
        }
    }

    val takePictureLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicture()
    ) { success ->
        val uri = pendingCameraUri
        if (success && uri != null) {
            onScanReceiptUri(uri)
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            val uri = createTempReceiptUri(context)
            pendingCameraUri = uri
            try {
                takePictureLauncher.launch(uri)
            } catch (_: Exception) {
                onShowMessage("Camera unavailable on this device — pick a photo or paste receipt text.")
            }
        } else {
            onShowMessage("Camera permission denied. You can still pick a photo without permissions.")
        }
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = when {
                        isEditingGroup -> "Modify Shared Expense"
                        isEditingPersonal -> "Modify Personal Expense"
                        initialGroupId == null -> "Add Personal Expense"
                        else -> "Add Expense"
                    },
                    style = MaterialTheme.typography.headlineSmall
                )
                IconButton(onClick = {
                    onClearScannedDraft()
                    onDismiss()
                }) {
                    Icon(Icons.Default.Close, contentDescription = "Close expense editor")
                }
            }

            // Offline Receipt Scanner Card
            Card(
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            Icons.Default.ReceiptLong,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Offline Receipt Scanner (On-Device ML)",
                            style = MaterialTheme.typography.titleSmall
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilledTonalButton(
                            onClick = {
                                val hasCam = ContextCompat.checkSelfPermission(
                                    context,
                                    Manifest.permission.CAMERA
                                ) == PackageManager.PERMISSION_GRANTED
                                if (hasCam) {
                                    val uri = createTempReceiptUri(context)
                                    pendingCameraUri = uri
                                    try {
                                        takePictureLauncher.launch(uri)
                                    } catch (_: Exception) {
                                        onShowMessage("No camera app available — use Photo Picker or Paste Text.")
                                    }
                                } else {
                                    cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
                                }
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("scan_camera_button")
                        ) {
                            Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Camera")
                        }
                        FilledTonalButton(
                            onClick = {
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("scan_gallery_button")
                        ) {
                            Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Photo")
                        }
                        OutlinedButton(
                            onClick = { showPasteTextDialog = true },
                            modifier = Modifier
                                .weight(1f)
                                .testTag("scan_paste_text_button")
                        ) {
                            Icon(Icons.Default.TextSnippet, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Text")
                        }
                    }

                    if (isScanningReceipt) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        Text(
                            text = "Scanning receipt offline on device...",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    scannedDraft?.takeIf { it.lineItems.isNotEmpty() }?.let { draft ->
                        Surface(
                            color = MaterialTheme.colorScheme.surface,
                            shape = MaterialTheme.shapes.small,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(
                                    text = "Detected items (${draft.lineItems.size})",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                                draft.lineItems.take(4).forEach { item ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = item.description,
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                        Text(
                                            text = formatCurrency(
                                                item.amountCents,
                                                selectedGroup?.currency ?: defaultCurrency
                                            ),
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            val hasOpenGroupContext = initialGroupId != null && selectedGroup != null
            if (!isEditMode && hasOpenGroupContext) {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = !isGroupMode,
                        onClick = { isGroupMode = false },
                        shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                        modifier = Modifier.testTag("mode_personal_button")
                    ) {
                        Text("Personal")
                    }
                    SegmentedButton(
                        selected = isGroupMode,
                        onClick = { isGroupMode = true },
                        shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                        modifier = Modifier.testTag("mode_group_button")
                    ) {
                        Text("Shared Expense")
                    }
                }
            }

            if ((isEditingGroup || (isGroupMode && hasOpenGroupContext)) && selectedGroup != null) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = CircleShape
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                    ) {
                        Icon(
                            Icons.Default.Groups,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "${selectedGroup.name} • ${selectedGroup.currency}",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
            }

            OutlinedTextField(
                value = title,
                onValueChange = { title = it.take(80) },
                label = { Text("Expense Title") },
                placeholder = { Text("e.g., Team Dinner, Train Ticket") },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("expense_title_input")
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = amountText,
                    onValueChange = { amountText = it },
                    label = { Text("Amount (${selectedGroup?.currency ?: defaultCurrency})") },
                    placeholder = { Text("0.00") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier
                        .weight(1f)
                        .testTag("expense_amount_input")
                )
                OutlinedTextField(
                    value = merchant,
                    onValueChange = { merchant = it.take(80) },
                    label = { Text("Merchant") },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("expense_merchant_input")
                )
            }

            // Manual Expense Date selector (Today / Yesterday / Calendar Picker)
            val dateLabel = remember(occurredAtMillis) {
                SimpleDateFormat("EEE, MMM d, yyyy", Locale.getDefault()).format(Date(occurredAtMillis))
            }
            val isTodaySelected = remember(occurredAtMillis) {
                isSameLocalDay(occurredAtMillis, System.currentTimeMillis())
            }
            val isYesterdaySelected = remember(occurredAtMillis) {
                isSameLocalDay(occurredAtMillis, yesterdayNoonMillis())
            }

            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Expense Date", style = MaterialTheme.typography.labelLarge)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FilterChip(
                        selected = isTodaySelected,
                        onClick = { occurredAtMillis = System.currentTimeMillis() },
                        label = { Text("Today") },
                        modifier = Modifier.testTag("date_today_chip")
                    )
                    FilterChip(
                        selected = isYesterdaySelected,
                        onClick = { occurredAtMillis = yesterdayNoonMillis() },
                        label = { Text("Yesterday") },
                        modifier = Modifier.testTag("date_yesterday_chip")
                    )
                    FilterChip(
                        selected = !isTodaySelected && !isYesterdaySelected,
                        onClick = { showDatePicker = true },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Default.CalendarToday,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = { Text(dateLabel) },
                        modifier = Modifier.testTag("expense_date_picker_button")
                    )
                }
            }

            // Category chips
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("Category", style = MaterialTheme.typography.labelLarge)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ExpenseCategory.entries.forEach { item ->
                        FilterChip(
                            selected = category == item,
                            onClick = { category = item },
                            label = { Text(item.label) }
                        )
                    }
                }
            }

            if (isGroupMode && selectedGroup != null) {
                if (!isEditingGroup && initialGroupId == null && groups.size > 1) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text("Group / Trip", style = MaterialTheme.typography.labelLarge)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            groups.forEach { grp ->
                                FilterChip(
                                    selected = grp.id == selectedGroup.id,
                                    onClick = { selectedGroupId = grp.id },
                                    label = { Text(grp.name) }
                                )
                            }
                        }
                    }
                }

                GroupSplitSection(
                    group = selectedGroup,
                    amountCentsPreview = parseAmountToCents(amountText) ?: 0L,
                    availableFundCents = availableFundForSelectedMonth,
                    paymentSource = paymentSource,
                    onPaymentSourceChange = { paymentSource = it },
                    fundPaidAmountText = fundPaidAmountText,
                    onFundPaidAmountTextChange = { fundPaidAmountText = it },
                    paidByMemberId = paidByMemberId,
                    onPaidByChange = { paidByMemberId = it },
                    splitScope = splitScope,
                    onSplitScopeChange = { splitScope = it },
                    selectedParticipantIds = selectedParticipantIds,
                    onSelectedParticipantIdsChange = { selectedParticipantIds = it },
                    splitType = splitType,
                    onSplitTypeChange = { splitType = it },
                    exactInputs = exactInputs,
                    percentInputs = percentInputs,
                    onAddMemberToGroup = onAddMemberToGroup
                )

                // Optional Trip Map Pin
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    OutlinedButton(
                        onClick = { showMapPicker = true },
                        modifier = Modifier
                            .weight(1f)
                            .testTag("pin_osm_location_button")
                    ) {
                        Icon(Icons.Default.LocationOn, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            pinnedLabel?.let { "Pinned: $it" } ?: "Pin on OpenStreetMap (Optional)"
                        )
                    }
                    if (pinnedLat != null) {
                        IconButton(onClick = {
                            pinnedLat = null
                            pinnedLon = null
                            pinnedLabel = null
                        }) {
                            Icon(Icons.Default.Close, contentDescription = "Clear map pin")
                        }
                    }
                }
            } else {
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it.take(300) },
                    label = { Text("Notes (optional)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            validationError?.let { err ->
                Surface(
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    shape = MaterialTheme.shapes.small,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = err,
                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(10.dp)
                    )
                }
            }

            Button(
                onClick = {
                    validationError = null
                    val parsedCents = parseAmountToCents(amountText)
                    if (title.isBlank()) {
                        validationError = "Please enter an expense title."
                        return@Button
                    }
                    if (parsedCents == null || parsedCents <= 0L) {
                        validationError = "Enter a valid positive amount."
                        return@Button
                    }

                    if (!isGroupMode || selectedGroup == null) {
                        onSavePersonal(
                            title,
                            merchant,
                            parsedCents,
                            category,
                            occurredAtMillis,
                            notes.takeIf { it.isNotBlank() },
                            receiptSummary
                        )
                    } else {
                        val validMemberIds = selectedGroup.members.map { it.id }.toSet()
                        val participants = if (splitScope == SplitScope.ALL) {
                            selectedGroup.members.map { it.id }
                        } else {
                            selectedParticipantIds.filter { it in validMemberIds }
                        }
                        val exactMap = participants.associateWith { id ->
                            parseAmountToCents(exactInputs[id] ?: "0") ?: 0L
                        }
                        val percentMap = participants.associateWith { id ->
                            (percentInputs[id] ?: "0").trim().toDoubleOrNull() ?: 0.0
                        }
                        val splitResult = SettlementCalculator.computeSplits(
                            amountCents = parsedCents,
                            participantIds = participants,
                            splitType = splitType,
                            exactInputsCents = exactMap,
                            percentInputs = percentMap
                        )
                        if (!splitResult.isValid) {
                            validationError = splitResult.errorMessage ?: "Invalid split distribution."
                            return@Button
                        }
                        val resolvedFundPaidCents = when (paymentSource) {
                            ExpensePaymentSource.MEMBER -> 0L
                            ExpensePaymentSource.FUND -> parsedCents
                            ExpensePaymentSource.FUND_PLUS_MEMBER -> {
                                val entered = parseAmountToCents(fundPaidAmountText) ?: 0L
                                if (entered <= 0L || entered >= parsedCents) {
                                    validationError = "Fund portion must be between 0.01 and total expense amount."
                                    return@Button
                                }
                                entered
                            }
                        }
                        val resolvedPaidBy = when (paymentSource) {
                            ExpensePaymentSource.FUND -> GROUP_FUND_PAYER_ID
                            ExpensePaymentSource.MEMBER,
                            ExpensePaymentSource.FUND_PLUS_MEMBER -> {
                                paidByMemberId.takeIf { it.isNotBlank() && it != GROUP_FUND_PAYER_ID }
                                    ?: selectedGroup.members.first().id
                            }
                        }
                        onSaveGroup(
                            selectedGroup,
                            title,
                            merchant,
                            parsedCents,
                            category,
                            resolvedPaidBy,
                            paymentSource,
                            resolvedFundPaidCents,
                            splitScope,
                            splitType,
                            participants,
                            splitResult.splits,
                            pinnedLat,
                            pinnedLon,
                            pinnedLabel,
                            receiptSummary,
                            occurredAtMillis
                        )
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("save_expense_button")
            ) {
                Text(
                    text = when {
                        isEditingGroup -> "Update Shared Expense"
                        isEditingPersonal -> "Update Personal Expense"
                        isGroupMode -> "Save Shared Expense"
                        else -> "Save Personal Expense"
                    },
                    fontWeight = FontWeight.SemiBold
                )
            }

            Spacer(modifier = Modifier.height(12.dp))
        }
    }

    if (showMapPicker) {
        OsmLocationPickerDialog(
            initialLat = pinnedLat,
            initialLon = pinnedLon,
            initialLabel = pinnedLabel ?: merchant.ifBlank { title },
            onDismiss = { showMapPicker = false },
            onConfirm = { lat, lon, label ->
                pinnedLat = lat
                pinnedLon = lon
                pinnedLabel = label
                showMapPicker = false
            }
        )
    }

    if (showPasteTextDialog) {
        var rawReceiptText by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showPasteTextDialog = false },
            title = { Text("Paste Receipt Text (Offline)") },
            text = {
                OutlinedTextField(
                    value = rawReceiptText,
                    onValueChange = { rawReceiptText = it },
                    label = { Text("Receipt text") },
                    placeholder = { Text("Blue Bottle Coffee\nLatte 6.50\nCroissant 4.75\nTOTAL 11.25") },
                    minLines = 4,
                    maxLines = 8,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("paste_receipt_text_input")
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showPasteTextDialog = false
                        onParseReceiptText(rawReceiptText)
                    },
                    enabled = rawReceiptText.isNotBlank(),
                    modifier = Modifier.testTag("confirm_parse_receipt_button")
                ) {
                    Text("Parse Offline")
                }
            },
            dismissButton = {
                TextButton(onClick = { showPasteTextDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = localMillisToUtcDateMillis(occurredAtMillis)
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { utcMillis ->
                            occurredAtMillis = utcDateMillisToLocalNoon(utcMillis)
                        }
                        showDatePicker = false
                    },
                    modifier = Modifier.testTag("confirm_expense_date_button")
                ) {
                    Text("OK")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text("Cancel")
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }
}

private fun yesterdayNoonMillis(): Long {
    return Calendar.getInstance().apply {
        add(Calendar.DAY_OF_YEAR, -1)
        set(Calendar.HOUR_OF_DAY, 12)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis
}

private fun isSameLocalDay(firstMillis: Long, secondMillis: Long): Boolean {
    val c1 = Calendar.getInstance().apply { timeInMillis = firstMillis }
    val c2 = Calendar.getInstance().apply { timeInMillis = secondMillis }
    return c1.get(Calendar.YEAR) == c2.get(Calendar.YEAR) &&
        c1.get(Calendar.DAY_OF_YEAR) == c2.get(Calendar.DAY_OF_YEAR)
}

private fun localMillisToUtcDateMillis(localMillis: Long): Long {
    val local = Calendar.getInstance().apply { timeInMillis = localMillis }
    return Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
        set(
            local.get(Calendar.YEAR),
            local.get(Calendar.MONTH),
            local.get(Calendar.DAY_OF_MONTH),
            0,
            0,
            0
        )
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis
}

private fun utcDateMillisToLocalNoon(utcMillis: Long): Long {
    val utc = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = utcMillis }
    return Calendar.getInstance().apply {
        set(
            utc.get(Calendar.YEAR),
            utc.get(Calendar.MONTH),
            utc.get(Calendar.DAY_OF_MONTH),
            12,
            0,
            0
        )
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis
}

private fun createTempReceiptUri(context: Context): Uri {
    val dir = File(context.cacheDir, "receipts").apply { mkdirs() }
    val file = File(dir, "receipt_${System.currentTimeMillis()}.jpg")
    return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
}
