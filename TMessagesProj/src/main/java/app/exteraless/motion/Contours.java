package app.exteraless.motion;

/** Normalized clockwise contours. Indices 0..9 retain the MargyAvatars order. */
final class Contours {
    static final int COUNT = 14, N = 240;
    private static final float[][] contours = new float[COUNT][];

    static float[] points(int shape) {
        if (contours[shape] != null) return contours[shape];
        float[] p = new float[N*2];
        for (int i = 0; i < N; i++) {
            double a = 2 * Math.PI * i / N, x = Math.sin(a), y = -Math.cos(a);
            double ax = Math.abs(x), ay = Math.abs(y), r = 1;
            switch (shape) {
                case 1:
                    if (Math.min(ax,ay) / Math.max(ax,ay) > .56) {
                        double b = .56 * (ax + ay);
                        r = b + Math.sqrt(b*b - 2*.56*.56 + .44*.44);
                        break;
                    }
                    // Straight sides
                case 2: r = 1 / Math.max(ax,ay); break;
                case 3: r = .92 + .08 * Math.cos(9*a); break;
                case 4: r = .84 - .16 * Math.cos(4*a); break;
                case 5: r = .90 + .10 * Math.cos(12*a); break;
                case 6: r = .87 + .13 * Math.cos(8*a); break;
                case 7: r = sided(5,a); break;
                case 8: r = sided(6,a); break;
                case 9:
                    x = x*x*x;
                    y = -(13*Math.cos(a)-5*Math.cos(2*a)-2*Math.cos(3*a)-Math.cos(4*a)+2.5)/14.5;
                    break;
                case 10: r = Math.pow(x*x*x*x+y*y*y*y,-.25); break;
                case 11: r = sided(8,a); break;
                case 12: r = 1/(ax+ay); break;
                case 13:
                    double d = Math.abs(a % (Math.PI*.4)-Math.PI*.2);
                    d = Math.PI*.2-d;
                    r = 1/(Math.cos(d)+1.72*Math.sin(d)); break;
            }
            p[2*i] = (float)(x*r);
            p[2*i+1] = (float)(y*r);
        }
        return contours[shape] = p;
    }
    private static float sided(int sides, double around) {
        double slice = 2 * Math.PI / sides;
        double within = around % slice;
        if (within < 0) {
            within += slice;
        }
        double flat = Math.cos(Math.PI / sides) / Math.cos(within - slice / 2);
        double cap = 0.93;
        double sharp = 36.0;
        double soft = -Math.log(Math.exp(-sharp * flat) + Math.exp(-sharp * cap)) / sharp;
        return (float) (soft / cap);
    }

}
