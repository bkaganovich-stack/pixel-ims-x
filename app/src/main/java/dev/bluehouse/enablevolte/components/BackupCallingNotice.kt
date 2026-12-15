package dev.bluehouse.enablevolte.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import dev.bluehouse.enablevolte.BackupCalling
import dev.bluehouse.enablevolte.BackupCallingStatus
import dev.bluehouse.enablevolte.R
import dev.bluehouse.enablevolte.SubscriptionModer
import dev.bluehouse.enablevolte.pages.openAutoDataSwitchSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Says under the Backup calling switch that Android will turn it off again, and opens the
 * screen with the setting that decides it. Read again on every return to the app.
 */
@Composable
fun BackupCallingNotice(
    moder: SubscriptionModer,
    enabled: Boolean,
) {
    val context = LocalContext.current
    var status by remember { mutableStateOf(BackupCallingStatus.NOT_APPLICABLE) }
    var resumes by remember { mutableIntStateOf(0) }

    OnLifecycleEvent { _, event -> if (event == Lifecycle.Event.ON_RESUME) resumes++ }
    LaunchedEffect(moder, enabled, resumes) {
        status =
            if (enabled) {
                withContext(Dispatchers.IO) { BackupCalling.read(context, moder).status(crossSimConfig = true) }
            } else {
                BackupCallingStatus.NOT_APPLICABLE
            }
    }
    if (status != BackupCallingStatus.WILL_BE_RESET) return

    Column(modifier = Modifier.padding(bottom = 8.dp)) {
        Text(
            text = stringResource(R.string.backup_calling_will_be_reset),
            fontSize = 14.sp,
            color = MaterialTheme.colorScheme.outline,
        )
        TextButton(onClick = { openAutoDataSwitchSettings(context, moder.subscriptionId) }) {
            Text(stringResource(R.string.diag_fix_sim_settings))
        }
    }
}
