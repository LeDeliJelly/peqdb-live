package app.peqdblive;

import android.app.*;
import android.content.*;
import android.graphics.Color;
import android.net.Uri;
import android.os.*;
import android.provider.DocumentsContract;
import android.text.*;
import android.view.*;
import android.webkit.*;
import android.widget.*;
import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.concurrent.*;

public class MainActivity extends Activity {
    WebView web;TextView status,route;Switch on;CheckBox corr,pref;Button saveButton;
    Handler handler=new Handler(Looper.getMainLooper());ExecutorService io=Executors.newSingleThreadExecutor();
    String adapter="Loading PEQDB…",lastRoute="";boolean suppressRestore=false,syncing=false,manualPending=false,bridgeReady=false;
    int pad(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
    Button button(String text){Button b=new Button(this);b.setText(text);b.setTextSize(11);b.setMinWidth(0);b.setMinimumWidth(0);return b;}
    LinearLayout vertical(){LinearLayout l=new LinearLayout(this);l.setOrientation(1);l.setPadding(pad(16),pad(8),pad(16),pad(8));return l;}
    void message(String text){adapter=text;Toast.makeText(this,text,Toast.LENGTH_LONG).show();}
    void failure(Exception e){runOnUiThread(()->message(e.getMessage()==null?e.toString():e.getMessage()));}
    @Override public void onCreate(Bundle saved){
        super.onCreate(saved);getWindow().setStatusBarColor(0xff101824);getWindow().setNavigationBarColor(0xff101824);
        LinearLayout root=new LinearLayout(this);root.setOrientation(1);root.setBackgroundColor(0xff101824);
        root.setOnApplyWindowInsetsListener((v,i)->{v.setPadding(i.getSystemWindowInsetLeft(),i.getSystemWindowInsetTop(),i.getSystemWindowInsetRight(),i.getSystemWindowInsetBottom());return i.consumeSystemWindowInsets();});
        SharedPreferences settings=getSharedPreferences("settings",0);
        LinearLayout bar=new LinearLayout(this);bar.setPadding(pad(12),0,pad(8),0);bar.setGravity(Gravity.CENTER_VERTICAL);
        on=new Switch(this);on.setText("PEQDB Live  ");on.setChecked(settings.getBoolean("enabled",true));bar.addView(on,new LinearLayout.LayoutParams(0,-2,1));
        Button options=button("Settings");options.setOnClickListener(v->settings());bar.addView(options);root.addView(bar);
        route=new TextView(this);route.setTextSize(12);route.setPadding(pad(12),0,pad(12),0);route.setOnClickListener(v->outputs());root.addView(route);
        LinearLayout toggles=new LinearLayout(this);toggles.setPadding(pad(4),0,pad(4),0);toggles.setGravity(Gravity.CENTER_VERTICAL);
        corr=new CheckBox(this);corr.setText("Correction");corr.setTextSize(12);corr.setChecked(settings.getBoolean("correction",true));toggles.addView(corr);
        pref=new CheckBox(this);pref.setText("Preference");pref.setTextSize(12);pref.setChecked(settings.getBoolean("preference",true));toggles.addView(pref);
        Button phones=button("Headphones");phones.setOnClickListener(v->{suppressRestore=true;web.reload();});toggles.addView(phones,new LinearLayout.LayoutParams(0,-2,1));root.addView(toggles);
        LinearLayout actions=new LinearLayout(this);actions.setPadding(pad(8),0,pad(8),0);
        saveButton=button("Save");saveButton.setOnClickListener(v->manualSave());actions.addView(saveButton,new LinearLayout.LayoutParams(0,-2,1));
        Button savedButton=button("Saved EQs");savedButton.setOnClickListener(v->library(false));actions.addView(savedButton,new LinearLayout.LayoutParams(0,-2,1));
        Button outputs=button("Outputs");outputs.setOnClickListener(v->outputs());actions.addView(outputs,new LinearLayout.LayoutParams(0,-2,1));
        Button edit=button("Edit circle");edit.setOnClickListener(v->editCurrent());actions.addView(edit,new LinearLayout.LayoutParams(0,-2,1));root.addView(actions);
        TextView note=new TextView(this);note.setText("128-band magnitude approximation · 0.2 library build");note.setTextColor(0xffffca80);note.setTextSize(10);note.setPadding(pad(12),0,pad(8),0);root.addView(note);
        status=new TextView(this);status.setTextSize(10);status.setMaxLines(3);status.setPadding(pad(12),0,pad(8),pad(4));root.addView(status);
        web=new WebView(this);root.addView(web,new LinearLayout.LayoutParams(-1,0,1));setContentView(root);
        WebView.setWebContentsDebuggingEnabled(true);WebSettings s=web.getSettings();s.setJavaScriptEnabled(true);s.setDomStorageEnabled(true);s.setMediaPlaybackRequiresUserGesture(true);s.setAllowFileAccess(false);s.setAllowContentAccess(false);s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);CookieManager.getInstance().setAcceptThirdPartyCookies(web,false);
        web.setWebViewClient(new WebViewClient(){
            @Override public void onPageStarted(WebView v,String url,android.graphics.Bitmap favicon){bridgeReady=false;}
            @Override public WebResourceResponse shouldInterceptRequest(WebView v,WebResourceRequest r){Uri u=r.getUrl();
                if("peqdb.com".equals(u.getHost())&&u.getPath()!=null&&u.getPath().matches("/assets/index-[A-Za-z0-9_-]+\\.js")){
                    try{return response(SiteAdapter.fetchAndPatch(MainActivity.this,u.toString()));}
                    catch(Exception e){runOnUiThread(()->adapter="Adapter blocked: "+e.getMessage());return response("document.getElementById('app').textContent="+JSONObject.quote("PEQDB adapter unavailable: "+e.getMessage())+";");}
                }return super.shouldInterceptRequest(v,r);
            }
            @Override public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest r){Uri u=r.getUrl();
                if("https".equals(u.getScheme())&&"peqdb.com".equals(u.getHost())&&(u.getPath().equals("/")||u.getPath().isEmpty()))return false;
                if(r.isForMainFrame()&&r.hasGesture()&&"https".equals(u.getScheme()))try{startActivity(new Intent(Intent.ACTION_VIEW,u));}catch(Exception e){message("No browser available");}return true;
            }
            @Override public void onReceivedError(WebView v,WebResourceRequest r,WebResourceError e){if(r.isForMainFrame())adapter="Website unavailable; saved EQs still work";}
        });
        web.setWebChromeClient(new WebChromeClient(){
            @Override public boolean onJsPrompt(WebView v,String url,String msg,String data,JsPromptResult result){Uri u=Uri.parse(url);
                if(!"https".equals(u.getScheme())||!"peqdb.com".equals(u.getHost())||!"__PEQDB_LIVE__".equals(msg))return false;
                try{
                    if(data==null||data.length()>2100000)throw new IllegalArgumentException("Message too large");
                    JSONObject o=new JSONObject(data);String type=o.getString("type");
                    if(type.equals("profile")){JSONObject reply=new JSONObject();reply.put("routeKey",EqService.routeKey);
                        if(!suppressRestore&&EqService.instance!=null&&!EqService.instance.lastJson.isEmpty())reply.put("profile",new JSONObject(EqService.instance.lastJson));
                        suppressRestore=false;result.confirm(reply.toString());return true;
                    }else if(type.equals("apply")){EqService.parse(o.optJSONArray("correction"));EqService.parse(o.optJSONArray("preference"));if(o.optJSONArray("finalizedFilters")!=null)EqService.parse(o.getJSONArray("finalizedFilters"));EqService.submit(MainActivity.this,o.toString());}
                    else if(type.equals("adapter")){adapter="PEQDB connected";bridgeReady=true;}
                    else if(type.equals("manualSaveBundle")){if(!manualPending)throw new IllegalStateException("Press Save to create a library entry");JSONObject bundle=o.getJSONObject("bundle");EqLibrary.validate(bundle);resetSave();handler.post(()->nameSave(bundle));}
                    else if(type.equals("manualSaveError")){resetSave();message(o.optString("message","Cannot prepare exports"));}
                    else if(type.equals("download")){String name=o.getString("name"),text=o.getString("text"),mime=o.optString("mime","text/plain");io.execute(()->{try{String path=EqLibrary.download(getApplicationContext(),name,mime,text);runOnUiThread(()->message("Saved "+path));}catch(Exception e){failure(e);}});}
                    else if(type.equals("downloadError"))message(o.optString("message","Download failed"));
                    result.confirm("{\"ok\":true}");
                }catch(Exception e){resetSave();adapter="Bridge error: "+e.getMessage();result.confirm("{\"ok\":false,\"error\":"+JSONObject.quote(e.getMessage())+"}");}return true;
            }
            @Override public boolean onConsoleMessage(ConsoleMessage m){android.util.Log.i("PEQDBWeb",m.message()+" @"+m.lineNumber());return true;}
        });
        on.setOnCheckedChangeListener((b,c)->controls());corr.setOnCheckedChangeListener((b,c)->controls());pref.setOnCheckedChangeListener((b,c)->controls());
        ensureService();if(Build.VERSION.SDK_INT>=33&&checkSelfPermission("android.permission.POST_NOTIFICATIONS")!=0)requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"},1);
        web.loadUrl("https://peqdb.com/#");handler.post(refresh);
    }
    void ensureService(){if(EqService.instance==null)startForegroundService(new Intent(this,EqService.class));}
    WebResourceResponse response(String text){Map<String,String> headers=new HashMap<>();headers.put("Access-Control-Allow-Origin","https://peqdb.com");headers.put("Cache-Control","no-store");return new WebResourceResponse("application/javascript","UTF-8",200,"OK",headers,new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8)));}
    void controls(){if(!syncing&&EqService.instance!=null)EqService.instance.controls(on.isChecked(),corr.isChecked(),pref.isChecked());}
    void resetSave(){manualPending=false;saveButton.setEnabled(true);saveButton.setText("Save");}
    void manualSave(){
        if(manualPending)return;manualPending=true;saveButton.setEnabled(false);saveButton.setText("Preparing…");adapter="Preparing PEQDB exports…";
        try{
            if(EqService.instance!=null&&!EqService.instance.lastJson.isEmpty()){
                JSONObject state=new JSONObject(EqService.instance.lastJson);JSONObject cached=state.optJSONObject("result");
                if(cached!=null&&(state.optString("view").equals("result")||!bridgeReady)){JSONObject bundle=new JSONObject();bundle.put("schemaVersion",1);bundle.put("state",state);bundle.put("result",cached);EqLibrary.validate(bundle);resetSave();nameSave(bundle);return;}
            }
        }catch(Exception e){resetSave();message(e.getMessage());return;}
        web.evaluateJavascript("if(window.__peqManualSave){window.__peqManualSave()}else{window.prompt('__PEQDB_LIVE__',JSON.stringify({type:'manualSaveError',message:'Open a PEQDB EQ first.'}))}",null);
        handler.postDelayed(()->{if(manualPending){resetSave();message("Preparing exports timed out. Check the website connection and try again.");}},60000);
    }
    void nameSave(JSONObject bundle){nameSave(bundle,null);}
    void nameSave(JSONObject bundle,String suggested){
        try{JSONObject state=bundle.getJSONObject("state");if(!state.has("correctionOn"))state.put("correctionOn",EqService.correctionOn);if(!state.has("preferenceOn"))state.put("preferenceOn",EqService.preferenceOn);}catch(JSONException e){message(e.getMessage());return;}
        EditText name=new EditText(this);name.setSingleLine();name.setText(suggested!=null?suggested:bundle.optJSONObject("state").optString("headphone","EQ")+" "+new SimpleDateFormat("MM-dd HH:mm",Locale.getDefault()).format(new Date()));name.selectAll();
        LinearLayout box=vertical();box.addView(name);TextView info=new TextView(this);info.setText("Saves all 8 PEQDB exports, profile.json and manifest.json to Downloads/PEQDB Live, plus a reloadable library entry.");info.setTextSize(12);box.addView(info);
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle("Save EQ and exports").setView(box).setNegativeButton("Cancel",null).setPositiveButton("Save",null).create();
        dialog.setOnShowListener(d->dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v->{String value=name.getText().toString().trim();if(value.isEmpty()||value.length()>100){name.setError("Enter a name of up to 100 characters");return;}dialog.dismiss();saveButton.setEnabled(false);adapter="Writing exports…";
            io.execute(()->{try{JSONObject meta=EqLibrary.save(getApplicationContext(),value,bundle);runOnUiThread(()->{resetSave();adapter="Saved "+value;new AlertDialog.Builder(this).setTitle("EQ saved").setMessage(meta.optString("folder")+"\n\n10 files saved. Export curves and filters came directly from PEQDB.").setPositiveButton("Saved EQs",(a,b)->library(false)).setNeutralButton("Open folder",(a,b)->openFolder(meta.optString("folder"))).setNegativeButton("Close",null).show();});}catch(Exception e){runOnUiThread(this::resetSave);failure(e);}});
        }));dialog.show();
    }
    void library(boolean trash){
        adapter="Loading saved EQs…";io.execute(()->{try{JSONArray all=EqLibrary.list(getApplicationContext());runOnUiThread(()->showLibrary(all,trash));}catch(Exception e){failure(e);}});
    }
    void showLibrary(JSONArray all,boolean trash){
        LinearLayout box=vertical();EditText search=new EditText(this);search.setSingleLine();search.setHint("Search names or headphones");box.addView(search);
        List<JSONObject> visible=new ArrayList<>();for(int i=0;i<all.length();i++){JSONObject e=all.optJSONObject(i);if(e!=null&&(e.optLong("deletedAt",0)>0)==trash)visible.add(e);}
        List<JSONObject> filtered=new ArrayList<>(visible);ListView list=new ListView(this);TextView empty=new TextView(this);empty.setText(trash?"Trash is empty":"No saved EQs yet. Open an EQ and tap Save.");empty.setPadding(0,pad(12),0,pad(12));box.addView(empty);
        BaseAdapter rows=new BaseAdapter(){public int getCount(){return filtered.size();}public JSONObject getItem(int p){return filtered.get(p);}public long getItemId(int p){return p;}
            public View getView(int p,View old,ViewGroup parent){TextView row=old instanceof TextView?(TextView)old:new TextView(MainActivity.this);JSONObject item=getItem(p);row.setPadding(pad(4),pad(14),pad(4),pad(14));row.setTextSize(14);String time=new SimpleDateFormat("MMM d, HH:mm",Locale.getDefault()).format(new Date(item.optLong("createdAt")));row.setText(item.optString("name")+"\n"+item.optString("headphone")+" · "+time);return row;}};
        list.setAdapter(rows);list.setEmptyView(empty);box.addView(list,new LinearLayout.LayoutParams(-1,pad(330)));
        search.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int st,int c,int a){}public void onTextChanged(CharSequence s,int st,int before,int count){String q=s.toString().toLowerCase(Locale.ROOT);filtered.clear();for(JSONObject e:visible)if((e.optString("name")+" "+e.optString("headphone")).toLowerCase(Locale.ROOT).contains(q))filtered.add(e);rows.notifyDataSetChanged();}public void afterTextChanged(Editable e){}});
        AlertDialog dialog=new AlertDialog.Builder(this).setTitle(trash?"Trash":"Saved EQs").setView(box).setPositiveButton("Close",null).setNeutralButton(trash?"Saved EQs":"Trash",(d,w)->library(!trash)).create();
        list.setOnItemClickListener((p,v,pos,id)->{dialog.dismiss();savedEntry(filtered.get(pos),trash);});dialog.show();adapter="Saved EQ library";
    }
    void savedEntry(JSONObject meta,boolean trash){
        if(trash){new AlertDialog.Builder(this).setTitle(meta.optString("name")).setMessage("This EQ is in Trash. Its exported files remain at:\n"+meta.optString("folder"))
            .setPositiveButton("Restore",(d,w)->io.execute(()->{try{EqLibrary.trash(getApplicationContext(),meta.getString("id"),false);runOnUiThread(()->{message("Restored");library(false);});}catch(Exception e){failure(e);}})).setNegativeButton("Close",null).show();return;}
        String[] actions={"Load EQ","Edit its circle","Rename","Duplicate","Open exported files","Move to Trash"};
        new AlertDialog.Builder(this).setTitle(meta.optString("name")).setItems(actions,(d,which)->{
            if(which==0||which==1){ensureService();if(EqService.instance==null){message("Audio service is starting; try Load again.");return;}EqService.instance.loadSaved(meta.optString("id"),which==1,()->runOnUiThread(()->{adapter="Loaded "+meta.optString("name");web.reload();}));}
            else if(which==2)rename(meta);
            else if(which==3)io.execute(()->{try{JSONObject e=EqLibrary.get(getApplicationContext(),meta.getString("id"));JSONObject b=new JSONObject();b.put("schemaVersion",1);b.put("state",e.getJSONObject("state"));b.put("result",e.getJSONObject("result"));runOnUiThread(()->nameSave(b,meta.optString("name")+" copy"));}catch(Exception e){failure(e);}});
            else if(which==4)openFolder(meta.optString("folder"));
            else if(which==5)new AlertDialog.Builder(this).setTitle("Move EQ to Trash?").setMessage("You can restore it later. Exported files stay in Downloads. Output rules using it will return to their last-used EQ; current audio keeps its loaded filters.")
                .setPositiveButton("Move to Trash",(a,b)->io.execute(()->{try{String id=meta.getString("id");EqLibrary.trash(getApplicationContext(),id,true);if(EqService.instance!=null)EqService.instance.libraryIdentityChanged(id,"",true);runOnUiThread(()->{message("Moved to Trash");library(false);});}catch(Exception e){failure(e);}})).setNegativeButton("Cancel",null).show();
        }).setNegativeButton("Close",null).show();
    }
    void rename(JSONObject meta){EditText text=new EditText(this);text.setSingleLine();text.setText(meta.optString("name"));text.selectAll();LinearLayout box=vertical();box.addView(text);TextView info=new TextView(this);info.setText("The existing export folder keeps its original name.");info.setTextSize(12);box.addView(info);
        new AlertDialog.Builder(this).setTitle("Rename saved EQ").setView(box).setPositiveButton("Rename",(d,w)->io.execute(()->{try{String name=text.getText().toString().trim();EqLibrary.rename(getApplicationContext(),meta.getString("id"),name);if(EqService.instance!=null)EqService.instance.libraryIdentityChanged(meta.getString("id"),name,false);runOnUiThread(()->{message("Renamed");library(false);});}catch(Exception e){failure(e);}})).setNegativeButton("Cancel",null).show();}
    void openFolder(String folder){try{String id="primary:"+folder.replaceAll("/$","");Uri u=DocumentsContract.buildDocumentUri("com.android.externalstorage.documents",id);startActivity(new Intent(Intent.ACTION_VIEW).setDataAndType(u,DocumentsContract.Document.MIME_TYPE_DIR).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));}catch(Exception e){message("Open My Files → Internal storage → "+folder);}}
    void outputs(){try{JSONArray rules=OutputRules.list(this),saved=EqLibrary.list(this);Map<String,String> names=new HashMap<>();for(int i=0;i<saved.length();i++){JSONObject e=saved.getJSONObject(i);if(e.optLong("deletedAt",0)==0)names.put(e.getString("id"),e.getString("name"));}
        String[] rows=new String[rules.length()];for(int i=0;i<rows.length;i++){JSONObject r=rules.getJSONObject(i);String id=r.optString("presetId","");rows[i]=r.optString("name")+(r.optString("key").equals(EqService.routeKey)?" (current)":"")+"\n"+(r.optBoolean("enabled")?"On":"Off")+" · "+(id.isEmpty()?"Last used on this output":names.getOrDefault(id,"Unavailable saved EQ"));}
        new AlertDialog.Builder(this).setTitle("Audio output rules").setItems(rows,(d,which)->editRule(rules.optJSONObject(which),saved)).setPositiveButton("Close",null).show();
    }catch(Exception e){failure(e);}}
    void editRule(JSONObject rule,JSONArray saved){try{
        LinearLayout box=vertical();Switch enabled=new Switch(this);enabled.setText("Enable EQ on this output  ");enabled.setChecked(rule.optBoolean("enabled",true));box.addView(enabled);
        TextView help=new TextView(this);help.setText("Automatically apply when this output becomes active:");help.setPadding(0,pad(14),0,pad(8));box.addView(help);
        List<String> ids=new ArrayList<>(),labels=new ArrayList<>();ids.add("");labels.add("Last used on this output");
        for(int i=0;i<saved.length();i++){JSONObject e=saved.getJSONObject(i);if(e.optLong("deletedAt",0)>0)continue;ids.add(e.getString("id"));labels.add(e.getString("name")+" — "+e.optString("headphone"));}
        Spinner spinner=new Spinner(this);spinner.setAdapter(new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,labels));spinner.setSelection(Math.max(0,ids.indexOf(rule.optString("presetId",""))));box.addView(spinner);
        new AlertDialog.Builder(this).setTitle(rule.optString("name")).setView(box).setPositiveButton("Save rule",(d,w)->{
            try{rule.put("enabled",enabled.isChecked());rule.put("presetId",ids.get(spinner.getSelectedItemPosition()));OutputRules.put(this,rule);if(EqService.instance!=null)EqService.instance.outputRuleChanged(rule.getString("key"),()->runOnUiThread(()->web.reload()));message("Output rule saved");}catch(Exception e){failure(e);}
        }).setNegativeButton("Cancel",null).show();
    }catch(Exception e){failure(e);}}
    void editCurrent(){if(EqService.instance==null||EqService.instance.lastJson.isEmpty()){message("Open a saved EQ or select headphones first.");return;}EqService service=EqService.instance;service.worker.post(()->{
        try{JSONObject state=new JSONObject(service.lastJson);state.put("view","circle");state.remove("finalizedFilters");state.put("siteEnabled",true);service.latest=state.toString();service.consume.run();runOnUiThread(()->web.reload());}catch(Exception e){failure(e);}
    });}
    void settings(){SharedPreferences prefs=getSharedPreferences("settings",0);LinearLayout box=vertical();
        Switch background=new Switch(this);background.setText("Keep EQ running in background  ");background.setChecked(prefs.getBoolean("background",true));box.addView(background);
        Switch boot=new Switch(this);boot.setText("Start automatically after reboot  ");boot.setChecked(prefs.getBoolean("startOnBoot",false));box.addView(boot);
        TextView note=new TextView(this);note.setText("The notification can pause/resume EQ. Android can still stop the service after a force-stop or under OEM background restrictions. Phone speaker EQ defaults to off.");note.setTextSize(12);note.setPadding(0,pad(12),0,pad(12));box.addView(note);
        Button output=button("Audio output rules");output.setOnClickListener(v->outputs());box.addView(output);Button details=button("Audio engine and limitations");details.setOnClickListener(v->details());box.addView(details);
        String error=prefs.getString("startupError","");if(!error.isEmpty()){TextView e=new TextView(this);e.setText("Last startup issue: "+error);box.addView(e);}
        new AlertDialog.Builder(this).setTitle("PEQDB Live settings").setView(box).setPositiveButton("Save",(d,w)->{prefs.edit().putBoolean("background",background.isChecked()).putBoolean("startOnBoot",boot.isChecked()).apply();message("Settings saved");}).setNegativeButton("Cancel",null).show();
    }
    void details(){String text="Output: "+EqService.route+"\nHeadphones: "+EqService.label+"\n"+EqService.status+"\nHeadroom: "+String.format(Locale.US,"%.2f dB",EqService.preamp)+"\nSample rate: "+EqService.outputRate+" Hz\nFFT window: "+String.format(Locale.US,"%.2f ms",1000.0*EqService.fftSize/EqService.outputRate)+
        "\n\nCircle mode combines all correction and preference filters. Finalize uses PEQDB's finalized combined filters when both components are on; component-only controls retain the original separate filter groups.\n\nAndroid playback approximates the complete magnitude response with 128 bands. Biquad phase, narrow filters and low bass can differ. Headroom is based on this app's EQ plus 0.7 dB, with no true-peak limiter. Samsung/Qudelix EQ is outside that calculation.\n\nBuds4 Pro: match Samsung Balanced and ANC maximum to the selected measurement. Calls, direct/offloaded playback and some audio routes can bypass effects. End-to-end latency and per-song loudness matching are not provided.\n\nSaved EQs can be applied without the site. Editing the circle and generating new PEQDB exports need a working site connection.";
        new AlertDialog.Builder(this).setTitle("Audio engine and limitations").setMessage(text).setPositiveButton("Close",null).setNeutralButton("Reload website",(d,w)->web.reload()).setNegativeButton("DSP mode",(d,w)->new AlertDialog.Builder(this).setTitle("Audio effect attachment").setItems(new String[]{"Global output mix","Individual media sessions (tested)"},(dlg,which)->{if(EqService.instance!=null)EqService.instance.mode(which==1);}).show()).show();}
    final Runnable refresh=new Runnable(){public void run(){
        route.setText(EqService.route+(EqService.activeSavedName.isEmpty()?"":" · "+EqService.activeSavedName));status.setText(adapter+" · "+EqService.status);
        syncing=true;on.setChecked(EqService.enabled);corr.setChecked(EqService.correctionOn);pref.setChecked(EqService.preferenceOn);syncing=false;
        String key=EqService.routeKey;if(!key.isEmpty()&&!lastRoute.isEmpty()&&!key.equals(lastRoute)){web.reload();adapter="Audio output changed";}if(!key.isEmpty())lastRoute=key;handler.postDelayed(this,800);
    }};
    @Override protected void onStart(){super.onStart();if(web!=null)ensureService();}
    @Override protected void onStop(){super.onStop();if(!getSharedPreferences("settings",0).getBoolean("background",true))stopService(new Intent(this,EqService.class));}
    @Override public void onBackPressed(){if(web.canGoBack())web.goBack();else super.onBackPressed();}
    @Override public void onDestroy(){handler.removeCallbacksAndMessages(null);web.destroy();io.shutdown();super.onDestroy();}
}
