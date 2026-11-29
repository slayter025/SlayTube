package com.slaytercitytv.slaytube.player

import android.content.ComponentName
import android.content.Context
import androidx.core.content.ContextCompat
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

/** Łączy się z serwisem odtwarzania (np. z widżetu), wykonuje polecenie i się rozłącza. */
suspend fun <T> withController(context: Context, block: (MediaController) -> T): T {
    val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
    val future = MediaController.Builder(context, token).buildAsync()
    val controller = suspendCancellableCoroutine { cont ->
        future.addListener({
            try {
                cont.resume(future.get())
            } catch (e: Exception) {
                cont.resumeWithException(e)
            }
        }, ContextCompat.getMainExecutor(context))
        cont.invokeOnCancellation { MediaController.releaseFuture(future) }
    }
    return try {
        block(controller)
    } finally {
        controller.release()
    }
}
