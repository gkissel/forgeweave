package dev.gkissel.forgeweave.jei;

/** Stands in for the root project's class until the JEI plugin is in the Fabric build: no categories to photograph. */
public final class JeiScreenshotHarness {
    public static int categoryCount() {
        return 0;
    }

    public static boolean openCategory(int index) {
        return false;
    }

    public static String categoryFileName(int index) {
        return "";
    }

    private JeiScreenshotHarness() {}
}
