package com.github.kr328.clash.design.compose.glass

import android.app.ActivityManager
import android.content.Context
import android.os.Build
import android.os.PowerManager

/**
 * 液态玻璃渲染档位（兼作用户持久化偏好项与运行期实际生效档位，全档位均零模糊）：
 * - [Auto]：按设备 Android 版本、省电模式与低内存状态自动选择最优档位
 *   （API 33+ 且非省电/非低内存设备启用 AGSL 高通透实时折射，其余情况自动降级为轻量高通透玻璃）；
 * - [FullRefraction]：Android 13+ 完整 AGSL `lens` 实时光学折射、微色散与镜面高光（零模糊）；
 * - [Lightweight]：纯绘制高通透液态玻璃 + 弧面高光与双面菲涅尔描边（零离屏开销、全版本可用、低功耗）；
 * - [Off]：关闭透明折射效果，回落为纯色高对比卡片与细描边，适合极致省电或高对比阅读需求。
 */
enum class GlassRenderTier {
    Auto,
    FullRefraction,
    Lightweight,
    Off;

    /**
     * 将用户选择的档位结合当前设备 Android API 版本、省电模式与低内存状态解析为运行期真正可执行的档位：
     * - Android 12 及以下始终不会触发不支持的 AGSL `RuntimeShader` 透镜路径；
     * - 选择 [Auto] 时，若系统开启省电模式或为低内存设备，自动降级到 [Lightweight]。
     */
    fun resolve(
        sdkInt: Int = Build.VERSION.SDK_INT,
        isPowerSaveMode: Boolean = false,
        isLowRamDevice: Boolean = false,
    ): GlassRenderTier {
        return when (this) {
            Auto -> if (
                sdkInt >= Build.VERSION_CODES.TIRAMISU &&
                !isPowerSaveMode &&
                !isLowRamDevice
            ) {
                FullRefraction
            } else {
                Lightweight
            }

            FullRefraction -> if (sdkInt >= Build.VERSION_CODES.TIRAMISU) {
                FullRefraction
            } else {
                Lightweight
            }

            Lightweight -> Lightweight
            Off -> Off
        }
    }

    /**
     * 通过 [Context] 读取系统省电模式与低内存设备标记，将档位解析为运行期实际生效档位。
     */
    fun resolve(
        context: Context,
        sdkInt: Int = Build.VERSION.SDK_INT,
    ): GlassRenderTier {
        return resolve(
            sdkInt = sdkInt,
            isPowerSaveMode = isPowerSaveMode(context),
            isLowRamDevice = isLowRamDevice(context),
        )
    }

    /**
     * 当前（已解析）档位是否启用硬件实时 `drawBackdrop` 离屏采样（仅 AGSL 光学折射档位需要）。
     */
    val usesRealtimeBackdrop: Boolean
        get() = this == FullRefraction

    /**
     * 当前（已解析）档位是否启用 AGSL 透镜折射着色器（Android 13+）。
     */
    val usesLensRefraction: Boolean
        get() = this == FullRefraction

    companion object {
        /**
         * 解析 [Auto] 在当前设备上实际生效的具体渲染档位，供外观设置页展示实际生效状态。
         */
        fun resolveAutoEffectiveTier(
            context: Context,
            sdkInt: Int = Build.VERSION.SDK_INT,
        ): GlassRenderTier = Auto.resolve(context = context, sdkInt = sdkInt)

        /**
         * 检测系统当前是否处于省电模式（异常时安全回退为 false，不阻塞渲染）。
         */
        fun isPowerSaveMode(context: Context): Boolean {
            val powerManager = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
            return runCatching { powerManager?.isPowerSaveMode == true }.getOrDefault(false)
        }

        /**
         * 检测当前设备是否为 Android Go / 低内存设备（异常时安全回退为 false）。
         */
        fun isLowRamDevice(context: Context): Boolean {
            val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as? ActivityManager
            return runCatching { activityManager?.isLowRamDevice == true }.getOrDefault(false)
        }
    }
}
