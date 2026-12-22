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
import androidx.compose.foundation.clickable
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
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle

private val Muted = Color(0xFF8A97A6)

private fun fmt(d: Double): String = d.toString().removeSuffix(".0")

private fun bandRange(b: Band): String = "${fmt(b.startMHz)}–${fmt(b.stopMHz)} MHz · ${fmt(b.channelKHz)} kHz"

@Composable
fun MonitorScreen(vm: MonitorViewModel, onStart: (Boolean) -> Unit, onLaunchDriver: () -> Unit) {
    val st by vm.state.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val lang = I18n.resolve(settings.language)

    CompositionLocalProvider(LocalLang provides lang) {
        MonitorContent(
            st = st,
            settings = settings,
            onSettings = vm::updateSettings,
            onStart = onStart,
            onStop = vm::stop,
            onLaunchDriver = onLaunchDriver,
        )
    }
}

@Composable
private fun MonitorContent(
    st: RakelState,
    settings: AppSettings,
    onSettings: (AppSettings) -> Unit,
    onStart: (Boolean) -> Unit,
    onStop: () -> Unit,
    onLaunchDriver: () -> Unit,
) {
    val lang = LocalLang.current
    var showSettings by remember { mutableStateOf(false) }
    var showRegion by remember { mutableStateOf(false) }
    var showDiag by remember { mutableStateOf(false) }
    var testMode by remember { mutableStateOf(st.running && st.testMode) }
    val band = settings.activeBand()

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
            Header(
                st = st,
                languageSetting = settings.language,
                onLanguage = { onSettings(settings.copy(language = it)) },
                onSettings = { showSettings = true },
            )
            WarningBanner(st)

            Panel { LevelDots(st.level) }

            Readout(st)

            // Land / frekvenser
            Panel {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(tr("band_title"), color = Muted, fontSize = 12.sp)
                        val title = if (settings.regionId == Regions.CUSTOM_ID) tr("region_custom") else
                            Regions.find(settings.regionId)?.let { "${it.displayName(lang)} · ${it.system}" } ?: ""
                        Text(title, fontWeight = FontWeight.SemiBold)
                        Text("${tr(band.labelKey)}\n${bandRange(band)}", color = Muted, fontSize = 12.sp)
                    }
                    OutlinedButton(onClick = { showRegion = true }, shape = RoundedCornerShape(12.dp)) {
                        Text(tr("band_change"))
                    }
                }
            }

            Panel {
                Text(
                    tr("spectrum_title", fmt(band.startMHz), fmt(band.stopMHz), fmt(band.channelKHz)),
                    color = Muted, fontSize = 12.sp,
                )
                Spectrum(st.spectrum, settings.levels)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("${fmt(band.startMHz)} MHz", color = Muted, fontSize = 11.sp)
                    Text("${fmt(band.stopMHz)} MHz", color = Muted, fontSize = 11.sp)
                }
            }

            Panel {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(tr("test_title"), fontWeight = FontWeight.SemiBold)
                        Text(tr("test_desc"), color = Muted, fontSize = 12.sp)
                    }
                    Switch(
                        checked = testMode,
                        onCheckedChange = {
                            testMode = it
                            if (st.running) onStart(it) // startar om tjänsten i valt läge
                        },
                    )
                }
            }

            Button(
                onClick = { if (st.running) onStop() else onStart(testMode) },
                modifier = Modifier.fillMaxWidth().height(56.dp),
                shape = RoundedCornerShape(14.dp),
                colors = if (st.running)
                    ButtonDefaults.buttonColors(containerColor = Color(0xFF3A2024), contentColor = Color(0xFFFF8A80))
                else ButtonDefaults.buttonColors(),
            ) {
                Text(
                    if (st.running) tr("btn_stop") else if (testMode) tr("btn_start_test") else tr("btn_start"),
                    fontWeight = FontWeight.Bold, fontSize = 16.sp,
                )
            }

            if (!testMode) {
                OutlinedButton(
                    onClick = onLaunchDriver,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(14.dp),
                ) { Text(tr("btn_driver")) }
                Text(tr("steps_help", settings.port), color = Muted, fontSize = 12.sp)
            }

            Text(
                tr("footer_note"),
                color = Muted, fontSize = 11.sp, textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }

    if (showRegion) {
        RegionDialog(
            s = settings,
            onDismiss = { showRegion = false },
            onSave = {
                onSettings(it)
                showRegion = false
                if (st.running) onStart(testMode)
            },
        )
    }

    if (showSettings) {
        SettingsDialog(
            s = settings,
            onDismiss = { showSettings = false },
            onDiag = { showDiag = true },
            onSave = {
                onSettings(it)
                showSettings = false
                if (st.running) onStart(testMode)
            },
        )
    }

    if (showDiag) DiagDialog(onDismiss = { showDiag = false })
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
private fun Header(
    st: RakelState,
    languageSetting: String,
    onLanguage: (String) -> Unit,
    onSettings: () -> Unit,
) {
    val (label, color) = when {
        !st.running -> tr("status_stopped") to Muted
        st.testMode -> tr("status_test") to Color(0xFF4FC3F7)
        st.connected -> tr("status_connected") to Color(0xFF66BB6A)
        else -> tr("status_waiting") to Color(0xFFFFB300)
    }
    var menu by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("RAKEL Monitor", fontSize = 24.sp, fontWeight = FontWeight.Bold)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(8.dp).clip(RoundedCornerShape(50)).background(color))
                Text("  $label", color = color, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
        }
        Box {
            TextButton(onClick = { menu = true }) {
                Text("🌐 ${LocalLang.current.uppercase()}", color = Muted, fontWeight = FontWeight.SemiBold)
            }
            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                DropdownMenuItem(
                    text = { Text("Auto" + if (languageSetting == "auto") "  ✓" else "") },
                    onClick = { menu = false; onLanguage("auto") },
                )
                I18n.languages.forEach { l ->
                    DropdownMenuItem(
                        text = { Text(l.nativeName + if (languageSetting == l.code) "  ✓" else "") },
                        onClick = { menu = false; onLanguage(l.code) },
                    )
                }
            }
        }
        IconButton(onClick = onSettings) {
            Icon(Icons.Default.Settings, contentDescription = tr("settings_title"), tint = Muted)
        }
    }
}

@Composable
private fun WarningBanner(st: RakelState) {
    val lang = LocalLang.current
    val text = bannerFor(lang, st)
    val lit = st.running && st.level > 0
    val color = if (lit) LevelColors[st.level - 1] else UnlitColor
    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(color)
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
    val lang = LocalLang.current
    val has = st.running && st.sweeps > 0
    val big = if (has) num(st.bestDbm.toDouble(), 1) else "—"
    Panel {
        Row(verticalAlignment = Alignment.Bottom) {
            Text(big, fontSize = 56.sp, fontWeight = FontWeight.Bold)
            Text(" dBm", fontSize = 20.sp, color = Muted, modifier = Modifier.padding(bottom = 10.dp))
        }
        if (has) {
            val trend = when (st.trend) {
                1 -> tr("trend_closer")
                -1 -> tr("trend_away")
                else -> if (st.level > 0) tr("trend_stable") else ""
            }
            if (trend.isNotEmpty()) Text(
                trend, fontWeight = FontWeight.SemiBold,
                color = when (st.trend) { 1 -> LevelColors[2]; -1 -> Color(0xFF66BB6A); else -> Muted },
            )
            Text(
                tr("snr_line", I18n.num(lang, st.bestFreqMHz, 4), num(st.snrDb.toDouble(), 0)),
                color = Muted, fontSize = 13.sp,
            )
            Text(
                tr("noise_line", num(st.noiseDbm.toDouble(), 0), num(st.gainDb.toDouble(), 1)),
                color = Muted, fontSize = 12.sp,
            )
            if (st.testMode && st.simDistanceM >= 0) {
                val d = st.simDistanceM
                val txt = if (d >= 1000f) "${num(d / 1000.0, 1)} km" else "${d.toInt()} m"
                Text(tr("sim_distance", txt), color = Color(0xFF4FC3F7), fontSize = 13.sp)
            }
        } else if (st.running) {
            Text(I18n.engineMessage(lang, st.message), color = Muted, fontSize = 13.sp)
        } else {
            Text(tr("readout_idle"), color = Muted, fontSize = 13.sp)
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

// ---------------------------------------------------------------- Land och frekvenser

@Composable
private fun RadioRow(selected: Boolean, label: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Text(label, Modifier.padding(start = 10.dp), fontSize = 14.sp)
    }
}

@Composable
private fun RegionDialog(s: AppSettings, onDismiss: () -> Unit, onSave: (AppSettings) -> Unit) {
    val lang = LocalLang.current
    var cur by remember { mutableStateOf(s) }
    var cStart by remember { mutableStateOf(fmt(s.customStartMHz.toDouble())) }
    var cStop by remember { mutableStateOf(fmt(s.customStopMHz.toDouble())) }
    var cChan by remember { mutableStateOf(fmt(s.customChannelKHz.toDouble())) }
    val isCustom = cur.regionId == Regions.CUSTOM_ID
    val region = Regions.find(cur.regionId)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("region_dialog_title")) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(tr("region_country_title"), fontWeight = FontWeight.SemiBold)
                Regions.all.forEach { r ->
                    RadioRow(
                        selected = cur.regionId == r.id,
                        label = "${r.displayName(lang)} · ${r.system}",
                    ) { cur = cur.copy(regionId = r.id, bandId = r.bands.first().id) }
                }
                RadioRow(selected = isCustom, label = tr("region_custom")) {
                    cur = cur.copy(regionId = Regions.CUSTOM_ID)
                }

                HorizontalDivider(Modifier.padding(vertical = 8.dp))

                if (isCustom) {
                    OutlinedTextField(
                        value = cStart, onValueChange = { cStart = it }, label = { Text(tr("custom_start")) },
                        singleLine = true, modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = cStop, onValueChange = { cStop = it }, label = { Text(tr("custom_stop")) },
                        singleLine = true, modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = cChan, onValueChange = { cChan = it }, label = { Text(tr("custom_channel")) },
                        singleLine = true, modifier = Modifier.fillMaxWidth(),
                    )
                } else if (region != null) {
                    Text(tr("region_band_title"), fontWeight = FontWeight.SemiBold)
                    region.bands.forEach { b ->
                        RadioRow(
                            selected = cur.bandId == b.id,
                            label = "${tr(b.labelKey)}\n${bandRange(b)}",
                        ) { cur = cur.copy(bandId = b.id) }
                    }
                }
                Text(tr("region_disclaimer"), color = Muted, fontSize = 11.sp, modifier = Modifier.padding(top = 8.dp))
            }
        },
        confirmButton = {
            TextButton(onClick = {
                fun parse(t: String, d: Float) = t.trim().replace(',', '.').toFloatOrNull() ?: d
                onSave(
                    cur.copy(
                        customStartMHz = parse(cStart, cur.customStartMHz),
                        customStopMHz = parse(cStop, cur.customStopMHz),
                        customChannelKHz = parse(cChan, cur.customChannelKHz),
                    )
                )
            }) { Text(tr("btn_save")) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("btn_cancel")) } },
    )
}

// ---------------------------------------------------------------- Inställningar

@Composable
private fun SettingsDialog(s: AppSettings, onDismiss: () -> Unit, onDiag: () -> Unit, onSave: (AppSettings) -> Unit) {
    val ctx = LocalContext.current
    var cur by remember { mutableStateOf(s) }
    var portText by remember { mutableStateOf(s.port.toString()) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("settings_title")) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(tr("set_levels"), fontWeight = FontWeight.SemiBold)
                for (i in 0..3) {
                    SliderRow(
                        label = tr("set_plupp", i + 1, num(cur.levels[i].toDouble(), 0)),
                        value = cur.levels[i], range = -130f..-40f,
                    ) { nv -> cur = cur.copy(levels = cur.levels.toMutableList().also { it[i] = nv }) }
                }
                SliderRow(tr("set_snr", num(cur.minSnrDb.toDouble(), 0)), cur.minSnrDb, 3f..20f) {
                    cur = cur.copy(minSnrDb = it)
                }
                SliderRow(tr("set_cal", num(cur.calOffsetDb.toDouble(), 0)), cur.calOffsetDb, -60f..0f) {
                    cur = cur.copy(calOffsetDb = it)
                }
                SwitchRow(tr("set_agc"), cur.autoGain) { cur = cur.copy(autoGain = it) }
                if (!cur.autoGain) {
                    SliderRow(tr("set_gain", num(cur.gainDb.toDouble(), 1)), cur.gainDb, 0f..49.6f) {
                        cur = cur.copy(gainDb = it)
                    }
                }

                HorizontalDivider(Modifier.padding(vertical = 6.dp))
                Text(tr("bg_title"), fontWeight = FontWeight.SemiBold)
                SwitchRow(tr("set_alerts"), cur.alerts) { cur = cur.copy(alerts = it) }
                Text(tr("set_alerts_hint"), color = Muted, fontSize = 11.sp)
                OutlinedButton(onClick = { SystemSettings.notifications(ctx) }, modifier = Modifier.fillMaxWidth()) {
                    Text(tr("btn_notif_settings"))
                }
                OutlinedButton(onClick = { SystemSettings.liveNotifications(ctx) }, modifier = Modifier.fillMaxWidth()) {
                    Text(tr("btn_live_settings"))
                }
                OutlinedButton(onClick = { SystemSettings.battery(ctx) }, modifier = Modifier.fillMaxWidth()) {
                    Text(tr("btn_battery"))
                }
                OutlinedButton(onClick = onDiag, modifier = Modifier.fillMaxWidth()) {
                    Text(tr("btn_diag"))
                }
                Text(tr("bg_hint"), color = Muted, fontSize = 11.sp)

                HorizontalDivider(Modifier.padding(vertical = 6.dp))
                OutlinedTextField(
                    value = cur.host, onValueChange = { cur = cur.copy(host = it.trim()) },
                    label = { Text(tr("set_host")) }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = portText, onValueChange = { portText = it.filter(Char::isDigit).take(5) },
                    label = { Text(tr("set_port")) }, singleLine = true, modifier = Modifier.fillMaxWidth(),
                )
                TextButton(onClick = {
                    cur = AppSettings(language = cur.language, regionId = cur.regionId, bandId = cur.bandId)
                    portText = "1234"
                }) { Text(tr("set_reset")) }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(cur.copy(port = portText.toIntOrNull() ?: cur.port)) }) {
                Text(tr("btn_save"))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("btn_cancel")) } },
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

@Composable
private fun DiagDialog(onDismiss: () -> Unit) {
    val ctx = LocalContext.current
    val report = remember { NowBarDiag.report(ctx) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(tr("btn_diag")) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(report, fontSize = 12.sp, fontFamily = FontFamily.Monospace)
                Text(tr("diag_hint"), color = Muted, fontSize = 12.sp)
                OutlinedButton(onClick = { SystemSettings.liveNotifications(ctx) }, modifier = Modifier.fillMaxWidth()) {
                    Text(tr("btn_live_settings"))
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(tr("btn_close")) } },
    )
}
