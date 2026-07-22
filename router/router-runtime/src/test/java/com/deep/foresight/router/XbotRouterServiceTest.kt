package com.deep.foresight.router

import android.content.Context
import com.deep.foresight.router.adapter.NavOptions
import com.deep.foresight.router.core.IProvider
import com.deep.foresight.router.core.RouteHandlerProvider
import com.deep.foresight.router.core.RouteRequest
import com.deep.foresight.router.core.RouteResult
import com.deep.foresight.router.core.RouteType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment

interface IAccountService : IProvider {
    fun getAccountName(): String
}

class AccountServiceImpl : IAccountService {
    var initialized = false
    override fun init(context: Context) {
        initialized = true
    }
    override fun getAccountName() = "test_account"
}

interface IAnalyticsService : RouteHandlerProvider {
    val events: MutableList<String>
}

class AnalyticsServiceImpl : IAnalyticsService {
    override val events = mutableListOf<String>()
    var lastContext: Context? = null

    override suspend fun onRoute(context: Context?, request: RouteRequest, options: NavOptions): Boolean {
        lastContext = context
        val eventName = request.query["event"] ?: options.extras.getString("event") ?: "unknown"
        events.add(eventName)
        return true
    }
}

class AnalyticsServiceImplV2 : IAnalyticsService {
    override val events = mutableListOf<String>()
    override suspend fun onRoute(context: Context?, request: RouteRequest, options: NavOptions): Boolean {
        events.add("v2")
        return true
    }
}

@RunWith(RobolectricTestRunner::class)
class XbotRouterServiceTest {

    @Before
    fun setup() {
        val app = RuntimeEnvironment.getApplication()
        XbotRouter.init(app)

        XbotRouter.register(
            pattern = "app://service/account",
            target = AccountServiceImpl::class.java,
            type = RouteType.PROVIDER,
            providerInterfaces = listOf(IAccountService::class.java.name)
        )

        XbotRouter.register(
            pattern = "app://service/analytics/v1",
            target = AnalyticsServiceImpl::class.java,
            type = RouteType.PROVIDER,
            providerInterfaces = listOf(IAnalyticsService::class.java.name)
        )

        XbotRouter.register(
            pattern = "app://service/analytics/v2",
            target = AnalyticsServiceImplV2::class.java,
            type = RouteType.PROVIDER,
            providerInterfaces = listOf(IAnalyticsService::class.java.name)
        )
    }

    @Test
    fun retrieve_service_by_interface_and_reified() {
        val accountService: IAccountService? = XbotRouter.service()
        assertNotNull(accountService)
        assertEquals("test_account", accountService?.getAccountName())
        assertTrue((accountService as AccountServiceImpl).initialized)
    }

    @Test
    fun retrieve_service_by_class() {
        val accountService = XbotRouter.service(IAccountService::class.java)
        assertNotNull(accountService)
        assertEquals("test_account", accountService?.getAccountName())
    }

    @Test
    fun retrieve_service_with_uri_disambiguation() {
        val v1: IAnalyticsService? = XbotRouter.service("app://service/analytics/v1")
        val v2: IAnalyticsService? = XbotRouter.service("app://service/analytics/v2")
        assertNotNull(v1)
        assertNotNull(v2)
        assertTrue(v1 is AnalyticsServiceImpl)
        assertTrue(v2 is AnalyticsServiceImplV2)
    }

    @Test
    fun dispatch_route_to_provider_triggers_onRoute() {
        val service = XbotRouter.service<IAnalyticsService>("app://service/analytics/v1") as AnalyticsServiceImpl
        service.events.clear()

        val result = XbotRouter.routeBlocking("app://service/analytics/v1?event=click")
        assertTrue("分发到 Provider 应成功", result is RouteResult.Success)
        assertEquals(listOf("click"), service.events)
    }
}
