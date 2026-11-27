package io.github.cfraz89.slipstream

import android.Manifest
import android.app.LocaleManager
import android.app.NotificationManager
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Bundle
import android.os.LocaleList
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.foundation.Image
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import io.github.cfraz89.slipstream.aa.AndroidAuto
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import rikka.shizuku.Shizuku

/**
 * The app's screen: the mode, what's left to set up, and the choices; the phone remote instead during
 * a session. Opening it restarts the listening.
 */
class SettingsActivity : ComponentActivity() {

    companion object {
        private const val REQUEST_PERMISSIONS = 1
        private const val REQUEST_SHIZUKU = 4
        private const val DISCOVERABLE_SECONDS = 300
        const val SHIZUKU_PACKAGE = "moe.shizuku.privileged.api"
        /** Opened from the phone remote: stays, rather than going back to it mid-session. */
        const val EXTRA_STAY = "stay"
        private const val TAILSCALE_PACKAGE = "com.tailscale.ipn"

        val PERMISSIONS = arrayOf(
            Manifest.permission.BLUETOOTH_CONNECT,
            Manifest.permission.BLUETOOTH_SCAN,
            Manifest.permission.BLUETOOTH_ADVERTISE,
            Manifest.permission.NEARBY_WIFI_DEVICES,
            Manifest.permission.POST_NOTIFICATIONS,
            // The phone's wallpaper, for the launcher on the head unit.
            Manifest.permission.READ_MEDIA_IMAGES,
        )

        /**
         * Granted with the rest through Shizuku, but nothing waits on them: the weather, and the
         * system bar's mobile data network type.
         */
        private val OPTIONAL_PERMISSIONS = arrayOf(
            Manifest.permission.ACCESS_COARSE_LOCATION,
            Manifest.permission.READ_PHONE_STATE,
        )
    }

    private enum class Dialog { LOGS }

    /** A thing still to set up, with the button that sees to it and how to do it by hand. */
    private data class Step(
        val text: String,
        val action: String,
        val help: Help,
        val onClick: () -> Unit,
    )

    private var help by mutableStateOf<Help?>(null)

    /** Bumped by [refresh]: the screen reads everything afresh from settings and the system. */
    private var revision by mutableIntStateOf(0)
    private var dialog by mutableStateOf<Dialog?>(null)
    private var profilesOpen by mutableStateOf(false)
    private var choosingLanguage by mutableStateOf(false)
    private var settingUp = false
    private var optionalTried = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.setDecorFitsSystemWindows(false)
        Shizuku.addRequestPermissionResultListener(shizukuResult)
        Profiles.global(this).registerOnSharedPreferenceChangeListener(prefsChanged)
        setContent {
            SlipstreamTheme {
                Screen()
                // Outside the screen, which a change to the profiles rebuilds.
                if (profilesOpen) {
                    ProfilesScreen(this) {
                        profilesOpen = false
                        revision++
                    }
                }
            }
        }
        if (savedInstanceState == null && PhoneRemoteActivity.connected && !intent.getBooleanExtra(EXTRA_STAY, false)) {
            startActivity(Intent(this, PhoneRemoteActivity::class.java))
            finish()
        }
    }

    private val shizukuResult =
        Shizuku.OnRequestPermissionResultListener { _, _ -> runOnUiThread(::refresh) }

    /** Whether a unit's link is up, for the Bluetooth shortcut. */
    private val prefsChanged = SharedPreferences.OnSharedPreferenceChangeListener { _, key ->
        // And the selected profile, which a connecting head unit can change.
        if (key == "linked" || key == "vehicle" || key == "vehicles") {
            runOnUiThread { revision++ }
        }
    }

    override fun onDestroy() {
        Shizuku.removeRequestPermissionResultListener(shizukuResult)
        Profiles.global(this).unregisterOnSharedPreferenceChangeListener(prefsChanged)
        super.onDestroy()
    }

    override fun onResume() {
        super.onResume()
        refresh()
        SlipstreamMode.setListening(this, true)
        SlipstreamMode.listen(this)
        Thread { Variant.rememberBluetoothAddress(this) }.start()
    }

    @Deprecated("Deprecated in Java")
    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<String>,
        grantResults: IntArray,
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        refresh()
    }

    private fun refresh() {
        Profiles.settle(this)
        revision++
        autoSetUp()
    }

    @Composable
    private fun Screen() = key(revision) {
        Page {
            Header()
            LanguageRow()
            val steps = setupSteps()
            // Pairing has a card of its own, once there's Bluetooth to pair with.
            val unpaired = permissionsGranted() && bluetoothOn() && pairedDevices(this@SettingsActivity).isEmpty()
            if (steps.isEmpty() && !unpaired) ReadyCard()
            ProfileBar(this@SettingsActivity, onEdit = { profilesOpen = true }) { revision++ }
            ModeCard()
            if (steps.isNotEmpty()) {
                SetupCard(steps)
            }

            if (unpaired) {
                Spacer(Modifier.height(12.dp))
                PairCard()
            }
            Heading(getString(R.string.section_connection))
            HeadingNote(getString(R.string.connection_note))
            SettingsCard()
            Heading(getString(R.string.section_phone_remote))
            HeadingNote(getString(R.string.phone_remote_note))
            RemoteCard()
            Heading(getString(R.string.section_switchgear))
            HeadingNote(getString(R.string.switchgear_note))
            SwitchgearCard(this@SettingsActivity)
            if (SlipstreamMode.isOn(this@SettingsActivity)) {
                Heading(getString(R.string.slipstream_mode))
                SlipstreamModeCard()
                Heading(getString(R.string.section_system_bar))
                HeadingNote(getString(R.string.system_bar_note))
                SystemBarCard()
            } else if (AndroidAuto.installed(this@SettingsActivity)) {
                Heading(getString(R.string.section_android_auto))
                AndroidAutoCard()
            }
            Heading(getString(R.string.section_help))
            HelpCard()
        }
        when (dialog) {
            Dialog.LOGS -> SendLogsDialog()
            null -> {}
        }
        help?.let { HelpScreen(it) { help = null } }
    }

    @Composable
    private fun LanguageRow() {
        val locales = getSystemService(LocaleManager::class.java).applicationLocales
        val tags = locales.toLanguageTags()
        val selected = when {
            tags.isEmpty() -> 0
            tags.startsWith("zh") -> 2
            else -> 1
        }
        val options = listOf(
            getString(R.string.system_default),
            getString(R.string.english),
            getString(R.string.simplified_chinese),
        )
        ListRow(
            Leading.Glyph(R.drawable.ic_sl_language),
            getString(R.string.language),
            options[selected],
            trailing = { Chevron() },
        ) { choosingLanguage = true }
        if (choosingLanguage) {
            ChoiceDialog(
                getString(R.string.language),
                options,
                selected,
                onDismiss = { choosingLanguage = false },
            ) { choice ->
                getSystemService(LocaleManager::class.java).applicationLocales = when (choice) {
                    0 -> LocaleList.getEmptyLocaleList()
                    1 -> LocaleList.forLanguageTags("en")
                    else -> LocaleList.forLanguageTags("zh-CN")
                }
                choosingLanguage = false
            }
        }
    }

    @Composable
    private fun Header() {
        Row(
            Modifier.padding(start = 24.dp, top = 24.dp, bottom = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Image(painterResource(R.drawable.ic_sl_app), null, Modifier.size(56.dp))
            Spacer(Modifier.width(16.dp))
            // Yellowtail (Apache 2.0, res/font): a fast script, shaded pink into blue like a trail.
            val colors = MaterialTheme.colorScheme
            Text(
                "Slipstream",
                style = TextStyle(
                    fontFamily = FontFamily(Font(R.font.yellowtail)),
                    fontSize = 40.sp,
                    brush = Brush.horizontalGradient(listOf(colors.tertiary, colors.primary)),
                ),
            )
        }
    }

    /** What the head unit gets; a change takes effect mid-session. */
    @Composable
    private fun ModeCard() {
        val slipstream = SlipstreamMode.isOn(this)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Heading(getString(R.string.section_mode))
            Icon(
                painterResource(R.drawable.ic_sl_info),
                contentDescription = getString(R.string.about_modes),
                tint = MaterialTheme.colorScheme.tertiary,
                // Level with the heading's text, which sits low in its padding.
                modifier = Modifier
                    .padding(top = 12.dp)
                    .clip(CircleShape)
                    .clickable { help = SetupHelp.modes(this@SettingsActivity) }
                    .padding(4.dp)
                    .size(18.dp),
            )
        }
        SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
            listOf(
                getString(R.string.slipstream_mode),
                getString(R.string.section_android_auto),
            ).forEachIndexed { index, label ->
                SegmentedButton(
                    selected = slipstream == (index == 0),
                    onClick = {
                        SlipstreamMode.setOn(this@SettingsActivity, index == 0)
                        revision++
                    },
                    shape = SegmentedButtonDefaults.itemShape(index, 2),
                ) { Text(label) }
            }
        }
        Spacer(Modifier.height(16.dp))
    }

    /** Nothing left to set up. */
    @Composable
    private fun ReadyCard() {
        val on = colorResource(R.color.sl_on_ready_container)
        SectionCard(
            colorResource(R.color.sl_ready_container),
            padding = PaddingValues(start = 20.dp, end = 16.dp, top = 16.dp, bottom = 16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(painterResource(R.drawable.ic_sl_check), null, Modifier.size(24.dp), tint = on)
                Spacer(Modifier.width(14.dp))
                Column {
                    Text(getString(R.string.ready_to_stream), color = on, fontSize = 16.sp, fontWeight = FontWeight.Medium)
                    Text(getString(R.string.turn_on_head_unit), color = on, fontSize = 14.sp)
                }
            }
        }
    }

    /** One line per thing still missing; the card goes when nothing is. */
    @Composable
    private fun SetupCard(steps: List<Step>) {
        val colors = MaterialTheme.colorScheme
        SectionCard(
            colors.tertiaryContainer,
            padding = PaddingValues(start = 20.dp, end = 16.dp, top = 16.dp, bottom = 16.dp),
        ) {
            steps.forEachIndexed { index, step ->
                Row(
                    Modifier.padding(top = if (index == 0) 0.dp else 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        step.text,
                        color = colors.onTertiaryContainer,
                        fontSize = 15.sp,
                        modifier = Modifier.weight(1f).padding(end = 4.dp),
                    )
                    IconButton(onClick = { help = step.help }) {
                        Icon(
                            painterResource(R.drawable.ic_sl_info),
                            contentDescription = getString(R.string.how_to),
                            tint = colors.onTertiaryContainer,
                        )
                    }
                    FilledButton(step.action, step.onClick)
                }
            }
        }
    }

    private fun setupSteps(): List<Step> {
        val steps = mutableListOf<Step>()
        val shizuku = packageManager.getLaunchIntentForPackage(SHIZUKU_PACKAGE)
        if (shizuku == null) {
            steps += Step(getString(R.string.shizuku_not_installed), getString(R.string.install), SetupHelp.installShizuku(this), ::installShizuku)
        } else if (!pingShizuku()) {
            steps += Step(getString(R.string.shizuku_not_running), getString(R.string.open), SetupHelp.shizukuStopped(this)) { startActivity(shizuku) }
        } else if (!ShizukuDisplay.available()) {
            steps += Step(getString(R.string.shizuku_not_allowed), getString(R.string.allow), SetupHelp.allowShizuku(this)) {
                Shizuku.requestPermission(REQUEST_SHIZUKU)
            }
        }
        if (!SlipstreamMode.isOn(this)) {
            if (!AndroidAuto.installed(this)) {
                steps += Step(getString(R.string.android_auto_not_installed), getString(R.string.install), SetupHelp.installAndroidAuto(this)) {
                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=${AndroidAuto.PACKAGE}")))
                }
            } else if (AndroidAuto.serverFound(this) == false) {
                steps += Step(getString(R.string.android_auto_server_not_running), getString(R.string.open), SetupHelp.headUnitServer(this)) {
                    startActivity(AndroidAuto.settings())
                }
            }
        }
        // With Shizuku, autoSetUp sees to these.
        if (!ShizukuDisplay.available()) {
            if (!permissionsGranted()) {
                steps += Step(getString(R.string.slipstream_needs_permissions), getString(R.string.allow), SetupHelp.permissions(this)) {
                    requestPermissions(PERMISSIONS, REQUEST_PERMISSIONS)
                }
            }
            if (!bluetoothOn()) {
                steps += Step(getString(R.string.bluetooth_is_off), getString(R.string.turn_on), SetupHelp.bluetooth(this)) {
                    startActivity(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
                }
            }
        }
        // An app inside a VPN can't reach the head unit's Wi-Fi: the stream times out.
        if (inVpn()) {
            // Excluding an app is the VPN app's own setting; Android's VPN page only has on/off.
            val tailscale = packageManager.getLaunchIntentForPackage(TAILSCALE_PACKAGE)
            steps += if (tailscale != null) {
                Step(getString(R.string.tailscale_blocks_head_unit),
                    "Tailscale", SetupHelp.tailscale(this)) { startActivity(tailscale) }
            } else {
                Step(getString(R.string.vpn_blocks_head_unit), "VPN", SetupHelp.vpn(this)) {
                    startActivity(Intent(Settings.ACTION_VPN_SETTINGS))
                }
            }
        }
        return steps
    }

    /** First-time pairing, step by step: the head unit searches, the phone is found, codes match. */
    @Composable
    private fun PairCard() {
        val colors = MaterialTheme.colorScheme
        SectionCard(
            colors.primaryContainer,
            padding = PaddingValues(start = 20.dp, end = 16.dp, top = 16.dp, bottom = 16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    painterResource(R.drawable.ic_sl_bluetooth), null,
                    Modifier.size(20.dp), tint = colors.onPrimaryContainer,
                )
                Spacer(Modifier.width(10.dp))
                Text(
                    getString(R.string.pair_your_head_unit),
                    color = colors.onPrimaryContainer,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.Medium,
                )
            }
            listOf(
                getString(R.string.pair_step_add_phone),
                getString(R.string.pair_step_make_visible),
                getString(R.string.pair_step_confirm_code),
            ).forEachIndexed { index, step ->
                Row(Modifier.padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "${index + 1}",
                        color = colors.onTertiary,
                        fontSize = 13.sp,
                        modifier = Modifier
                            .size(22.dp)
                            .background(colors.tertiary, CircleShape)
                            .wrapContentSize(Alignment.Center),
                    )
                    Spacer(Modifier.width(12.dp))
                    Text(step, color = colors.onPrimaryContainer, fontSize = 15.sp)
                }
            }
            Row(Modifier.padding(top = 14.dp)) {
                FilledButton(getString(R.string.make_visible)) {
                    startActivity(
                        Intent(BluetoothAdapter.ACTION_REQUEST_DISCOVERABLE)
                            .putExtra(BluetoothAdapter.EXTRA_DISCOVERABLE_DURATION, DISCOVERABLE_SECONDS),
                    )
                }
                PlainButton(getString(R.string.bluetooth_settings)) {
                    startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
                }
            }
        }
    }

    /** Each a row showing its current value, opening its choices. */
    @Composable
    private fun SettingsCard() {
        val context = this
        SectionCard(MaterialTheme.colorScheme.surfaceContainer) {
            DeviceRow { revision++ }
        }
    }

    /** Which controls the phone remote shows during a session, in either mode. */
    @Composable
    private fun RemoteCard() {
        val context = this
        SectionCard(MaterialTheme.colorScheme.surfaceContainer) {
            for (control in RemoteControl.entries) {
                if (control == RemoteControl.APPS && !SlipstreamMode.isOn(context)) continue
                val shown = control.shown(context)
                ListRow(Leading.Glyph(control.icon), getString(control.title), trailing = { RowSwitch(shown) }) {
                    control.setShown(context, !shown)
                    revision++
                }
            }
        }
        Row(Modifier.padding(start = 16.dp, top = 12.dp)) {
            FilledButton(getString(R.string.preview_phone_remote)) { PhoneRemoteActivity.preview(context) }
        }
    }

    /** What only Slipstream mode uses: the head unit's screen, its apps and its controls. */
    @Composable
    private fun SlipstreamModeCard() {
        val context = this
        SectionCard(MaterialTheme.colorScheme.surfaceContainer) {
            OnConnectRow()
            ScaleRow { revision++ }
        }
        Row(Modifier.padding(start = 16.dp, top = 12.dp)) {
            FilledButton(getString(R.string.preview_display)) { startActivity(Intent(context, PreviewActivity::class.java)) }
        }
    }

    /** Whether the [SystemBar] shows, and what's on it. */
    @Composable
    private fun SystemBarCard() {
        val context = this
        fun changed() {
            Session.current?.systemBarChanged()
            revision++
        }
        val on = SystemBar.isOn(context)
        SectionCard(MaterialTheme.colorScheme.surfaceContainer) {
            ListRow(Leading.Glyph(R.drawable.ic_sl_screen), getString(R.string.show_system_bar), trailing = { RowSwitch(on) }) {
                SystemBar.setOn(context, !on)
                changed()
            }
            for (part in SystemBar.Part.entries) {
                val shown = part.shown(context)
                val icon = when (part) {
                    SystemBar.Part.BUTTONS -> R.drawable.ic_sl_home
                    SystemBar.Part.SIGNAL -> R.drawable.ic_sl_signal
                    SystemBar.Part.BATTERY -> R.drawable.ic_sl_battery
                    SystemBar.Part.TEMPERATURE -> R.drawable.ic_sl_thermometer
                }
                ListRow(Leading.Glyph(icon), getString(part.title), trailing = { RowSwitch(shown) }, enabled = on) {
                    part.setShown(context, !shown)
                    changed()
                }
            }
        }
    }

    @Composable
    private fun AndroidAutoCard() {
        val icon = remember {
            try {
                packageManager.getApplicationIcon(AndroidAuto.PACKAGE)
            } catch (e: PackageManager.NameNotFoundException) {
                null
            }
        }
        SectionCard(MaterialTheme.colorScheme.surfaceContainer) {
            ListRow(Leading.Picture(icon), getString(R.string.android_auto_settings), getString(R.string.android_auto_settings_note)) {
                startActivity(AndroidAuto.settings())
            }
        }
    }

    @Composable
    private fun HelpCard() {
        val context = this
        SectionCard(MaterialTheme.colorScheme.surfaceContainer) {
            ListRow(Leading.Glyph(R.drawable.ic_sl_share), getString(R.string.send_logs), getString(R.string.report_a_problem)) {
                dialog = Dialog.LOGS
            }
            if (Reports.configured(context)) {
                val reports = Profiles.global(context).getBoolean(Reports.PREF, true)
                ListRow(
                    Leading.Glyph(R.drawable.ic_sl_shield), getString(R.string.send_crash_reports),
                    getString(R.string.automatically_through_sentry), trailing = { RowSwitch(reports) },
                ) {
                    Profiles.global(context).edit().putBoolean(Reports.PREF, !reports).apply()
                    Reports.apply(context)
                    revision++
                }
            }
        }
    }

    /** The logs say more than their name suggests, so the sender knows before they go. */
    @Composable
    private fun SendLogsDialog() {
        val upload = remember { Reports.on() }
        var description by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { dialog = null },
            title = { Text(getString(R.string.send_logs_title)) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text(
                        getString(
                            R.string.logs_description,
                            if (upload) "" else getString(R.string.logs_email_note),
                        ),
                    )
                    if (upload) {
                        OutlinedTextField(
                            description,
                            { description = it },
                            placeholder = { Text(getString(R.string.logs_details_hint)) },
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    dialog = null
                    sendLogs(if (upload) description.trim() else "", !upload)
                }) { Text(getString(R.string.send)) }
            },
            dismissButton = {
                Row {
                    if (upload) {
                        TextButton(onClick = {
                            dialog = null
                            sendLogs(description.trim(), true)
                        }) { Text(getString(R.string.email)) }
                    }
                    TextButton(onClick = { dialog = null }) { Text(getString(R.string.cancel)) }
                }
            },
        )
    }

    private fun sendLogs(description: String, email: Boolean) {
        Toast.makeText(this, R.string.gathering_logs, Toast.LENGTH_SHORT).show()
        Thread({
            try {
                val share = LogBundle.send(this, description, email)
                runOnUiThread {
                    if (share != null) {
                        startActivity(share)
                    } else {
                        Toast.makeText(this, R.string.logs_sent, Toast.LENGTH_SHORT).show()
                    }
                }
            } catch (e: java.io.IOException) {
                runOnUiThread {
                    Toast.makeText(this, getString(R.string.gather_logs_failed, e.message), Toast.LENGTH_LONG)
                        .show()
                }
            }
        }, "slipstream-logs").start()
    }

    /** Shizuku's Play Store page, or its download page where there's no store. */
    private fun installShizuku() {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=$SHIZUKU_PACKAGE")))
        } catch (e: ActivityNotFoundException) {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://shizuku.rikka.app/download/")))
        }
    }

    /** With Shizuku: grant what's missing and switch Bluetooth on, unasked. */
    private fun autoSetUp() {
        val grant = !permissionsGranted()
        // Tried once a visit: refresh() follows, and one refused mustn't loop.
        // The launcher's now-playing panel needs a notification listener to see media sessions.
        val media = ComponentName(this, "io.github.cfraz89.slipstream.launcher.MediaListener")
        val listener = !getSystemService(NotificationManager::class.java)
            .isNotificationListenerAccessGranted(media)
        val optional = !optionalTried && (!granted(OPTIONAL_PERMISSIONS) || listener)
        val bluetooth = !bluetoothOn()
        if (settingUp || !(grant || optional || bluetooth) || !ShizukuDisplay.available()) return
        settingUp = true
        optionalTried = true
        Thread({
            ShizukuDisplay.setUp(packageName, PERMISSIONS + OPTIONAL_PERMISSIONS, bluetooth,
                if (listener) media.flattenToString() else null)
            runOnUiThread {
                settingUp = false
                refresh()
            }
        }, "slipstream-setup").start()
    }

    private fun permissionsGranted() = granted(PERMISSIONS)

    private fun granted(permissions: Array<String>) =
        permissions.all { checkSelfPermission(it) == PackageManager.PERMISSION_GRANTED }

    private fun bluetoothOn(): Boolean =
        getSystemService(BluetoothManager::class.java).adapter?.isEnabled == true

    /** This app's traffic goes through a VPN. */
    private fun inVpn(): Boolean {
        val cm = getSystemService(ConnectivityManager::class.java)
        val caps = cm.getNetworkCapabilities(cm.activeNetwork)
        return caps?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true
    }

    private fun pingShizuku() = try {
        Shizuku.pingBinder()
    } catch (e: RuntimeException) {
        false
    }
}
