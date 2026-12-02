package dev.ftcsim.sdk;

import android.app.Activity;
import android.content.Context;
import android.view.View;
import android.widget.LinearLayout;

/**
 * The activity the SDK's OpMode manager holds on to as its context; it has no screen and defers to the application,
 * while offering an inert {@code entire_screen} layout for dashboard libraries that attach a status view to it.
 */
final class SimActivity extends Activity {
    private LinearLayout entireScreen;

    SimActivity(Context application) {
        attachBaseContext(application);
    }

    @Override
    @SuppressWarnings("unchecked")
    public <T extends View> T findViewById(int id) {
        if (id != 0 && id == getResources().getIdentifier("entire_screen", "id", getPackageName())) {
            if (entireScreen == null) {
                entireScreen = new LinearLayout(this);
                entireScreen.setId(id);
            }
            return (T) entireScreen;
        }
        return null;
    }
}
