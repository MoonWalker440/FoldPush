package com.krish.pushhub.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.input.pointer.pointerInput
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Lightweight replacement for clickable: no ripple, a springy press-scale drawn
 * in the draw phase only (no recomposition while pressing). The press visual is
 * delayed slightly so that scrolling flings never flash.
 */
fun Modifier.tap(
    enabled: Boolean = true,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit,
): Modifier = composed {
    val scope = rememberCoroutineScope()
    val scale = remember { Animatable(1f) }
    val click by rememberUpdatedState(onClick)
    val long by rememberUpdatedState(onLongClick)
    if (!enabled) return@composed this
    this
        .drawWithContent {
            val s = scale.value
            if (s == 1f) drawContent() else scale(s, s) { this@drawWithContent.drawContent() }
        }
        .pointerInput(onLongClick != null) {
            detectTapGestures(
                onPress = {
                    val show = scope.launch {
                        delay(60)
                        scale.animateTo(0.97f, spring(stiffness = Spring.StiffnessMedium))
                    }
                    try {
                        tryAwaitRelease()
                    } finally {
                        show.cancel()
                        scope.launch { scale.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = Spring.StiffnessMedium)) }
                    }
                },
                onLongPress = if (onLongClick != null) { { long?.invoke() } } else null,
                onTap = { click() },
            )
        }
}
