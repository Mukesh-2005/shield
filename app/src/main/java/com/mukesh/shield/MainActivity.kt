package com.mukesh.shield

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.mukesh.shield.ui.theme.ShieldTheme
import com.mukesh.shield.ui.theme.StatusAttention
import com.mukesh.shield.ui.theme.StatusGood

data class LimitRow(
    val packageName: String,
    val limitMinutes: Int,
    val usedMinutes: Long,
    val isSuspended: Boolean,
)

data class ScheduleRow(
    val packageName: String,
    val startHour: Int,
    val endHour: Int,
    val isSuspended: Boolean,
)

class MainActivity : ComponentActivity() {

    private var dnsState by mutableStateOf(PrivateDnsManager.State(null, null))
    private var resultMessage by mutableStateOf<String?>(null)
    private var isApplying by mutableStateOf(false)
    private var isDeviceOwner by mutableStateOf(false)
    private var isDnsLocked by mutableStateOf(false)
    private var unknownSourcesBlocked by mutableStateOf(false)
    private var hasUsageAccess by mutableStateOf(false)
    private var hasBatteryExemption by mutableStateOf(false)
    private var limitRows by mutableStateOf<List<LimitRow>>(emptyList())
    private var scheduleRows by mutableStateOf<List<ScheduleRow>>(emptyList())
    private var newPackageText by mutableStateOf("")
    private var newMinutesText by mutableStateOf("")
    private var limitFormMessage by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        AppLimitsStore.seedDefaultsIfEmpty(this)
        AppLimitsStore.migrateChromeLimitIfNeeded(this)
        AppLimitsStore.addInstagramLiteLimitIfMissing(this)
        AppScheduleStore.seedDefaultsIfEmpty(this)
        AppScheduleStore.addTelegramScheduleIfMissing(this)
        // No UI toggle for this anymore - applying it here is now the only way it ever turns on.
        // Safe to call every launch: addUserRestriction is a no-op once already set.
        DeviceRestrictions.setUnknownSourcesBlocked(this, true)
        PrivateDnsManager.lockConfigurationIfReady(this)
        DnsWatchdog.schedule(this)
        AppLimitWatchdog.schedule(this)
        ContextCompat.startForegroundService(this, Intent(this, AppLimitForegroundService::class.java))
        refreshState()
        setContent {
            ShieldTheme {
                Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
                    ShieldScreen(
                        modifier = Modifier.padding(innerPadding),
                        state = dnsState,
                        resultMessage = resultMessage,
                        isApplying = isApplying,
                        isDeviceOwner = isDeviceOwner,
                        isDnsLocked = isDnsLocked,
                        unknownSourcesBlocked = unknownSourcesBlocked,
                        hasUsageAccess = hasUsageAccess,
                        hasBatteryExemption = hasBatteryExemption,
                        limitRows = limitRows,
                        scheduleRows = scheduleRows,
                        newPackageText = newPackageText,
                        newMinutesText = newMinutesText,
                        limitFormMessage = limitFormMessage,
                        onApply = { applyProtection() },
                        onRequestUsageAccess = { startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS)) },
                        onRequestBatteryExemption = { requestBatteryExemption() },
                        onNewPackageTextChange = { newPackageText = it },
                        onNewMinutesTextChange = { newMinutesText = it },
                        onSetLimit = { setLimitFromForm() },
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        refreshState()
        if (!dnsState.isEnforced && !isApplying) {
            applyProtection()
        }
        AppLimitEnforcer.checkAll(this)
        refreshState()
    }

    private fun refreshState() {
        dnsState = PrivateDnsManager.readState(this)
        isDeviceOwner = PrivateDnsManager.isDeviceOwner(this)
        isDnsLocked = PrivateDnsManager.isConfigLocked(this)
        unknownSourcesBlocked = DeviceRestrictions.isUnknownSourcesBlocked(this)
        hasUsageAccess = UsageTracker.hasUsageAccess(this)
        val powerManager = getSystemService(PowerManager::class.java)
        hasBatteryExemption = powerManager.isIgnoringBatteryOptimizations(packageName)
        limitRows = AppLimitsStore.getLimits(this).map { (pkg, limit) ->
            LimitRow(
                packageName = pkg,
                limitMinutes = limit,
                usedMinutes = UsageTracker.todaysForegroundMinutes(this, pkg),
                isSuspended = DeviceRestrictions.isPackageSuspended(this, pkg),
            )
        }
        scheduleRows = AppScheduleStore.getSchedules(this).map { (pkg, schedule) ->
            ScheduleRow(
                packageName = pkg,
                startHour = schedule.startHour,
                endHour = schedule.endHour,
                isSuspended = DeviceRestrictions.isPackageSuspended(this, pkg),
            )
        }
    }

    private fun applyProtection() {
        isApplying = true
        PrivateDnsManager.applyAsync(this) { result ->
            resultMessage = PrivateDnsManager.resultMessage(result)
            refreshState()
            isApplying = false
        }
    }

    private fun requestBatteryExemption() {
        val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
            data = Uri.parse("package:$packageName")
        }
        startActivity(intent)
    }

    private fun setLimitFromForm() {
        val minutes = newMinutesText.toIntOrNull()
        val pkg = newPackageText.trim()
        if (pkg.isBlank() || minutes == null || minutes <= 0) return

        val existingLimit = AppLimitsStore.getLimits(this)[pkg]
        if (existingLimit != null && minutes >= existingLimit) {
            // Raising or re-setting an existing limit to the same/higher value would weaken
            // enforcement - only a source change is allowed to do that. Lowering is always fine.
            limitFormMessage = "$pkg already has a $existingLimit minute limit. " +
                "Only a lower number can be set from here - raising it needs a source change."
            return
        }

        AppLimitsStore.setLimit(this, pkg, minutes)
        newPackageText = ""
        newMinutesText = ""
        limitFormMessage = null
        refreshState()
    }
}

/** One card section: a title plus whatever status lines/buttons belong together, read by
 * a screen reader as a single grouped block instead of many separate stops. */
@Composable
fun SectionCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 8.dp)
            .semantics(mergeDescendants = true) {},
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(text = title, style = MaterialTheme.typography.titleLarge)
            Spacer(modifier = Modifier.height(8.dp))
            content()
        }
    }
}

/** A "label: value" line, colored green when things are fine and red when they need attention -
 * the text itself always says which, so color is never the only signal. */
@Composable
fun StatusLine(label: String, value: String, isGood: Boolean) {
    Text(
        text = "$label: $value",
        style = MaterialTheme.typography.bodyLarge,
        color = if (isGood) StatusGood else StatusAttention,
    )
}

private fun formatHour(hour: Int): String = "%02d:00".format(hour)

/** A full-width, comfortably large button - easier to tap accurately than the default size. */
@Composable
fun BigButton(text: String, onClick: () -> Unit, enabled: Boolean = true) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .padding(vertical = 4.dp),
    ) {
        Text(text = text, style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
fun ShieldScreen(
    modifier: Modifier = Modifier,
    state: PrivateDnsManager.State,
    resultMessage: String?,
    isApplying: Boolean,
    isDeviceOwner: Boolean,
    isDnsLocked: Boolean,
    unknownSourcesBlocked: Boolean,
    hasUsageAccess: Boolean,
    hasBatteryExemption: Boolean,
    limitRows: List<LimitRow>,
    scheduleRows: List<ScheduleRow>,
    newPackageText: String,
    newMinutesText: String,
    limitFormMessage: String?,
    onApply: () -> Unit,
    onRequestUsageAccess: () -> Unit,
    onRequestBatteryExemption: () -> Unit,
    onNewPackageTextChange: (String) -> Unit,
    onNewMinutesTextChange: (String) -> Unit,
    onSetLimit: () -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.Top,
        horizontalAlignment = Alignment.Start,
    ) {
        Text(text = "Shield", style = MaterialTheme.typography.headlineMedium)

        SectionCard(title = "Protection") {
            StatusLine("Device Owner", if (isDeviceOwner) "active" else "NOT active", isDeviceOwner)
            StatusLine(
                "Status",
                if (state.isEnforced) {
                    if (isDnsLocked) "ON (locked)" else "ON"
                } else "OFF",
                state.isEnforced,
            )
            Text(text = "Mode: ${state.mode ?: "unknown"}", style = MaterialTheme.typography.bodyMedium)
            Text(text = "Host: ${state.specifier ?: "none"}", style = MaterialTheme.typography.bodyMedium)
            Spacer(modifier = Modifier.height(8.dp))
            BigButton(
                text = if (isApplying) "Checking host…" else "Apply protection",
                onClick = onApply,
                enabled = !isApplying,
            )
            resultMessage?.let {
                Spacer(modifier = Modifier.height(4.dp))
                Text(text = it, style = MaterialTheme.typography.bodyMedium)
            }
        }

        SectionCard(title = "Restrictions") {
            StatusLine(
                "Unknown sources",
                if (unknownSourcesBlocked) "BLOCKED (permanent)" else "allowed",
                isGood = unknownSourcesBlocked,
            )
        }

        SectionCard(title = "App time limits") {
            StatusLine("Usage access", if (hasUsageAccess) "granted" else "NOT granted", hasUsageAccess)
            if (!hasUsageAccess) {
                Spacer(modifier = Modifier.height(8.dp))
                BigButton(text = "Grant usage access", onClick = onRequestUsageAccess)
            }
            Spacer(modifier = Modifier.height(8.dp))
            StatusLine("Battery exemption", if (hasBatteryExemption) "granted" else "NOT granted", hasBatteryExemption)
            if (!hasBatteryExemption) {
                Spacer(modifier = Modifier.height(8.dp))
                BigButton(text = "Ignore battery optimizations", onClick = onRequestBatteryExemption)
            }

            if (limitRows.isNotEmpty()) {
                Spacer(modifier = Modifier.height(12.dp))
                HorizontalDivider()
                Spacer(modifier = Modifier.height(12.dp))
                for (row in limitRows) {
                    StatusLine(
                        label = row.packageName,
                        value = "${row.usedMinutes}/${row.limitMinutes} min" + if (row.isSuspended) " - SUSPENDED" else "",
                        isGood = !row.isSuspended,
                    )
                }
            }

            if (scheduleRows.isNotEmpty()) {
                Spacer(modifier = Modifier.height(12.dp))
                HorizontalDivider()
                Spacer(modifier = Modifier.height(12.dp))
                for (row in scheduleRows) {
                    StatusLine(
                        label = row.packageName,
                        value = "blocked ${formatHour(row.startHour)}-${formatHour(row.endHour)}" +
                            if (row.isSuspended) " - SUSPENDED now" else "",
                        isGood = !row.isSuspended,
                    )
                }
            }

            Spacer(modifier = Modifier.height(16.dp))
            HorizontalDivider()
            Spacer(modifier = Modifier.height(12.dp))
            Text(text = "Add a new limit, or lower an existing one:", style = MaterialTheme.typography.bodyMedium)
            Spacer(modifier = Modifier.height(4.dp))
            TextField(
                value = newPackageText,
                onValueChange = onNewPackageTextChange,
                label = { Text("Package name") },
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(8.dp))
            TextField(
                value = newMinutesText,
                onValueChange = onNewMinutesTextChange,
                label = { Text("Minutes") },
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(modifier = Modifier.height(8.dp))
            BigButton(text = "Set limit", onClick = onSetLimit)
            limitFormMessage?.let {
                Spacer(modifier = Modifier.height(4.dp))
                Text(text = it, style = MaterialTheme.typography.bodyMedium, color = StatusAttention)
            }
        }
    }
}
