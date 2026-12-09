package com.example.data

import android.content.Context
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import org.json.JSONObject

data class SavedFirebaseConfig(
    val projectId: String,
    val applicationId: String,
    val apiKey: String,
    val gcmSenderId: String = "",
    val storageBucket: String = "",
    val webClientId: String = ""
)

object FirebaseConfigStore {
    private const val PREFS_NAME = "splittrail_firebase_config"
    private const val KEY_PROJECT_ID = "project_id"
    private const val KEY_APPLICATION_ID = "application_id"
    private const val KEY_API_KEY = "api_key"
    private const val KEY_GCM_SENDER_ID = "gcm_sender_id"
    private const val KEY_STORAGE_BUCKET = "storage_bucket"
    private const val KEY_WEB_CLIENT_ID = "web_client_id"

    fun ensureFirebaseInitialized(context: Context): Boolean {
        val appContext = context.applicationContext
        if (FirebaseApp.getApps(appContext).isNotEmpty()) {
            return true
        }
        try {
            val defaultApp = FirebaseApp.initializeApp(appContext)
            if (defaultApp != null && FirebaseApp.getApps(appContext).isNotEmpty()) {
                return true
            }
        } catch (_: Throwable) {
            // Fall through to locally saved device configuration.
        }
        val saved = loadSavedConfig(appContext) ?: return false
        return initializeWithConfig(appContext, saved).isSuccess
    }

    fun initializeWithConfig(context: Context, config: SavedFirebaseConfig): Result<Unit> {
        val appContext = context.applicationContext
        val projectId = config.projectId.trim()
        val applicationId = config.applicationId.trim()
        val apiKey = config.apiKey.trim()
        if (projectId.isEmpty() || applicationId.isEmpty() || apiKey.isEmpty()) {
            return Result.failure(
                IllegalArgumentException("Project ID, Mobile SDK App ID, and API Key are required.")
            )
        }
        return try {
            if (FirebaseApp.getApps(appContext).isEmpty()) {
                val optionsBuilder = FirebaseOptions.Builder()
                    .setProjectId(projectId)
                    .setApplicationId(applicationId)
                    .setApiKey(apiKey)
                config.gcmSenderId.trim().takeIf { it.isNotEmpty() }?.let {
                    optionsBuilder.setGcmSenderId(it)
                }
                config.storageBucket.trim().takeIf { it.isNotEmpty() }?.let {
                    optionsBuilder.setStorageBucket(it)
                }
                FirebaseApp.initializeApp(appContext, optionsBuilder.build())
            }
            saveConfig(
                appContext,
                config.copy(
                    projectId = projectId,
                    applicationId = applicationId,
                    apiKey = apiKey,
                    gcmSenderId = config.gcmSenderId.trim(),
                    storageBucket = config.storageBucket.trim(),
                    webClientId = config.webClientId.trim()
                )
            )
            Result.success(Unit)
        } catch (t: Throwable) {
            Result.failure(
                IllegalStateException(t.localizedMessage ?: "Failed to initialize Firebase.")
            )
        }
    }

    fun parseGoogleServicesJson(rawJson: String, packageName: String): Result<SavedFirebaseConfig> {
        return try {
            val root = JSONObject(rawJson.trim())
            val projectInfo = root.optJSONObject("project_info")
                ?: return Result.failure(IllegalArgumentException("Missing project_info in google-services.json."))
            val projectId = projectInfo.optString("project_id", "").trim()
            val gcmSenderId = projectInfo.optString("project_number", "").trim()
            val storageBucket = projectInfo.optString("storage_bucket", "").trim()

            val clients = root.optJSONArray("client")
                ?: return Result.failure(IllegalArgumentException("Missing client array in google-services.json."))
            if (clients.length() == 0) {
                return Result.failure(IllegalArgumentException("No Android client found in google-services.json."))
            }

            var chosenClient: JSONObject = clients.getJSONObject(0)
            for (i in 0 until clients.length()) {
                val candidate = clients.getJSONObject(i)
                val pkg = candidate.optJSONObject("client_info")
                    ?.optJSONObject("android_client_info")
                    ?.optString("package_name", "")
                if (pkg == packageName) {
                    chosenClient = candidate
                    break
                }
            }

            val appId = chosenClient.optJSONObject("client_info")
                ?.optString("mobilesdk_app_id", "")
                ?.trim()
                .orEmpty()

            val apiKeys = chosenClient.optJSONArray("api_key")
            val apiKey = if (apiKeys != null && apiKeys.length() > 0) {
                apiKeys.getJSONObject(0).optString("current_key", "").trim()
            } else {
                ""
            }

            var webClientId = ""
            val oauthClients = chosenClient.optJSONArray("oauth_client")
            if (oauthClients != null) {
                for (i in 0 until oauthClients.length()) {
                    val oauth = oauthClients.getJSONObject(i)
                    if (oauth.optInt("client_type", 0) == 3) {
                        webClientId = oauth.optString("client_id", "").trim()
                        if (webClientId.isNotEmpty()) break
                    }
                }
            }

            if (projectId.isEmpty() || appId.isEmpty() || apiKey.isEmpty()) {
                return Result.failure(
                    IllegalArgumentException("Could not find project_id, mobilesdk_app_id, or api_key in JSON.")
                )
            }

            Result.success(
                SavedFirebaseConfig(
                    projectId = projectId,
                    applicationId = appId,
                    apiKey = apiKey,
                    gcmSenderId = gcmSenderId,
                    storageBucket = storageBucket,
                    webClientId = webClientId
                )
            )
        } catch (e: Exception) {
            Result.failure(IllegalArgumentException("Invalid JSON format: ${e.localizedMessage ?: "cannot parse"}"))
        }
    }

    fun getSavedWebClientId(context: Context): String? {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return prefs.getString(KEY_WEB_CLIENT_ID, null)?.trim()?.takeIf { it.isNotEmpty() }
    }

    fun loadSavedConfig(context: Context): SavedFirebaseConfig? {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val projectId = prefs.getString(KEY_PROJECT_ID, null)?.trim().orEmpty()
        val appId = prefs.getString(KEY_APPLICATION_ID, null)?.trim().orEmpty()
        val apiKey = prefs.getString(KEY_API_KEY, null)?.trim().orEmpty()
        if (projectId.isEmpty() || appId.isEmpty() || apiKey.isEmpty()) return null
        return SavedFirebaseConfig(
            projectId = projectId,
            applicationId = appId,
            apiKey = apiKey,
            gcmSenderId = prefs.getString(KEY_GCM_SENDER_ID, "").orEmpty(),
            storageBucket = prefs.getString(KEY_STORAGE_BUCKET, "").orEmpty(),
            webClientId = prefs.getString(KEY_WEB_CLIENT_ID, "").orEmpty()
        )
    }

    private fun saveConfig(context: Context, config: SavedFirebaseConfig) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_PROJECT_ID, config.projectId)
            .putString(KEY_APPLICATION_ID, config.applicationId)
            .putString(KEY_API_KEY, config.apiKey)
            .putString(KEY_GCM_SENDER_ID, config.gcmSenderId)
            .putString(KEY_STORAGE_BUCKET, config.storageBucket)
            .putString(KEY_WEB_CLIENT_ID, config.webClientId)
            .apply()
    }
}
