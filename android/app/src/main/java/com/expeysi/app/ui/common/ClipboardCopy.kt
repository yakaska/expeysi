package com.expeysi.app.ui.common

import android.content.ClipData
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.LocalClipboard
import kotlinx.coroutines.launch

/** Копирование в буфер обмена: (метка, текст). Метку видно в менеджерах буфера. */
@Composable
fun rememberClipboardCopy(sensitive: Boolean = false): (String, String) -> Unit {
    val clipboard = LocalClipboard.current
    val scope = rememberCoroutineScope()
    return remember(clipboard, scope, sensitive) {
        { label: String, text: String ->
            val clip = ClipData.newPlainText(label, text)
            if (sensitive) {
                clip.description.extras = android.os.PersistableBundle().apply {
                    putBoolean("android.content.extra.IS_SENSITIVE", true)
                }
            }
            scope.launch { clipboard.setClipEntry(ClipEntry(clip)) }
        }
    }
}
