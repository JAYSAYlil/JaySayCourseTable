package com.jaysay.coursetable.widget

import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.os.Parcel
import android.os.Build
import android.widget.RemoteViews
import android.widget.TextView
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.jaysay.coursetable.R
import com.jaysay.coursetable.data.preferences.ThemeAccent
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/** Verifies the actual RemoteViews actions after parceling and host-side night-mode changes. */
@RunWith(AndroidJUnit4::class)
class WidgetAccentRemoteViewsTest {
    private val baseContext: Context
        get() = InstrumentationRegistry.getInstrumentation().targetContext

    @Test
    fun sameRemoteViewsTracksHostNightModeForBothWidgetVariantsAndEveryAccent() {
        WidgetVariant.entries.forEach { variant ->
            ThemeAccent.entries.forEach { accent ->
                val header = RemoteViews(baseContext.packageName, variant.layoutForAccent(accent))
                WidgetAccent.applyHeader(header, accent)
                val restoredHeader = parcelRoundTrip(header)
                val resourceHeader = parcelRoundTrip(
                    RemoteViews(baseContext.packageName, variant.layoutForAccent(accent))
                )

                val item = WidgetCourseItemViews.create(
                    baseContext,
                    WidgetCourseRow(0, "regression", "Course", "Room", "Teacher", "08:00–09:40"),
                    WidgetWidthMode.COMPACT,
                    variant.itemLayoutForAccent(accent),
                    accent
                )
                val restoredItem = parcelRoundTrip(item)
                val resourceItem = parcelRoundTrip(
                    RemoteViews(baseContext.packageName, variant.itemLayoutForAccent(accent))
                )

                listOf(false, true, false).forEach { night ->
                    val host = contextForNightMode(night)
                    val headerView = restoredHeader.apply(host, null)
                    val itemView = restoredItem.apply(host, null)
                    val resourceHeaderView = resourceHeader.apply(host, null)
                    val resourceItemView = resourceItem.apply(host, null)
                    assertEquals("host context should resolve $variant background resources",
                        if (night) Color.rgb(22, 24, 26) else Color.WHITE,
                        host.getColor(R.color.widget_background))
                    val expected = WidgetAccent.textColor(accent, night)
                    assertEquals("$variant/$accent header weekday night=$night", expected,
                        (headerView.findViewById<android.widget.TextView>(R.id.widget_weekday)).currentTextColor)
                    assertEquals("$variant/$accent today title night=$night", expected,
                        (headerView.findViewById<android.widget.TextView>(R.id.widget_today_title)).currentTextColor)
                    assertEquals("$variant/$accent tomorrow title night=$night", expected,
                        (headerView.findViewById<android.widget.TextView>(R.id.widget_tomorrow_title)).currentTextColor)
                    assertEquals("$variant/$accent item time night=$night", expected,
                        (itemView.findViewById<android.widget.TextView>(R.id.widget_item_time)).currentTextColor)
                    assertEquals("$variant/$accent resource weekday night=$night", expected,
                        (resourceHeaderView.findViewById<android.widget.TextView>(R.id.widget_weekday)).currentTextColor)
                    assertEquals("$variant/$accent resource item time night=$night", expected,
                        (resourceItemView.findViewById<android.widget.TextView>(R.id.widget_item_time)).currentTextColor)

                    // Replay against existing views with stale opposite-mode colors, without inflation.
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                        val headerIds = listOf(R.id.widget_weekday, R.id.widget_today_title, R.id.widget_tomorrow_title)
                        val staleColor = WidgetAccent.textColor(accent, !night)
                        headerIds.forEach { headerView.findViewById<TextView>(it).setTextColor(staleColor) }
                        itemView.findViewById<TextView>(R.id.widget_item_time).setTextColor(staleColor)
                        restoredHeader.reapply(host, headerView)
                        restoredItem.reapply(host, itemView)
                        headerIds.forEach {
                            assertEquals("$variant/$accent reapply header night=$night", expected,
                                headerView.findViewById<TextView>(it).currentTextColor)
                        }
                        assertEquals("$variant/$accent reapply item night=$night", expected,
                            itemView.findViewById<TextView>(R.id.widget_item_time).currentTextColor)
                    }
                }
            }
        }
    }

    private fun contextForNightMode(night: Boolean): Context {
        val configuration = Configuration(baseContext.resources.configuration).apply {
            uiMode = (uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or
                if (night) Configuration.UI_MODE_NIGHT_YES else Configuration.UI_MODE_NIGHT_NO
        }
        return baseContext.createConfigurationContext(configuration)
    }

    private fun parcelRoundTrip(views: RemoteViews): RemoteViews {
        val parcel = Parcel.obtain()
        return try {
            views.writeToParcel(parcel, 0)
            parcel.setDataPosition(0)
            RemoteViews.CREATOR.createFromParcel(parcel)
        } finally {
            parcel.recycle()
        }
    }
}
