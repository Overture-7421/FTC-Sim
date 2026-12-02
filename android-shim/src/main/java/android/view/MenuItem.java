package android.view;

/**
 * One item of an {@link Menu}. The simulated controller has no menu bar, so items only remember their title,
 * visibility and click listener for libraries that populate options menus.
 */
public interface MenuItem {

    /** Called when a menu item is clicked. */
    interface OnMenuItemClickListener {
        boolean onMenuItemClick(MenuItem item);
    }

    CharSequence getTitle();

    MenuItem setVisible(boolean visible);

    boolean isVisible();

    MenuItem setOnMenuItemClickListener(OnMenuItemClickListener menuItemClickListener);
}
