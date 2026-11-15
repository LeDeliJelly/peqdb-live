package app.peqdblive;
import android.content.Context;
import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.net.*;
import java.security.*;

final class SiteAdapter {
    static String asset(Context c,String name)throws IOException {
        try(InputStream in=c.getAssets().open(name)){return read(in);}
    }
    static String read(InputStream in)throws IOException {
        ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] b=new byte[16384];int n;
        while((n=in.read(b))>0){out.write(b,0,n);if(out.size()>8000000)throw new IOException("Site script is unexpectedly large");}
        return new String(out.toByteArray(),StandardCharsets.UTF_8);
    }
    static String fetchAndPatch(Context c,String url)throws Exception {
        URL u=new URL(url);
        if(!u.getProtocol().equals("https")||!u.getHost().equals("peqdb.com"))throw new SecurityException("Unsupported origin");
        HttpURLConnection conn=(HttpURLConnection)u.openConnection();conn.setConnectTimeout(15000);conn.setReadTimeout(20000);
        conn.setInstanceFollowRedirects(false);String source;
        try {
            if(conn.getResponseCode()!=200)throw new IOException("PEQDB script HTTP "+conn.getResponseCode());
            source=read(conn.getInputStream());
        }finally{conn.disconnect();}
        JSONObject config=new JSONObject(asset(c,"adapter.json"));
        byte[] digest=MessageDigest.getInstance("SHA-256").digest(source.getBytes(StandardCharsets.UTF_8));
        StringBuilder hex=new StringBuilder();for(byte b:digest)hex.append(String.format("%02x",b&255));
        if(!hex.toString().equals(config.getString("sha256")))throw new IOException("PEQDB changed. Adapter needs review; saved EQ remains available.");
        JSONArray patches=config.getJSONArray("patches");
        for(int i=0;i<patches.length();i++){
            JSONObject p=patches.getJSONObject(i);String from=p.getString("from");
            int at=source.indexOf(from);
            if(at<0||source.indexOf(from,at+from.length())>=0)throw new IOException("Adapter marker mismatch: "+p.getString("name"));
            source=source.substring(0,at)+p.getString("to")+source.substring(at+from.length());
        }
        return asset(c,"bridge.js")+"\n"+source+"\nwindow.__peqNative('adapter',{ok:true});";
    }
}
