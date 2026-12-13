"""Exercise production bitmap/render-node routing and capture cache invalidation with fakes."""
from pathlib import Path
import shutil
import subprocess
import tempfile

root = Path(__file__).resolve().parents[1]
text = (root / "TMessagesProj/src/main/java/org/telegram/ui/Components/blur3/drawable/BlurredBackgroundDrawable.java").read_text()
start = text.index("    public BlurredBackgroundDrawable setRadius(float radius)")
radii = text[start:text.index("    public BlurredBackgroundDrawable setThickness", start)]
radii = radii.replace("BlurredBackgroundDrawable", "Check")
start = text.index("    private Impl resolveImpl() {")
end = text.index("    /** The implementation drawing", start)
routing = text[start:end]
start = text.index("        private void syncBitmapSource() {")
end = text.index("        /** How much the lens", start)
cache = text[start:end]
assert "syncBitmapSource();\n            if (!hasDisplayList() || invalidated)" in text
start = text.index("        boolean hasDisplayList() {", end)
cache += text[start:text.index("\n        }", start) + len("\n        }")]
bitmap = (root / "TMessagesProj/src/main/java/org/telegram/utils/glass/source/GlassSourceBitmap.java").read_text()
start = bitmap.index("    public Canvas beginRecording(int width, int height, float scale)")
record = bitmap[start:bitmap.index("    public void endRecording()", start)]
java = r'''
import java.util.Arrays;

public class Check {
 static class Props {
   float[] radii = new float[8], shaderRadii = new float[8];
   void build() {}
 }
 final Props boundProps = new Props();
 void onBoundPropsChanged() {}
RADII
 static class Build {static class VERSION {static int SDK_INT=36;}static class VERSION_CODES {static final int Q=29;}}
 interface GlassSource {}
 static class GlassSourceColor implements GlassSource {}
 static class GlassSourceBitmap implements GlassSource {Bitmap b;Matrix m=new Matrix();Bitmap getBitmap(){return b;}Matrix getMatrix(){return m;}}
 static class Bitmap {
  enum Config { ARGB_8888 }
  int gen=1,w,h;boolean recycled;
  int getWidth(){return w;}int getHeight(){return h;}
  int getGenerationId(){return gen;}boolean isRecycled(){return recycled;}
  static Bitmap createBitmap(int w,int h,Config config){Bitmap bitmap=new Bitmap();bitmap.w=w;bitmap.h=h;return bitmap;}
  void eraseColor(int color){}
 }
 static class Canvas {
  float scaleX, scaleY;
  Canvas(Bitmap bitmap){}
  void scale(float x, float y){scaleX=x;scaleY=y;}
 }
 Bitmap bitmapInternal;
RECORD
 static class Matrix {int value;void set(Matrix m){value=m.value;}public boolean equals(Object o){return o instanceof Matrix&&value==((Matrix)o).value;}}
 static class Color {static int alpha(int c){return c>>>24;}}
 static class BlurredBackgroundDrawableViewFactory {interface DrawableOwner extends GlassSource {}}
 static class Impl {boolean liquid;void setLiquidGlassEnabled(boolean v){liquid=v;}void discard(){}}
 static class ImplColor extends Impl {}
 static class ImplBitmap extends Impl {}
 GlassSource source,resolvedFor;boolean resolvedOpaque,implInvalidated=true,liquid=true;int backgroundColor=0x44000000;
 Impl impl,renderNodeImpl;ImplColor colorImpl=new ImplColor();ImplBitmap bitmapImpl=new ImplBitmap();
 Impl createRenderNodeImpl(){return new Impl();}void invalidateDisplayList(){}
 GlassSource getUnwrappedSource(){return source;}GlassSource pickSource(){return source;}
 boolean isLiquidGlassEffectEnabled(){return liquid;}
 Impl directImpl(GlassSource s){return s instanceof GlassSourceColor?colorImpl:bitmapImpl;}
 Bitmap recordedBitmap;int recordedBitmapGeneration;Matrix recordedBitmapMatrix=new Matrix();boolean invalidated;
 static class Node {
  boolean recorded = true;
  boolean hasDisplayList() { return recorded; }
 }
 final Node renderNode = new Node(), renderNodeFill = new Node();
ROUTING
CACHE
 static int checks;static void check(boolean b){if(!b)throw new AssertionError("check "+checks);checks++;}
 public static void main(String[] args){
  Check c=new Check();GlassSourceBitmap s=new GlassSourceBitmap();s.b=new Bitmap();c.source=s;
  check(c.hasDisplayList());
  c.renderNodeFill.recorded = false;
  check(!c.hasDisplayList());
  c.renderNodeFill.recorded = true;
  c.renderNode.recorded = false;
  check(!c.hasDisplayList());
  check(c.resolveImpl()==c.renderNodeImpl&&c.renderNodeImpl.liquid);
  c.liquid=false;c.implInvalidated=true;check(c.resolveImpl()==c.bitmapImpl&&!c.renderNodeImpl.liquid);
  c.liquid=true;c.implInvalidated=true;Build.VERSION.SDK_INT=32;check(c.resolveImpl()==c.bitmapImpl);
  Build.VERSION.SDK_INT=36;c.source=new GlassSourceColor();c.implInvalidated=true;check(c.resolveImpl()==c.colorImpl);
  c.source=s;c.syncBitmapSource();check(c.invalidated);c.invalidated=false;
  c.syncBitmapSource();check(!c.invalidated);s.b.gen++;c.syncBitmapSource();check(c.invalidated);c.invalidated=false;
  s.m.value++;c.syncBitmapSource();check(c.invalidated);c.invalidated=false;
  s.b=new Bitmap();c.syncBitmapSource();check(c.invalidated);c.invalidated=false;
  s.b.recycled=true;c.syncBitmapSource();check(c.invalidated);c.invalidated=false;
  s.b=null;c.syncBitmapSource();check(c.invalidated);c.invalidated=false;
  c.syncBitmapSource();check(!c.invalidated);
  c.setRadius(12, 23, 21, 14);
  check(Arrays.equals(c.boundProps.radii, c.boundProps.shaderRadii));
  check(Arrays.equals(c.boundProps.shaderRadii, new float[]{12, 12, 23, 23, 21, 21, 14, 14}));
  c.setRadius(12, 23, 21, 14, true);
  check(Arrays.equals(c.boundProps.radii, new float[]{12, 12, 23, 23, 0, 0, 0, 0}));
  check(Arrays.equals(c.boundProps.shaderRadii, new float[]{12, 12, 23, 23, 21, 21, 14, 14}));
  Canvas menu = c.beginRecording(120, 40, 2f);
  check(menu.scaleX == 0.5f && menu.scaleY == 0.5f);
  Bitmap crop=c.bitmapInternal;
  check(crop.w==60 && crop.h==20);
  c.beginRecording(120, 40, 2f);
  check(c.bitmapInternal==crop);
  c.beginRecording(100, 40, 2f);
  check(c.bitmapInternal!=crop && c.bitmapInternal.w==50);
  Canvas odd = c.beginRecording(123, 51, 8f);
  check(Math.abs(odd.scaleX * 123 - c.bitmapInternal.w) < 0.001f);
  check(Math.abs(odd.scaleY * 51 - c.bitmapInternal.h) < 0.001f);
  System.out.println("PASS: "+checks+" bitmap glass routing/cache checks; fallback, new/reused/recycled capture, transform, body and shader corners");
 }
}
'''.replace("RADII", radii).replace("ROUTING", routing).replace("CACHE", cache).replace("RECORD", record)
chat = (root / "TMessagesProj/src/main/java/org/telegram/ui/ChatActivity.java").read_text()
start = chat.index("final boolean glassMenu = GlassMenuHelper.isEnabled")
end = chat.index("            return true;", chat.index("Runnable showMenu =", start))
menu = chat[start:end]
assert "messageMenuFactory.setSourceRootView(viewPositionWatcher, contentView)" in menu
assert menu.index("messageMenuFactory.setLiquidGlassEffectAllowed(true)") < menu.index("GlassMenuHelper.applyToPopup(messageMenuFactory")
assert "reactionsLayout.setBackgroundFactory(messageMenuFactory" in menu
assert "updateScrimSourceBitmap()" not in menu and "popupLayout.setBackground(" not in menu
assert menu.index("captureMessageMenuBackdrop(menuBackdrop)") < menu.index("messageMenu.showAtLocation") < menu.index("dimBehindView(v, true)")

with tempfile.TemporaryDirectory(prefix="bitmap-glass-") as tmp:
    file = Path(tmp) / "Check.java"
    file.write_text(java)
    subprocess.run([shutil.which("javac"), "-d", tmp, str(file)], check=True)
    subprocess.run([shutil.which("java"), "-cp", tmp, "Check"], check=True)
