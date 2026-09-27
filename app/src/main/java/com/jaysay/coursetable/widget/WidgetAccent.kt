package com.jaysay.coursetable.widget

import android.content.Context
import android.os.Build
import android.widget.RemoteViews
import androidx.annotation.RequiresApi
import androidx.compose.ui.graphics.toArgb
import com.jaysay.coursetable.R
import com.jaysay.coursetable.data.preferences.PreferencesManager
import com.jaysay.coursetable.data.preferences.ThemeAccent
import com.jaysay.coursetable.ui.theme.accentPalette

/**
 * 小组件跟随应用主题色。
 *
 * Provider 从偏好里选一层轻量主题包装布局；其中的颜色资源由桌面宿主按
 * 当前 uiMode 解析，系统切换深浅色并重建 RemoteViews 时无需 Provider 先刷新。
 * Android 12+ 还使用夜间感知的文本颜色动作，覆盖宿主直接重放旧 RemoteViews 的路径。
 */
internal object WidgetAccent {
    fun textColor(accent: ThemeAccent, night: Boolean): Int {
        val palette = accentPalette(accent)
        return (if (night) palette.darkOnContainer else palette.lightOnContainer).toArgb()
    }

    /** 按当前偏好读取强调色；偏好不可读时与新建应用一样回落到青绿。 */
    suspend fun accentOf(context: Context): ThemeAccent =
        runCatching { PreferencesManager(context).load().themeAccent }
            .getOrDefault(ThemeAccent.TEAL)

    /** Android 12+ can also update an already-inflated host view when it replays these actions. */
    fun applyHeader(views: RemoteViews, accent: ThemeAccent) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            setNightAwareTextColor(views, R.id.widget_weekday, accent)
            setNightAwareTextColor(views, R.id.widget_today_title, accent)
            setNightAwareTextColor(views, R.id.widget_tomorrow_title, accent)
        }
    }

    fun applyItem(views: RemoteViews, accent: ThemeAccent) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            setNightAwareTextColor(views, R.id.widget_item_time, accent)
        }
    }

    @RequiresApi(Build.VERSION_CODES.S)
    private fun setNightAwareTextColor(views: RemoteViews, viewId: Int, accent: ThemeAccent) {
        views.setColorInt(
            viewId,
            "setTextColor",
            textColor(accent, night = false),
            textColor(accent, night = true)
        )
    }

}
