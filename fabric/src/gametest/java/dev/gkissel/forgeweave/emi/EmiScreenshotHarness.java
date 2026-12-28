package dev.gkissel.forgeweave.emi;

/** Stands in for the root project's class. The Fabric build has no EMI pages. */
public final class EmiScreenshotHarness {
    public static int categoryCount() {
        return 0;
    }

    public static String categoryFileName(int index) {
        throw new IllegalStateException();
    }

    public static boolean ready() {
        return true;
    }

    public static void openCategory(int index) {}

    private EmiScreenshotHarness() {}
}
