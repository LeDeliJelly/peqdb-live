package app.peqdblive;
import android.content.*;
import android.media.audiofx.*;
import android.media.session.*;
import android.os.*;
import java.io.*;
import java.util.*;
import org.json.*;

/** ADB-only test harness: spectral measurements, no PCM recording. Not an exported component. */
public final class AudioProbe {
    public static void main(String[] args)throws Exception {
        Looper.prepareMainLooper();
        if(args[0].equals("rate")){System.out.println("NATIVE_MUSIC_RATE="+android.media.AudioTrack.getNativeOutputSampleRate(3));return;}
        if(args[0].equals("spotify")) {
            // app_process does not run the app bind step that initializes media's service registerer.
            Class<?> msm=Class.forName("android.media.MediaServiceManager");
            Class.forName("android.media.MediaFrameworkPlatformInitializer")
                .getMethod("setMediaServiceManager",msm).invoke(null,msm.getConstructor().newInstance());
            Class<?> cls=Class.forName("android.app.ActivityThread");
            Object at=cls.getMethod("systemMain").invoke(null);
            Context ctx=(Context)cls.getMethod("getSystemContext").invoke(at);
            MediaSessionManager mgr=(MediaSessionManager)ctx.getSystemService(Context.MEDIA_SESSION_SERVICE);
            for(MediaController c:mgr.getActiveSessions(null))if(c.getPackageName().equals("com.spotify.music")) {
                if(args.length>1)c.getTransportControls().seekTo(Long.parseLong(args[1]));
                if(args.length>2&&args[2].equals("play"))c.getTransportControls().play();
                Thread.sleep(700);
                PlaybackState s=c.getPlaybackState();System.out.println("SPOTIFY state="+s.getState()+" position="+s.getPosition());return;
            }
            throw new IllegalStateException("Spotify has no active media session");
        }
        int session=Integer.parseInt(args[1]),seconds=Integer.parseInt(args[3]);
        Visualizer v=new Visualizer(session);
        v.setCaptureSize(Visualizer.getCaptureSizeRange()[1]);v.setScalingMode(Visualizer.SCALING_MODE_AS_PLAYED);
        v.setMeasurementMode(Visualizer.MEASUREMENT_MODE_PEAK_RMS);v.setEnabled(true);
        int size=v.getCaptureSize();byte[] fft=new byte[size];double[] power=new double[size/2];
        int count=0,errors=0;double peak=0,rms=0;
        Visualizer.MeasurementPeakRms measured=new Visualizer.MeasurementPeakRms();
        for(int n=0;n<seconds*10;n++) {
            if(v.getFft(fft)==Visualizer.SUCCESS){
                for(int k=1;k<size/2;k++){double re=fft[2*k],im=fft[2*k+1];power[k]+=re*re+im*im;}count++;
            }else errors++;
            v.getMeasurementPeakRms(measured);peak+=measured.mPeak;rms+=measured.mRms;Thread.sleep(100);
        }
        JSONObject o=new JSONObject();o.put("session",session);o.put("captureSize",size);o.put("samplingRateMilliHz",v.getSamplingRate());
        o.put("samples",count);o.put("errors",errors);o.put("peakMilliBel",peak/(seconds*10));o.put("rmsMilliBel",rms/(seconds*10));
        JSONArray a=new JSONArray();for(double p:power)a.put(p/Math.max(1,count));o.put("fftPower",a);
        v.release();
        try(FileOutputStream out=new FileOutputStream(args[2])){out.write(o.toString().getBytes("UTF-8"));}
        System.out.println("METER session="+session+" rate="+o.get("samplingRateMilliHz")+" nonzero="+Arrays.stream(power).filter(p->p>0).count()+" peak="+o.get("peakMilliBel")+" rms="+o.get("rmsMilliBel"));
    }
}
