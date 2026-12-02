package android.view;

/**
 * The options menu of the robot controller app. The simulated controller has no screen, so items added to a menu
 * are inert placeholders kept only so library menu hooks and references link and run cleanly.
 */
public interface Menu {

    MenuItem add(CharSequence title);

    MenuItem add(int groupId, int itemId, int order, CharSequence title);
}
