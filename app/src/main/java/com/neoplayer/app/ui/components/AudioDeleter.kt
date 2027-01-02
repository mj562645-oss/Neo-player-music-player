package com.neoplayer.app.ui.components

import android.app.Activity
import android.content.IntentSender
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberUpdatedState

/**
 * Consent UI only. LibraryFileOperations owns API-specific deletion, retry, verified success,
 * and process-death recovery; never delete again from this callback (API 30 already did so).
 * The caller keeps the durable operation ID/token with rememberSaveable.
 */
@Composable
fun rememberAudioDeleter(onConsentResult: (Boolean) -> Unit): (IntentSender) -> Unit {
    val callback = rememberUpdatedState(onConsentResult)
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) {
        callback.value(it.resultCode == Activity.RESULT_OK)
    }
    return { sender ->
        // Caller reports launch failures separately; do not disguise them as a user's denial.
        launcher.launch(IntentSenderRequest.Builder(sender).build())
    }
}
