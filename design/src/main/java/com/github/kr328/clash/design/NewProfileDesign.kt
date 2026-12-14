package com.github.kr328.clash.design

import android.content.Context
import android.view.View
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.github.kr328.clash.design.compose.bridge.createComposeRoot
import com.github.kr328.clash.design.compose.bridge.navigateBack
import com.github.kr328.clash.design.compose.screen.newprofile.NewProfileScreen
import com.github.kr328.clash.design.model.ProfileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class NewProfileDesign(context: Context) : Design<NewProfileDesign.Request>(context) {
    sealed class Request {
        data class Create(val provider: ProfileProvider) : Request()
        data class OpenDetail(val provider: ProfileProvider.External) : Request()
        data class LaunchScanner(val provider: ProfileProvider.QR) : Request()
    }

    private var providersState by mutableStateOf<List<ProfileProvider>>(emptyList())

    override val root: View = createComposeRoot(frostedForTextPage = true) { _, _ ->
        NewProfileScreen(
            providers = providersState,
            onBackClick = { context.navigateBack() },
            onProviderClick = this::requestCreate,
            onExternalLongClick = { requestDetail(it) },
        )
    }

    suspend fun patchProviders(providers: List<ProfileProvider>) {
        withContext(Dispatchers.Main.immediate) {
            providersState = providers
        }
    }

    private fun requestCreate(provider: ProfileProvider) {
        if (provider is ProfileProvider.QR) {
            requests.trySend(Request.LaunchScanner(provider))
        } else {
            requests.trySend(Request.Create(provider))
        }
    }

    private fun requestDetail(provider: ProfileProvider): Boolean {
        if (provider !is ProfileProvider.External) return false

        requests.trySend(Request.OpenDetail(provider))

        return true
    }
}
