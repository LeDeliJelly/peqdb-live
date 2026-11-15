package app.peqdblive;
import android.content.*;
import android.util.Log;
public final class BootReceiver extends BroadcastReceiver{
    @Override public void onReceive(Context c,Intent i){
        if(!Intent.ACTION_BOOT_COMPLETED.equals(i.getAction())&&!Intent.ACTION_MY_PACKAGE_REPLACED.equals(i.getAction()))return;
        if(!c.getSharedPreferences("settings",0).getBoolean("startOnBoot",false))return;
        if(!c.getSharedPreferences("settings",0).getBoolean("background",true))return;
        try{c.startForegroundService(new Intent(c,EqService.class));}
        catch(Exception e){c.getSharedPreferences("settings",0).edit().putString("startupError",e.toString()).apply();Log.e("PEQDB","Background startup blocked",e);}
    }
}
