package com.joker.netgate.webview

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class WifiNetworkBinderRobolectricTest {

    @Test
    fun `binding null and unbinding repeatedly are safe`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val binder = WifiNetworkBinder(context)

        binder.bindToNetwork(null)
        assertFalse(binder.isBound)

        binder.unbind()
        binder.unbind()
        assertFalse(binder.isBound)
    }
}
