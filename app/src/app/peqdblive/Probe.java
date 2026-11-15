package app.peqdblive;
import android.media.audiofx.*;
public class Probe {
    public static void main(String[] args) throws Exception {
        for(AudioEffect.Descriptor d:AudioEffect.queryEffects())
            System.out.println("EFFECT "+d.name+" "+d.type+" "+d.uuid+" "+d.connectMode);
        DynamicsProcessing.Config.Builder b=new DynamicsProcessing.Config.Builder(0,2,true,128,false,0,false,0,false);
        b.setPreferredFrameDuration(85.33333f);
        DynamicsProcessing d=new DynamicsProcessing(0,Integer.parseInt(args.length>0?args[0]:"0"),b.build());
        System.out.println("DP id="+d.getId()+" control="+d.hasControl()+" channels="+d.getChannelCount()+" bands="+d.getPreEqByChannelIndex(0).getBandCount());
        System.out.println(d.getConfig());
        d.release();
    }
}
