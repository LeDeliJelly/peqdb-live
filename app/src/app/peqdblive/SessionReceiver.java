package app.peqdblive;
import android.content.*;
import android.media.audiofx.AudioEffect;
public class SessionReceiver extends BroadcastReceiver {
    @Override public void onReceive(Context c,Intent i) {
        int session=i.getIntExtra(AudioEffect.EXTRA_AUDIO_SESSION,-1);
        if(session<=0) return;
        EqService service=EqService.instance;
        if(service!=null) service.sessionEvent(session, AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION.equals(i.getAction()));
    }
}
