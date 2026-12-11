package net.kollnig.missioncontrol;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;

import android.view.ViewGroup;
import android.widget.LinearLayout;

import com.google.android.material.appbar.MaterialToolbar;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.robolectric.Robolectric;
import org.robolectric.RobolectricTestRunner;
import org.robolectric.android.controller.ActivityController;
import org.robolectric.annotation.Config;

@RunWith(RobolectricTestRunner.class)
@Config(sdk = 35)
public class ActivityBlocklistsToolbarTest {
    @Test
    public void noActionBarActivityProvidesVisibleToolbarAndUpNavigation() {
        ActivityController<ActivityBlocklists> controller =
                Robolectric.buildActivity(ActivityBlocklists.class).setup();
        try {
            ActivityBlocklists activity = controller.get();
            ViewGroup content = activity.findViewById(android.R.id.content);
            assertEquals(1, content.getChildCount());

            LinearLayout root = (LinearLayout) content.getChildAt(0);
            assertEquals(2, root.getChildCount());
            MaterialToolbar toolbar = (MaterialToolbar) root.getChildAt(0);
            assertNotNull(toolbar);
            assertEquals(activity.getString(R.string.dashboard_ad_filter), toolbar.getTitle());
            assertNotNull(toolbar.getNavigationIcon());
            assertEquals("Navigate up", toolbar.getNavigationContentDescription());

            // The first toolbar child is the navigation button; tapping it must finish this screen.
            assertNotNull(toolbar.getChildAt(0));
            toolbar.getChildAt(0).performClick();
            assertTrue(activity.isFinishing());
        } finally {
            controller.pause().stop().destroy();
        }
    }
}
