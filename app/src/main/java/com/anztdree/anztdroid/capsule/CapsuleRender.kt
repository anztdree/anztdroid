package com.anztdree.anztdroid.capsule

import android.util.Log
import android.view.Gravity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import com.anztdree.anztdroid.cap.phone.a11y.OverlayPlacement
import com.anztdree.anztdroid.cap.phone.a11y.OverlayWindow
import com.anztdree.anztdroid.cap.phone.a11y.ScreenAccessibility
import com.anztdree.anztdroid.capsule.CapsuleController.Snapshot
import com.anztdree.anztdroid.capsule.CapsuleController.Touch
import com.anztdree.anztdroid.capsule.CapsuleController.Companion.TAG

internal fun CapsuleController.render(s: Snapshot) {
    last = s
    val service = s.service
    if (windowOn != null && windowOn !== service) {
        talk.abort()
        window = null
        cardWindow = null
        panelWindow = null
        windowOn = null
    }
    val inputs = CapsuleInputs(
        s.runs, s.mode, s.appInForeground, screenInteractive = !s.locked,
        serviceAvailable = service != null && service !== failedOn, cardOpen = expanded, kept = s.kept, fullscreen = s.fullscreen,
        notices = s.notices,
    )
    val shown = model.update(inputs, System.currentTimeMillis()) as? CapsuleView.Shown
    schedule(model.nextChangeAt)
    if (shown == null || service == null) {
        val suppressed = s.mode == CapsuleMode.Off || service == null || service === failedOn ||
            s.fullscreen || s.appInForeground || s.locked
        hide(clearLastLook = s.mode == CapsuleMode.Off || !suppressed)
        return
    }
    if (shown.kind == CapsuleKind.HandedOver) resetCard()
    view = shown
    card = if (expanded) CapsuleCards.of(model.cardRuns(), follow, idle, s.kept) else null
    if (expanded && card == null) resetCard()
    updateThread(card as? CardView.Chat, s.runs)
    if (inputUi.open && card?.let(CapsuleCards::input) == null) closeInput()
    val detail = card as? CardView.Detail
    val keptCard = card as? CardView.Kept
    if (keptCard != null) watchKept(keptCard.page.id)
    else watchPreview(detail?.takeIf { CapsuleCards.showsScreen(it.content) }?.run?.run?.key)
    val nowLook = CapsuleLook.of(shown)
    val previousLook = look
    val wakeOnShow = CapsuleEdge.shouldWake(
        hideAtEdge = s.hideAtEdge,
        visible = previousLook != null,
        previous = previousLook ?: lastLook,
        current = nowLook,
    )
    if (nowLook != previousLook) resetTaps()
    look = nowLook
    if (wakeOnShow) wake() else fade()
    val w = window ?: openWindows(service)
    if (w == null) {
        fadeJob?.cancel()
        look = null
        lastActive = 0L
        edgeHidden = false
        view = null
        card = null
        _showing.value = false
        return
    }
    lastLook = nowLook
    applyDrag()
    place()
    _showing.value = true
}

internal fun CapsuleController.openWindows(service: ScreenAccessibility): OverlayWindow? {
    val overlays = service.overlays()
    val panel = overlays.open(OverlayPlacement(Gravity.TOP or Gravity.LEFT), touchable = false) { VoicePanelOverlay() }
    val ball = overlays.open(OverlayPlacement(Gravity.TOP or Gravity.RIGHT), allowOffscreen = true) { CapsuleOverlay() }
    val cardW = ball?.let { overlays.open(OverlayPlacement(Gravity.TOP or Gravity.CENTER_HORIZONTAL), ::outside) { CardOverlay() } }
    if (ball == null || cardW == null) {
        ball?.close()
        panel?.close()
        failedOn = service
        Log.w(TAG, "capsule overlay unavailable, falling back to notifications")
        return null
    }
    window = ball
    cardWindow = cardW
    panelWindow = panel
    windowOn = service
    syncWindowVisibility()
    syncPanelWindow()
    for (it in listOf(ball, cardW)) it.onResize(::place)
    ball.onTouch { e ->
        // Replacing the half-circle on ACTION_DOWN would turn the same touch into a full-ball click.
        if (!edgeHidden) wake()
        capsuleTouch = Touch(e.eventTime, e.rawX, e.rawY, e.source)
    }
    cardW.onTouch { wake() }
    cardW.onBack(::back)
    watchIme(service)
    return ball
}

internal fun CapsuleController.refresh() {
    last?.let(::render)
}

/**
 */
internal fun CapsuleController.forget(id: String) {
    model.forget(id)
    if (follow == id) follow = null
    if (idle?.conversationId == id) idle = if (expanded) CardView.Chat(null) else null
    refresh()
}

internal fun CapsuleController.hide(clearLastLook: Boolean = false) {
    resetTaps()
    snap?.cancel()
    fadeJob?.cancel()
    look = null
    if (clearLastLook) lastLook = null
    lastActive = 0L
    imeJob?.cancel()
    imeJob = null
    imeTop = null
    cardImeTop = null
    dragging = false
    tucking = false
    tuckJob?.cancel()
    tuckPending = false
    revealInstant = false
    edgeHidden = false
    talk.abort()
    talkIdle = null
    noteJob?.cancel()
    note = null
    window?.close()
    window = null
    cardWindow?.close()
    cardWindow = null
    panelWindow?.close()
    panelWindow = null
    windowOn = null
    view = null
    resetCard()
    card = null
    _showing.value = false
}

internal fun CapsuleController.resetCard() {
    expanded = false
    closing = false
    cardOut = false
    syncWindowVisibility()
    follow = null
    zoomed = false
    quitConfirm = false
    cardHandle = null
    closeInput()
    inputUi = inputUi.collapsed()
    watchPreview(null)
    updateThread(null, emptyList())
}

internal fun CapsuleController.syncWindowVisibility() {
    val visible = capsuleWindowVisibility(expanded, cardOut, closing)
    window?.setVisible(visible.capsule)
    cardWindow?.setVisible(visible.card)
}

/**
 */
internal fun CapsuleController.syncPanelWindow() {
    val w = panelWindow ?: return
    if (talk.active) {
        w.setFullScreen(true)
        w.setVisible(true)
    } else {
        w.setVisible(false)
        w.setFullScreen(false)
    }
}
