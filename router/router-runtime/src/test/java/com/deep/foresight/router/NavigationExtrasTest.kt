package com.deep.foresight.router

import android.app.Activity
import android.os.Parcel
import android.os.Parcelable
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf

class ExtrasHostActivity : Activity()
class ExtrasTargetActivity : Activity()

data class DemoUser(val name: String) : Parcelable {
    constructor(p: Parcel) : this(p.readString() ?: "")
    override fun writeToParcel(dest: Parcel, flags: Int) { dest.writeString(name) }
    override fun describeContents() = 0
    companion object CREATOR : Parcelable.Creator<DemoUser> {
        override fun createFromParcel(p: Parcel) = DemoUser(p)
        override fun newArray(size: Int) = arrayOfNulls<DemoUser>(size)
    }
}

@RunWith(RobolectricTestRunner::class)
class NavigationExtrasTest {
    @Test fun passes_parcelable_and_serializable_to_target() {
        XbotRouter.init(RuntimeEnvironment.getApplication())
        XbotRouter.register("app://demo/extras", ExtrasTargetActivity::class.java)
        val host = Robolectric.buildActivity(ExtrasHostActivity::class.java).setup().get()

        XbotRouter.route("app://demo/extras")
            .withParcelable("user", DemoUser("Ada"))
            .withSerializable("count", 7)
            .navigation(host)
        shadowOf(host.mainLooper).idle()

        val started = shadowOf(host).nextStartedActivity
        assertNotNull(started)
        assertEquals(DemoUser("Ada"), started.getParcelableExtra<DemoUser>("user"))
        assertEquals(7, started.getSerializableExtra("count"))
    }
}
