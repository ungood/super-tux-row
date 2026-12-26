package name.onetrue.supertuxrower

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import name.onetrue.supertuxrower.sensor.Rower
import name.onetrue.supertuxrower.sensor.RowerSource
import name.onetrue.supertuxrower.sensor.SimRowerSource
import name.onetrue.supertuxrower.sensor.UsbRowerSource
import name.onetrue.supertuxrower.workout.Phase
import name.onetrue.supertuxrower.workout.WorkoutRunner

/**
 * The rower and where its events come from, kept for the whole process rather than one activity,
 * so rowing to a video carries on while another app is in front.
 */
object RowerHub {
    val rower = Rower()
    var source by mutableStateOf<RowerSource?>(null)
        private set

    fun use(context: Context, simulate: Boolean) {
        source?.stop()
        val app = context.applicationContext
        source = (if (simulate) SimRowerSource(rower) else UsbRowerSource(app, rower)).also { it.start() }
    }

    fun stop() {
        source?.stop()
        source = null
    }
}

/** Points the simulated rower at whatever the workout is asking for. */
internal fun steer(sim: SimRowerSource, runner: WorkoutRunner) {
    val profile = runner.profile
    val piece = runner.piece
    when (runner.phase) {
        Phase.READY -> {
            sim.targetWatts = profile.twoKWatts * 0.55
            sim.targetSpm = 20.0
        }
        Phase.WORK -> {
            val band = piece?.band
            sim.targetWatts = profile.twoKWatts * (band?.middle ?: 0.95)
            sim.targetSpm = piece?.rate?.let { (it.first + it.last) / 2.0 } ?: (band?.typicalRate ?: 30).toDouble()
        }
        Phase.REST -> {
            sim.targetWatts = profile.twoKWatts * 0.3
            sim.targetSpm = 16.0
        }
        Phase.DONE -> {}
    }
}
