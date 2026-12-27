package dev.koda.core.designsystem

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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.koda.core.model.EqualizerState
import kotlin.math.roundToInt

private data class EqPresetItem(val id: Int, val labelRes: Int)

private val eqPresets = listOf(
    EqPresetItem(0, R.string.eq_preset_flat),
    EqPresetItem(1, R.string.eq_preset_bass),
    EqPresetItem(2, R.string.eq_preset_vocal),
    EqPresetItem(3, R.string.eq_preset_rock),
    EqPresetItem(4, R.string.eq_preset_pop),
    EqPresetItem(5, R.string.eq_preset_electronic),
    EqPresetItem(6, R.string.eq_preset_jazz)
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EqualizerSheet(
    state: EqualizerState,
    onEnabledChange: (Boolean) -> Unit,
    onSelectPreset: (Int) -> Unit,
    onBandLevelChange: (Int, Int) -> Unit,
    onBassBoostChange: (Int) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.Rounded.GraphicEq,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(26.dp)
                )
                Spacer(modifier = Modifier.width(10.dp))
                Text(
                    text = stringResource(R.string.eq_title),
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onReset, enabled = state.isSupported) {
                    Icon(
                        imageVector = Icons.Rounded.RestartAlt,
                        contentDescription = stringResource(R.string.eq_reset)
                    )
                }
                Switch(
                    checked = state.enabled,
                    onCheckedChange = onEnabledChange,
                    enabled = state.isSupported
                )
            }

            if (!state.isSupported) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = stringResource(R.string.eq_start_playback_hint),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(20.dp)
                    )
                }
            } else {
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 0.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(eqPresets, key = { it.id }) { preset ->
                        FilterChip(
                            selected = state.selectedPresetId == preset.id,
                            onClick = { onSelectPreset(preset.id) },
                            enabled = state.enabled,
                            label = { Text(stringResource(preset.labelRes), maxLines = 1) }
                        )
                    }
                }

                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier
                        .fillMaxWidth()
                        .alpha(if (state.enabled) 1f else 0.5f)
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val minF = state.minBandLevelMb.toFloat()
                        val maxF = state.maxBandLevelMb.toFloat().coerceAtLeast(minF + 1f)
                        state.bands.forEach { band ->
                            val db = band.levelMb / 100f
                            val dbLabel = if (db >= 0f) String.format("+%.0f dB", db) else String.format("%.0f dB", db)
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = formatFreqHz(band.centerFreqHz),
                                    style = MaterialTheme.typography.labelMedium.merge(TabularNumStyle),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.width(56.dp)
                                )
                                Slider(
                                    value = band.levelMb.toFloat().coerceIn(minF, maxF),
                                    valueRange = minF..maxF,
                                    enabled = state.enabled,
                                    onValueChange = { onBandLevelChange(band.index, it.roundToInt()) },
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = dbLabel,
                                    style = MaterialTheme.typography.labelMedium.merge(TabularNumStyle).copy(fontWeight = FontWeight.Medium),
                                    color = MaterialTheme.colorScheme.primary,
                                    textAlign = TextAlign.End,
                                    modifier = Modifier.width(52.dp)
                                )
                            }
                        }
                    }
                }

                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainerHigh,
                    modifier = Modifier
                        .fillMaxWidth()
                        .alpha(if (state.enabled) 1f else 0.5f)
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = stringResource(R.string.eq_bass_boost),
                                style = MaterialTheme.typography.titleSmall
                            )
                            Text(
                                text = "${(state.bassBoostStrength / 10)}%",
                                style = MaterialTheme.typography.labelMedium.merge(TabularNumStyle),
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Spacer(modifier = Modifier.height(2.dp))
                        Slider(
                            value = state.bassBoostStrength.toFloat(),
                            valueRange = 0f..1000f,
                            enabled = state.enabled,
                            onValueChange = { onBassBoostChange(it.roundToInt()) }
                        )
                    }
                }
            }
        }
    }
}

private fun formatFreqHz(hz: Int): String = when {
    hz >= 1000 -> {
        val khz = hz / 1000f
        if (khz % 1f == 0f) "${khz.toInt()} kHz" else String.format("%.1f kHz", khz)
    }
    else -> "$hz Hz"
}
