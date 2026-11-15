package app.peqdblive;

import android.content.*;
import android.net.Uri;
import android.os.Environment;
import android.provider.MediaStore;
import android.util.AtomicFile;
import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.*;

/** Local named profiles, plus public Downloads exports of the actual PEQDB result. */
public final class EqLibrary {
    private EqLibrary(){}
    public static String clean(String name){
        String safe=name.replaceAll("[^a-zA-Z0-9._ -]","_").replaceAll("\\s+"," ").trim();
        return safe.isEmpty()?"EQ":safe.substring(0,Math.min(70,safe.length()));
    }
    static File directory(Context c){File f=new File(c.getFilesDir(),"library");f.mkdirs();return f;}
    static void atomic(File path,String data)throws IOException{
        AtomicFile file=new AtomicFile(path);FileOutputStream out=file.startWrite();
        try{out.write(data.getBytes(StandardCharsets.UTF_8));file.finishWrite(out);}catch(IOException e){file.failWrite(out);throw e;}
    }
    static String readFile(File path)throws IOException{
        try(InputStream in=new AtomicFile(path).openRead()){return SiteAdapter.read(in);}
    }
    public static synchronized JSONArray list(Context c)throws Exception{
        File path=new File(directory(c),"index.json");return path.exists()?new JSONArray(readFile(path)):new JSONArray();
    }
    public static synchronized JSONObject get(Context c,String id)throws Exception{
        if(!id.matches("[a-f0-9-]{36}"))throw new IllegalArgumentException("Invalid saved EQ ID");
        JSONObject entry=new JSONObject(readFile(new File(directory(c),id+".json")));
        if(entry.optLong("deletedAt",0)>0)throw new IllegalArgumentException("This saved EQ is in Trash");return entry;
    }
    public static void validate(JSONObject bundle)throws Exception{
        if(bundle.optInt("schemaVersion")!=1)throw new IllegalArgumentException("Unsupported EQ profile version");
        JSONObject state=bundle.getJSONObject("state"),result=bundle.getJSONObject("result");
        EqService.parse(state.getJSONArray("correction"));EqService.parse(state.getJSONArray("preference"));
        if(state.optJSONArray("finalizedFilters")!=null)EqService.parse(state.getJSONArray("finalizedFilters"));
        EqService.parse(result.getJSONArray("filters"));
        JSONObject apo=result.getJSONObject("apo"),extra=result.getJSONObject("extra"),targets=result.getJSONObject("targets");
        if(apo.getString("10").isEmpty()||apo.getString("15").isEmpty())throw new IllegalArgumentException("PEQDB did not return both band exports");
        extra.getJSONObject("Wavelet").getString("data");String poweramp=extra.getJSONObject("Poweramp").getString("data");
        Object parsed=new JSONTokener(poweramp).nextValue();if(!(parsed instanceof JSONObject)&&!(parsed instanceof JSONArray))throw new IllegalArgumentException("Invalid Poweramp JSON");
        JSONArray x=result.getJSONArray("x");
        if(x.length()<2||x.length()>10000)throw new IllegalArgumentException("Invalid frequency grid");
        for(String key:new String[]{"_Diffuse Field","Your EQ Target","Original Response","Equalized Response"}){
            JSONArray curve=targets.getJSONArray(key);if(curve.length()!=x.length())throw new IllegalArgumentException("Curve length mismatch: "+key);
            for(int i=0;i<x.length();i++)if(!Double.isFinite(x.getDouble(i))||!Double.isFinite(curve.getDouble(i)))throw new IllegalArgumentException("Non-finite response data");
        }
        if(bundle.toString().length()>2000000)throw new IllegalArgumentException("EQ profile is too large");
    }
    public static LinkedHashMap<String,String> exports(JSONObject bundle)throws Exception{
        validate(bundle);JSONObject result=bundle.getJSONObject("result");LinkedHashMap<String,String> files=new LinkedHashMap<>();
        files.put("10-band.txt",result.getJSONObject("apo").getString("10"));
        files.put("15-band.txt",result.getJSONObject("apo").getString("15"));
        files.put("Wavelet.txt",result.getJSONObject("extra").getJSONObject("Wavelet").getString("data"));
        files.put("Poweramp.json",result.getJSONObject("extra").getJSONObject("Poweramp").getString("data"));
        String[][] curves={{"_Diffuse Field","Diffuse-field.txt"},{"Your EQ Target","Your-EQ-target.txt"},{"Original Response","Original-response.txt"},{"Equalized Response","Equalized-response.txt"}};
        JSONArray x=result.getJSONArray("x");
        for(String[] curve:curves){
            JSONArray y=result.getJSONObject("targets").getJSONArray(curve[0]);StringBuilder data=new StringBuilder();
            for(int i=0;i<x.length();i++)data.append(x.get(i)).append('\t').append(y.get(i)).append('\n');
            files.put(curve[1],data.toString());
        }
        return files;
    }
    static Uri pendingFile(Context c,String relative,String name,String mime,String data)throws Exception{
        ContentValues values=new ContentValues();values.put(MediaStore.Downloads.DISPLAY_NAME,name);
        values.put(MediaStore.Downloads.MIME_TYPE,mime);values.put(MediaStore.Downloads.RELATIVE_PATH,relative);values.put(MediaStore.Downloads.IS_PENDING,1);
        Uri uri=c.getContentResolver().insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI,values);
        if(uri==null)throw new IOException("Android could not create "+name);
        try(OutputStream out=c.getContentResolver().openOutputStream(uri,"w")){
            if(out==null)throw new IOException("Cannot open "+name);out.write(data.getBytes(StandardCharsets.UTF_8));
        }catch(Exception e){c.getContentResolver().delete(uri,null,null);throw e;}
        return uri;
    }
    static void publish(Context c,Uri uri){ContentValues values=new ContentValues();values.put(MediaStore.Downloads.IS_PENDING,0);c.getContentResolver().update(uri,values,null,null);}
    public static synchronized JSONObject save(Context c,String name,JSONObject bundle)throws Exception{
        LinkedHashMap<String,String> files=exports(bundle);String id=UUID.randomUUID().toString();long now=System.currentTimeMillis();
        String stamp=new SimpleDateFormat("yyyyMMdd-HHmmss",Locale.US).format(new Date(now));
        String folder=Environment.DIRECTORY_DOWNLOADS+"/PEQDB Live/"+stamp+"_"+clean(name)+"_"+id.substring(0,8)+"/";
        JSONObject entry=new JSONObject(bundle.toString());entry.put("id",id);entry.put("name",name.trim());entry.put("createdAt",now);entry.put("folder",folder);
        JSONObject state=entry.getJSONObject("state");state.put("result",entry.getJSONObject("result"));
        entry.put("headphone",state.optString("headphone","EQ"));entry.put("outputKey",state.optString("routeKey",""));
        files.put("profile.json",entry.toString(2));
        JSONObject manifest=new JSONObject();manifest.put("schemaVersion",1);manifest.put("name",name);manifest.put("source","PEQDB exports");
        manifest.put("files",new JSONArray(files.keySet()));manifest.put("note","Response curves are PEQDB data, not an acoustic measurement of this device. Android playback uses the documented 128-band magnitude approximation.");
        files.put("manifest.json",manifest.toString(2));entry.put("files",new JSONArray(files.keySet()));
        List<Uri> uris=new ArrayList<>();
        try{
            for(Map.Entry<String,String> f:files.entrySet())uris.add(pendingFile(c,folder,f.getKey(),f.getKey().endsWith(".json")?"application/json":"text/plain",f.getValue()));
            atomic(new File(directory(c),id+".json"),entry.toString());
            JSONArray index=list(c);JSONObject meta=new JSONObject();for(String key:new String[]{"id","name","createdAt","folder","headphone","outputKey","files"})meta.put(key,entry.get(key));
            JSONArray next=new JSONArray();next.put(meta);for(int i=0;i<index.length();i++)next.put(index.get(i));
            for(Uri uri:uris)publish(c,uri);
            atomic(new File(directory(c),"index.json"),next.toString());
            return meta;
        }catch(Exception e){for(Uri uri:uris)try{c.getContentResolver().delete(uri,null,null);}catch(Exception ignored){}throw e;}
    }
    public static String download(Context c,String name,String mime,String text)throws Exception{
        if(text.length()>1000000)throw new IllegalArgumentException("Export is too large");
        String filename=new SimpleDateFormat("yyyyMMdd-HHmmss-SSS",Locale.US).format(new Date())+"_"+clean(name);
        Uri uri=pendingFile(c,Environment.DIRECTORY_DOWNLOADS+"/PEQDB Live/Individual/",filename,mime,text);publish(c,uri);
        return "Downloads/PEQDB Live/Individual/"+filename;
    }
    public static JSONObject materialize(JSONObject entry,String routeKey,boolean edit)throws Exception{
        JSONObject state=new JSONObject(entry.getJSONObject("state").toString());state.put("routeKey",routeKey);state.put("savedId",entry.getString("id"));state.put("savedName",entry.getString("name"));state.put("result",entry.getJSONObject("result"));
        state.put("siteEnabled",true);if(edit){state.put("view","circle");state.remove("finalizedFilters");}
        return state;
    }
    public static synchronized void rename(Context c,String id,String name)throws Exception{
        if(name.trim().isEmpty()||name.length()>100)throw new IllegalArgumentException("Enter a name of up to 100 characters");
        JSONObject entry=get(c,id);entry.put("name",name.trim());atomic(new File(directory(c),id+".json"),entry.toString());
        JSONArray index=list(c);for(int i=0;i<index.length();i++)if(index.getJSONObject(i).getString("id").equals(id))index.getJSONObject(i).put("name",name.trim());
        atomic(new File(directory(c),"index.json"),index.toString());
    }
    public static synchronized void trash(Context c,String id,boolean deleted)throws Exception{
        if(!id.matches("[a-f0-9-]{36}"))throw new IllegalArgumentException("Invalid saved EQ ID");
        JSONObject entry=new JSONObject(readFile(new File(directory(c),id+".json")));long time=deleted?System.currentTimeMillis():0;entry.put("deletedAt",time);
        atomic(new File(directory(c),id+".json"),entry.toString());JSONArray index=list(c);
        for(int i=0;i<index.length();i++)if(index.getJSONObject(i).getString("id").equals(id))index.getJSONObject(i).put("deletedAt",time);
        atomic(new File(directory(c),"index.json"),index.toString());
        c.getSharedPreferences("libraryDeleted",0).edit().putBoolean(id,deleted).apply();
        if(deleted){JSONArray rules=OutputRules.list(c);for(int i=0;i<rules.length();i++){JSONObject r=rules.getJSONObject(i);if(id.equals(r.optString("presetId"))){r.put("presetId","");OutputRules.put(c,r);}}}
    }
}
