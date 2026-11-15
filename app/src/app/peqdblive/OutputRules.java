package app.peqdblive;
import android.content.*;
import org.json.*;
import java.util.*;

public final class OutputRules {
    public static JSONObject get(Context c,String key)throws JSONException{
        String stored=c.getSharedPreferences("outputs",0).getString(key,null);
        if(stored!=null)return new JSONObject(stored);
        JSONObject r=new JSONObject();r.put("key",key);r.put("name",key.equals("SPEAKER:built-in")?"Phone speaker":key.replaceFirst("^[A-Z]+:",""));
        r.put("enabled",!key.startsWith("SPEAKER:")&&!key.startsWith("OTHER:"));r.put("presetId","");return r;
    }
    public static void put(Context c,JSONObject rule)throws JSONException{c.getSharedPreferences("outputs",0).edit().putString(rule.getString("key"),rule.toString()).apply();}
    public static void remember(Context c,String key,String name)throws JSONException{
        JSONObject r=get(c,key);r.put("name",name);put(c,r);
    }
    public static JSONArray list(Context c)throws JSONException{
        Set<String> keys=new TreeSet<>(c.getSharedPreferences("outputs",0).getAll().keySet());keys.add("SPEAKER:built-in");
        keys.addAll(c.getSharedPreferences("profiles",0).getAll().keySet());JSONArray result=new JSONArray();for(String key:keys)if(!key.isEmpty())result.put(get(c,key));return result;
    }
}
