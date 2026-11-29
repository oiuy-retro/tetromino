package com.oiuy.tetromino.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.oiuy.tetromino.game.Game

/**
 * Maps activity lifecycle events onto [Game.onLeaveForeground] / [Game.onEnterForeground].
 * Isolated so tests can drive the same dispatch as the screen, including the
 * replay of events up to the current state when a [LifecycleEventObserver] is added.
 */
fun dispatchGameLifecycleEvent(game: Game, event: Lifecycle.Event) {
    when (event) {
        Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> game.onLeaveForeground()
        Lifecycle.Event.ON_RESUME -> game.onEnterForeground()
        else -> {}
    }
}

@Composable
internal fun GameLifecycleEffect(
    game: Game,
    onForegroundChanged: (Boolean) -> Unit = {},
    onRestartFrameClock: () -> Unit = {},
    onInvalidate: () -> Unit = {},
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, game) {
        val observer = LifecycleEventObserver { _, event ->
            dispatchGameLifecycleEvent(game, event)
            when (event) {
                Lifecycle.Event.ON_PAUSE, Lifecycle.Event.ON_STOP -> {
                    onForegroundChanged(false)
                    onInvalidate()
                }
                Lifecycle.Event.ON_RESUME -> {
                    onForegroundChanged(true)
                    onRestartFrameClock()
                    onInvalidate()
                }
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
}
