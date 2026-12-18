package com.kevin.strictalarm.service

import android.media.AudioDeviceInfo
import android.os.Build
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AlarmVolumeGuardTest {

    @Test
    fun speakerRamp_startsAt40AndRampsOver20SecondsTo85Ceiling() {
        // Even if requested is 100 (legacy alarm), speaker ceiling is capped at 85%
        assertEquals(
            40f,
            AlarmVolumePolicy.computeActiveRampPercent(
                elapsedMs = 0L,
                requestedPercent = 100,
                headphonesConnected = false
            ),
            0.01f
        )
        assertEquals(
            62.5f,
            AlarmVolumePolicy.computeActiveRampPercent(
                elapsedMs = 10_000L,
                requestedPercent = 85,
                headphonesConnected = false
            ),
            0.01f
        )
        assertEquals(
            85f,
            AlarmVolumePolicy.computeActiveRampPercent(
                elapsedMs = 20_000L,
                requestedPercent = 100,
                headphonesConnected = false
            ),
            0.01f
        )
        assertEquals(
            85f,
            AlarmVolumePolicy.computeActiveRampPercent(
                elapsedMs = 45_000L,
                requestedPercent = 100,
                headphonesConnected = false
            ),
            0.01f
        )
    }

    @Test
    fun headphoneRamp_startsAt40AndHardCapsAt55() {
        assertEquals(
            55f,
            AlarmVolumePolicy.computeCeilingPercent(requestedPercent = 85, headphonesConnected = true),
            0.01f
        )
        assertEquals(
            40f,
            AlarmVolumePolicy.computeActiveRampPercent(
                elapsedMs = 0L,
                requestedPercent = 85,
                headphonesConnected = true
            ),
            0.01f
        )
        assertEquals(
            47.5f,
            AlarmVolumePolicy.computeActiveRampPercent(
                elapsedMs = 10_000L,
                requestedPercent = 85,
                headphonesConnected = true
            ),
            0.01f
        )
        assertEquals(
            55f,
            AlarmVolumePolicy.computeActiveRampPercent(
                elapsedMs = 20_000L,
                requestedPercent = 85,
                headphonesConnected = true
            ),
            0.01f
        )
    }

    @Test
    fun lowerUserVolume_doesNotExceedUserRequest() {
        assertEquals(
            30f,
            AlarmVolumePolicy.computeActiveRampPercent(
                elapsedMs = 0L,
                requestedPercent = 30,
                headphonesConnected = false
            ),
            0.01f
        )
        assertEquals(
            0f,
            AlarmVolumePolicy.computeActiveRampPercent(
                elapsedMs = 10_000L,
                requestedPercent = 0,
                headphonesConnected = false
            ),
            0.01f
        )
    }

    @Test
    fun streamSteps_neverExceedHardCeilingAcrossCommonStreamScales() {
        // On a 15-step alarm stream: 40% = 6, 55% ceiling = 8 (53.3%), 85% ceiling = 12 (80%)
        assertEquals(6, AlarmVolumePolicy.computeVolumeStep(40f, 85f, maxStreamVolume = 15))
        assertEquals(8, AlarmVolumePolicy.computeCeilingStep(55f, maxStreamVolume = 15))
        assertEquals(12, AlarmVolumePolicy.computeCeilingStep(85f, maxStreamVolume = 15))

        // On a 7-step alarm stream (e.g. Pixel): 55% ceiling = 3 (42.8%), 85% ceiling = 5 (71.4%)
        assertEquals(3, AlarmVolumePolicy.computeCeilingStep(55f, maxStreamVolume = 7))
        assertEquals(5, AlarmVolumePolicy.computeCeilingStep(85f, maxStreamVolume = 7))

        // Respects minimum stream volume when ceiling > 0
        assertEquals(1, AlarmVolumePolicy.computeCeilingStep(10f, maxStreamVolume = 15, minStreamVolume = 1))
    }

    @Test
    fun headphoneDeviceDetection_identifiesWiredAndBluetoothDevices() {
        assertTrue(AlarmVolumePolicy.isHeadphoneDeviceType(AudioDeviceInfo.TYPE_WIRED_HEADSET))
        assertTrue(AlarmVolumePolicy.isHeadphoneDeviceType(AudioDeviceInfo.TYPE_WIRED_HEADPHONES))
        assertTrue(AlarmVolumePolicy.isHeadphoneDeviceType(AudioDeviceInfo.TYPE_BLUETOOTH_A2DP))
        assertTrue(AlarmVolumePolicy.isHeadphoneDeviceType(AudioDeviceInfo.TYPE_BLUETOOTH_SCO))
        assertTrue(AlarmVolumePolicy.isHeadphoneDeviceType(AudioDeviceInfo.TYPE_USB_HEADSET))
        assertTrue(AlarmVolumePolicy.isHeadphoneDeviceType(AudioDeviceInfo.TYPE_HEARING_AID, Build.VERSION_CODES.P))
        assertTrue(AlarmVolumePolicy.isHeadphoneDeviceType(AudioDeviceInfo.TYPE_BLE_HEADSET, Build.VERSION_CODES.S))

        assertFalse(AlarmVolumePolicy.isHeadphoneDeviceType(AudioDeviceInfo.TYPE_BUILTIN_SPEAKER))
        assertFalse(AlarmVolumePolicy.isHeadphoneDeviceType(AudioDeviceInfo.TYPE_BUILTIN_EARPIECE))
    }
}
