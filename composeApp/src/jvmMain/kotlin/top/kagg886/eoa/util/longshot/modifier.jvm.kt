package top.kagg886.eoa.util.longshot

import androidx.compose.foundation.gestures.ScrollableState
import androidx.compose.ui.Modifier
import top.kagg886.util.asTaggedLogger


private object LongShotModifier : Modifier.Element {
    init {
        "LongShot".asTaggedLogger.w("longshot api is unsupported on this platform")
    }
}

actual fun Modifier.miuiLongShotSupport(scrollState: ScrollableState, enabled: Boolean): Modifier = this then LongShotModifier
