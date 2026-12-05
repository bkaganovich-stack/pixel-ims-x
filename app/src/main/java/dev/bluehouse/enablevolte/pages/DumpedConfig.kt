package dev.bluehouse.enablevolte.pages

import android.content.Context
import android.telephony.CarrierConfigManager
import android.widget.Toast
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.Dp
import dev.bluehouse.enablevolte.R
import dev.bluehouse.enablevolte.SubscriptionModer
import dev.bluehouse.enablevolte.components.InfiniteLoadingDialog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Suppress("ktlint:standard:function-naming")
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun DumpedConfig(
    context: Context,
    subId: Int,
) {
    // Not saveable: the dump is 100-200 KB and is rebuilt after recreation anyway (upstream #489).
    var dumpedConfig by remember { mutableStateOf("") }
    var loading by remember { mutableStateOf(true) }

    val moder = remember { SubscriptionModer(context, subId) }
    val clipboardManager = LocalClipboardManager.current
    val context = LocalContext.current

    val dumpDoneText = stringResource(R.string.dump_completed)

    LaunchedEffect(true) {
        withContext(Dispatchers.Default) {
            val fields =
                listOf(CarrierConfigManager::class.java, *CarrierConfigManager::class.java.declaredClasses)
                    .map {
                        it.declaredFields.filter { field -> field.name != "KEY_PREFIX" && field.name.startsWith("KEY_") }
                    }.flatten()
            // One fetch of the carrier config for all ~700 keys, not one per key.
            val sb =
                moder.withConfigSnapshot {
                    fields.map {
                        try {
                            val split = it.name.split("_")
                            val value = it.get(it) as String
                            when (split.last()) {
                                "BOOL", "BOOLEAN" -> "${it.name}: ${moder.getBooleanValue(value)}"
                                "STRING" -> "${it.name}: ${moder.getStringValue(value)}"
                                "STRINGS" -> "${it.name}: ${moder.getStringArrayValue(value).joinToString(",")}"
                                "INT" -> "${it.name}: ${moder.getIntValue(value)}"
                                "LONG" -> "${it.name}: ${moder.getLongValue(value)}"
                                "ARRAY" -> {
                                    when (split[split.size - 2]) {
                                        "INT" -> "${it.name}: [${moder.getIntArrayValue(value).joinToString(",")}]"
                                        "BOOL", "BOOLEAN" -> "${it.name}: [${moder.getBooleanArrayValue(value).joinToString(",")}]"
                                        "STRING" -> "${it.name}: [${moder.getStringArrayValue(value).joinToString(",")}]"
                                        else -> "${it.name}: Unknown (${split[split.size - 2]}Array)"
                                    }
                                }
                                else -> {
                                    val anyVal = moder.getValue(value)
                                    if (anyVal != null) {
                                        "${it.name}: $anyVal"
                                    } else {
                                        "${it.name}: Unknown (${split.last()})"
                                    }
                                }
                            }
                        } catch (e: NullPointerException) {
                            "${it.name}: null"
                        }
                    }
                }
            dumpedConfig = sb.joinToString("\n")
            loading = false
        }
    }

    if (loading) {
        InfiniteLoadingDialog()
    } else {
        // One item per line: the dump is ~900 lines, 100-200 KB, which as a single Text was
        // measured and laid out in full, and scrolled in jerks.
        val lines = remember(dumpedConfig) { dumpedConfig.lines() }
        Surface(
            modifier =
                Modifier.fillMaxSize().combinedClickable(
                    onClick = {},
                    onLongClick = {
                        clipboardManager.setText(buildAnnotatedString { append(dumpedConfig) })
                        Toast.makeText(context, dumpDoneText, Toast.LENGTH_SHORT).show()
                    },
                ),
        ) {
            LazyColumn(contentPadding = PaddingValues(Dp(16f))) {
                items(lines) { line -> Text(text = line, fontFamily = FontFamily.Monospace) }
            }
        }
    }
}
