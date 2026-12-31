package com.jaysay.coursetable.util

import org.junit.Assert.*
import org.junit.Test

class UpdateCheckerTest {
    @Test fun onlyOwnReleaseTagsAreAccepted() {
        val url = "https://github.com/JAYSAYlil/JaySayCourseTable/releases/tag/v3.4.52"
        assertEquals(url, UpdateChecker.trustedRelease(url))
        for (bad in listOf(url.replace("github.com", "example.com"), url.replace("https","http"),
            url.replace("JAYSAYlil","other"), "file:///path", "$url?next=other")) {
            assertNull(UpdateChecker.trustedRelease(bad))
        }
    }
}
