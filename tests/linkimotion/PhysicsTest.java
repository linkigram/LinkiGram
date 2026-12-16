package app.exteraless.motion;

public final class PhysicsTest {
    public static void main(String[] args) {
        for (int hz : new int[]{60,90,120}) {
            for (float k : new float[]{180,380,500,640,950,3078}) {
                for (float damping : new float[]{.6f,.71f,.94f,.98f}) {
                    Physics spring = new Physics();
                    spring.target = 1;
                    spring.velocity = 2;
                    spring.step(1f/hz,k,damping,.001f);
                    float v = spring.velocity, x = spring.x;
                    spring.target = 0;
                    assert spring.velocity == v && spring.x == x && x > 0;
                    for (int i=0;i<2*hz;i++) spring.step(1f/hz,k,damping,.001f);
                    assert spring.x == 0 && spring.velocity == 0;
                    for (int i=0;i<=hz;i++) {
                        float y = Physics.response(i/(float)hz,damping,0);
                        assert Float.isFinite(y) && y >= 0 && y <= 1.1;
                    }
                    spring.snap(.5f);
                    assert !spring.step(1,k,damping,.001f);
                }
            }
        }
        assert Physics.returnToStart(850,1000,-2200,100,1500);
        assert !Physics.returnToStart(25,1000,2200,0,1500);
        assert Physics.returnToStart(80,1000,0,2300,1500);
        assert !Physics.returnToStart(320,1000,0,0,1500);
        assert Physics.clamp(-1,0,13) == 0;
        assert Physics.clamp(Integer.MAX_VALUE,0,13) == 13;
        assert Physics.clamp(82,60,98) == 82;
        for (int i=0;i<Contours.COUNT;i++) {
            float[] a = Contours.points(i);
            assert a == Contours.points(i);
            assert a.length == Contours.N*2;
            for (int j=0;j<Contours.COUNT;j++) {
                float[] b = Contours.points(j);
                for (int step=0;step<=10;step++) {
                    double area = 0;
                    float t = step*.1f;
                    for (int n=0;n<a.length;n+=2) {
                        int m = (n+2)%a.length;
                        float x = a[n]+t*(b[n]-a[n]), y = a[n+1]+t*(b[n+1]-a[n+1]);
                        assert Math.abs(x) <= 1.001 && Math.abs(y) <= 1.001 : i+"/"+j+" "+x+" "+y;
                        area += x*(a[m+1]+t*(b[m+1]-a[m+1]))-y*(a[m]+t*(b[m]-a[m]));
                    }
                    assert area > 2 && area < 8.01 : area;
                }
            }
        }
        System.out.println("OK: 72 spring configurations, gesture reversal, limits, 196 contour pairs");
    }
}
