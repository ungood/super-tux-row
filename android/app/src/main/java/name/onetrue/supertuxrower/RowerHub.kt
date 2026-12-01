package name.onetrue.supertuxrower

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import name.onetrue.supertuxrower.sensor.Rower
import name.onetrue.supertuxrower.sensor.RowerSource
import name.onetrue.supertuxrower.sensor.SimRowerSource
import name.onetrue.supertuxrower.sensor.UsbRowerSource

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
