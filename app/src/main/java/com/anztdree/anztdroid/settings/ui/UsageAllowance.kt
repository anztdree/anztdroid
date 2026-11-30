package com.anztdree.anztdroid.settings.ui

import android.util.Log
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.anztdree.anztdroid.R
import com.anztdree.anztdroid.core.model.ModelError
import com.anztdree.anztdroid.core.model.usage.AllowanceMoney
import com.anztdree.anztdroid.core.model.usage.AllowanceSource
import com.anztdree.anztdroid.core.model.usage.ProviderAllowance
import com.anztdree.anztdroid.core.model.usage.ProviderAllowanceClient
import com.anztdree.anztdroid.core.model.usage.ResetPeriod
import com.anztdree.anztdroid.i18n.tr
import com.anztdree.anztdroid.i18n.uiLocale
import com.anztdree.anztdroid.settings.AllowanceRoute
import com.anztdree.anztdroid.settings.Provider
import com.anztdree.anztdroid.settings.ProviderStore
import com.anztdree.anztdroid.settings.allowanceKey
import com.anztdree.anztdroid.settings.matchesAllowanceConnection
import com.anztdree.anztdroid.ui.components.GroupCard
import com.anztdree.anztdroid.ui.components.ListRow
import com.anztdree.anztdroid.ui.components.RowChevron
import com.anztdree.anztdroid.ui.theme.AnztdroidTheme
import com.anztdree.anztdroid.ui.theme.AnztdroidType
import java.text.NumberFormat
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import com.anztdree.anztdroid.settings.ui.models.refresh

private val allowanceClient by lazy { ProviderAllowanceClient(ProviderStore.modelHttp) }

/**
 */
internal class AllowanceQuery internal constructor(source: AllowanceSource?, lastUpdated: MutableState<Instant?>) {
    var value: ProviderAllowance? by mutableStateOf(null)
    var updated: Instant? by lastUpdated
    var loading: Boolean by mutableStateOf(source != null)
}

/**
 */
@Composable
internal fun rememberAllowanceQuery(
    provider: Provider, source: AllowanceSource?, store: ProviderStore, revision: Long, refresh: Int = 0,
): AllowanceQuery {
    val lastUpdated = remember(provider.baseUrl, source, revision) { mutableStateOf<Instant?>(null) }
    val query = remember(provider.baseUrl, source, revision, refresh) { AllowanceQuery(source, lastUpdated) }
    if (source != null) {
        LaunchedEffect(provider.baseUrl, source, revision, refresh) {
            val result = try {
                withContext(Dispatchers.IO) {
                    store.allowanceKey(provider, revision)?.takeIf { it.isNotBlank() }?.let { allowanceClient.query(source, it) }
                }
            } catch (error: ModelError) {
                Log.w("AnztdroidAllowance", "Gagal kuota penyedia layanan (${source.name}, ${error.javaClass.simpleName})")
                null
            } catch (_: IllegalArgumentException) {
                Log.w("AnztdroidAllowance", "Permintaan kuota penyedia layanan tidak valid (${source.name})")
                null
            }
            if (store.matchesAllowanceConnection(provider, revision)) {
                query.value = result
                if (result != null) query.updated = Instant.now()
                query.loading = false
            }
        }
    }
    return query
}

@Composable
internal fun UsageAllowanceCard(providers: List<Provider>, store: ProviderStore, onOpenUrl: (String) -> Unit) {
    if (providers.isEmpty()) return
    val routes = remember(providers) { providers.map { it to AllowanceRoute.forProvider(it) } }
    val revisions by store.providerKeyRevisions.collectAsState()
    var refresh by remember { mutableIntStateOf(0) }
    GroupCard {
        Row(Modifier.padding(start = 16.dp, end = 8.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(tr(R.string.usage_allowance_title), Modifier.weight(1f).padding(vertical = 12.dp),
                style = AnztdroidType.Body, color = AnztdroidTheme.colors.ink)
            if (routes.any { (_, route) -> route.source != null }) {
                TextButton(onClick = { refresh++ }) { Text(tr(R.string.refresh)) }
            }
        }
        routes.forEachIndexed { index, (provider, route) ->
            key(provider.id) {
                AllowanceRow(provider, route, store, revisions[provider.id] ?: 0L, refresh, index == 0, onOpenUrl)
            }
        }
    }
}

@Composable
private fun AllowanceRow(
    provider: Provider, route: AllowanceRoute, store: ProviderStore, revision: Long,
    refresh: Int, first: Boolean, onOpenUrl: (String) -> Unit,
) {
    val source = route.source
    val query = rememberAllowanceQuery(provider, source, store, revision, refresh)
    val link = route.dashboard?.let {
        val label = if (source == AllowanceSource.OpenRouter) R.string.usage_allowance_view_balance else R.string.chatgpt_manage_usage
        tr(label)
    }
    val current = query.value
    val subtitle = when {
        query.loading -> tr(R.string.usage_allowance_loading)
        current != null -> allowanceText(current)
        source != null -> tr(R.string.usage_allowance_unavailable)
        route.selfHosted -> tr(R.string.usage_allowance_self_hosted)
        link != null -> link
        else -> tr(R.string.usage_allowance_unsupported)
    }
    val lastUpdated = query.updated?.let {
        val formatter = DateTimeFormatter.ofLocalizedDateTime(FormatStyle.SHORT).withLocale(uiLocale()).withZone(ZoneId.systemDefault())
        tr(R.string.usage_allowance_updated, formatter.format(it))
    }
    val detail = listOfNotNull(lastUpdated, link?.takeIf { source != null }).joinToString("\n")
    ListRow(icon = null, title = provider.name, subtitle = subtitle, detail = detail, first = first,
        onClick = route.dashboard?.let { url -> { onOpenUrl(url) } }) {
        if (route.dashboard != null) RowChevron()
    }
}

internal fun allowanceText(value: ProviderAllowance): String = when (value) {
    is ProviderAllowance.Balance -> tr(R.string.usage_allowance_balance, value.amounts.joinToString(" · ", transform = ::formatAmount))
    is ProviderAllowance.KeyLimit -> {
        val remaining = value.remaining
        if (remaining == null) tr(R.string.usage_allowance_no_key_limit) else {
            val reset = when (value.reset) {
                ResetPeriod.Daily -> tr(R.string.usage_allowance_reset_daily)
                ResetPeriod.Weekly -> tr(R.string.usage_allowance_reset_weekly)
                ResetPeriod.Monthly -> tr(R.string.usage_allowance_reset_monthly)
                null -> null
            }
            listOfNotNull(tr(R.string.usage_allowance_key_limit, formatAmount(remaining)), reset).joinToString(" · ")
        }
    }
}

private fun formatAmount(money: AllowanceMoney): String {
    val number = NumberFormat.getNumberInstance(uiLocale()).apply {
        maximumFractionDigits = money.amount.stripTrailingZeros().scale().coerceIn(2, 12)
        minimumFractionDigits = 2
    }
    return "${number.format(money.amount)} ${money.currency}"
}
