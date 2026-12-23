package com.kingzcheung.xime.ui.settings

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import com.kingzcheung.xime.ui.i18n.Text

@Composable
internal fun WindowsPairingScanner(onDismiss: () -> Unit, @Suppress("UNUSED_PARAMETER") onCode: (String) -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("扫码配对已移除") },
        text = { Text("已移除相机与扫码模块，请直接输入配对码连接。") },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("确定") }
        },
    )
}
