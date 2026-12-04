package com.example.notifications

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DelegatingNode
import com.example.R
import kotlinx.coroutines.launch

/**
 * Sound policy enforcing user control over UI button tap sounds while keeping
 * notification alert sounds permanently active and impossible to mute in-app.
 */
object AppSoundPolicy {
    const val NOTIFICATION_SOUND_LOCKED = true

    fun shouldPlayUiTap(uiTapSoundsEnabled: Boolean): Boolean = uiTapSoundsEnabled

    @Suppress("UNUSED_PARAMETER")
    fun shouldPlayNotificationSound(uiTapSoundsEnabled: Boolean): Boolean = true
}

/**
 * Low-latency synthesized WAV SoundPool manager:
 * - UI pool (tap crystal, success chord, soft alert): user-toggleable via [setUiTapSoundsEnabled].
 * - Notification pool (rich shimmer bell, urgent double chime): always active regardless of UI mute.
 */
class AppSoundEngine(context: Context) {
    private val appContext = context.applicationContext

    private val uiPool: SoundPool = SoundPool.Builder()
        .setMaxStreams(4)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
        )
        .build()

    private val notificationPool: SoundPool = SoundPool.Builder()
        .setMaxStreams(3)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_NOTIFICATION)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
        )
        .build()

    private val tapSoundId: Int = uiPool.load(appContext, R.raw.ui_tap_crystal, 1)
    private val successSoundId: Int = uiPool.load(appContext, R.raw.ui_success_chord, 1)
    private val softAlertSoundId: Int = uiPool.load(appContext, R.raw.ui_alert_soft, 1)

    private val notifRichSoundId: Int = notificationPool.load(appContext, R.raw.notif_bell_rich, 1)
    private val notifUrgentSoundId: Int = notificationPool.load(appContext, R.raw.notif_bell_urgent, 1)

    @Volatile
    private var uiTapSoundsEnabled: Boolean = true

    @Volatile
    private var lastTapPlayedAtMs: Long = 0L

    @Volatile
    private var lastNotifPlayedAtMs: Long = 0L

    fun setUiTapSoundsEnabled(enabled: Boolean) {
        uiTapSoundsEnabled = enabled
    }

    fun isUiTapSoundsEnabled(): Boolean = uiTapSoundsEnabled

    fun playTap(forcePreview: Boolean = false) {
        if (!forcePreview && !AppSoundPolicy.shouldPlayUiTap(uiTapSoundsEnabled)) return
        val now = System.currentTimeMillis()
        if (!forcePreview && now - lastTapPlayedAtMs < 28L) return
        lastTapPlayedAtMs = now
        if (tapSoundId != 0) {
            uiPool.play(tapSoundId, 0.72f, 0.72f, 1, 0, 1.0f)
        }
    }

    fun playSuccess(forcePreview: Boolean = false) {
        if (!forcePreview && !AppSoundPolicy.shouldPlayUiTap(uiTapSoundsEnabled)) return
        if (successSoundId != 0) {
            uiPool.play(successSoundId, 0.85f, 0.85f, 2, 0, 1.0f)
        }
    }

    fun playSoftAlert(forcePreview: Boolean = false) {
        if (!forcePreview && !AppSoundPolicy.shouldPlayUiTap(uiTapSoundsEnabled)) return
        if (softAlertSoundId != 0) {
            uiPool.play(softAlertSoundId, 0.80f, 0.80f, 2, 0, 1.0f)
        }
    }

    /**
     * Always plays the notification chime (never muted by the UI tap switch).
     */
    fun playNotificationChime(urgent: Boolean = false) {
        if (!AppSoundPolicy.shouldPlayNotificationSound(uiTapSoundsEnabled)) return
        val now = System.currentTimeMillis()
        if (now - lastNotifPlayedAtMs < 250L) return
        lastNotifPlayedAtMs = now
        val id = if (urgent) notifUrgentSoundId else notifRichSoundId
        if (id != 0) {
            notificationPool.play(id, 0.96f, 0.96f, 3, 0, 1.0f)
        }
    }

    fun release() {
        runCatching { uiPool.release() }
        runCatching { notificationPool.release() }
    }
}

val LocalSoundEngine = staticCompositionLocalOf<AppSoundEngine?> { null }

/**
 * Wraps any Material3 [IndicationNodeFactory] (e.g. ripple()) so every genuine
 * tap release on buttons, chips, cards, tabs, switches, and menu items plays a crisp
 * tactile UI click without triggering on scroll drags or empty-background touches.
 */
class SoundAwareIndication(
    private val delegate: IndicationNodeFactory,
    private val soundEngine: AppSoundEngine
) : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode {
        val delegateNode = delegate.create(interactionSource)
        return SoundPressWrapperNode(delegateNode, interactionSource, soundEngine)
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is SoundAwareIndication) return false
        return delegate == other.delegate && soundEngine === other.soundEngine
    }

    override fun hashCode(): Int = 31 * delegate.hashCode() + System.identityHashCode(soundEngine)
}

private class SoundPressWrapperNode(
    delegateNode: DelegatableNode,
    private val interactionSource: InteractionSource,
    private val soundEngine: AppSoundEngine
) : DelegatingNode() {
    init {
        delegate(delegateNode)
    }

    override fun onAttach() {
        super.onAttach()
        coroutineScope.launch {
            interactionSource.interactions.collect { interaction ->
                if (interaction is PressInteraction.Release) {
                    soundEngine.playTap()
                }
            }
        }
    }
}
