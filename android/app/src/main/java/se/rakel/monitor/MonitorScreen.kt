package se.rakel.monitor

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle

private val Muted = Color(0xFF8A97A6)

@Composable
fun MonitorScreen(vm: MonitorViewModel, onLaunchDriver: () -> Unit) {
    val st by vm.state.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    var showSettings by remember { mutableStateOf(false) }
    var testMode by remember { mutableStateOf(false) }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Header(st, onSettings = { showSettings = true })
            WarningBanner(st)

            Panel { LevelDots(st.level) }

            Readout(st)

            Panel {
                Text(
                    "Spektrum ${"%.0f".format(settings.bandStartMHz)}–${"%.0f".format(settings.bandStopMHz)} MHz · 25 kHz-kanaler",
                    color = Muted, fontSize = 12.sp,
                )
                Spectrum(st.spectrum, settings.levels)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("${"%.0f".format(settings.bandStartMHz)} MHz", color = Muted, fontSize = 11.sp)
                    Text("${"%.0f".format(settings.bandStopMHz)} MHz", color = Muted, fontSize = 11.sp)
                }
            }

            Panel {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Testläge", fontWeight = FontWeight.SemiBold)
                        Text(
                            "Simulerar bilar med RAKEL som närmar sig och kör förbi – testar att appen och mätkedjan fungerar utan dongel.",
                            color = Muted, fontSize = 12.sp,
                        )
                    }
                    Switch(
                        checked = testMode,
                        onCheckedChange = {
                            testMode = it
                            if (st.running) {
                                vm.stop()
                                vm.start(it)
                            }
                        },
                    )
                }
            }

            Button(
                onClick = { if (st.running) vm.stop() else vm.start(testMode) },
                modifier = Modifier.fillMaxWidth().height(56.dp),
                shape = RoundedCornerShape(14.dp),
                colors = if (st.running)
                    ButtonDefaults.buttonColors(containerColor = Color(0xFF3A2024), contentColor = Color(0xFFFF8A80))
                else ButtonDefaults.buttonColors(),
            ) {
                Text(
                    if (st.running) "STOPPA" else if (testMode) "STARTA TESTLÄGE" else "STARTA MÄTNING",
                    fontWeight = FontWeight.Bold, fontSize = 16.sp,
                )
            }

            if (!testMode) {
                OutlinedButton(
                    onClick = onLaunchDriver,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                ) { Text("Öppna RTL-SDR-drivrutin") }
                Text(
                    "1. Koppla RTL-SDR (V3/V4) via OTG-adapter.\n" +
                        "2. Öppna drivrutinen och starta den på port ${settings.port}.\n" +
                        "3. Kom tillbaka hit och tryck STARTA MÄTNING.",
                    color = Muted, fontSize = 12.sp,
                )
            }

            Text(
                "Appen mäter endast signalnivå per 25 kHz-kanal. Inget innehåll avkodas.",
                color = Muted, fontSize = 11.sp, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }

    if (showSettings) {
        SettingsDialog(
            s = settings,
            onDismiss = { showSettings = false },
            onSave = {
                vm.updateSettings(it)
                showSettings = false
                if (st.running) {
                    vm.stop()
                    vm.start(testMode)
                }
            },
        )
    }
}

@Composable
private fun Panel(content: @Composable () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(SurfaceColor)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) { content() }
}

@Composable
private fun Header(st: RakelState, onSettings: () -> Unit) {
    val (label, color) = when {
        !st.running -> "STOPPAD" to Muted
        st.testMode -> "TESTLÄGE" to Color(0xFF4FC3F7)
        st.connected -> "ANSLUTEN" to Color(0xFF66BB6A)
        else -> "VÄNTAR PÅ RTL-SDR" to Color(0xFFFFB300)
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("RAKEL Monitor", fontSize = 24.sp, fontWeight = FontWeight.Bold)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(8.dp).clip(RoundedCornerShape(50)).background(color))
                Text("  $label", color = color, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        IconButton(onClick = onSettings) {
            Icon(Icons.Default.Settings, contentDescription = "Inställningar", tint = Muted)
        }
    }
}

@Composable
private fun WarningBanner(st: RakelState) {
    val (text, color) = when {
        !st.running -> "Mätningen är inte igång" to UnlitColor
        st.level == 0 -> (if (st.connected) "Ingen RAKEL-signal i närheten" else st.message) to UnlitColor
        st.level == 1 -> "NIVÅ 1 · RAKEL-sändning upptäckt i området" to LevelColors[0]
        st.level == 2 -> "NIVÅ 2 · RAKEL-radio närmar sig – var uppmärksam" to LevelColors[1]
        st.level == 3 -> "NIVÅ 3 · Fordon nära – se dig för!" to LevelColors[2]
        else -> "NIVÅ 4 · MYCKET NÄRA – fordon med RAKEL strax intill!" to LevelColors[3]
    }
    val lit = st.running && st.level > 0
    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(if (lit) color else UnlitColor)
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        Text(
            text,
            color = if (lit) (if (st.level >= 3) Color.White else Color(0xFF1A1200)) else Muted,
            fontWeight = if (lit) FontWeight.Bold else FontWeight.Normal,
            fontSize = 15.sp,
        )
    }
}

/** De fyra pluppar. Nivå n tänder pluppar 1..n; den översta tända pulserar. */
@Composable
private fun LevelDots(level: Int) {
    val pulse by rememberInfiniteTransition(label = "pulse").animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            tween(if (level >= 4) 350 else 750, easing = FastOutSlowInEasing),
            RepeatMode.Reverse,
        ),
        label = "pulseValue",
    )
    Row(
        Modifier.fillMaxWidth().padding(vertical = 14.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        for (i in 1..4) Dot(index = i, lit = level >= i, pulsing = level == i, pulse = pulse)
    }
}

@Composable
private fun Dot(index: Int, lit: Boolean, pulsing: Boolean, pulse: Float) {
    val color = LevelColors[index - 1]
    val sc by animateFloatAsState(if (lit) 1f else 0.82f, label = "dotScale")
    Box(contentAlignment = Alignment.Center, modifier = Modifier.size(78.dp)) {
        Canvas(Modifier.fillMaxSize()) {
            val half = size.minDimension / 2f
            val r = half * 0.78f * sc
            if (lit) {
                val glow = if (pulsing) 0.25f + 0.35f * pulse else 0.2f
                drawCircle(
                    brush = Brush.radialGradient(
                        listOf(color.copy(alpha = glow), Color.Transparent),
                        center = center, radius = half,
                    ),
                    radius = half, center = center,
                )
                drawCircle(color, radius = r * (if (pulsing) 1f + 0.06f * pulse else 1f), center = center)
            } else {
                drawCircle(UnlitColor, radius = r, center = center)
            }
        }
        Text(
            "$index",
            color = if (lit) Color(0xFF1A1200) else Color(0xFF55616F),
            fontWeight = FontWeight.Bold, fontSize = 26.sp,
        )
    }
}

@Composable
private fun Readout(st: RakelState) {
    val has = st.running && st.sweeps > 0
    val big = if (has) "%.1f".format(st.bestDbm) else "—"
    Panel {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(big, fontSize = 56.sp, fontWeight = FontWeight.Bold)
            Text(" dBm", fontSize = 20.sp, color = Muted, modifier = Modifier.padding(bottom = 10.dp))
        }
        if (has) {
            val trend = when (st.trend) {
                1 -> "▲ Närmar sig"
                -1 -> "▼ Avlägsnar sig"
                else -> if (st.level > 0) "● Stabil" else ""
            }
            if (trend.isNotEmpty()) Text(trend, fontWeight = FontWeight.SemiBold,
                color = when (st.trend) { 1 -> LevelColors[2]; -1 -> Color(0xFF66BB6A); else -> Muted })
            Text(
                "${"%.4f".format(st.bestFreqMHz)} MHz   ·   SNR ${"%.0f".format(st.snrDb)} dB",
                color = Muted, fontSize = 13.sp,
            )
            Text(
                "Brus ${"%.0f".format(st.noiseDbm)} dBm   ·   Förstärkning ${"%.1f".format(st.gainDb)} dB",
                color = Muted, fontSize = 12.sp,
            )
            if (st.testMode && st.simDistanceM >= 0) {
                val d = st.simDistanceM
                val txt = if (d >= 1000f) "${"%.1f".format(d / 1000f)} km" else "${d.toInt()} m"
                Text("Simulerat fordon på ca $txt", color = Color(0xFF4FC3F7), fontSize = 13.sp)
            }
        } else if (st.running) {
            Text(st.message, color = Muted, fontSize = 13.sp)
        } else {
            Text("Tryck på STARTA för att börja mäta", color = Muted, fontSize = 13.sp)
        }
    }
}

@Composable
private fun Spectrum(values: FloatArray, thresholds: List<Float>) {
    Canvas(
        Modifier
            .fillMaxWidth()
            .height(120.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(Color(0xFF0E141B)),
    ) {
        val n = values.size
        if (n == 0) return@Canvas
        val lo = -130f
        val hi = -40f
        val bw = size.width / n
        for (i in 0 until n) {
            val d = values[i]
            val v = ((d - lo) / (hi - lo)).coerceIn(0f, 1f)
            val h = v * size.height
            val col = when {
                d >= thresholds[3] -> LevelColors[3]
                d >= thresholds[2] -> LevelColors[2]
                d >= thresholds[1] -> LevelColors[1]
                d >= thresholds[0] -> LevelColors[0]
                else -> Color(0xFF3A6EA5)
            }
            drawRect(col, topLeft = Offset(i * bw, size.height - h), size = Size(maxOf(bw * 0.8f, 1f), h))
        }
        thresholds.forEachIndexed { i, t ->
            val y = size.height * (1f - ((t - lo) / (hi - lo)).coerceIn(0f, 1f))
            drawLine(LevelColors[i].copy(alpha = 0.55f), Offset(0f, y), Offset(size.width, y), strokeWidth = 1.5f)
        }
    }
}

// ---------------------------------------------------------------- Inställningar

@Composable
private fun SettingsDialog(s: Settings, onDismiss: () -> Unit, onSave: (Settings) -> Unit) {
    var cur by remember { mutableStateOf(s) }
    var portText by remember { mutableStateOf(s.port.toString()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Inställningar") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Varningsnivåer (dBm per 25 kHz-kanal)", fontWeight = FontWeight.SemiBold)
                for (i in 0..3) {
                    SliderRow(
                        label = "Plupp ${i + 1}: ${"%.0f".format(cur.levels[i])} dBm",
                        value = cur.levels[i], range = -130f..-40f,
                    ) { nv -> cur = cur.copy(levels = cur.levels.toMutableList().also { it[i] = nv }) }
                }
                SliderRow("Minsta SNR: ${"%.0f".format(cur.minSnrDb)} dB", cur.minSnrDb, 3f..20f) {
                    cur = cur.copy(minSnrDb = it)
                }
                SliderRow("dBm-kalibrering: ${"%.0f".format(cur.calOffsetDb)} dB", cur.calOffsetDb, -60f..0f) {
                    cur = cur.copy(calOffsetDb = it)
                }
                SwitchRow("Automatisk förstärkning", cur.autoGain) { cur = cur.copy(autoGain = it) }
                if (!cur.autoGain) {
                    SliderRow("Förstärkning: ${"%.1f".format(cur.gainDb)} dB", cur.gainDb, 0f..49.6f) {
                        cur = cur.copy(gainDb = it)
                    }
                }
                SwitchRow("Nedlänk 390–395 MHz (basstationer)", cur.downlink) { cur = cur.copy(downlink = it) }
                SwitchRow("Vibration", cur.vibration) { cur = cur.copy(vibration = it) }
                SwitchRow("Ljud", cur.sound) { cur = cur.copy(sound = it) }
                OutlinedTextField(
                    value = cur.host, onValueChange = { cur = cur.copy(host = it.trim()) },
                    label = { Text("rtl_tcp-adress") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = portText, onValueChange = { portText = it.filter(Char::isDigit).take(5) },
                    label = { Text("rtl_tcp-port") }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                )
                TextButton(onClick = { cur = Settings(); portText = "1234" }) { Text("Återställ standard") }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(cur.copy(port = portText.toIntOrNull() ?: cur.port)) }) { Text("Spara") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Avbryt") } },
    )
}

@Composable
private fun SliderRow(label: String, value: Float, range: ClosedFloatingPointRange<Float>, onChange: (Float) -> Unit) {
    Column {
        Text(label, fontSize = 13.sp)
        Slider(value = value.coerceIn(range.start, range.endInclusive), onValueChange = onChange, valueRange = range)
    }
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), fontSize = 14.sp)
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
