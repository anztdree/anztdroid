package com.anztdree.anztdroid.chat.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.anztdree.anztdroid.settings.RecommendedTask
import com.anztdree.anztdroid.ui.components.AnztdroidBrandedText
import com.anztdree.anztdroid.ui.theme.AnztdroidIcons
import com.anztdree.anztdroid.ui.theme.AnztdroidTheme
import com.anztdree.anztdroid.ui.theme.AnztdroidType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalTime

/**
 */
@Composable
internal fun EmptyState(
    conversation: String?,
    modifier: Modifier = Modifier,
    reduceMotion: Boolean = false,
    inputEmpty: Boolean = true,
    onPick: (RecommendedTask) -> Unit,
) {
    val c = AnztdroidTheme.colors
    val context = LocalContext.current
    val hour = remember(conversation) { LocalTime.now().hour }
    val seed = remember(conversation) { System.nanoTime() }
    val ideas by produceState<EmptyIdeas?>(null, seed) {
        value = withContext(Dispatchers.IO) { loadEmptyIdeas(context, kotlin.random.Random(seed)) }
    }
    val typing = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    val dim by animateFloatAsState(if (typing) 0.32f else 1f, if (reduceMotion) snap() else tween(450), label = "nebula-dim")
    var linked by remember(conversation) { mutableStateOf<Linked?>(null) }
    Column(modifier.fillMaxSize()) {
        Box(Modifier.weight(1f).fillMaxWidth().graphicsLayer { alpha = dim }) {
            ideas?.takeIf { it.apps.isNotEmpty() }?.let { all ->
                val enter = remember(all) { Animatable(if (reduceMotion) 1f else 0f) }
                LaunchedEffect(all) { enter.animateTo(1f, tween(520)) }
                AppNebula(
                    all.apps, all.promos, paused = typing, reduceMotion = reduceMotion,
                    onShow = { idea, promo, tint -> linked = Linked(idea, promo) },
                    onTap = { app -> app.idea?.let { onPick(it.task) } },
                    modifier = Modifier.fillMaxSize().graphicsLayer {
                        alpha = enter.value
                        scaleX = 0.96f + 0.04f * enter.value
                        scaleY = scaleX
                    },
                )
            }
        }
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 24.dp).graphicsLayer { alpha = 0.35f + 0.65f * (dim - 0.32f) / 0.68f },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(ChatCopy.greeting(hour), style = EmptyGreeting, color = c.ink, textAlign = TextAlign.Center)
            // Nama asisten ("anztdroid" bawaan) tampil sebagai wordmark dua warna seperti logo.
            AnztdroidBrandedText(
                ChatCopy.emptyValue(com.anztdree.anztdroid.settings.rememberChatIdentity().assistantDisplayName),
                Modifier.padding(top = 6.dp), style = EmptyLead, color = c.ink3, textAlign = TextAlign.Center,
            )
            Box(Modifier.padding(top = 16.dp).heightIn(min = 40.dp), contentAlignment = Alignment.Center) {
                LinkedIdea(linked, reduceMotion) { l ->
                    l.promo?.let { PromoSeen.mark(context, it.id) }
                    onPick(l.idea.task)
                }
            }
        }
        Spacer(Modifier.weight(0.2f))
        val suggestions = ideas?.suggestions.orEmpty()
        AnimatedVisibility(typing && inputEmpty && suggestions.isNotEmpty(), enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
            Row(
                Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = ComposerInset).padding(bottom = 8.dp).testTag("empty-suggestions"),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) { suggestions.forEach { Pill(it, onPick) } }
        }
    }
}

private data class Linked(val idea: Idea, val promo: Promo?)

@Composable
private fun LinkedIdea(linked: Linked?, reduceMotion: Boolean, onPick: (Linked) -> Unit) {
    val c = AnztdroidTheme.colors
    AnimatedContent(
        linked,
        transitionSpec = {
            if (reduceMotion) EnterTransition.None togetherWith ExitTransition.None
            else (fadeIn(tween(320, delayMillis = 140)) + slideInVertically(tween(320, delayMillis = 140)) { it / 4 }) togetherWith fadeOut(tween(180))
        },
        contentAlignment = Alignment.Center,
        label = "linked-idea",
    ) { item ->
        if (item == null) return@AnimatedContent
        val shape = RoundedCornerShape(20.dp)
        Row(
            Modifier.widthIn(max = 340.dp).clip(shape)
                .background(c.fill)
                .clickable(role = Role.Button) { onPick(item) }
                .padding(start = 7.dp, end = 10.dp, top = 7.dp, bottom = 7.dp)
                .testTag("empty-linked-idea"),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            AppMark(item.idea, 26.dp)
            Spacer(Modifier.width(8.dp))
            Text(item.idea.task.title, Modifier.weight(1f, fill = false), style = AnztdroidType.Hint, color = c.ink, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Icon(AnztdroidIcons.Chevron, null, Modifier.padding(start = 4.dp).size(12.dp), tint = c.ink3)
        }
    }
}

@Composable
private fun AppMark(idea: Idea, size: androidx.compose.ui.unit.Dp, tile: Color = AnztdroidTheme.colors.fill) {
    val c = AnztdroidTheme.colors
    val shape = RoundedCornerShape(size * 0.26f)
    val app = idea.app
    if (app != null) {
        Image(app, null, Modifier.size(size).clip(shape))
    } else {
        val site = idea.site
        Box(Modifier.size(size).clip(shape).background(tile), contentAlignment = Alignment.Center) {
            if (site != null) Icon(painterResource(site), null, Modifier.size(size * 0.58f), tint = c.ink)
            else Icon(idea.fallback, null, Modifier.size(size * 0.5f), tint = c.ink2)
        }
    }
}

@Composable
private fun Pill(idea: Idea, onPick: (RecommendedTask) -> Unit) {
    val c = AnztdroidTheme.colors
    Row(
        Modifier.height(40.dp).clip(CircleShape).background(c.fill)
            .clickable(role = Role.Button) { onPick(idea.task) }
            .padding(start = 7.dp, end = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AppMark(idea, 26.dp)
        Spacer(Modifier.width(8.dp))
        Text(idea.task.title, style = AnztdroidType.Hint, color = c.ink, maxLines = 1)
    }
}

