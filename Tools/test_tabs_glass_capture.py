"""Run the production bottom-bar capture callback against lifecycle fakes.

This checks invalidation routing, not Android RenderNode rendering.
"""
import os
from pathlib import Path
import shutil
import subprocess
import tempfile


root = Path(__file__).resolve().parents[1]
source = (root / "TMessagesProj/src/main/java/org/telegram/ui/MainTabsActivity.java").read_text()
start = source.index("    private void blur3_onFragmentGlassCaptured() {")
end = source.index("\n    /**", start)
method = source[start:end]
java = r"""
public class Check {
    static class Build {
        static class VERSION { static int SDK_INT = 36; }
        static class VERSION_CODES { static final int S = 31; }
    }
    static class Source { int resets; void invalidateRenderer() { resets++; } }
    static class Background {
        boolean stale = true;
        int redraws;
        void invalidateDisplayList() { stale = false; }
        void invalidateSelf() {
            if (stale) throw new AssertionError("redraw requested before clearing cached fill");
            redraws++;
        }
    }
    static class View { int redraws; void invalidate() { redraws++; } }
    Source iBlur3SourceTabGlass = new Source(), iBlur3SourceTabFrosted = new Source();
    Background tabsViewBackground = new Background();
    View tabsView = new View();
    int sourceUpdates;
    void blur3_invalidateBlur() {
        if (iBlur3SourceTabGlass.resets == 0) throw new AssertionError("source not invalidated");
        sourceUpdates++;
    }
    static void check(boolean ok) { if (!ok) throw new AssertionError(); }
    public static void main(String[] args) {
        Check c = new Check();
        c.blur3_onFragmentGlassCaptured();
        check(c.iBlur3SourceTabGlass.resets == 1 && c.iBlur3SourceTabFrosted.resets == 1);
        check(c.sourceUpdates == 1 && !c.tabsViewBackground.stale);
        check(c.tabsViewBackground.redraws == 1 && c.tabsView.redraws == 1);
        c.tabsViewBackground.stale = true;
        c.blur3_onFragmentGlassCaptured();
        check(!c.tabsViewBackground.stale && c.tabsView.redraws == 2);
        c.tabsViewBackground = null;
        c.tabsView = null;
        c.blur3_onFragmentGlassCaptured();
        check(c.sourceUpdates == 3);
        c.iBlur3SourceTabGlass = null;
        c.blur3_onFragmentGlassCaptured();
        check(c.sourceUpdates == 3);
        Build.VERSION.SDK_INT = 24;
        c.blur3_onFragmentGlassCaptured();
        check(c.sourceUpdates == 3);
        System.out.println("PASS: callback invalidates both capture nodes and clears the cached panel before redraw");
    }
METHOD
}
""".replace("METHOD", method)
home = os.environ.get("JAVA_HOME")
javac = str(Path(home) / "bin/javac") if home else shutil.which("javac")
runtime = str(Path(home) / "bin/java") if home else shutil.which("java")
with tempfile.TemporaryDirectory(prefix="tabs-capture-") as tmp:
    path = Path(tmp) / "Check.java"
    path.write_text(java)
    subprocess.run([javac, str(path)], check=True)
    subprocess.run([runtime, "-cp", tmp, "Check"], check=True)

profile = (root / "TMessagesProj/src/main/java/org/telegram/ui/ProfileActivity.java").read_text()
assert "glass.setCapture(iBlur3Capture);" in profile
assert "return getBaseSimpleGlass().getGlassSource();" in profile
assert "return prepareTabFragment(new ProfileActivity(args));" in source
assert source.index("tabsCapturePosition.offset(-fragmentPosition.left") < source.index("tabsCapturePosition.intersect(0, 0")
assert "fragment.setParentGlass(tabsCapturePosition, onFragmentGlassCaptured);" in source
settings = (root / "TMessagesProj/src/main/java/org/telegram/ui/SettingsActivity.java").read_text()
assert "public IBlur3Capture getTabGlassCapture()" in profile and "return iBlur3Capture;" in profile
assert "public IBlur3Capture getTabGlassCapture()" in settings and "return getBaseSimpleGlass().getCapture();" in settings
assert "capture.capture(canvas, captureInPage);" in source
assert "setLiquidGlassMaterial(LiquidGlassEffect.Material.CLEAR)" in source
layout = (root / "TMessagesProj/src/main/java/org/telegram/ui/MainTabsLayout.java").read_text()
lens = (root / "TMessagesProj/src/main/java/org/telegram/ui/Components/glass/TabCapsuleLens.java").read_text()
assert "capsuleLens.draw(" in layout and "panel.drawBackdrop(" in lens
assert "panel.draw(" not in lens
print("PASS: settings and profile share the live scene for the panel and lifted capsule")
