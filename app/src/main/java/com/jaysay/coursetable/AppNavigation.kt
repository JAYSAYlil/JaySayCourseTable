package com.jaysay.coursetable

/** 应用内部页面与统一返回目的地；UI 按钮和系统返回手势共用这套规则。 */
internal enum class Screen {
    MAIN,
    SETTINGS,
    IMPORT_CONFIRM,
    TABLE_MANAGE,
    AGENDA,
    HISTORY,
    CALENDAR,
    COURSE_DETAIL,
    AI_CONVERT
}

internal enum class NavTransitionDirection {
    PUSH,
    POP,
    HERO_ENTER,
    HERO_EXIT
}

internal fun Screen.navDepth(): Int = when (this) {
    Screen.MAIN -> 0
    Screen.SETTINGS, Screen.TABLE_MANAGE, Screen.AGENDA, Screen.IMPORT_CONFIRM -> 1
    Screen.HISTORY, Screen.CALENDAR, Screen.AI_CONVERT -> 2
    Screen.COURSE_DETAIL -> 3
}

internal fun resolveNavTransition(from: Screen, to: Screen): NavTransitionDirection = when {
    to == Screen.COURSE_DETAIL -> NavTransitionDirection.HERO_ENTER
    from == Screen.COURSE_DETAIL -> NavTransitionDirection.HERO_EXIT
    from == Screen.AI_CONVERT && to == Screen.IMPORT_CONFIRM -> NavTransitionDirection.PUSH
    from == Screen.IMPORT_CONFIRM && to == Screen.AI_CONVERT -> NavTransitionDirection.POP
    to.navDepth() > from.navDepth() -> NavTransitionDirection.PUSH
    to.navDepth() < from.navDepth() -> NavTransitionDirection.POP
    else -> NavTransitionDirection.PUSH
}

internal fun Screen.backDestination(
    detailOrigin: Screen = Screen.MAIN,
    calendarOrigin: Screen = Screen.SETTINGS
): Screen? = when (this) {
    Screen.MAIN -> null
    Screen.HISTORY -> Screen.SETTINGS
    Screen.CALENDAR -> calendarOrigin.takeIf { it == Screen.MAIN || it == Screen.SETTINGS } ?: Screen.SETTINGS
    Screen.COURSE_DETAIL -> detailOrigin.takeIf { it == Screen.MAIN || it == Screen.AGENDA } ?: Screen.MAIN
    Screen.SETTINGS, Screen.IMPORT_CONFIRM, Screen.TABLE_MANAGE, Screen.AGENDA -> Screen.MAIN
    Screen.AI_CONVERT -> Screen.SETTINGS
}
