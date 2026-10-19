package me.kavishdevar.librepods

import android.app.Activity
import android.app.Instrumentation
import android.content.Intent
import android.os.Bundle
import android.os.SystemClock
import androidx.lifecycle.ViewModelProvider
import me.kavishdevar.librepods.bluetooth.AACPManager.Companion.ControlCommandIdentifiers
import me.kavishdevar.librepods.bluetooth.ControlConnectionPhase
import me.kavishdevar.librepods.presentation.viewmodel.AirPodsViewModel
import me.kavishdevar.librepods.services.ServiceManager
import java.io.File

/**
 * Debug-only: checks that the Settings options really change the AirPods. Pro 3 rarely echoes a
 * write, so the proof is the value the AirPods report when they next connect; every
 * `am instrument` run restarts the app, which reconnects.
 *
 * - `-e step apply`: notes each option's reported value, then changes it the way its UI does.
 * - `-e step check`: reports which changes the AirPods kept, then writes the noted values back.
 * - `-e step restored`: confirms the AirPods report the noted values again.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
class OptionsLiveInstrumentation : Instrumentation() {
    private val lines = mutableListOf<String>()
    private lateinit var model: AirPodsViewModel
    private var step = "apply"

    override fun onCreate(arguments: Bundle?) {
        super.onCreate(arguments)
        step = arguments?.getString("step") ?: "apply"
        start()
    }

    override fun onStart() {
        var activity: MainActivity? = null
        var result = Activity.RESULT_OK
        try {
            activity = startActivitySync(Intent(targetContext, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)) as MainActivity
            runOnMainSync { model = ViewModelProvider(activity)[AirPodsViewModel::class.java] }
            check(await(20_000) { model.isReady && ServiceManager.getService()?.controlConnectionState?.value?.phase == ControlConnectionPhase.READY }) {
                "AACP session not ready"
            }
            SystemClock.sleep(3000) // the connect status burst
            when (step) {
                "apply" -> apply()
                "check" -> check()
                "restored" -> restored()
            }
        } catch (error: Throwable) {
            result = Activity.RESULT_CANCELED
            lines += "FAILED: ${error.stackTraceToString()}"
        } finally {
            runOnMainSync { activity?.finish() }
        }
        finish(result, Bundle().apply { putString("stream", "\n" + lines.joinToString("\n") + "\n") })
    }

    private val record get() = File(targetContext.filesDir, "options_live.txt")

    private fun reported(id: ControlCommandIdentifiers) = model.uiState.value.controlStates[id]?.copyOf()

    private fun apply() {
        val saved = mutableListOf<String>()
        for (option in options) {
            val original = reported(option.id)
            if (original == null) { lines += "SKIP ${option.name}: not reported at connect"; continue }
            val desired = option.change(original.copyOf())
            runOnMainSync { option.write(model, desired) }
            SystemClock.sleep(400)
            saved += "${option.id.name}=${hex(original)}=${hex(desired)}"
            lines += "SENT ${option.name}: ${hex(original)} -> ${hex(desired)}"
        }
        SystemClock.sleep(1500) // let the queued writes leave before the process ends
        record.writeText(saved.joinToString("\n"))
    }

    private fun entries() = record.readLines().filter { it.isNotBlank() }.map { line ->
        val (name, original, desired) = line.split("=")
        Triple(ControlCommandIdentifiers.valueOf(name), bytes(original), bytes(desired))
    }

    private fun check() {
        var kept = 0
        val all = entries()
        for ((id, original, desired) in all) {
            val now = reported(id)
            val option = options.first { it.id == id }
            val ok = now != null && option.matches(now, desired)
            if (ok) kept++
            lines += "${if (ok) "KEPT" else "LOST"} ${option.name}: wrote ${hex(desired)}, AirPods now report ${hex(now)} (was ${hex(original)})"
            runOnMainSync { option.write(model, original) }
            SystemClock.sleep(400)
        }
        lines += "$kept/${all.size} options kept after reconnect; originals written back"
        SystemClock.sleep(1500)
    }

    private fun restored() {
        var back = 0
        val all = entries()
        for ((id, original, _) in all) {
            val now = reported(id)
            val option = options.first { it.id == id }
            val ok = now != null && option.matches(now, original)
            if (ok) back++
            lines += "${if (ok) "RESTORED" else "NOT RESTORED"} ${option.name}: ${hex(now)} (expected ${hex(original)})"
        }
        lines += "$back/${all.size} options back to their original values"
    }

    private fun await(timeout: Long, condition: () -> Boolean): Boolean {
        val deadline = SystemClock.elapsedRealtime() + timeout
        while (SystemClock.elapsedRealtime() < deadline) {
            var matched = false
            runOnMainSync { matched = condition() }
            if (matched) return true
            SystemClock.sleep(100)
        }
        return false
    }

    private class Option(
        val name: String,
        val id: ControlCommandIdentifiers,
        val change: (ByteArray) -> ByteArray,
        /** The ViewModel call the option's UI makes. */
        val write: (AirPodsViewModel, ByteArray) -> Unit,
        /** Single-byte sliders only set the first byte. */
        val firstByteOnly: Boolean = false,
    ) {
        fun matches(now: ByteArray, expected: ByteArray) =
            if (firstByteOnly) now.firstOrNull() == expected.firstOrNull() else now.contentEquals(expected)
    }

    private companion object {
        fun hex(value: ByteArray?) = value?.joinToString(" ") { "%02x".format(it) } ?: "null"
        fun bytes(hex: String) = hex.split(" ").filter { it.isNotEmpty() }.map { it.toInt(16).toByte() }.toByteArray()

        fun flip12(v: ByteArray) = v.also { it[0] = if (it[0] == 1.toByte()) 2 else 1 }
        fun cycle3(v: ByteArray) = v.also { it[0] = ((it[0] + 1) % 3).toByte() }

        fun toggle(name: String, id: ControlCommandIdentifiers) =
            Option(name, id, ::flip12, { m, v -> m.setControlCommandBoolean(id, v[0] == 1.toByte()) })
        fun choice(name: String, id: ControlCommandIdentifiers) =
            Option(name, id, ::cycle3, { m, v -> m.setControlCommandByte(id, v[0]) })

        val options = listOf(
            toggle("대화 인지", ControlCommandIdentifiers.CONVERSATION_DETECT_CONFIG),
            toggle("개인 맞춤형 음량", ControlCommandIdentifiers.ADAPTIVE_VOLUME_CONFIG),
            toggle("AirPod 한쪽으로 노이즈 캔슬링", ControlCommandIdentifiers.ONE_BUD_ANC_MODE),
            toggle("잠들면 미디어 일시 정지", ControlCommandIdentifiers.SLEEP_DETECTION_CONFIG),
            toggle("음량 조절(스와이프)", ControlCommandIdentifiers.VOLUME_SWIPE_MODE),
            toggle("보청기 스와이프 조절", ControlCommandIdentifiers.HPS_GAIN_SWIPE),
            Option("최적화된 충전 한도", ControlCommandIdentifiers.DYNAMIC_END_OF_CHARGE, ::flip12,
                { m, v -> m.setDynamicEndOfCharge(v[0] == 1.toByte()) }),
            choice("누르기 속도", ControlCommandIdentifiers.DOUBLE_CLICK_INTERVAL),
            choice("길게 누르기 지속 시간", ControlCommandIdentifiers.CLICK_HOLD_INTERVAL),
            choice("음량 스와이프 길이", ControlCommandIdentifiers.VOLUME_SWIPE_INTERVAL),
            Option("적응형 오디오 강도", ControlCommandIdentifiers.AUTO_ANC_STRENGTH,
                { v -> v.also { it[0] = if (it[0].toInt() and 0xff >= 50) 0 else 100 } },
                { m, v -> m.setControlCommandInt(ControlCommandIdentifiers.AUTO_ANC_STRENGTH, v[0].toInt() and 0xff) }),
            Option("신호음 음량", ControlCommandIdentifiers.CHIME_VOLUME,
                { v -> v.also { it[0] = if ((it[0].toInt() and 0xff) >= 60) 40 else 80 } },
                { m, v -> m.setControlCommandIntThrottled(ControlCommandIdentifiers.CHIME_VOLUME, v[0].toInt() and 0xff) },
                firstByteOnly = true),
            Option("통화 종료(통화 제어)", ControlCommandIdentifiers.CALL_MANAGEMENT_CONFIG,
                { v -> v.also { if (it.size > 1) it[1] = if (it[1] == 3.toByte()) 2 else 3 } },
                { m, v -> m.setControlCommandValue(ControlCommandIdentifiers.CALL_MANAGEMENT_CONFIG, v) }),
        )
    }
}
