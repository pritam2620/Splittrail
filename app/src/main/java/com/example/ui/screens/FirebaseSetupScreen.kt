package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.FirebaseConfigStore
import com.example.data.SavedFirebaseConfig

@Composable
fun FirebaseSetupScreen(
    onConfigured: () -> Unit
) {
    val context = LocalContext.current
    var rawJson by remember { mutableStateOf("") }
    var projectId by remember { mutableStateOf("") }
    var applicationId by remember { mutableStateOf("") }
    var apiKey by remember { mutableStateOf("") }
    var webClientId by remember { mutableStateOf("") }
    var gcmSenderId by remember { mutableStateOf("") }
    var storageBucket by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    fun applyParsedJson(jsonText: String) {
        FirebaseConfigStore.parseGoogleServicesJson(jsonText, context.packageName)
            .onSuccess { parsed ->
                projectId = parsed.projectId
                applicationId = parsed.applicationId
                apiKey = parsed.apiKey
                webClientId = parsed.webClientId
                gcmSenderId = parsed.gcmSenderId
                storageBucket = parsed.storageBucket
                errorMessage = null
            }
            .onFailure { err ->
                errorMessage = err.localizedMessage ?: "Could not parse google-services.json."
            }
    }

    val jsonFilePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            try {
                val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use {
                    it.readText()
                }.orEmpty()
                if (text.isBlank()) {
                    errorMessage = "Selected file is empty."
                } else {
                    rawJson = text
                    applyParsedJson(text)
                }
            } catch (e: Exception) {
                errorMessage = e.localizedMessage ?: "Failed to read selected file."
            }
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .systemBarsPadding()
                .imePadding(),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = 560.dp)
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 20.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = MaterialTheme.shapes.medium,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.CloudSync,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer
                            )
                        }
                    }
                    Column {
                        Text(
                            text = "Connect Firebase",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "This build didn't bundle google-services.json. Load or paste it once to save it on this device.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        OutlinedButton(
                            onClick = { jsonFilePicker.launch(arrayOf("application/json", "*/*")) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("pick_google_services_file_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.FileOpen,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Select google-services.json File")
                        }

                        OutlinedTextField(
                            value = rawJson,
                            onValueChange = { rawJson = it },
                            label = { Text("Or paste google-services.json contents") },
                            minLines = 3,
                            maxLines = 5,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("google_services_json_input")
                        )

                        if (rawJson.isNotBlank()) {
                            OutlinedButton(
                                onClick = { applyParsedJson(rawJson) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("parse_google_services_json_button")
                            ) {
                                Text("Fill Fields From JSON")
                            }
                        }

                        OutlinedTextField(
                            value = projectId,
                            onValueChange = { projectId = it },
                            label = { Text("Project ID") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("firebase_project_id_input")
                        )

                        OutlinedTextField(
                            value = applicationId,
                            onValueChange = { applicationId = it },
                            label = { Text("Mobile SDK App ID (1:...:android:...)") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("firebase_app_id_input")
                        )

                        OutlinedTextField(
                            value = apiKey,
                            onValueChange = { apiKey = it },
                            label = { Text("Firebase API Key") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("firebase_api_key_input")
                        )

                        OutlinedTextField(
                            value = webClientId,
                            onValueChange = { webClientId = it },
                            label = { Text("Web Client ID (optional, for Google Sign-In)") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("firebase_web_client_id_input")
                        )

                        errorMessage?.let { msg ->
                            Surface(
                                color = MaterialTheme.colorScheme.tertiaryContainer,
                                shape = MaterialTheme.shapes.small,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = msg,
                                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }

                        Button(
                            onClick = {
                                errorMessage = null
                                val configToSave = if (
                                    (projectId.isBlank() || applicationId.isBlank() || apiKey.isBlank()) &&
                                    rawJson.isNotBlank()
                                ) {
                                    val parsed = FirebaseConfigStore.parseGoogleServicesJson(rawJson, context.packageName)
                                    parsed.getOrElse { err ->
                                        errorMessage = err.localizedMessage ?: "Invalid google-services.json."
                                        return@Button
                                    }
                                } else {
                                    SavedFirebaseConfig(
                                        projectId = projectId,
                                        applicationId = applicationId,
                                        apiKey = apiKey,
                                        gcmSenderId = gcmSenderId,
                                        storageBucket = storageBucket,
                                        webClientId = webClientId
                                    )
                                }

                                FirebaseConfigStore.initializeWithConfig(context, configToSave)
                                    .onSuccess { onConfigured() }
                                    .onFailure { err ->
                                        errorMessage = err.localizedMessage ?: "Failed to save Firebase config."
                                    }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp)
                                .testTag("save_firebase_config_button")
                        ) {
                            Text("Save on Device & Continue")
                        }
                    }
                }
            }
        }
    }
}
