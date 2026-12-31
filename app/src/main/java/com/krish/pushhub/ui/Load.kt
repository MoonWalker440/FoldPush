@file:OptIn(ExperimentalMaterial3Api::class)

package com.krish.pushhub.ui

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.alpha
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.krish.pushhub.errorText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface Ui<out T> {
    data object Loading : Ui<Nothing>
    data class Ok<T>(val value: T) : Ui<T>
    data class Err(val message: String) : Ui<Nothing>
}

/** Remembers the last result per key so a screen can show it instantly while it refreshes. Cleared on sign-out. */
object LoaderCache {
    private val map = HashMap<String, Any?>()

    @Synchronized
    fun get(key: String): Any? = map[key]

    @Synchronized
    fun put(key: String, value: Any?) {
        map[key] = value
    }

    @Synchronized
    fun clear() {
        map.clear()
    }
}

/** Loads something on a background thread and exposes Loading / Ok / Err plus a refresh flag. */
class Loader<T>(
    private val scope: CoroutineScope,
    private val cacheKey: String?,
    private val fetch: () -> T,
) {
    var state: Ui<T> by mutableStateOf(initialState())
        private set
    var refreshing by mutableStateOf(false)
        private set

    private var job: Job? = null

    @Suppress("UNCHECKED_CAST")
    private fun initialState(): Ui<T> {
        val cached = if (cacheKey == null) null else LoaderCache.get(cacheKey)
        return if (cached != null) Ui.Ok(cached as T) else Ui.Loading
    }

    /** [silent] keeps the current content on screen and just refreshes it in the background. */
    fun load(silent: Boolean = false) {
        job?.cancel()
        job = scope.launch {
            val hadData = state is Ui.Ok
            if (!hadData) state = Ui.Loading
            refreshing = hadData && !silent
            try {
                val value = withContext(Dispatchers.IO) { fetch() }
                if (cacheKey != null) LoaderCache.put(cacheKey, value)
                state = Ui.Ok(value)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                if (!hadData) state = Ui.Err(errorText(e))
            } finally {
                refreshing = false
            }
        }
    }

    /** Changes the loaded value locally (for optimistic updates) without calling the server. */
    fun update(transform: (T) -> T) {
        val s = state
        if (s is Ui.Ok) state = Ui.Ok(transform(s.value))
    }

    val value: T? get() = (state as? Ui.Ok)?.value
}

/**
 * Creates a [Loader] that fetches once, and again whenever one of [keys] changes.
 * With a [cacheKey] the previous result is shown straight away and refreshed in the background.
 */
@Composable
fun <T> rememberLoader(vararg keys: Any?, cacheKey: String? = null, fetch: () -> T): Loader<T> {
    val scope = rememberCoroutineScope()
    val loader = remember(*keys) { Loader(scope, cacheKey, fetch) }
    LaunchedEffect(loader) { loader.load(silent = loader.state is Ui.Ok) }
    return loader
}

@Composable
fun <T> LoadView(loader: Loader<T>, content: @Composable (T) -> Unit) {
    when (val s = loader.state) {
        is Ui.Loading -> SkeletonList()
        is Ui.Err -> ErrorHint(s.message) { loader.load() }
        is Ui.Ok -> content(s.value)
    }
}

/** Pull-to-refresh around a scrollable [content]. */
@Composable
fun <T> Refreshable(loader: Loader<T>, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    PullToRefreshBox(
        isRefreshing = loader.refreshing,
        onRefresh = { loader.load() },
        modifier = modifier,
    ) {
        content()
    }
}

@Composable
fun ErrorHint(message: String, onRetry: (() -> Unit)? = null) {
    Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text(
                message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
                textAlign = TextAlign.Center,
            )
            if (onRetry != null) Button(onClick = onRetry) { Text("Try again") }
        }
    }
}

/** Pulsing placeholder rows shown while a list loads, instead of a lone spinner. */
@Composable
fun SkeletonList(rows: Int = 7) {
    val pulse = rememberInfiniteTransition(label = "skeleton")
    val alpha by pulse.animateFloat(
        initialValue = 0.35f,
        targetValue = 0.8f,
        animationSpec = infiniteRepeatable(tween(800), RepeatMode.Reverse),
        label = "alpha",
    )
    val block = MaterialTheme.colorScheme.surfaceVariant
    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
        repeat(rows) {
            Row(Modifier.alpha(alpha), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.height(40.dp).width(40.dp).background(block, RoundedCornerShape(20.dp)))
                Column(Modifier.padding(start = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.height(12.dp).fillMaxWidth(0.7f).background(block, RoundedCornerShape(6.dp)))
                    Box(Modifier.height(10.dp).fillMaxWidth(0.45f).background(block, RoundedCornerShape(6.dp)))
                }
            }
        }
    }
}
