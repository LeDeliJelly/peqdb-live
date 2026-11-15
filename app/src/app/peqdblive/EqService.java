package app.peqdblive;

import android.app.*;
import android.content.*;
import android.media.*;
import android.media.audiofx.*;
import android.os.*;
import android.util.Log;
import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;
import java.util.regex.*;

/** Platform effects, never playback capture or microphone audio. */
public class EqService extends Service {
    static volatile EqService instance;
    static volatile String status="Starting audio service…",route="Checking output…",routeKey="",label="Choose your headphones in PEQDB";
    static volatile int correctionCount=0,preferenceCount=0,updates=0;
    static volatile double preamp=0;
    static volatile int outputRate=48000,fftSize=4096;
    static volatile boolean enabled=true,correctionOn=true,preferenceOn=true;
    static volatile boolean outputEnabled=true;
    static volatile String activeSavedId="",activeSavedName="";
    static final int BANDS=128;
    Handler worker; HandlerThread thread;
    DynamicsProcessing global;
    Map<Integer,DynamicsProcessing> sessions=new HashMap<>();
    Map<Integer,Long> lastSeen=new HashMap<>();
    List<EqMath.Filter> correction=new ArrayList<>(),preference=new ArrayList<>(),finalized=new ArrayList<>();
    String latest="";volatile String lastJson="";boolean scheduled=false,sessionMode=false,siteEnabled=true;
    String notificationSignature="";
    AudioManager audio;
    AudioDeviceCallback deviceCallback;
    AudioManager.AudioPlaybackCallback playbackCallback;
    public static void submit(Context c,String payload) {
        EqService s=instance;
        if(s==null) {c.startForegroundService(new Intent(c,EqService.class).setAction("apply").putExtra("json",payload));return;}
        synchronized(s) {
            s.latest=payload;
            if(!s.scheduled){s.scheduled=true;s.worker.postDelayed(s.consume,60);}
        }
    }
    final Runnable consume=()->{
        String value;
        synchronized(this){value=latest;scheduled=false;}
        try {
            JSONObject o=new JSONObject(value);
            if(o.has("routeKey")&&!routeKey.equals(o.getString("routeKey")))throw new IllegalStateException("Audio output changed; reopen headphone selection");
            correction=parse(o.optJSONArray("correction")); preference=parse(o.optJSONArray("preference"));
            finalized=parse(o.optJSONArray("finalizedFilters"));siteEnabled=o.optBoolean("siteEnabled",true);
            activeSavedId=o.optString("savedId","");activeSavedName=o.optString("savedName","");
            if(getSharedPreferences("libraryDeleted",0).getBoolean(activeSavedId,false)){activeSavedId=activeSavedName="";o.remove("savedId");o.remove("savedName");value=o.toString();}
            label=o.optString("headphone",label);lastJson=value;
            o.put("correctionOn",correctionOn);o.put("preferenceOn",preferenceOn);lastJson=o.toString();
            correctionCount=correction.size();preferenceCount=preference.size();
            apply();worker.removeCallbacks(this.save);worker.postDelayed(this.save,600);
        }catch(Exception ex){error("Filter rejected",ex);}
    };
    final Runnable save=()->{
        if(!routeKey.isEmpty()&&!lastJson.isEmpty()) getSharedPreferences("profiles",0).edit().putString(routeKey,lastJson).apply();
    };
    static List<EqMath.Filter> parse(JSONArray a)throws JSONException {
        List<EqMath.Filter> list=new ArrayList<>();
        if(a==null)return list;
        if(a.length()>64)throw new IllegalArgumentException("Too many filters");
        for(int k=0;k<a.length();k++) {
            JSONObject f=a.getJSONObject(k);
            list.add(new EqMath.Filter(f.getString("type"),f.getDouble("f0"),f.getDouble("gain"),f.getDouble("Q")));
        }
        return list;
    }
    @Override public void onCreate() {
        super.onCreate();instance=this;
        SharedPreferences settings=getSharedPreferences("settings",0);
        enabled=settings.getBoolean("enabled",true);correctionOn=settings.getBoolean("correction",true);preferenceOn=settings.getBoolean("preference",true);
        sessionMode=settings.getBoolean("sessions",true);
        NotificationManager nm=getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel("eq","Live equalizer",NotificationManager.IMPORTANCE_LOW));
        startForeground(1,notification());
        thread=new HandlerThread("PEQDB audio");thread.start();worker=new Handler(thread.getLooper());
        audio=getSystemService(AudioManager.class);
        deviceCallback=new AudioDeviceCallback(){
            @Override public void onAudioDevicesAdded(AudioDeviceInfo[] d){worker.post(()->checkRoute(null));}
            @Override public void onAudioDevicesRemoved(AudioDeviceInfo[] d){worker.post(()->checkRoute(null));}
        };
        audio.registerAudioDeviceCallback(deviceCallback,worker);
        playbackCallback=new AudioManager.AudioPlaybackCallback(){@Override public void onPlaybackConfigChanged(List<AudioPlaybackConfiguration> configs){worker.removeCallbacks(poll);worker.postDelayed(poll,150);}};
        audio.registerAudioPlaybackCallback(playbackCallback,worker);
        worker.post(()->{
            try {if(!sessionMode)global=create(0);status="DSP ready; waiting for headphone selection";}
            catch(Exception e){sessionMode=true;error("Global DSP unavailable; using media sessions",e);}
            checkRoute(null);worker.post(poll);
        });
    }
    DynamicsProcessing create(int session) {
        DynamicsProcessing.Config.Builder b=new DynamicsProcessing.Config.Builder(0,2,true,BANDS,false,0,false,0,false);
        b.setPreferredFrameDuration(85.33333f);
        DynamicsProcessing.Eq eq=new DynamicsProcessing.Eq(true,true,BANDS);
        int rate=AudioTrack.getNativeOutputSampleRate(AudioManager.STREAM_MUSIC);
        for(int k=0;k<BANDS;k++)eq.setBand(k,new DynamicsProcessing.EqBand(true,cutoff(k,rate),0));
        b.setPreEqAllChannelsTo(eq);
        DynamicsProcessing d=new DynamicsProcessing(0,session,b.build());
        d.setEnabled(false);
        d.setControlStatusListener((effect,control)->{if(!control)status="DSP control lost: another equalizer is active";});
        Log.i("PEQDB","Created DP session="+session+" id="+d.getId()+" bands="+BANDS+" channels="+d.getChannelCount());
        return d;
    }
    static float cutoff(int k,int rate){double top=Math.min(24000,rate/2.0);return k==BANDS-1?(float)top:(float)(20*Math.pow(top/20,(k+1)/(double)BANDS));}
    List<EqMath.Filter> effective() {
        if(!siteEnabled)return new ArrayList<>();
        if(correctionOn&&preferenceOn&&!finalized.isEmpty())return new ArrayList<>(finalized);
        List<EqMath.Filter> all=new ArrayList<>();
        if(correctionOn)all.addAll(correction);if(preferenceOn)all.addAll(preference);return all;
    }
    void update(DynamicsProcessing d,List<EqMath.Filter> all,double headroom) {
        if(!d.hasControl())throw new IllegalStateException("Another equalizer owns the DSP");
        if(!enabled||!outputEnabled||all.isEmpty()||routeKey.isEmpty()){d.setEnabled(false);return;}
        // AOSP maps each upper cutoff to a rounded FFT bin; sample the represented bin range.
        DynamicsProcessing.Eq eq=new DynamicsProcessing.Eq(true,true,BANDS);
        int first=0;
        for(int k=0;k<BANDS;k++) {
            float upper=cutoff(k,outputRate);int last=(int)(.5+upper*fftSize/outputRate);
            double f=Math.min(Math.min(23990,outputRate/2.0-.1),Math.max(5,(first+Math.max(first,last))*.5*outputRate/fftSize));
            float gain=(float)EqMath.response(all,f,48000);
            if(gain < -60 || gain > 30)throw new IllegalArgumentException("Curve exceeds platform DSP gain range");
            eq.setBand(k,new DynamicsProcessing.EqBand(true,upper,gain));first=last+1;
        }
        d.setInputGainAllChannelsTo((float)headroom);
        d.setPreEqAllChannelsTo(eq);d.setEnabled(true);
    }
    void apply() {
        try {
            int rate=AudioTrack.getNativeOutputSampleRate(AudioManager.STREAM_MUSIC);
            if(rate<8000||rate>192000)throw new IllegalStateException("Unknown audio output sample rate "+rate);
            outputRate=rate;int frames=(int)Math.ceil(rate*85.33333/1000);
            fftSize=Math.max(16,Math.min(16384,Integer.highestOneBit(frames-1)<<1));
            List<EqMath.Filter> all=effective();preamp=all.isEmpty()?0:EqMath.headroom(all);
            if(global!=null&&!sessionMode)update(global,all,preamp);
            if(sessionMode)for(DynamicsProcessing d:sessions.values())update(d,all,preamp);
            updates++;
            status=!enabled?"Paused":!outputEnabled?"Off for this output":routeKey.isEmpty()?"Connect an audio output":all.isEmpty()?(correctionCount+preferenceCount>0?"EQ components bypassed":"Choose headphones and open Neural Circle"):
                sessionMode&&sessions.isEmpty()?"Waiting for a media playback session":
                (sessionMode?"Media session DSP":"Global DSP")+" • "+correctionCount+" correction + "+preferenceCount+" preference filters";
            Log.i("PEQDB","APPLIED update="+updates+" corr="+correction.size()+" pref="+preference.size()+" headroom="+preamp+" route="+route+" enabled="+enabled);
            writeState();
            updateNotification();
        }catch(Exception ex){error("DSP update failed",ex);}
    }
    void error(String message,Exception ex){status=message+": "+ex.getMessage();Log.e("PEQDB",message,ex);writeState();}
    void writeState(){
        try {
            JSONObject o=new JSONObject();o.put("status",status);o.put("route",route);o.put("routeKey",routeKey);o.put("headphone",label);
            o.put("correctionCount",correctionCount);o.put("preferenceCount",preferenceCount);o.put("updates",updates);o.put("preampDb",preamp);
            o.put("enabled",enabled);o.put("correctionOn",correctionOn);o.put("preferenceOn",preferenceOn);
            o.put("outputEnabled",outputEnabled);o.put("activeSavedId",activeSavedId);o.put("activeSavedName",activeSavedName);o.put("finalizedFilterCount",finalized.size());
            o.put("outputSampleRate",outputRate);o.put("fftSize",fftSize);o.put("fftWindowMs",1000.0*fftSize/outputRate);
            o.put("engine","Android DynamicsProcessing, 128 bands, 85.333ms frame, approximate magnitude response");
            o.put("mode",sessionMode?"sessions":"global");o.put("globalEffectId",global==null?-1:global.getId());
            JSONArray active=new JSONArray();for(int id:sessions.keySet())active.put(id);o.put("effectSessions",active);
            o.put("globalEnabled",global!=null&&global.getEnabled());o.put("globalControl",global!=null&&global.hasControl());
            o.put("filters",lastJson.isEmpty()?new JSONObject():new JSONObject(lastJson));
            EqLibrary.atomic(new File(getFilesDir(),"state.json"),o.toString(2));
        }catch(Exception ex){Log.w("PEQDB","Cannot write diagnostic state",ex);}
    }
    void checkRoute(String dump) {
        AudioDeviceInfo selected=null;
        Set<Integer> active=new HashSet<>();
        if(dump!=null) {
            Matcher m=Pattern.compile("AudioPlaybackConfiguration[^\\n]*deviceIds:\\[([0-9, ]+)\\][^\\n]*state:started[^\\n]*USAGE_MEDIA").matcher(dump);
            while(m.find())for(String id:m.group(1).split(","))active.add(Integer.parseInt(id.trim()));
        }
        for(AudioDeviceInfo d:audio.getDevices(AudioManager.GET_DEVICES_OUTPUTS)) {
            int t=d.getType();boolean valid=t==8||t==22||t==26||t==27||t==3||t==4||t==11||t==2;
            if(!valid)continue;
            if(selected==null||active.contains(d.getId())||(selected.getType()==2&&t!=2&&!active.contains(selected.getId())))selected=d;
            if(active.contains(d.getId()))break;
        }
        String key=selected==null?"":selected.getType()==2?"SPEAKER:built-in":(selected.getType()==8||selected.getType()==26||selected.getType()==27?"BT:":"WIRED:")+selected.getProductName();
        route=selected==null?"No audio output":selected.getType()==2?"Phone speaker":selected.getProductName()+" • "+(selected.getType()==8?"Bluetooth A2DP":selected.getType()==26||selected.getType()==27?"Bluetooth LE Audio":"USB / wired");
        if(!key.equals(routeKey)){
            save.run();routeKey=key;
            try{OutputRules.remember(this,key,route);outputEnabled=OutputRules.get(this,key).optBoolean("enabled",true);}catch(Exception e){error("Output rule error",e);outputEnabled=false;}
            String stored=getSharedPreferences("profiles",0).getString(key,"");
            correction.clear();preference.clear();finalized.clear();correctionCount=preferenceCount=0;lastJson="";label="Choose headphones for this output";activeSavedId=activeSavedName="";siteEnabled=true;
            try{
                String id=OutputRules.get(this,key).optString("presetId","");
                if(!id.isEmpty()){stored=EqLibrary.materialize(EqLibrary.get(this,id),key,false).toString();}
            }catch(Exception e){error("Saved output EQ unavailable; using last setting",e);}
            if(!stored.isEmpty()){
                try{JSONObject old=new JSONObject(stored);old.put("routeKey",key);restoreComponents(old);latest=old.toString();consume.run();}
                catch(JSONException ex){error("Saved profile is invalid",ex);}
            }else apply();
            Log.i("PEQDB","ROUTE "+route);
        }
    }
    final Runnable poll=new Runnable(){public void run(){
        worker.removeCallbacks(this);
        try {
            if(!audio.isMusicActive()){
                checkRoute(null);
                for(int id:new HashSet<>(sessions.keySet()))if(SystemClock.elapsedRealtime()-lastSeen.getOrDefault(id,0L)>60000){sessions.remove(id).release();lastSeen.remove(id);}
                worker.postDelayed(this,30000);return;
            }
            if(checkSelfPermission("android.permission.DUMP")==0) {
                java.lang.Process p=new ProcessBuilder("/system/bin/dumpsys","audio").redirectErrorStream(true).start();
                ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] buf=new byte[8192];int n;
                while((n=p.getInputStream().read(buf))>0&&out.size()<800000)out.write(buf,0,n);
                String dump=new String(out.toByteArray(),StandardCharsets.UTF_8);checkRoute(dump);
                if(outputRate!=AudioTrack.getNativeOutputSampleRate(AudioManager.STREAM_MUSIC))apply();
                if(sessionMode){
                    Set<Integer> found=new HashSet<>();
                    Matcher m=Pattern.compile("AudioPlaybackConfiguration[^\\n]*state:started[^\\n]*USAGE_MEDIA[^\\n]*sessionId:(\\d+)").matcher(dump);
                    while(m.find()){int id=Integer.parseInt(m.group(1));if(id>0)found.add(id);}
                    for(int id:found){lastSeen.put(id,SystemClock.elapsedRealtime());if(!sessions.containsKey(id))sessionEvent(id,true);}
                    for(int id:new HashSet<>(sessions.keySet()))if(SystemClock.elapsedRealtime()-lastSeen.getOrDefault(id,0L)>60000){sessions.remove(id).release();lastSeen.remove(id);}
                }
            }
        }catch(Exception ex){Log.w("PEQDB","Session detection",ex);}
        worker.postDelayed(this,3000);
    }};
    void sessionEvent(int id,boolean open) {worker.post(()->{
        if(!sessionMode)return;
        if(open&&!sessions.containsKey(id)){try{sessions.put(id,create(id));apply();}catch(Exception e){error("Cannot process session "+id,e);}}
        else if(!open&&sessions.containsKey(id)){sessions.remove(id).release();}
    });}
    public void controls(boolean on,boolean corr,boolean pref){enabled=on;correctionOn=corr;preferenceOn=pref;
        getSharedPreferences("settings",0).edit().putBoolean("enabled",on).putBoolean("correction",corr).putBoolean("preference",pref).apply();worker.post(()->{try{if(!lastJson.isEmpty()){JSONObject state=new JSONObject(lastJson);state.put("correctionOn",correctionOn);state.put("preferenceOn",preferenceOn);lastJson=state.toString();save.run();}}catch(JSONException e){error("Cannot save component controls",e);}apply();});}
    public void mode(boolean perSession){worker.post(()->{
        sessionMode=perSession;
        getSharedPreferences("settings",0).edit().putBoolean("sessions",perSession).apply();
        if(global!=null)global.setEnabled(false);
        if(!perSession&&global==null){try{global=create(0);}catch(Exception ex){error("Global DSP unavailable",ex);return;}}
        for(DynamicsProcessing d:sessions.values())d.release();sessions.clear();apply();worker.removeCallbacks(poll);worker.post(poll);
    });}
    Notification notification(){
        PendingIntent open=PendingIntent.getActivity(this,0,new Intent(this,MainActivity.class),PendingIntent.FLAG_IMMUTABLE);
        PendingIntent toggle=PendingIntent.getService(this,1,new Intent(this,EqService.class).setAction("toggle"),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
        return new Notification.Builder(this,"eq").setSmallIcon(android.R.drawable.ic_media_play).setContentTitle("PEQDB Live")
            .setContentText(!enabled?"Paused":!outputEnabled?"Off for "+route:route+" · "+(activeSavedName.isEmpty()?label:activeSavedName))
            .setContentIntent(open).addAction(new Notification.Action.Builder(android.R.drawable.ic_media_pause,enabled?"Pause":"Resume",toggle).build()).setOngoing(true).build();
    }
    void updateNotification(){String sig=enabled+"/"+outputEnabled+"/"+route+"/"+label+"/"+activeSavedName;if(!sig.equals(notificationSignature)){notificationSignature=sig;getSystemService(NotificationManager.class).notify(1,notification());}}
    void restoreComponents(JSONObject state){correctionOn=state.optBoolean("correctionOn",true);preferenceOn=state.optBoolean("preferenceOn",true);getSharedPreferences("settings",0).edit().putBoolean("correction",correctionOn).putBoolean("preference",preferenceOn).apply();}
    void loadSavedNow(String id,boolean edit)throws Exception{JSONObject state=EqLibrary.materialize(EqLibrary.get(this,id),routeKey,edit);restoreComponents(state);latest=state.toString();consume.run();}
    public void loadSaved(String id,boolean edit,Runnable after){worker.post(()->{
        try{loadSavedNow(id,edit);if(after!=null)after.run();}
        catch(Exception e){error("Cannot load saved EQ",e);}
    });}
    public void outputRuleChanged(String key,Runnable after){worker.post(()->{
        if(!key.equals(routeKey))return;
        try{
            JSONObject rule=OutputRules.get(this,key);outputEnabled=rule.optBoolean("enabled",true);
            String id=rule.optString("presetId","");
            if(!id.isEmpty())loadSavedNow(id,false);else apply();if(after!=null)after.run();
        }catch(Exception e){error("Output rule error",e);}
    });}
    public void libraryIdentityChanged(String id,String newName,boolean deleted){worker.post(()->{
        if(!id.equals(activeSavedId))return;
        try{JSONObject state=new JSONObject(lastJson);state.put("savedId",deleted?"":id);state.put("savedName",deleted?"":newName);latest=state.toString();consume.run();}
        catch(Exception e){error("Cannot refresh saved EQ name",e);}
    });}
    @Override public int onStartCommand(Intent i,int flags,int startId) {
        if(i!=null&&"apply".equals(i.getAction()))submit(this,i.getStringExtra("json"));
        if(i!=null&&"toggle".equals(i.getAction()))controls(!enabled,correctionOn,preferenceOn);
        return START_STICKY;
    }
    @Override public void onDestroy(){instance=null;audio.unregisterAudioDeviceCallback(deviceCallback);audio.unregisterAudioPlaybackCallback(playbackCallback);stopForeground(true);worker.post(()->{
        save.run();if(global!=null)global.release();for(DynamicsProcessing d:sessions.values())d.release();thread.quitSafely();
    });super.onDestroy();}
    @Override public IBinder onBind(Intent i){return null;}
}
