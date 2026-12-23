/**
 * What the simulator and the window need from the operating system itself. From Windows: a high-resolution timer for
 * holding a thread to a cadence, a parker that uses it (or the JDK's own park where it cannot be opened) and the limiter
 * and deadline waiter on top. From a Mac: that it does not slow the program down ({@code MacActivity}).
 * Nothing here knows about the simulation or the screen.
 */
package dev.ftcsim.platform;
