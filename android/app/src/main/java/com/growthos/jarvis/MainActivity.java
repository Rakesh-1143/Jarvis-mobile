package com.growthos.jarvis;

import android.Manifest;
import android.app.Activity;
import android.content.*;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.provider.ContactsContract;
import android.os.*;
import android.provider.Settings;
import android.webkit.*;
import android.widget.Toast;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.*;

/** Thin, secure WebView shell with explicit, preview-only Android share handoff. */
public final class MainActivity extends Activity {
    private static final int AUDIO_REQUEST=41, WAKE_REQUEST=42, FILE_REQUEST=43, SPEECH_REQUEST=44, CONTACTS_REQUEST=45;
    private WebView webView; private AdvancedIntelligenceBridge advancedBridge; private PermissionRequest pendingPermissionRequest; private ValueCallback<Uri[]> fileCallback;
    private String pendingShareJson; private String pendingWhatsApp; private SpeechBridge speech; private String pendingSpeechLang;
    @Override protected void onCreate(Bundle state){ super.onCreate(state); getWindow().setStatusBarColor(0xff02070d); getWindow().setNavigationBarColor(0xff02070d);
        webView=new WebView(this); setContentView(webView); WebSettings s=webView.getSettings(); s.setJavaScriptEnabled(true); s.setDomStorageEnabled(true); s.setMediaPlaybackRequiresUserGesture(true); s.setAllowFileAccess(false); s.setAllowContentAccess(true); s.setAllowFileAccessFromFileURLs(false); s.setAllowUniversalAccessFromFileURLs(false); s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW); s.setSafeBrowsingEnabled(true);
        advancedBridge=new AdvancedIntelligenceBridge(this,(event,payload)->dispatch(event,payload),()->onAppPage);
        speech=new SpeechBridge(this,json->dispatch("jarvis-native-speech",json));
        webView.addJavascriptInterface(new NativeBridge(),"JarvisNative");
        webView.addJavascriptInterface(advancedBridge,"JarvisAdvanced");
        webView.addJavascriptInterface(new AutomationBridge(this,()->onAppPage),"JarvisAutomation"); webView.setWebViewClient(new WebViewClient(){
            @Override public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest r){return r.isForMainFrame()&&openExternalIfNeeded(r.getUrl());}
            @Override public boolean shouldOverrideUrlLoading(WebView v,String u){return openExternalIfNeeded(Uri.parse(u));}
            @Override public void onPageStarted(WebView v,String u,android.graphics.Bitmap f){pageReady=false;onAppPage=u!=null&&isAppHost(Uri.parse(u));super.onPageStarted(v,u,f);}
            @Override public void onPageFinished(WebView v,String u){onAppPage=u!=null&&isAppHost(Uri.parse(u));super.onPageFinished(v,u);pageReady=true;dispatchPendingShare();syncAiKey();}
        });
        webView.setWebChromeClient(new WebChromeClient(){
            @Override public void onPermissionRequest(final PermissionRequest r){runOnUiThread(()->{if(hasRecordAudioPermission()&&isTrustedOrigin(r.getOrigin()))r.grant(new String[]{PermissionRequest.RESOURCE_AUDIO_CAPTURE});else if(!hasRecordAudioPermission()){pendingPermissionRequest=r;requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},AUDIO_REQUEST);}else r.deny();});}
            @Override public boolean onShowFileChooser(WebView v,ValueCallback<Uri[]> cb,FileChooserParams p){if(fileCallback!=null)fileCallback.onReceiveValue(null);fileCallback=cb;try{startActivityForResult(p.createIntent(),FILE_REQUEST);}catch(Exception e){fileCallback=null;return false;}return true;}
        });
        String url=BuildConfig.JARVIS_START_URL; if(!url.startsWith("https://")){Toast.makeText(this,"KALKI URL must use HTTPS",Toast.LENGTH_LONG).show();return;} webView.loadUrl(url); handleIntent(getIntent()); }
    @Override protected void onNewIntent(Intent i){super.onNewIntent(i);setIntent(i);handleIntent(i);}
    private void handleIntent(Intent i){
        if(i==null)return; String a=i.getAction(); Uri u=i.getData();
        // A link to KALKI's own site (from a browser, a message, a QR code) opens that page here; anything else is ignored.
        if(Intent.ACTION_VIEW.equals(a)&&u!=null){if(webView!=null&&"https".equalsIgnoreCase(u.getScheme())&&isAppHost(u)&&inAppPath(u))webView.loadUrl(u.toString());return;}
        if(!Intent.ACTION_SEND.equals(a)&&!Intent.ACTION_SEND_MULTIPLE.equals(a))return;
        try { JSONObject p=new JSONObject(); p.put("mimeType",i.getType()==null?"application/octet-stream":i.getType());
            CharSequence title=i.getCharSequenceExtra(Intent.EXTRA_TITLE), text=i.getCharSequenceExtra(Intent.EXTRA_TEXT);
            if(title!=null)p.put("title",title.toString()); if(text!=null)p.put("text",text.toString()); JSONArray fs=new JSONArray(); ClipData clip=i.getClipData();
            if(clip!=null)for(int n=0;n<clip.getItemCount();n++)addShareUri(fs,clip.getItemAt(n).getUri(),i.getType()); else {Uri stream=i.getParcelableExtra(Intent.EXTRA_STREAM);if(stream!=null)addShareUri(fs,stream,i.getType());}
            p.put("files",fs);p.put("previewOnly",true);
            // Read a stream only when the sender granted it (a share made with startActivity sets this for its uris), so KALKI never
            // reads something with its own permissions that the sending app couldn't read itself.
            final int seq=++shareSeq;List<Uri> streams=(i.getFlags()&Intent.FLAG_GRANT_READ_URI_PERMISSION)!=0?readableStreams(fs):new ArrayList<>();
            if(streams.isEmpty()){pendingShareJson=p.toString();pendingShareSmall=null;dispatchPendingShare();return;}
            // Read the first image/PDF/text file off the main thread, then show the preview with its content attached.
            final String shareType=i.getType();final ContentResolver cr=getContentResolver();final String pkg=getPackageName();
            new Thread(()->{JSONObject c=null;for(int n=0;n<streams.size()&&n<10&&c==null;n++)c=ShareContent.read(cr,streams.get(n),shareType,pkg);final JSONObject found=c;runOnUiThread(()->finishShare(seq,p,found));},"kalki-share-read").start();
        } catch(Exception ignored){Toast.makeText(this,"Unable to preview shared content",Toast.LENGTH_SHORT).show();}
    }
    /** Bumped for every share, so a slow read of an older share never replaces a newer one. */
    private int shareSeq;
    /** The shared content:// streams of other apps, in order (file:// paths and KALKI's own files are left out). */
    private List<Uri> readableStreams(JSONArray fs){List<Uri> out=new ArrayList<>();String pkg=getPackageName();for(int n=0;n<fs.length();n++){Uri u=Uri.parse(fs.optJSONObject(n).optString("uri"));if(ShareContent.readable(u.getScheme(),u.getAuthority(),pkg))out.add(u);}return out;}
    private void finishShare(int seq,JSONObject p,JSONObject content){if(seq!=shareSeq)return;String small=null;
        try{if(content!=null){if(!content.has("skipped"))small=ShareContent.withoutContent(p,content.optString("name"),content.optString("mimeType")).toString();p.put(content.has("skipped")?"contentSkipped":"content",content);JSONArray fs=p.optJSONArray("files");
            // The provider's display name ("report.pdf") reads better than the last part of the uri ("1234").
            String src=content.optString("uri");if(fs!=null)for(int n=0;n<fs.length();n++){JSONObject f=fs.getJSONObject(n);if(src.equals(f.optString("uri"))){f.put("name",content.optString("name"));break;}}content.remove("uri");}}
        catch(Exception ex){ErrorLog.ignored("MainActivity.finishShare",ex);}
        // A big file can run out of memory as JSON: then only its name goes, marked too big.
        try{pendingShareJson=p.toString();pendingShareSmall=small;}catch(OutOfMemoryError ex){ErrorLog.ignored("MainActivity.finishShare",ex);pendingShareJson=small;pendingShareSmall=null;}
        dispatchPendingShare();}
    /** The pending share without its file content, sent if the full one runs out of memory on its way to the page. */
    private String pendingShareSmall;
    private void addShareUri(JSONArray fs,Uri u,String type)throws Exception{if(u==null)return;JSONObject f=new JSONObject();f.put("uri",u.toString());f.put("name",u.getLastPathSegment()==null?"Shared item":u.getLastPathSegment());f.put("mimeType",type==null?"application/octet-stream":type);fs.put(f);}
    /** A file picked with "Choose PDF/source/image": shown like a shared file (name and type only; the page never reads it). */
    private void showChosenFile(Uri u){if(u==null)return;try{String type=getContentResolver().getType(u),name=null;
        try(Cursor c=getContentResolver().query(u,new String[]{android.provider.OpenableColumns.DISPLAY_NAME},null,null,null)){if(c!=null&&c.moveToFirst())name=c.getString(0);}catch(Exception ex){ErrorLog.ignored("MainActivity.showChosenFile",ex);}
        JSONArray fs=new JSONArray();addShareUri(fs,u,type);if(name!=null&&!name.trim().isEmpty())fs.getJSONObject(0).put("name",name.trim());
        JSONObject p=new JSONObject();p.put("mimeType",type==null?"application/octet-stream":type);p.put("title",fs.getJSONObject(0).getString("name"));p.put("files",fs);p.put("previewOnly",true);
        pendingShareJson=p.toString();pendingShareSmall=null;dispatchPendingShare();}catch(Exception ex){ErrorLog.ignored("MainActivity.showChosenFile",ex);}}
    /**
     * Keeps the phone's AI key (used by voice commands) in step with the key saved on KALKI's own page: a new key typed on
     * the page is copied to the phone, a key removed on the page is removed from the phone, and a key removed in Jarvis
     * setup is removed from the page too. The key stays on this phone.
     */
    private void syncAiKey(){if(webView==null||!pageReady)return;String u=webView.getUrl();if(u==null||!isAppHost(Uri.parse(u)))return;
        if(GeminiClient.removedInSetup(this)){webView.evaluateJavascript("(function(){try{localStorage.removeItem('jarvis_api_key');return ''}catch(e){return ''}})()",v->GeminiClient.pageKeyRemoved(this));return;}
        webView.evaluateJavascript("(function(){try{return localStorage.getItem('jarvis_api_key')||''}catch(e){return null}})()",v->{try{if(v!=null&&!v.equals("null"))GeminiClient.syncFromPage(this,new org.json.JSONArray("["+v+"]").getString(0));}catch(Exception ex){ErrorLog.ignored("MainActivity.syncAiKey", ex);}});}
    @Override protected void onPause(){syncAiKey();super.onPause();}
    /** True once the page has loaded, so a shared item is shown once (not again on every later page load). */
    private boolean pageReady;
    /** The share preview lives on the main page only (not on Connectors or Settings). */
    private boolean onHomePage(){String u=webView.getUrl();String path=u==null?null:Uri.parse(u).getPath();return path==null||path.endsWith("/")||path.endsWith("/index.html");}
    private void dispatchPendingShare(){if(webView==null||pendingShareJson==null||!pageReady||!onAppPage||!onHomePage())return;final String json=pendingShareJson,small=pendingShareSmall;pendingShareJson=null;pendingShareSmall=null;
        webView.post(()->{try{webView.evaluateJavascript(shareScript(json),null);}catch(OutOfMemoryError ex){ErrorLog.ignored("MainActivity.dispatchPendingShare",ex);if(small!=null)webView.evaluateJavascript(shareScript(small),null);}});}
    private static String shareScript(String json){return "window.dispatchEvent(new CustomEvent('kalki-share',{detail:JSON.parse("+JSONObject.quote(json)+")}));";}
    private void dispatch(String event,String value){if(webView==null)return;webView.post(()->webView.evaluateJavascript("window.dispatchEvent(new CustomEvent("+JSONObject.quote(event)+",{detail:"+JSONObject.quote(value)+"}));",null));}
    private String JSONObjectQuote(String s){return org.json.JSONObject.quote(s);}
    @Override protected void onStart(){super.onStart();syncAiKey();
        // Back on screen: let the page's timers and animations run again (paused in onStop).
        if(webView!=null){webView.onResume();webView.resumeTimers();}
        // If "Hey Jarvis" was switched on but the listener died (app update, app disabled/re-enabled,
        // KALKI no longer the default assistant), opening the app brings it back. The app is in the
        // foreground here, so Android allows starting the microphone service.
        if(WakeWordService.isEnabled(this)&&!WakeWordService.running)WakeWordService.start(this,null);}
    @Override protected void onStop(){
        // Off screen: stop the page's JavaScript timers and animations so they use no CPU or battery in the background.
        // "Hey Jarvis" keeps working: it runs in WakeWordService, not in the page.
        if(webView!=null){webView.onPause();webView.pauseTimers();}super.onStop();}
    private boolean openExternalIfNeeded(Uri u){String scheme=u.getScheme();if(("http".equalsIgnoreCase(scheme)||"https".equalsIgnoreCase(scheme))&&isAppHost(u))return false;try{startActivity(new Intent(Intent.ACTION_VIEW,u));}catch(Exception e){Toast.makeText(this,"No app can open this link",Toast.LENGTH_SHORT).show();}return true;}
    /** KALKI's own pages stay in the app; other sites (YouTube, Google sign-in, ...) open in their app or the browser. */
    /** Inside KALKI's own folder on the host (other sites share github.io), e.g. /Jarvis-mobile/... */
    private boolean inAppPath(Uri u){String base=Uri.parse(BuildConfig.JARVIS_START_URL).getPath(),p=u.getPath();if(base==null||base.isEmpty()||base.equals("/"))return true;String dir=base.substring(0,base.lastIndexOf('/')+1);return p!=null&&p.startsWith(dir);}
    private boolean isAppHost(Uri u){String host=u.getHost(),appHost=Uri.parse(BuildConfig.JARVIS_START_URL).getHost();return host!=null&&host.equalsIgnoreCase(appHost);}
    /** Only KALKI's own site may use the microphone; other sites (for example inside a frame) are refused. */
    private boolean isTrustedOrigin(Uri o){return o!=null&&"https".equalsIgnoreCase(o.getScheme())&&isAppHost(o);}
    /** True while the page shown is KALKI's own site. The native bridges ignore calls from any other page. */
    private volatile boolean onAppPage;
    private boolean hasRecordAudioPermission(){return checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED;}
    private boolean hasCameraPermission(){return checkSelfPermission(Manifest.permission.CAMERA)==PackageManager.PERMISSION_GRANTED;}
    private boolean hasNotificationPermission(){return Build.VERSION.SDK_INT<33||checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)==PackageManager.PERMISSION_GRANTED;}
    private void requestWakePermissions(){ArrayList<String> p=new ArrayList<>();if(!hasRecordAudioPermission())p.add(Manifest.permission.RECORD_AUDIO);if(Build.VERSION.SDK_INT>=33&&!hasNotificationPermission())p.add(Manifest.permission.POST_NOTIFICATIONS);if(p.isEmpty())startWakeService();else requestPermissions(p.toArray(new String[0]),WAKE_REQUEST);}
    private void startNativeSpeech(String lang){if(speech==null)return;if(hasRecordAudioPermission()){speech.start(lang);return;}pendingSpeechLang=lang==null?"":lang;requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},SPEECH_REQUEST);}
    private void startWakeService(){if(!hasRecordAudioPermission())return;WakeWordService.setEnabled(this,true);}
    private void stopWakeService(){WakeWordService.setEnabled(this,false);}
    private final class NativeBridge{
        @JavascriptInterface public void enableWakeWord(){if(!onAppPage)return;runOnUiThread(MainActivity.this::requestWakePermissions);}
        @JavascriptInterface public void requestScreenCapture(){if(!onAppPage)return;advancedBridge.requestScreenCapture();}
        @JavascriptInterface public void requestCameraPermission(){if(!onAppPage)return;advancedBridge.requestCameraPermission();}
        @JavascriptInterface public void chooseSourceFile(){if(!onAppPage)return;advancedBridge.chooseSourceFile();}
        @JavascriptInterface public void launchSafeIntent(String action){if(!onAppPage)return;advancedBridge.launchSafeIntent(action);}
        @JavascriptInterface public boolean speechAvailable(){if(!onAppPage)return false;return speech!=null&&speech.isAvailable();}
        @JavascriptInterface public void startListening(String lang){if(!onAppPage)return;runOnUiThread(()->startNativeSpeech(lang));}
        @JavascriptInterface public void stopListening(){if(!onAppPage)return;runOnUiThread(()->{if(speech!=null)speech.stop();});}
        @JavascriptInterface public void speak(String text,String lang){if(!onAppPage)return;runOnUiThread(()->{if(speech!=null)speech.speak(text,lang);});}
        @JavascriptInterface public void stopSpeaking(){if(!onAppPage)return;runOnUiThread(()->{if(speech!=null)speech.stopSpeaking();});}
        @JavascriptInterface public void disableWakeWord(){if(!onAppPage)return;runOnUiThread(MainActivity.this::stopWakeService);}
        @JavascriptInterface public String permissionStatus(){if(!onAppPage)return "{}";return "{\"microphone\":"+hasRecordAudioPermission()+",\"camera\":"+hasCameraPermission()+",\"notifications\":"+hasNotificationPermission()+"}";}
        @JavascriptInterface public void openWhatsApp(){if(!onAppPage)return;runOnUiThread(()->{try{Intent i=getPackageManager().getLaunchIntentForPackage("com.whatsapp");if(i==null)i=getPackageManager().getLaunchIntentForPackage("com.whatsapp.w4b");if(i==null)throw new ActivityNotFoundException();startActivity(i);}catch(Exception e){if(!onAppPage)return;Toast.makeText(MainActivity.this,"WhatsApp is not installed",Toast.LENGTH_SHORT).show();}});}
        @JavascriptInterface public void openCamera(){if(!onAppPage)return;runOnUiThread(()->{try{startActivity(new Intent(android.provider.MediaStore.ACTION_IMAGE_CAPTURE));}catch(Exception e){if(!onAppPage)return;Toast.makeText(MainActivity.this,"No camera app is available",Toast.LENGTH_SHORT).show();}});}
        @JavascriptInterface public void openNotificationSettings(){if(!onAppPage)return;runOnUiThread(()->safeStart(()->startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE,getPackageName()))));}
        @JavascriptInterface public void openBatterySettings(){if(!onAppPage)return;runOnUiThread(()->{try{startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));}catch(Exception e){if(!onAppPage)return;startActivity(new Intent(Settings.ACTION_SETTINGS));}});}
        @JavascriptInterface public void openAssistantSetup(){if(!onAppPage)return;runOnUiThread(()->safeStart(()->startActivity(new Intent(MainActivity.this,AssistantSetupActivity.class))));}
        @JavascriptInterface public void openAppSettings(){if(!onAppPage)return;runOnUiThread(()->safeStart(()->startActivity(new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,Uri.parse("package:"+getPackageName())))));}
        /** Opens a WhatsApp chat with the message typed. The user still taps Send. */
        @JavascriptInterface public void whatsappToContact(String json){if(!onAppPage)return;runOnUiThread(()->{if(hasContactsPermission())openWhatsAppForCandidates(json);else{pendingWhatsApp=json;requestPermissions(new String[]{Manifest.permission.READ_CONTACTS},CONTACTS_REQUEST);}});}
        /** Typed chat: the phone's own answer for world time, unit conversions and dates, or "" to let the chat carry on. */
        @JavascriptInterface public String offlineAnswer(String text){if(!onAppPage)return "";try{String a=TypedAnswers.answer(text,System.currentTimeMillis(),java.time.ZoneId.systemDefault());return a==null?"":a;}catch(RuntimeException e){return "";}}
        @JavascriptInterface public String nativeVersion(){return "kalki-android-0.8.0-voice";}
    }
    @Override protected void onActivityResult(int req,int result,Intent data){super.onActivityResult(req,result,data);if(req==AdvancedIntelligenceBridge.SCREEN_CAPTURE_REQUEST&&advancedBridge!=null){advancedBridge.screenResult(result==RESULT_OK);return;}if(req==AdvancedIntelligenceBridge.FILE_REQUEST&&advancedBridge!=null){boolean ok=result==RESULT_OK&&data!=null&&data.getData()!=null;advancedBridge.fileResult(ok);if(ok)showChosenFile(data.getData());return;}if(req==FILE_REQUEST&&fileCallback!=null){Uri[] r=WebChromeClient.FileChooserParams.parseResult(result,data);fileCallback.onReceiveValue(r);fileCallback=null;}}
    private void safeStart(Runnable r){try{r.run();}catch(Exception e){Toast.makeText(this,"This phone has no such settings screen",Toast.LENGTH_SHORT).show();}}
    private boolean hasContactsPermission(){return checkSelfPermission(Manifest.permission.READ_CONTACTS)==PackageManager.PERMISSION_GRANTED;}
    /** Tries each {to,message} guess; the first name found in contacts wins. Never sends by itself. */
    private void openWhatsAppForCandidates(String json){
        try{JSONArray a=new JSONArray(json);if(a.length()==0)return;
            if(hasContactsPermission()){for(int i=0;i<a.length();i++){JSONObject o=a.getJSONObject(i);String num=findContactNumber(o.optString("to"));if(num!=null){openWhatsAppUrl("https://wa.me/"+num+"?text="+Uri.encode(o.optString("message")));return;}}}
            JSONObject first=a.getJSONObject(0);
            Toast.makeText(this,(hasContactsPermission()?"\""+first.optString("to")+"\" is not in your contacts.":"No contacts permission.")+" Pick the chat in WhatsApp.",Toast.LENGTH_LONG).show();
            openWhatsAppUrl("whatsapp://send?text="+Uri.encode(first.optString("message")));
        }catch(Exception e){Toast.makeText(this,"Could not open WhatsApp",Toast.LENGTH_SHORT).show();}
    }
    private void openWhatsAppUrl(String url){Intent i=new Intent(Intent.ACTION_VIEW,Uri.parse(url));for(String pkg:new String[]{"com.whatsapp","com.whatsapp.w4b",null}){try{i.setPackage(pkg);startActivity(i);return;}catch(Exception ex){ErrorLog.ignored("MainActivity", ex);}}Toast.makeText(this,"WhatsApp is not installed",Toast.LENGTH_SHORT).show();}
    /** Best phone-contact match for a spoken name, as digits with country code (10-digit numbers get 91). */
    private String findContactNumber(String name){
        if(name==null)return null;String q=name.trim().toLowerCase(Locale.ROOT);if(q.length()<2||q.matches(".*\\d.*"))return null;
        String best=null;int bestScore=0;
        try(Cursor c=getContentResolver().query(ContactsContract.CommonDataKinds.Phone.CONTENT_URI,new String[]{ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME,ContactsContract.CommonDataKinds.Phone.NUMBER},ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME+" LIKE ?",new String[]{"%"+q+"%"},null)){
            while(c!=null&&c.moveToNext()){String dn=c.getString(0),n=c.getString(1);if(dn==null||n==null)continue;String d=dn.trim().toLowerCase(Locale.ROOT);
                int score=d.equals(q)?4:(d.startsWith(q+" ")||d.endsWith(" "+q)||d.contains(" "+q+" "))?3:d.startsWith(q)?2:1;
                String num=normalizePhone(n);if(num!=null&&score>bestScore){best=num;bestScore=score;}}
        }catch(Exception ex){ErrorLog.ignored("MainActivity", ex);}
        return best;
    }
    private static String normalizePhone(String raw){String d=raw.replaceAll("[^0-9]","");if(raw.trim().startsWith("+"))return d.length()>=8?d:null;if(d.startsWith("00"))d=d.substring(2);else if(d.length()==11&&d.startsWith("0"))d="91"+d.substring(1);else if(d.length()==10)d="91"+d;return d.length()>=8?d:null;}
    @Override public void onRequestPermissionsResult(int c,String[] p,int[] r){super.onRequestPermissionsResult(c,p,r);if(c==AdvancedIntelligenceBridge.CAMERA_REQUEST&&advancedBridge!=null){advancedBridge.cameraResult(hasCameraPermission());return;}if(c==CONTACTS_REQUEST){String j=pendingWhatsApp;pendingWhatsApp=null;if(j!=null)openWhatsAppForCandidates(j);return;}if(c==SPEECH_REQUEST){String l=pendingSpeechLang;pendingSpeechLang=null;if(hasRecordAudioPermission())speech.start(l);else dispatch("jarvis-native-speech","{\"type\":\"error\",\"error\":\"not-allowed\"}");return;}if(c==AUDIO_REQUEST&&pendingPermissionRequest!=null){if(hasRecordAudioPermission()&&isTrustedOrigin(pendingPermissionRequest.getOrigin()))pendingPermissionRequest.grant(new String[]{PermissionRequest.RESOURCE_AUDIO_CAPTURE});else pendingPermissionRequest.deny();pendingPermissionRequest=null;}else if(c==WAKE_REQUEST&&hasRecordAudioPermission()&&hasNotificationPermission())startWakeService();else if(c==WAKE_REQUEST&&webView!=null)webView.evaluateJavascript("document.getElementById('wake-word-toggle')?.click();document.getElementById('wake-word-toggle')&&(document.getElementById('wake-word-toggle').checked=false);",null);}
    @Override public void onBackPressed(){if(webView!=null&&webView.canGoBack())webView.goBack();else super.onBackPressed();}
    @Override protected void onDestroy(){/* Jarvis keeps listening after the app closes; turn it off in Jarvis setup or the notification. */if(speech!=null)speech.destroy();if(fileCallback!=null)fileCallback.onReceiveValue(null);if(webView!=null){webView.removeJavascriptInterface("JarvisNative");webView.removeJavascriptInterface("JarvisAdvanced");webView.removeJavascriptInterface("JarvisAutomation");webView.destroy();}super.onDestroy();}
}

