/*
    LibrePods - AirPods liberated from Apple’s ecosystem
    Copyright (C) 2025 LibrePods contributors

    This program is free software: you can redistribute it and/or modify
    it under the terms of the GNU General Public License as published by
    the Free Software Foundation, either version 3 of the License, or
    any later version.

    This program is distributed in the hope that it will be useful,
    but WITHOUT ANY WARRANTY; without even the implied warranty of
    MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
    GNU General Public License for more details.

    You should have received a copy of the GNU General Public License
    along with this program.  If not, see <https://www.gnu.org/licenses/>.
*/

package me.kavishdevar.librepods.presentation.screens

// import me.kavishdevar.librepods.utils.RadareOffsetFinder
import android.annotation.SuppressLint
import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import kotlin.math.roundToInt
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.launch
import me.kavishdevar.librepods.R
import me.kavishdevar.librepods.presentation.components.screenBottomPadding
import me.kavishdevar.librepods.presentation.components.screenTopPadding
import me.kavishdevar.librepods.bluetooth.AACPManager
import me.kavishdevar.librepods.bluetooth.ATTHandles
import me.kavishdevar.librepods.data.Capability
import me.kavishdevar.librepods.presentation.components.PageTopSpacer
import me.kavishdevar.librepods.presentation.components.SectionSpacer
import me.kavishdevar.librepods.presentation.components.StyledButton
import me.kavishdevar.librepods.presentation.components.StyledList
import me.kavishdevar.librepods.presentation.components.StyledListItem
import me.kavishdevar.librepods.presentation.components.StyledSlider
import me.kavishdevar.librepods.presentation.components.StyledToggle
import me.kavishdevar.librepods.presentation.theme.DesignSystem
import me.kavishdevar.librepods.presentation.theme.LocalDesignSystem
import me.kavishdevar.librepods.presentation.viewmodel.AirPodsViewModel
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlin.time.Duration.Companion.milliseconds
import me.kavishdevar.librepods.presentation.theme.sfProFamily



@SuppressLint("DefaultLocale")
@OptIn(ExperimentalMaterial3Api::class, ExperimentalEncodingApi::class, FlowPreview::class)
@Composable
fun AccessibilitySettingsScreen(viewModel: AirPodsViewModel, navigateToPurchase: () -> Unit, navigateToTransparencyCustomization: () -> Unit) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    val hearingAidEnabled =
        state.controlStates[AACPManager.Companion.ControlCommandIdentifiers.HEARING_AID]?.getOrNull(
            1
        )
            ?.toInt() == 1 && state.controlStates[AACPManager.Companion.ControlCommandIdentifiers.HEARING_AID]?.getOrNull(
            0
        )?.toInt() == 1


    val m3eEnabled = LocalDesignSystem.current == DesignSystem.Material
    val topPadding = screenTopPadding(material = 0.dp)
    val bottomPadding = screenBottomPadding(material = 0.dp)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp),
        // The Apple design spaces its sections as iOS 27 does, by what meets between them.
        verticalArrangement = if (m3eEnabled) Arrangement.spacedBy(8.dp) else Arrangement.Top
    ) {
        Spacer(modifier = Modifier.height(topPadding))
        PageTopSpacer(beforeHeader = true)

        if (!state.isPremium) {
            StyledButton(
                onClick = navigateToPurchase,
                backdrop = rememberLayerBackdrop(),
                modifier = Modifier.fillMaxWidth(),
                maxScale = 0.05f,
                surfaceColor = MaterialTheme.colorScheme.primary
            ) {
                Text(
                    stringResource(R.string.unlock_advanced_features),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onPrimary
                )
            }
            Spacer(modifier = Modifier.height(16.dp))
        }

        val pressSpeedOptions = mapOf(
            0.toByte() to stringResource(R.string.default_option),
            1.toByte() to stringResource(R.string.slower),
            2.toByte() to stringResource(R.string.slowest))
        val pressAndHoldDurationOptions = mapOf(
            0.toByte() to stringResource(R.string.default_option),
            1.toByte() to stringResource(R.string.shorter),
            2.toByte() to stringResource(R.string.shortest))
        val volumeSwipeSpeedOptions = mapOf(
            1.toByte() to stringResource(R.string.default_option),
            2.toByte() to stringResource(R.string.longer),
            3.toByte() to stringResource(R.string.longest))
        val selectedPressSpeed = pressSpeedOptions[state.controlStates[
            AACPManager.Companion.ControlCommandIdentifiers.DOUBLE_CLICK_INTERVAL]?.firstOrNull()]
            ?: pressSpeedOptions[0.toByte()]
        val selectedPressAndHoldDuration = pressAndHoldDurationOptions[state.controlStates[
            AACPManager.Companion.ControlCommandIdentifiers.CLICK_HOLD_INTERVAL]?.firstOrNull()]
            ?: pressAndHoldDurationOptions[0.toByte()]
        val selectedVolumeSwipeSpeed = volumeSwipeSpeedOptions[state.controlStates[
            AACPManager.Companion.ControlCommandIdentifiers.VOLUME_SWIPE_INTERVAL]?.firstOrNull()]
            ?: volumeSwipeSpeedOptions[1.toByte()]

        StyledList(
            title = stringResource(R.string.press_speed),
            description = stringResource(R.string.press_speed_description)
        ) {
            pressSpeedOptions.forEach { (value, label) ->
                StyledListItem(
                    name = label,
                    selected = selectedPressSpeed == label,
                    onClick = {

                        viewModel.setControlCommandByte(
                            identifier = AACPManager.Companion.ControlCommandIdentifiers.DOUBLE_CLICK_INTERVAL,
                            value = value
                        )
                    }
                )
            }
        }

        SectionSpacer(afterFooter = true, beforeHeader = true)
        StyledList(
            title = stringResource(R.string.press_and_hold_duration),
            description = stringResource(R.string.press_and_hold_duration_description)
        ) {
            pressAndHoldDurationOptions.forEach { (value, label) ->
                StyledListItem(
                    name = label,
                    selected = selectedPressAndHoldDuration == label,
                    onClick = {

                        viewModel.setControlCommandByte(
                            identifier = AACPManager.Companion.ControlCommandIdentifiers.CLICK_HOLD_INTERVAL,
                            value = value
                        )
                    }
                )
            }
        }

        SectionSpacer(afterFooter = true, beforeHeader = true)
        StyledToggle(
            title = stringResource(R.string.noise_control_section),
            label = stringResource(R.string.noise_cancellation_single_airpod),
            description = stringResource(R.string.noise_cancellation_single_airpod_description),
            checked = state.controlStates[AACPManager.Companion.ControlCommandIdentifiers.ONE_BUD_ANC_MODE]?.getOrNull(
                0
            ) == 0x01.toByte(),
            onCheckedChange = {
                viewModel.setControlCommandBoolean(
                    AACPManager.Companion.ControlCommandIdentifiers.ONE_BUD_ANC_MODE, it
                )
            },
            enabled = state.isPremium
        )

        if (state.featureAvailability[me.kavishdevar.librepods.data.AirPodsFeature.LOUD_SOUND_REDUCTION]?.canUse == true) {
            SectionSpacer(afterFooter = true)
            StyledToggle(
                label = stringResource(R.string.loud_sound_reduction),
                description = stringResource(R.string.loud_sound_reduction_description),
                checked = state.loudSoundReductionEnabled,
                onCheckedChange = {
                    viewModel.setATTCharacteristicValue(
                        ATTHandles.LOUD_SOUND_REDUCTION,
                        if (it) byteArrayOf(0x01) else byteArrayOf(0x00)
                    )
                },
                enabled = state.isPremium
            )
        }

        val transparencyShown = !hearingAidEnabled &&
            state.featureAvailability[me.kavishdevar.librepods.data.AirPodsFeature.TRANSPARENCY]?.canUse == true
        if (transparencyShown) {
            SectionSpacer(afterFooter = true)
            StyledListItem(
                name = stringResource(R.string.customize_transparency_mode),
                onClick = navigateToTransparencyCustomization,
                enabled = state.isPremium
            )
        }

        val confirmedToneVolume = state.controlStates[AACPManager.Companion.ControlCommandIdentifiers.CHIME_VOLUME]?.getOrNull(0)?.toInt()?.and(0xff)
        val toneVolumeValue = remember(confirmedToneVolume) { mutableFloatStateOf(confirmedToneVolume?.toFloat() ?: 75f) }

        SectionSpacer(afterFooter = !transparencyShown, beforeHeader = true)
        StyledSlider(
            label = stringResource(R.string.tone_volume),
            description = stringResource(R.string.tone_volume_description),
            value = toneVolumeValue.floatValue,
            onValueChange = {
                toneVolumeValue.floatValue = it
                viewModel.setControlCommandIntThrottled(AACPManager.Companion.ControlCommandIdentifiers.CHIME_VOLUME, it.toInt())
            },
            // iOS 27 shows tone volume as 15\u2013125 %, 100 % being the AirPods' default of 80.
            valueRange = 12f..100f,
            snapPoints = listOf(80f),
            independent = true,
            enabled = state.isPremium && confirmedToneVolume in 0..100,
            valueText = { "${(it * 1.25f).roundToInt()}%" }
        )

        if (state.capabilities.contains(Capability.SWIPE_FOR_VOLUME)) {
            val volumeSwipeEnabled =
                state.controlStates[AACPManager.Companion.ControlCommandIdentifiers.VOLUME_SWIPE_MODE]?.getOrNull(
                    0
                )?.toInt() == 0x01
            // iOS heads the section "Volume Control" over its "Swipe for Volume" toggle.
            SectionSpacer(afterFooter = true, beforeHeader = true)
            StyledToggle(
                title = stringResource(R.string.volume_control),
                label = stringResource(R.string.volume_swipe),
                description = stringResource(R.string.volume_control_description),
                checked = volumeSwipeEnabled,
                onCheckedChange = {
                    viewModel.setControlCommandBoolean(
                        AACPManager.Companion.ControlCommandIdentifiers.VOLUME_SWIPE_MODE, it
                    )
                },
                enabled = state.isPremium
            )

            SectionSpacer(afterFooter = true)
            StyledList(
                // Headed on iOS only by the toggle above; One UI keeps its own title.
                title = if (me.kavishdevar.librepods.presentation.theme.LocalDesignSystem.current ==
                    me.kavishdevar.librepods.presentation.theme.DesignSystem.Apple) null
                    else stringResource(R.string.volume_swipe_speed),
                description = stringResource(R.string.volume_swipe_speed_description)
            ) {
                volumeSwipeSpeedOptions.forEach { (value, label) ->
                    StyledListItem(
                        name = label,
                        selected = selectedVolumeSwipeSpeed == label,
                        onClick = {

                            viewModel.setControlCommandByte(
                                identifier = AACPManager.Companion.ControlCommandIdentifiers.VOLUME_SWIPE_INTERVAL,
                                value = value
                            )
                        }
                    )
                }
            }
        }

//            if (!hearingAidEnabled && XposedState.isAvailable) {
//                Text(
//                    text = stringResource(R.string.apply_eq_to), style = TextStyle(
//                        fontSize = 14.sp,
//                        fontWeight = FontWeight.Bold,
//                        color = textColor.copy(alpha = 0.6f),
//                        fontFamily = sfProFamily
//                    ), modifier = Modifier.padding(8.dp, bottom = 0.dp)
//                )
//                Column(
//                    modifier = Modifier
//                        .fillMaxWidth()
//                        .background(
//                            if (isDarkTheme) Color(0xFF1C1C1E) else Color(0xFFFFFFFF),
//                            RoundedCornerShape(28.dp)
//                        )
//                        .padding(vertical = 0.dp)
//                ) {
//                    val darkModeLocal = isSystemInDarkTheme()
//
//                    val phoneShape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)
//                    var phoneBackgroundColor by remember {
//                        mutableStateOf(
//                            if (darkModeLocal) Color(
//                                0xFF1C1C1E
//                            ) else Color(0xFFFFFFFF)
//                        )
//                    }
//                    val phoneAnimatedBackgroundColor by animateColorAsState(
//                        targetValue = phoneBackgroundColor,
//                        animationSpec = tween(durationMillis = 500)
//                    )
//
//                    Row(
//                        modifier = Modifier
//                            .height(48.dp)
//                            .fillMaxWidth()
//                            .background(phoneAnimatedBackgroundColor, phoneShape)
//                            .pointerInput(Unit) {
//                                detectTapGestures(
//                                    onPress = {
//                                        phoneBackgroundColor =
//                                            if (darkModeLocal) Color(0x40888888) else Color(
//                                                0x40D9D9D9
//                                            )
//                                        tryAwaitRelease()
//                                        phoneBackgroundColor =
//                                            if (darkModeLocal) Color(0xFF1C1C1E) else Color(
//                                                0xFFFFFFFF
//                                            )
//                                        phoneEQEnabled.value = !phoneEQEnabled.value
//                                    })
//                            }
//                            .padding(horizontal = 16.dp),
//                        verticalAlignment = Alignment.CenterVertically) {
//                        Text(
//                            stringResource(R.string.phone),
//                            fontSize = 16.sp,
//                            color = textColor,
//                            fontFamily = sfProFamily,
//                            modifier = Modifier.weight(1f)
//                        )
//                        Checkbox(
//                            checked = phoneEQEnabled.value,
//                            onCheckedChange = { phoneEQEnabled.value = it },
//                            colors = CheckboxDefaults.colors().copy(
//                                checkedCheckmarkColor = Color(0xFF007AFF),
//                                uncheckedCheckmarkColor = Color.Transparent,
//                                checkedBoxColor = Color.Transparent,
//                                uncheckedBoxColor = Color.Transparent,
//                                checkedBorderColor = Color.Transparent,
//                                uncheckedBorderColor = Color.Transparent
//                            ),
//                            modifier = Modifier
//                                .height(24.dp)
//                                .scale(1.5f)
//                        )
//                    }
//
//                    HorizontalDivider(
//                        thickness = 1.dp, color = Color(0x40888888)
//                    )
//
//                    val mediaShape = RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp)
//                    var mediaBackgroundColor by remember {
//                        mutableStateOf(
//                            if (darkModeLocal) Color(
//                                0xFF1C1C1E
//                            ) else Color(0xFFFFFFFF)
//                        )
//                    }
//                    val mediaAnimatedBackgroundColor by animateColorAsState(
//                        targetValue = mediaBackgroundColor,
//                        animationSpec = tween(durationMillis = 500)
//                    )
//
//                    Row(
//                        modifier = Modifier
//                            .height(48.dp)
//                            .fillMaxWidth()
//                            .background(mediaAnimatedBackgroundColor, mediaShape)
//                            .pointerInput(Unit) {
//                                detectTapGestures(
//                                    onPress = {
//                                        mediaBackgroundColor =
//                                            if (darkModeLocal) Color(0x40888888) else Color(
//                                                0x40D9D9D9
//                                            )
//                                        tryAwaitRelease()
//                                        mediaBackgroundColor =
//                                            if (darkModeLocal) Color(0xFF1C1C1E) else Color(
//                                                0xFFFFFFFF
//                                            )
//                                        mediaEQEnabled.value = !mediaEQEnabled.value
//                                    })
//                            }
//                            .padding(horizontal = 16.dp),
//                        verticalAlignment = Alignment.CenterVertically) {
//                        Text(
//                            stringResource(R.string.media),
//                            fontSize = 16.sp,
//                            color = textColor,
//                            fontFamily = sfProFamily,
//                            modifier = Modifier.weight(1f)
//                        )
//                        Checkbox(
//                            checked = mediaEQEnabled.value,
//                            onCheckedChange = { mediaEQEnabled.value = it },
//                            colors = CheckboxDefaults.colors().copy(
//                                checkedCheckmarkColor = Color(0xFF007AFF),
//                                uncheckedCheckmarkColor = Color.Transparent,
//                                checkedBoxColor = Color.Transparent,
//                                uncheckedBoxColor = Color.Transparent,
//                                checkedBorderColor = Color.Transparent,
//                                uncheckedBorderColor = Color.Transparent
//                            ),
//                            modifier = Modifier
//                                .height(24.dp)
//                                .scale(1.5f)
//                        )
//                    }
//                }
//
////                 EQ Settings. Don't seem to have an effect?
//                Column(
//                    modifier = Modifier
//                        .fillMaxWidth()
//                        .background(
//                            if (isDarkTheme) Color(0xFF1C1C1E) else Color(0xFFFFFFFF),
//                            RoundedCornerShape(28.dp)
//                        )
//                        .padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally
//                ) {
//                    val trackColor = if (isDarkTheme) Color(0xFFB3B3B3) else Color(0xFF929491)
//                    val activeTrackColor = if (isDarkTheme) Color(0xFF007AFF) else Color(0xFF3C6DF5)
//                    val thumbColor = if (isDarkTheme) Color(0xFFFFFFFF) else Color(0xFFFFFFFF)
//
//                    for (i in 0 until 8) {
//                        val eqPhoneValue =
//                            remember(phoneMediaEQ.value[i]) { mutableFloatStateOf(phoneMediaEQ.value[i]) }
//                        Row(
//                            horizontalArrangement = Arrangement.SpaceBetween,
//                            verticalAlignment = Alignment.CenterVertically,
//                            modifier = Modifier
//                                .fillMaxWidth()
//                                .height(38.dp)
//                        ) {
//                            Text(
//                                text = String.format("%.2f", eqPhoneValue.floatValue),
//                                fontSize = 12.sp,
//                                color = textColor,
//                                modifier = Modifier.padding(bottom = 4.dp)
//                            )
//
//                            Slider(
//                                value = eqPhoneValue.floatValue,
//                                onValueChange = { newVal ->
//                                    eqPhoneValue.floatValue = newVal
//                                    val newEQ = phoneMediaEQ.value.copyOf()
//                                    newEQ[i] = eqPhoneValue.floatValue
//                                    phoneMediaEQ.value = newEQ
//                                },
//                                valueRange = 0f..100f,
//                                modifier = Modifier
//                                    .fillMaxWidth(0.9f)
//                                    .height(36.dp),
//                                colors = SliderDefaults.colors(
//                                    thumbColor = thumbColor,
//                                    activeTrackColor = activeTrackColor,
//                                    inactiveTrackColor = trackColor
//                                ),
//                                thumb = {
//                                    Box(
//                                        modifier = Modifier
//                                            .size(24.dp)
//                                            .shadow(4.dp, CircleShape)
//                                            .background(thumbColor, CircleShape)
//                                    )
//                                },
//                                track = {
//                                    Box(
//                                        modifier = Modifier
//                                            .fillMaxWidth()
//                                            .height(12.dp),
//                                        contentAlignment = Alignment.CenterStart
//                                    ) {
//                                        Box(
//                                            modifier = Modifier
//                                                .fillMaxWidth()
//                                                .height(4.dp)
//                                                .background(trackColor, RoundedCornerShape(4.dp))
//                                        )
//                                        Box(
//                                            modifier = Modifier
//                                                .fillMaxWidth(eqPhoneValue.floatValue / 100f)
//                                                .height(4.dp)
//                                                .background(
//                                                    activeTrackColor, RoundedCornerShape(4.dp)
//                                                )
//                                        )
//                                    }
//                                })
//
//                            Text(
//                                text = stringResource(R.string.band_label, i + 1),
//                                fontSize = 12.sp,
//                                color = textColor,
//                                modifier = Modifier.padding(top = 4.dp)
//                            )
//                        }
//                    }
//                }
//            }
        Spacer(modifier = Modifier.height(bottomPadding))
    }
}
