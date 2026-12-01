package dev.sun.wechat.features.items.system

import dev.sun.wechat.R
import dev.sun.wechat.dexkit.abc.IResolveDex
import dev.sun.wechat.dexkit.dsl.dexMethod
import dev.sun.wechat.features.core.FeatureCategoryIds
import dev.sun.wechat.features.core.SwitchFeature

object DisableShareScreenshotToast : SwitchFeature(), IResolveDex {

    override val technicalId = "禁用「转发截图」提示"
    override val nameRes = R.string.feature_disable_share_screenshot_toast_name
    override val categoryIds = listOf(FeatureCategoryIds.SYSTEM_PRIVACY)
    override val descriptionRes = R.string.feature_disable_share_screenshot_toast_description

    // 8.0.80 把 4 条 shareTongue 日志全部裁掉（8.0.78 有、8.0.80 为 0），提示改为 BottomSheet 实现：
    // 78 的锚点 y0.rj(Activity, w, OnClickListener) 在 8.0.80 主类 x1 里已无同形方法（只剩 Ej/Gj/Kj/Lj）。
    // 硬换锚点会误拦正常 toast，因此这里只让锚点允许失败 —— 8.0.80 上功能自动降级，其余 hook 不受影响。
    private val methodDisplayToast by dexMethod(allowFailure = true) {
        searchPackages("com.tencent.mm.ui.feature.api.screenshot")
        matcher {
            usingEqStrings("MicroMsg.ScreenShotShareService", "showShareTongue, shareTongue already showing, reset onClick & countDown")
        }
    }

    override fun onEnable() {
        if (methodDisplayToast.isPlaceholder) return
        methodDisplayToast.hookBefore {
            result = null
        }
    }
}
