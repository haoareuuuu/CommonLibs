package com.deep.foresight.router

import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

@RunWith(RobolectricTestRunner::class)
class NotFoundRobolectricTest {
    @Test fun unmatched_uri_invokes_not_found_handler() {
        XbotRouter.init(RuntimeEnvironment.getApplication())
        var captured: String? = null
        XbotRouter.setNotFoundHandler { req -> captured = req.uri }

        XbotRouter.routeBlocking("app://no/such/route")

        assertEquals("app://no/such/route", captured)
    }
}
