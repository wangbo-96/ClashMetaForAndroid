package com.github.kr328.clash.design

import android.content.Context
import android.view.View
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.github.kr328.clash.design.compose.bridge.createComposeRoot
import com.github.kr328.clash.design.compose.bridge.navigateBack
import com.github.kr328.clash.design.compose.screen.accesscontrol.AccessControlScreen
import com.github.kr328.clash.design.model.AppInfo
import com.github.kr328.clash.design.model.AppInfoSort
import com.github.kr328.clash.design.store.UiStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class AccessControlDesign(
    context: Context,
    private val uiStore: UiStore,
    private val selected: MutableSet<String>,
) : Design<AccessControlDesign.Request>(context) {
    enum class Request {
        ReloadApps,
        SelectAll,
        SelectNone,
        SelectInvert,
        Import,
        Export,
    }

    private var appsState by mutableStateOf<List<AppInfo>>(emptyList())
    private var isLoadingState by mutableStateOf(true)
    private var selectedPackagesState by mutableStateOf(selected.toSet())
    // 保留原 AccessControlMenu 的反向布尔语义：菜单勾选态为 !uiStore.accessControlSystemApp
    private var filterSystemAppsCheckedState by mutableStateOf(!uiStore.accessControlSystemApp)
    private var sortState by mutableStateOf(uiStore.accessControlSort)
    private var reverseState by mutableStateOf(uiStore.accessControlReverse)

    val apps: List<AppInfo>
        get() = appsState

    override val root: View = createComposeRoot(frostedForTextPage = true) { _, _ ->
        AccessControlScreen(
            apps = appsState,
            selectedPackages = selectedPackagesState,
            isLoading = isLoadingState,
            filterSystemAppsChecked = filterSystemAppsCheckedState,
            sort = sortState,
            reverse = reverseState,
            onBackClick = { context.navigateBack() },
            onTogglePackage = this::togglePackage,
            onSelectAll = { requests.trySend(Request.SelectAll) },
            onSelectNone = { requests.trySend(Request.SelectNone) },
            onSelectInvert = { requests.trySend(Request.SelectInvert) },
            onFilterSystemAppsChange = this::updateFilterSystemApps,
            onSortChange = this::updateSort,
            onReverseChange = this::updateReverse,
            onImportClipboard = { requests.trySend(Request.Import) },
            onExportClipboard = { requests.trySend(Request.Export) },
        )
    }

    suspend fun patchApps(apps: List<AppInfo>) {
        withContext(Dispatchers.Main.immediate) {
            appsState = apps
            isLoadingState = false
            selectedPackagesState = selected.toSet()
        }
    }

    suspend fun rebindAll() {
        withContext(Dispatchers.Main.immediate) {
            selectedPackagesState = selected.toSet()
        }
    }

    private fun togglePackage(packageName: String) {
        if (!selected.remove(packageName)) {
            selected.add(packageName)
        }
        selectedPackagesState = selected.toSet()
    }

    private fun updateFilterSystemApps(checked: Boolean) {
        uiStore.accessControlSystemApp = !checked
        filterSystemAppsCheckedState = checked
        isLoadingState = true
        requests.trySend(Request.ReloadApps)
    }

    private fun updateSort(sort: AppInfoSort) {
        if (sortState != sort) {
            uiStore.accessControlSort = sort
            sortState = sort
            isLoadingState = true
            requests.trySend(Request.ReloadApps)
        }
    }

    private fun updateReverse(reversed: Boolean) {
        uiStore.accessControlReverse = reversed
        reverseState = reversed
        isLoadingState = true
        requests.trySend(Request.ReloadApps)
    }
}
