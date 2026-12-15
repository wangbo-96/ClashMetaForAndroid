package com.github.kr328.clash.design.compose.glass

import android.os.Build

/**
 * 液态玻璃渲染档位（兼作用户持久化偏好项与运行期实际生效档位，全档位均零模糊）：
 * - [Auto]：按设备 Android 版本自动选择最优档位（API 33+ 启用 AGSL 高通透实时折射，API 24–32 使用轻量高通透玻璃）；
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
     * 将用户选择的档位结合当前设备 Android API 版本解析为运行期真正可执行的档位，
     * 保证 Android 12 及以下设备不会触发不支持的 AGSL `RuntimeShader` 透镜路径。
     */
    fun resolve(sdkInt: Int = Build.VERSION.SDK_INT): GlassRenderTier {
        return when (this) {
            Auto -> if (sdkInt >= Build.VERSION_CODES.TIRAMISU) {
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
     * 当前（已解析）档位是否启用硬件实时 `drawBackdrop` 离屏采样（仅 AGSL 光学折射档位需要）。
     */
    val usesRealtimeBackdrop: Boolean
        get() = this == FullRefraction

    /**
     * 当前（已解析）档位是否启用 AGSL 透镜折射着色器（Android 13+）。
     */
    val usesLensRefraction: Boolean
        get() = this == FullRefraction
}
