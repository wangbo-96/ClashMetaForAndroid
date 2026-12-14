package com.github.kr328.clash.design

import android.content.Context
import android.view.View
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.setValue
import com.github.kr328.clash.core.model.Provider
import com.github.kr328.clash.design.compose.bridge.createComposeRoot
import com.github.kr328.clash.design.compose.bridge.navigateBack
import com.github.kr328.clash.design.compose.screen.providers.ProviderItemUiState
import com.github.kr328.clash.design.compose.screen.providers.ProvidersScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class ProvidersDesign(
    context: Context,
    providers: List<Provider>,
) : Design<ProvidersDesign.Request>(context) {
    sealed class Request {
        data class Update(val index: Int, val provider: Provider) : Request()
    }

    private val itemStates = mutableStateListOf<ProviderItemUiState>().apply {
        providers.forEach { provider ->
            add(
                ProviderItemUiState(
                    provider = provider,
                    updatedAt = provider.updatedAt,
                    updating = false,
                )
            )
        }
    }

    private var currentTimeMs by mutableLongStateOf(System.currentTimeMillis())

    override val root: View = createComposeRoot(frostedForTextPage = true) { _, _ ->
        ProvidersScreen(
            items = itemStates,
            currentTimeMs = currentTimeMs,
            onBackClick = { context.navigateBack() },
            onUpdateAllClick = this::requestUpdateAll,
            onUpdateItemClick = this::requestUpdate,
        )
    }

    fun updateElapsed() {
        currentTimeMs = System.currentTimeMillis()
    }

    suspend fun notifyUpdated(index: Int) {
        withContext(Dispatchers.Main.immediate) {
            if (index in itemStates.indices) {
                itemStates[index] = itemStates[index].copy(updating = false)
            }
        }
    }

    suspend fun notifyChanged(index: Int) {
        withContext(Dispatchers.Main.immediate) {
            if (index in itemStates.indices) {
                val now = System.currentTimeMillis()
                itemStates[index] = itemStates[index].copy(
                    updating = false,
                    updatedAt = now,
                )
                currentTimeMs = now
            }
        }
    }

    fun requestUpdateAll() {
        itemStates.forEachIndexed { index, state ->
            if (!state.updating && state.provider.vehicleType != Provider.VehicleType.Inline) {
                itemStates[index] = state.copy(updating = true)
                requests.trySend(Request.Update(index, state.provider))
            }
        }
    }

    private fun requestUpdate(index: Int) {
        val state = itemStates.getOrNull(index) ?: return
        if (state.updating || state.provider.vehicleType == Provider.VehicleType.Inline) {
            return
        }
        itemStates[index] = state.copy(updating = true)
        requests.trySend(Request.Update(index, state.provider))
    }
}
