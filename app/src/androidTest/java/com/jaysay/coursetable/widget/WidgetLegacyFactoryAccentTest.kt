package com.jaysay.coursetable.widget

import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.jaysay.coursetable.data.model.Course
import com.jaysay.coursetable.data.preferences.AppPreferences
import com.jaysay.coursetable.data.preferences.PreferencesManager
import com.jaysay.coursetable.data.preferences.ThemeAccent
import com.jaysay.coursetable.data.repository.CourseRepository
import com.jaysay.coursetable.data.repository.TableData
import com.jaysay.coursetable.util.TimeUtils
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.time.LocalDate

@RunWith(AndroidJUnit4::class)
class WidgetLegacyFactoryAccentTest {
    @Test
    fun reusedFactoryBuildsItemsWithTheLatestPreferenceAccent() = runBlocking {
        val appContext = InstrumentationRegistry.getInstrumentation().targetContext
        val isolatedFiles = File(appContext.cacheDir, "widget-factory-accent-regression").apply {
            deleteRecursively()
            mkdirs()
        }
        try {
            val context = object : ContextWrapper(appContext) {
                override fun getFilesDir(): File = isolatedFiles
            }
            val tomorrow = LocalDate.now().plusDays(1)
            CourseRepository(context).saveAllTables(
                listOf(
                    TableData(
                        name = "Widget accent test",
                        courses = listOf(
                            Course(
                                courseId = "widget-accent-test",
                                courseName = "Factory refresh",
                                classNumber = "1",
                                department = "Test",
                                credits = 1f,
                                weeks = listOf(1),
                                dayOfWeek = tomorrow.dayOfWeek.value,
                                startPeriod = 1,
                                endPeriod = 2,
                                teacher = "Teacher",
                                classroom = "Room",
                                courseType = "Required",
                                courseCategory = "Test",
                                isOnline = false,
                                assessmentMethod = "Exam"
                            )
                        ),
                        semesterStart = TimeUtils.weekStart(tomorrow).toString()
                    )
                )
            )
            val preferences = PreferencesManager(context)
            val intent = Intent().apply {
                putExtra(CourseWidgetProvider.EXTRA_DAY_OFFSET, 1)
                putExtra(CourseWidgetProvider.EXTRA_VARIANT, WidgetVariant.FROSTED.tag)
                putExtra(CourseWidgetProvider.EXTRA_WIDTH_MODE, WidgetWidthMode.COMPACT.name)
            }
            val factory = CourseWidgetRemoteViewsFactory(context, intent)
            val expectedViewTypes = ThemeAccent.entries.size
            assertEquals(expectedViewTypes, factory.getViewTypeCount())

            preferences.save(AppPreferences(themeAccent = ThemeAccent.BLUE))
            factory.onDataSetChanged()
            assertEquals(1, factory.getCount())
            assertEquals(
                WidgetVariant.FROSTED.itemLayoutForAccent(ThemeAccent.BLUE),
                factory.getViewAt(0)?.layoutId
            )

            preferences.save(AppPreferences(themeAccent = ThemeAccent.VIOLET))
            factory.onDataSetChanged()
            assertEquals(
                WidgetVariant.FROSTED.itemLayoutForAccent(ThemeAccent.VIOLET),
                factory.getViewAt(0)?.layoutId
            )
        } finally {
            isolatedFiles.deleteRecursively()
        }
    }
}
