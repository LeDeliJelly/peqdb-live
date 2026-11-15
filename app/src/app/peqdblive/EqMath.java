package app.peqdblive;

import java.util.*;

/** RBJ coefficients matching PEQDB hS/gS/_S, including shelf Q (not slope). */
public final class EqMath {
    public static final class Filter {
        public final String type;
        public final double f0, gain, q;
        public Filter(String type, double f0, double gain, double q) {
            if (!Arrays.asList("PK","LSC","HSC").contains(type) || !Double.isFinite(f0)
                    || !Double.isFinite(gain) || !Double.isFinite(q) || f0 < 5 || f0 >= 24000
                    || gain < -60 || gain > 30 || q < .05 || q > 100)
                throw new IllegalArgumentException("Unsupported or invalid PEQ filter");
            this.type=type; this.f0=f0; this.gain=gain; this.q=q;
        }
        public double[] coefficients(double rate) {
            double A=Math.pow(10,gain/40), w=2*Math.PI*f0/rate, c=Math.cos(w);
            double alpha=Math.sin(w)/(2*q), beta=2*Math.sqrt(A)*alpha;
            double b0,b1,b2,a0,a1,a2;
            switch(type) {
                case "LSC":
                    b0=A*((A+1)-(A-1)*c+beta); b1=2*A*((A-1)-(A+1)*c); b2=A*((A+1)-(A-1)*c-beta);
                    a0=(A+1)+(A-1)*c+beta; a1=-2*((A-1)+(A+1)*c); a2=(A+1)+(A-1)*c-beta; break;
                case "HSC":
                    b0=A*((A+1)+(A-1)*c+beta); b1=-2*A*((A-1)+(A+1)*c); b2=A*((A+1)+(A-1)*c-beta);
                    a0=(A+1)-(A-1)*c+beta; a1=2*((A-1)-(A+1)*c); a2=(A+1)-(A-1)*c-beta; break;
                default:
                    b0=1+alpha*A; b1=-2*c; b2=1-alpha*A; a0=1+alpha/A; a1=-2*c; a2=1-alpha/A;
            }
            return new double[]{b0/a0,b1/a0,b2/a0,a1/a0,a2/a0};
        }
    }
    public static double response(List<Filter> filters,double f,double rate) {
        double sum=0, w=2*Math.PI*f/rate, c=Math.cos(w),s=Math.sin(w),c2=Math.cos(2*w),s2=Math.sin(2*w);
        for(Filter filter:filters) {
            double[] a=filter.coefficients(rate);
            double nr=a[0]+a[1]*c+a[2]*c2,ni=-a[1]*s-a[2]*s2,dr=1+a[3]*c+a[4]*c2,di=-a[3]*s-a[4]*s2;
            sum+=10*Math.log10(Math.max(1e-30,(nr*nr+ni*ni)/(dr*dr+di*di)));
        }
        return sum;
    }
    public static double headroom(List<Filter> filters) {
        double peak=0;
        for(int k=0;k<=4096;k++) peak=Math.max(peak,response(filters,5*Math.pow(23990.0/5,k/4096.0),48000));
        return -peak-.7;
    }
}
