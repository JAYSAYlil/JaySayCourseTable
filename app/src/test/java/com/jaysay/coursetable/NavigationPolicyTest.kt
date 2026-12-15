package com.jaysay.coursetable

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NavigationPolicyTest {
    @Test
    fun transitionDirectionFollowsNavigationPathsRatherThanDeclarationOrder() {
        for (origin in listOf(Screen.MAIN, Screen.AGENDA)) {
            assertEquals(NavTransitionDirection.HERO_ENTER, resolveNavTransition(origin, Screen.COURSE_DETAIL))
            assertEquals(NavTransitionDirection.HERO_EXIT, resolveNavTransition(Screen.COURSE_DETAIL, origin))
        }
        assertEquals(NavTransitionDirection.PUSH, resolveNavTransition(Screen.AI_CONVERT, Screen.IMPORT_CONFIRM))
        assertEquals(NavTransitionDirection.POP, resolveNavTransition(Screen.IMPORT_CONFIRM, Screen.AI_CONVERT))
        assertEquals(NavTransitionDirection.PUSH, resolveNavTransition(Screen.AGENDA, Screen.SETTINGS))
        assertEquals(NavTransitionDirection.PUSH, resolveNavTransition(Screen.MAIN, Screen.CALENDAR))
        assertEquals(NavTransitionDirection.POP, resolveNavTransition(Screen.CALENDAR, Screen.SETTINGS))
    }

    @Test
    fun everyTopLevelAndNestedScreenHasTheExpectedBackDestination() {
        assertNull(Screen.MAIN.backDestination())
        assertEquals(Screen.MAIN, Screen.SETTINGS.backDestination())
        assertEquals(Screen.MAIN, Screen.IMPORT_CONFIRM.backDestination())
        assertEquals(Screen.MAIN, Screen.TABLE_MANAGE.backDestination())
        assertEquals(Screen.MAIN, Screen.AGENDA.backDestination())
        assertEquals(Screen.SETTINGS, Screen.HISTORY.backDestination())
        assertEquals(Screen.SETTINGS, Screen.CALENDAR.backDestination())
        assertEquals(Screen.MAIN, Screen.CALENDAR.backDestination(calendarOrigin = Screen.MAIN))
    }

    @Test
    fun courseDetailReturnsToItsActualSourceAndRejectsInvalidOrigins() {
        assertEquals(Screen.MAIN, Screen.COURSE_DETAIL.backDestination(Screen.MAIN))
        assertEquals(Screen.AGENDA, Screen.COURSE_DETAIL.backDestination(Screen.AGENDA))
        assertEquals(Screen.MAIN, Screen.COURSE_DETAIL.backDestination(Screen.SETTINGS))
        assertEquals(Screen.MAIN, Screen.COURSE_DETAIL.backDestination(Screen.COURSE_DETAIL))
    }
}
