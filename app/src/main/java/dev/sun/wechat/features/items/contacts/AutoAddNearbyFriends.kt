package dev.sun.wechat.features.items.contacts

import android.view.MenuItem
import androidx.activity.ComponentActivity
import dev.sun.wechat.R
import dev.sun.wechat.reflekt.reflekt
import dev.sun.wechat.dexkit.abc.IResolveDex
import dev.sun.wechat.dexkit.dsl.dexMethod
import dev.sun.wechat.features.api.net.models.protobuf.NearbyFriendProto
import dev.sun.wechat.features.api.net.models.protobuf.WeProto
import dev.sun.wechat.features.core.ClickableFeature
import dev.sun.wechat.features.core.FeatureCategoryIds
import dev.sun.wechat.utils.reflection.int
import java.util.LinkedList

object AutoAddNearbyFriends : ClickableFeature(), IResolveDex {

    override val technicalId = "自动添加附近的人"
    override val nameRes = R.string.feature_auto_add_nearby_friends_name
    override val categoryIds = listOf(FeatureCategoryIds.CONTACTS_GROUPS)
    override val descriptionRes = R.string.feature_auto_add_nearby_friends_description

    // 8.0.80 起「附近的人」菜单实现从 NearbyPersonUIC(wx78: gw2.z) 搬到 plugin.nearby.ui.v，
    // 旧日志串（NearbyPersonUIC / showLiveBottomSheet create menu.）在 8.0.80 的 dex 里一条都不剩。
    // 未混淆的方法名两版一致：78 = v.onCreateMMMenu(Lkj5/i4;)V，80 = v.onCreateMMMenu(Lak5/h4;)V。
    private val methodCreateMenu by dexMethod {
        searchPackages("com.tencent.mm.plugin.nearby")
        matcher {
            name = "onCreateMMMenu"
        }
    }

    // NearbySayHiListUI 在 78/80 都未混淆，但菜单回调在它的内部类里，且 8.0.80 把类名串改成了
    // 描述符形式（Lcom/.../NearbySayHiListUI;），按串匹配必然落空。
    // 改按「包 + 方法名 + 参数表」定位：78 命中 gw2.a0，80 命中 plugin.nearby.ui.x0
    // （同签名的还有一个 u，是另一个页面的菜单；hook 里已有 itemId != 6 的过滤）。
    private val methodMenuOnClick by dexMethod(allowMultiple = true) {
        searchPackages("com.tencent.mm.plugin.nearby.ui")
        matcher {
            name = "onMMMenuItemSelected"
            paramTypes(MenuItem::class.java, int)
        }
    }

    override fun onEnable() {
        methodCreateMenu.hookBefore {
            args[0]!!.reflekt().firstMethod {
                parameters(int, CharSequence::class)
            }.invoke(6, localizedContactsString(R.string.contacts_auto_add_nearby_menu))
        }

        methodMenuOnClick.hookBefore {
            val menuItem = args[0] as MenuItem
            val itemId = menuItem.itemId
            if (itemId != 6) return@hookBefore

            val controller = thisObject!!.reflekt().firstField().get()!!
            val friends = controller.reflekt().firstField {
                type = List::class
            }.get()!! as LinkedList<*>

            val friendProtos = friends.map {
                WeProto.decode<NearbyFriendProto>(
                    it.reflekt().invokeMethod("toByteArray", superclass = true) as ByteArray
                )
            }

            result = null
        }
    }

    override fun onClick(context: ComponentActivity) {

    }
}
