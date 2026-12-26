package app.calstats.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import kotlinx.coroutines.delay

/**
 * Замок раздела «как у Доработки»: при входе просит пароль или отпечаток.
 * Закрывается при уходе из раздела и если приложение было свёрнуто больше 3 минут.
 */
@Composable
fun ModuleLockGate(mod: app.calstats.ModuleLock.Mod, content: @Composable () -> Unit) {
    val ctx = LocalContext.current
    var hasPin by remember(mod) { mutableStateOf(app.calstats.ModuleLock.has(ctx, mod)) }
    var unlocked by remember(mod) { mutableStateOf(false) }
    val activity = ctx as? android.app.Activity
    DisposableEffect(hasPin) {
        if (hasPin) activity?.window?.addFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
        else activity?.window?.clearFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE)
        onDispose { activity?.window?.clearFlags(android.view.WindowManager.LayoutParams.FLAG_SECURE) }
    }
    @Suppress("DEPRECATION") val owner = androidx.compose.ui.platform.LocalLifecycleOwner.current
    DisposableEffect(owner) {
        var stoppedAt = 0L
        val obs = LifecycleEventObserver { _, e ->
            if (e == Lifecycle.Event.ON_STOP) stoppedAt = System.currentTimeMillis()
            if (e == Lifecycle.Event.ON_START && stoppedAt > 0 && System.currentTimeMillis() - stoppedAt > 3 * 60_000L) unlocked = false
        }
        owner.lifecycle.addObserver(obs)
        onDispose { owner.lifecycle.removeObserver(obs) }
    }
    when {
        !hasPin -> content()
        !unlocked -> ModuleLockScreen(mod) {
            hasPin = app.calstats.ModuleLock.has(ctx, mod)
            unlocked = true
        }
        else -> content()
    }
}

@Composable
private fun ModuleLockScreen(mod: app.calstats.ModuleLock.Mod, onUnlocked: () -> Unit) {
    val ctx = LocalContext.current
    var pin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var wait by remember { mutableStateOf(app.calstats.ModuleLock.waitSeconds(ctx, mod)) }
    var forgot by remember { mutableStateOf(false) }
    val bio = app.calstats.ModuleLock.bio(ctx, mod) && app.calstats.AppLock.bioAvailable(ctx)
    val len = app.calstats.ModuleLock.length(ctx, mod)
    LaunchedEffect(Unit) { if (bio) bioPrompt(ctx, "Раздел «${mod.title}»", false, onUnlocked) }
    LaunchedEffect(wait) {
        while (wait > 0) {
            delay(1000)
            wait = app.calstats.ModuleLock.waitSeconds(ctx, mod)
        }
        if (error?.startsWith("Подождите") == true) error = null
    }
    Surface(Modifier.fillMaxSize()) {
        Box(Modifier.fillMaxSize().systemBarsPadding(), contentAlignment = Alignment.Center) {
            PinPad(
                title = "Раздел «${mod.title}»", subtitle = "Введите пароль раздела",
                error = if (wait > 0) "Подождите $wait с" else error,
                length = len, entered = pin.length,
                bio = if (bio) ({ bioPrompt(ctx, "Раздел «${mod.title}»", false, onUnlocked) }) else null,
                onDigit = { d ->
                    if (wait > 0) return@PinPad
                    if (d == "del") { pin = pin.dropLast(1); return@PinPad }
                    if (pin.length >= len) return@PinPad
                    pin += d
                    error = null
                    if (pin.length == len) {
                        if (app.calstats.ModuleLock.check(ctx, mod, pin)) { onUnlocked(); return@PinPad }
                        pin = ""
                        wait = app.calstats.ModuleLock.waitSeconds(ctx, mod)
                        error = "Неверный пароль"
                    }
                },
                extra = { TextButton(onClick = { forgot = true }) { Text("Забыли пароль?") } },
            )
        }
    }
    if (forgot) AlertDialog(
        onDismissRequest = { forgot = false },
        title = { Text("Снять пароль раздела?") },
        text = { Text("Подтвердите отпечатком или паролем телефона. Замок раздела «${mod.title}» будет снят.") },
        confirmButton = {
            TextButton(onClick = {
                forgot = false
                bioPrompt(ctx, "Снятие пароля раздела", true) {
                    app.calstats.ModuleLock.reset(ctx, mod)
                    onUnlocked()
                }
            }) { Text("Подтвердить") }
        },
        dismissButton = { TextButton(onClick = { forgot = false }) { Text("Отмена") } },
    )
}
