package com.github.kr328.clash.design.adapter

import android.content.Context
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.github.kr328.clash.common.compat.getDrawableCompat
import com.github.kr328.clash.design.R
import com.github.kr328.clash.design.databinding.AdapterProfileBinding
import com.github.kr328.clash.design.model.AppBackground
import com.github.kr328.clash.design.model.ProfilePageState
import com.github.kr328.clash.design.store.UiStore
import com.github.kr328.clash.design.ui.ObservableCurrentTime
import com.github.kr328.clash.design.util.AppBackgroundManager
import com.github.kr328.clash.design.util.getPixels
import com.github.kr328.clash.design.util.layoutInflater
import com.github.kr328.clash.design.view.SoftGlassDrawable
import com.github.kr328.clash.service.model.Profile

class ProfileAdapter(
    private val context: Context,
    private val onClicked: (Profile) -> Unit,
    private val onMenuClicked: (Profile) -> Unit,
) : RecyclerView.Adapter<ProfileAdapter.Holder>() {
    class Holder(val binding: AdapterProfileBinding) : RecyclerView.ViewHolder(binding.root)

    private val currentTime = ObservableCurrentTime()
    private val cardRadiusPx = context.getPixels(R.dimen.main_section_card_radius).toFloat()

    private var appBackground: AppBackground = AppBackground.Default
    private var isNightTheme: Boolean = false
    private var backgroundVersion: Long = 0L

    var profiles: List<Profile> = emptyList()
    val states = ProfilePageState()

    init {
        val uiStore = UiStore(context)
        appBackground = AppBackgroundManager.getEffectiveBackground(context, uiStore)
        isNightTheme = AppBackgroundManager.isNightTheme(context, uiStore)
        backgroundVersion = uiStore.appBackgroundVersion
    }

    /**
     * 刷新配置列表卡片的背景材质（原版纯色卡片或澎湃OS 柔光玻璃卡片）。
     */
    fun refreshBackground(uiStore: UiStore) {
        appBackground = AppBackgroundManager.getEffectiveBackground(context, uiStore)
        isNightTheme = AppBackgroundManager.isNightTheme(context, uiStore)
        backgroundVersion = uiStore.appBackgroundVersion
        notifyDataSetChanged()
    }

    fun updateElapsed() {
        currentTime.update()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): Holder {
        return Holder(
            AdapterProfileBinding
                .inflate(context.layoutInflater, parent, false)
                .also { it.currentTime = currentTime }
        )
    }

    override fun onBindViewHolder(holder: Holder, position: Int) {
        val current = profiles[position]
        val binding = holder.binding

        // 每次绑定都按最新全局背景刷新卡片材质，确保切换预设或相册图片后列表项即时更新
        if (appBackground.isCustomVisual) {
            binding.rootView.background = SoftGlassDrawable(
                hostView = binding.rootView,
                cornerRadiusPx = cardRadiusPx,
                background = appBackground,
                isNight = isNightTheme,
                backgroundVersion = backgroundVersion,
            )
        } else {
            binding.rootView.background = context.getDrawableCompat(R.drawable.bg_b)
        }

        if (current === binding.profile)
            return

        binding.profile = current
        binding.setClicked {
            onClicked(current)
        }
        binding.setMenu {
            onMenuClicked(current)
        }
    }

    override fun getItemCount(): Int {
        return profiles.size
    }
}