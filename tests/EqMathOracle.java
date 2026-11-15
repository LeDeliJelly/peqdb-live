package app.peqdblive;
import java.util.*;
public final class EqMathOracle {
    public static void main(String[] args) {
        Random random=new Random(53125);
        String[] types={"PK","LSC","HSC"};
        for(int i=0;i<600;i++){
            String type=types[i%3];double f=20*Math.pow(1000,random.nextDouble()),g=-16+32*random.nextDouble(),q=.1+8*random.nextDouble();
            EqMath.Filter filter=new EqMath.Filter(type,f,g,q);
            double[] c=filter.coefficients(48000);
            System.out.print(type+","+f+","+g+","+q);for(double v:c)System.out.print(","+v);System.out.println();
        }
        for(String type:types){
            EqMath.Filter identity=new EqMath.Filter(type,1000,0,.707);
            for(double f:new double[]{20,50,1000,10000,20000})if(Math.abs(EqMath.response(Arrays.asList(identity),f,48000))>1e-7)throw new AssertionError("Identity changes sound");
        }
        try{new EqMath.Filter("PK",1000,Double.NaN,1);throw new AssertionError("NaN accepted");}catch(IllegalArgumentException expected){}
        try{new EqMath.Filter("LP",1000,2,1);throw new AssertionError("Unsupported filter accepted");}catch(IllegalArgumentException expected){}
    }
}
