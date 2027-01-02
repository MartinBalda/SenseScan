package io.github.martinbalda.samplehost

import android.content.Intent
import android.content.res.Resources
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.sensescan.ui.ChannelSettingsActivity
import com.sensescan.ui.ImageScanOutcomeContract
import com.sensescan.ui.ScanOutcome
import com.sensescan.ui.ScanOutcomeContract

/** The smallest app that embeds SenseScan: it opens the guided scan or an image, and shows what came back. */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme(if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme(), typography = sampleTypography) {
                Surface(Modifier.fillMaxSize()) { SampleScreen() }
            }
        }
    }
}

/** Material's default text looks small next to SenseScan's screens. The size chosen on the phone still applies. */
private val sampleTypography = Typography().run {
    copy(
        labelLarge = labelLarge.copy(fontSize = 16.sp, lineHeight = 24.sp),
        bodyLarge = bodyLarge.copy(fontSize = 18.sp, lineHeight = 26.sp),
        titleMedium = titleMedium.copy(fontSize = 18.sp, lineHeight = 26.sp),
    )
}

// Everything here is saveable: turning the phone on the way back makes a new screen, which must not lose the answer.
@Composable
private fun SampleScreen() {
    val context = LocalContext.current
    val resources = LocalResources.current
    var atOnce by rememberSaveable { mutableStateOf(false) }
    var answer by rememberSaveable { mutableStateOf<String?>(null) }
    // The next answer, from the moment it arrives until this screen is back in front.
    var waiting by rememberSaveable { mutableStateOf<String?>(null) }

    val scan = rememberLauncherForActivityResult(ScanOutcomeContract()) { waiting = it.asText(resources) }
    val readImage = rememberLauncherForActivityResult(ImageScanOutcomeContract()) { waiting = it.asText(resources) }

    // The same, for an app that wants the code as soon as it is read, without SenseScan's result screen.
    val scanAtOnce = rememberLauncherForActivityResult(ScanOutcomeContract(returnAtOnce = true)) {
        waiting = it.asText(resources, asCode = true)
    }
    val readImageAtOnce = rememberLauncherForActivityResult(ImageScanOutcomeContract(returnAtOnce = true)) {
        waiting = it.asText(resources, asCode = true)
    }

    // The answer is a live region: TalkBack says it when it changes, once this screen is in front.
    val inFront = LocalWindowInfo.current.isWindowFocused
    LaunchedEffect(inFront, waiting) {
        if (inFront) {
            waiting?.let {
                answer = it
                waiting = null
            }
        }
    }

    Column(
        Modifier.verticalScroll(rememberScrollState()).safeDrawingPadding().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(stringResource(R.string.app_name), Modifier.semantics { heading() }, style = MaterialTheme.typography.headlineMedium)
        // The last answer goes when a new read starts, so the same code read twice is said twice.
        // The camera is the main action, so its button is the only filled one.
        Button({
            answer = ""
            (if (atOnce) scanAtOnce else scan).launch(Unit)
        }, Modifier.fillMaxWidth()) { IconAndLabel(R.drawable.ic_camera, stringResource(R.string.scan_with_camera)) }
        // Always next to the camera: not everyone can move the phone over a code.
        SecondButton({
            answer = ""
            (if (atOnce) readImageAtOnce else readImage).launch(Unit)
        }, R.drawable.ic_image, stringResource(R.string.read_from_image))
        SecondButton({
            context.startActivity(Intent(context, ChannelSettingsActivity::class.java))
        }, R.drawable.ic_settings, stringResource(R.string.sensescan_settings))
        Text(
            answer ?: stringResource(R.string.nothing_yet),
            Modifier.semantics { liveRegion = LiveRegionMode.Polite },
            style = MaterialTheme.typography.bodyLarge,
        )
        // Your app chooses this in its code; the switch is only here to try both ways.
        Text(
            stringResource(R.string.option_for_developers),
            Modifier.padding(top = 16.dp).semantics { heading() },
            style = MaterialTheme.typography.titleMedium,
        )
        LabeledSwitch(stringResource(R.string.return_at_once), atOnce) { atOnce = it }
    }
}

/** Its border is stronger than the default one, which is too faint for a person with low vision. */
@Composable
private fun SecondButton(onClick: () -> Unit, @DrawableRes icon: Int, label: String) {
    OutlinedButton(onClick, Modifier.fillMaxWidth(), border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)) {
        IconAndLabel(icon, label)
    }
}

/** What a button shows. The icon has no description: the label already says what the button does. */
@Composable
private fun IconAndLabel(@DrawableRes icon: Int, label: String) {
    Icon(painterResource(icon), contentDescription = null, Modifier.size(ButtonDefaults.IconSize))
    Spacer(Modifier.size(ButtonDefaults.IconSpacing))
    Text(label)
}

/** The whole row is the switch: one stop for a screen reader, and a target as wide as the screen. */
@Composable
private fun LabeledSwitch(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(checked, role = Role.Switch, onValueChange = onChange),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, Modifier.weight(1f))
        Switch(checked, onCheckedChange = null)
    }
}

/** With [asCode] it is the code itself, as an app that goes on by itself would use it. */
private fun ScanOutcome.asText(resources: Resources, asCode: Boolean = false): String = when (this) {
    // `value` is the code, what an app acts on; `description` is the sentence SenseScan says.
    is ScanOutcome.Used -> with(result) {
        (listOf(if (asCode) value else description ?: "$formatName: $value") + warnings.map { it.message }).joinToString("\n")
    }

    ScanOutcome.ReadNotUsed -> resources.getString(R.string.read_not_used)

    ScanOutcome.Cancelled -> resources.getString(R.string.nothing_read)

    is ScanOutcome.Error -> message
}
