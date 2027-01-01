package com.growthos.jarvis;

import android.Manifest;
import android.app.Activity;
import android.content.*;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.*;
import android.webkit.*;
import android.widget.Toast;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.*;

/** Thin, secure WebView shell with explicit, preview-only Android share handoff. */
public final class MainActivity extends Activity {
    private static final int AUDIO_REQUEST=41, WAKE_REQUEST=42, FILE_REQUEST=43, SPEECH_REQUEST=44, CONTACTS_REQUEST=45, WAKE_NOTIFY_REQUEST=46;
    private WebView webView; private PermissionRequest pendingPermissionRequest; private FilePicker filePicker;
    private String pendingShareJson; private String pendingWhatsApp; private String pendingCall; private SpeechBridge speech; private PageVoice voice; private String pendingSpeechLang;
    @Override protected void onCreate(Bundle state){ super.onCreate(state); ClearHistory.page=this::syncAiKey; AgentTyped.page=say->{if(onAppPage)dispatch("jarvis-native-job",say);};
        filePicker=new FilePicker(this,FILE_REQUEST); root=new android.widget.FrameLayout(this); offlineView=OfflineView.build(this,this::retryLoad,this::openTalk); offlineView.setVisibility(android.view.View.GONE); opening=OfflineView.opening(this); root.addView(opening); root.addView(offlineView); setContentView(root);
        speech=new SpeechBridge(this,json->dispatch("jarvis-native-speech",json)); voice=new PageVoice(this,json->{if(onAppPage)dispatch("jarvis-native-voice",json);});
        String url=BuildConfig.JARVIS_START_URL; if(!url.startsWith("https://")){Toast.makeText(this,"KALKI URL must use HTTPS",Toast.LENGTH_LONG).show();return;} openWeb(url); handleIntent(getIntent()); watchNetwork(); }
    private android.widget.FrameLayout root;
    /** The K of the logo, over the page until it has something to show. */
    private android.view.View opening;
    /** Makes the page's WebView (under the offline screen) and loads url: at start, and again after Android closed the page's process. */
    private void openWeb(String url){ mainFrameFailed=false; webView=new WebView(this); webView.setBackgroundColor(android.graphics.Color.BLACK); opening.setVisibility(android.view.View.VISIBLE); root.addView(webView,0); WebSettings s=webView.getSettings(); s.setCacheMode(cacheModeNow()); s.setJavaScriptEnabled(true); s.setDomStorageEnabled(true); s.setMediaPlaybackRequiresUserGesture(true); s.setAllowFileAccess(false); s.setAllowContentAccess(true); s.setAllowFileAccessFromFileURLs(false); s.setAllowUniversalAccessFromFileURLs(false); s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW); s.setSafeBrowsingEnabled(true);
        // Off screen, Android may close the page's process (often 100 MB or more) when other apps need the memory.
        webView.setRendererPriorityPolicy(WebView.RENDERER_PRIORITY_IMPORTANT,true);
        webView.addJavascriptInterface(new NativeBridge(),"JarvisNative");
        webView.addJavascriptInterface(new AutomationBridge(this,()->onAppPage),"JarvisAutomation"); webView.setWebViewClient(new WebViewClient(){
            @Override public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest r){return r.isForMainFrame()&&openExternalIfNeeded(r.getUrl());}
            @Override public boolean shouldOverrideUrlLoading(WebView v,String u){return openExternalIfNeeded(Uri.parse(u));}
            @Override public void onPageStarted(WebView v,String u,android.graphics.Bitmap f){pageReady=false;mainFrameFailed=false;voice.able(false);onAppPage=u!=null&&isAppPage(Uri.parse(u));super.onPageStarted(v,u,f);}
            @Override public void onPageCommitVisible(WebView v,String u){opening.setVisibility(android.view.View.GONE);}
            @Override public void onPageFinished(WebView v,String u){opening.setVisibility(android.view.View.GONE);onAppPage=!mainFrameFailed&&u!=null&&isAppPage(Uri.parse(u));super.onPageFinished(v,u);if(mainFrameFailed)return;offlineView.setVisibility(android.view.View.GONE);v.getSettings().setCacheMode(cacheModeNow());pageReady=true;dispatchPendingShare();syncAiKey();if(onScreen)voice.shown();}
            // The page itself could not load (offline, no cache yet): the native fallback, never the browser's error page.
            // The error page is not the app page, so the bridges ignore it.
            @Override public void onReceivedError(WebView v,WebResourceRequest r,WebResourceError e){if(r==null||!r.isForMainFrame())return;mainFrameFailed=true;onAppPage=false;pageReady=false;
                Uri u=r.getUrl();failedUrl=u!=null&&"https".equalsIgnoreCase(u.getScheme())&&isAppPage(u)?u.toString():BuildConfig.JARVIS_START_URL;offlineView.setVisibility(android.view.View.VISIBLE);}
            // Without this, Android closes the whole app, "Hey Jarvis" included, when the page's process dies.
            @Override public boolean onRenderProcessGone(WebView v,RenderProcessGoneDetail d){pageGone(v,d!=null&&d.didCrash());return true;}
        });
        webView.setWebChromeClient(new WebChromeClient(){
            @Override public void onPermissionRequest(final PermissionRequest r){runOnUiThread(()->{if(hasRecordAudioPermission()&&isTrustedOrigin(r.getOrigin()))r.grant(new String[]{PermissionRequest.RESOURCE_AUDIO_CAPTURE});else if(!hasRecordAudioPermission()){pendingPermissionRequest=r;requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},AUDIO_REQUEST);}else r.deny();});}
            // Every accept type (PDF, text, images), several files when the input allows it, and the camera for a capture input.
            @Override public boolean onShowFileChooser(WebView v,ValueCallback<Uri[]> cb,FileChooserParams p){return filePicker.show(cb,p);}
        });
        webView.loadUrl(url); }
    /** The page to load when the app comes back after its process was closed; null while the page is alive. */
    private String reopenUrl; private boolean onScreen; private long lastCrashAt;
    private static final long CRASH_AGAIN_MS=30_000L;
    /** The page's process is gone: drop the dead view. Opened again at once on screen, or when the app is next opened. */
    private void pageGone(WebView v,boolean crashed){
        if(v==webView){String u=v.getUrl();reopenUrl=u!=null&&isAppPage(Uri.parse(u))?u:BuildConfig.JARVIS_START_URL;webView=null;pageReady=false;onAppPage=false;pendingPermissionRequest=null;}
        root.removeView(v);v.destroy();
        if(webView!=null||!onScreen||isFinishing())return;
        long now=SystemClock.elapsedRealtime();boolean again=crashed&&lastCrashAt>0&&now-lastCrashAt<CRASH_AGAIN_MS;if(crashed)lastCrashAt=now;
        // A page that keeps crashing is not reloaded in a loop: the fallback screen with its Retry button shows instead.
        if(again){failedUrl=reopenUrl;offlineView.setVisibility(android.view.View.VISIBLE);}else reopenPage();}
    private void reopenPage(){if(webView!=null||reopenUrl==null||isDestroyed())return;String u=reopenUrl;reopenUrl=null;openWeb(u);}
    /** The native "no internet" screen over the WebView; the page to load again on Retry. */
    private android.view.View offlineView; private volatile boolean mainFrameFailed; private String failedUrl;
    /** Offline: the copy of KALKI saved by the last visit, if any; online: the normal web rules. */
    private int cacheModeNow(){return OfflineView.cacheMode(OfflineView.online(this));}
    private void retryLoad(){if(webView==null){reopenPage();return;}webView.getSettings().setCacheMode(cacheModeNow());Toast.makeText(this,"Trying again…",Toast.LENGTH_SHORT).show();webView.loadUrl(failedUrl==null?BuildConfig.JARVIS_START_URL:failedUrl);}
    /** Follows the connection: a validated network loads normally (and retries the offline screen once); a lost one uses the saved copy. */
    private android.net.ConnectivityManager.NetworkCallback netWatch; private boolean autoRetried;
    private void watchNetwork(){android.net.ConnectivityManager cm=(android.net.ConnectivityManager)getSystemService(CONNECTIVITY_SERVICE);if(cm==null)return;
        android.net.ConnectivityManager.NetworkCallback cb=new android.net.ConnectivityManager.NetworkCallback(){
            @Override public void onCapabilitiesChanged(android.net.Network n,android.net.NetworkCapabilities nc){if(OfflineView.online(nc.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET),nc.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_VALIDATED)))runOnUiThread(MainActivity.this::networkBack);}
            @Override public void onLost(android.net.Network n){runOnUiThread(MainActivity.this::networkLost);}};
        try{cm.registerDefaultNetworkCallback(cb);netWatch=cb;}catch(RuntimeException e){ErrorLog.ignored("MainActivity.watchNetwork",e);}}
    private void networkBack(){if(webView==null||isDestroyed())return;webView.getSettings().setCacheMode(OfflineView.cacheMode(true));
        // Once per reconnection, so a site that is down doesn't reload on every signal change.
        if(offlineView!=null&&offlineView.getVisibility()==android.view.View.VISIBLE&&!autoRetried){autoRetried=true;retryLoad();}}
    private void networkLost(){autoRetried=false;if(webView!=null&&!isDestroyed())webView.getSettings().setCacheMode(OfflineView.cacheMode(false));}
    /** Reads the contacts and the app list off the main thread, so the first typed "call amma" or "open camera" doesn't stall the page. */
    private void warmCaches(){final Context app=getApplicationContext();final boolean contacts=hasContactsPermission();
        new Thread(()->{try{LauncherApps.get(app);if(contacts)Contacts.withNumbers(app);}catch(RuntimeException e){ErrorLog.ignored("MainActivity.warmCaches",e);}},"kalki-warm").start();}
    /** Voice commands work without internet: "Talk to KALKI" takes one, like the launcher shortcut. */
    private void openTalk(){safeStart(()->startActivity(new Intent(this,TalkActivity.class)));}
    @Override protected void onNewIntent(Intent i){super.onNewIntent(i);setIntent(i);handleIntent(i);}
    private void handleIntent(Intent i){
        if(i==null)return; String a=i.getAction(); Uri u=i.getData();
        // A link to KALKI's own site (from a browser, a message, a QR code) opens that page here; anything else is ignored.
        if(Intent.ACTION_VIEW.equals(a)&&u!=null){if("https".equalsIgnoreCase(u.getScheme())&&isAppPage(u)){if(webView!=null)webView.loadUrl(u.toString());else reopenUrl=u.toString();}return;}
        if(!Intent.ACTION_SEND.equals(a)&&!Intent.ACTION_SEND_MULTIPLE.equals(a))return;
        try { JSONObject p=new JSONObject(); p.put("mimeType",i.getType()==null?"application/octet-stream":i.getType());
            CharSequence title=i.getCharSequenceExtra(Intent.EXTRA_TITLE), text=i.getCharSequenceExtra(Intent.EXTRA_TEXT);
            if(Intent.ACTION_SEND.equals(a)&&SheetSetupActivity.takes(this,text,i.getCharSequenceExtra(Intent.EXTRA_SUBJECT)))return; // the link of a Google Sheet: Jarvis keeps the sheet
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
    /**
     * Keeps the phone's AI key (used by voice commands) in step with the key saved on KALKI's own page: a new key typed on
     * the page is copied to the phone, a key removed on the page is removed from the phone, and a key removed in Jarvis
     * setup is removed from the page too. The key stays on this phone. The page's chat is cleared here after a spoken
     * "clear history" ({@link ClearHistory}).
     */
    private void syncAiKey(){if(webView==null||!pageReady)return;String u=webView.getUrl();if(u==null||!isAppPage(Uri.parse(u)))return;
        if(ClearHistory.pageWaits(this))webView.evaluateJavascript(ClearHistory.ON_PAGE,v->ClearHistory.pageCleared(this)); // "clear history" was said to Jarvis
        if(GeminiClient.removedInSetup(this)){webView.evaluateJavascript(PageKeys.CLEAR,v->PageKeys.cleared(this));return;}
        webView.evaluateJavascript(PageKeys.READ,v->PageKeys.fromPage(this,v));}
    @Override protected void onPause(){syncAiKey();super.onPause();}
    /** True once the page has loaded, so a shared item is shown once (not again on every later page load). */
    private boolean pageReady;
    /** The share preview lives on the main page only (not on Connectors or Settings). */
    private boolean onHomePage(){String u=webView.getUrl();String path=u==null?null:Uri.parse(u).getPath();return path==null||path.endsWith("/")||path.endsWith("/index.html");}
    private void dispatchPendingShare(){if(webView==null||pendingShareJson==null||!pageReady||!onAppPage||!onHomePage())return;final String json=pendingShareJson,small=pendingShareSmall;pendingShareJson=null;pendingShareSmall=null;final WebView w=webView;
        w.post(()->{try{w.evaluateJavascript(shareScript(json),null);}catch(OutOfMemoryError ex){ErrorLog.ignored("MainActivity.dispatchPendingShare",ex);if(small!=null)w.evaluateJavascript(shareScript(small),null);}});}
    private static String shareScript(String json){return "window.dispatchEvent(new CustomEvent('kalki-share',{detail:JSON.parse("+JSONObject.quote(json)+")}));";}
    private void dispatch(String event,String value){final WebView w=webView;if(w==null)return;w.post(()->w.evaluateJavascript("window.dispatchEvent(new CustomEvent("+JSONObject.quote(event)+",{detail:"+JSONObject.quote(value)+"}));",null));}
    @Override protected void onStart(){onScreen=true;reopenPage();super.onStart();syncAiKey();warmCaches();
        // Back on screen: let the page's timers and animations run again (paused in onStop).
        if(webView!=null){webView.onResume();webView.resumeTimers();webView.getSettings().setCacheMode(cacheModeNow());}voice.shown();
        // If "Hey Jarvis" was switched on but the listener died (app update, app disabled/re-enabled,
        // KALKI no longer the default assistant), opening the app brings it back. The app is in the
        // foreground here, so Android allows starting the microphone service.
        if(WakeWordService.isEnabled(this)&&!WakeWordService.running)WakeWordService.start(this,null);}
    @Override protected void onStop(){
        onScreen=false;voice.hidden();
        // Off screen: stop the page's JavaScript timers and animations so they use no CPU or battery in the background.
        // "Hey Jarvis" keeps working: it runs in WakeWordService, not in the page.
        if(webView!=null){webView.onPause();webView.pauseTimers();}super.onStop();}
    private boolean openExternalIfNeeded(Uri u){String scheme=u.getScheme();if(("http".equalsIgnoreCase(scheme)||"https".equalsIgnoreCase(scheme))&&isAppPage(u))return false;try{startActivity(new Intent(Intent.ACTION_VIEW,u));}catch(Exception e){Toast.makeText(this,"No app can open this link",Toast.LENGTH_SHORT).show();}return true;}
    /**
     * KALKI's own pages (the start page's folder on its host) stay in the app with the bridges; other sites, and other
     * folders on the same host (other projects on github.io), open in their app or the browser.
     */
    private boolean isAppPage(Uri u){return isAppHost(u)&&inAppPath(Uri.parse(BuildConfig.JARVIS_START_URL).getPath(),u.getPath());}
    /** Inside the start page's folder: start "/Jarvis-mobile/frontend/" allows "/Jarvis-mobile/frontend/settings.html", not "/other-repo/". Plain Java (unit-tested). */
    static boolean inAppPath(String base,String p){if(base==null||base.isEmpty()||base.equals("/"))return true;String dir=base.substring(0,base.lastIndexOf('/')+1);if(dir.equals("/")){if(base.indexOf('.')>=0)return true;dir=base+"/";}
        if(p==null)return false;if(p.contains("/../")||p.endsWith("/.."))return false;return p.regionMatches(true,0,dir,0,dir.length())||(p+"/").equalsIgnoreCase(dir);}
    private boolean isAppHost(Uri u){String host=u.getHost(),appHost=Uri.parse(BuildConfig.JARVIS_START_URL).getHost();return host!=null&&host.equalsIgnoreCase(appHost);}
    /** Only KALKI's own site may use the microphone; other sites (for example inside a frame) are refused. */
    private boolean isTrustedOrigin(Uri o){return o!=null&&"https".equalsIgnoreCase(o.getScheme())&&isAppHost(o);}
    /** True while the page shown is KALKI's own site. The native bridges ignore calls from any other page. */
    private volatile boolean onAppPage;
    private boolean hasRecordAudioPermission(){return checkSelfPermission(Manifest.permission.RECORD_AUDIO)==PackageManager.PERMISSION_GRANTED;}
    private boolean hasNotificationPermission(){return Build.VERSION.SDK_INT<33||checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)==PackageManager.PERMISSION_GRANTED;}
    /** "Hey Jarvis" needs only the microphone. The notification permission is asked after, and a no keeps it listening. */
    private void requestWakePermissions(){if(!hasRecordAudioPermission()){requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},WAKE_REQUEST);return;}startWakeService();askWakeNotifications();}
    private void askWakeNotifications(){if(!hasNotificationPermission())requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS},WAKE_NOTIFY_REQUEST);}
    /** Tells the settings page what really happened, so its switch shows the truth. */
    private void wakeStateToPage(String note){try{dispatch("jarvis-native-wake",new JSONObject().put("enabled",wakeOn()).put("note",note==null?"":note).toString());}catch(org.json.JSONException ex){ErrorLog.ignored("MainActivity.wakeStateToPage",ex);}}
    private void startNativeSpeech(String lang){if(speech==null)return;if(hasRecordAudioPermission()){speech.start(lang);return;}pendingSpeechLang=lang==null?"":lang;requestPermissions(new String[]{Manifest.permission.RECORD_AUDIO},SPEECH_REQUEST);}
    /** "Hey Jarvis" is really on: switched on and the microphone allowed (a refused or revoked mic means it can't listen). */
    private boolean wakeOn(){return WakeWordService.isEnabled(this)&&hasRecordAudioPermission();}
    private void startWakeService(){if(!hasRecordAudioPermission())return;WakeWordService.setEnabled(this,true);}
    private void stopWakeService(){WakeWordService.setEnabled(this,false);}
    private final class NativeBridge{
        @JavascriptInterface public void enableWakeWord(){if(!onAppPage)return;runOnUiThread(MainActivity.this::requestWakePermissions);}
        @JavascriptInterface public boolean speechAvailable(){if(!onAppPage)return false;return speech!=null&&speech.isAvailable();}
        @JavascriptInterface public void startListening(String lang){if(!onAppPage)return;runOnUiThread(()->startNativeSpeech(lang));}
        @JavascriptInterface public void stopListening(){if(!onAppPage)return;runOnUiThread(()->{if(speech!=null)speech.stop();});}
        @JavascriptInterface public void speak(String text,String lang){if(!onAppPage)return;runOnUiThread(()->{if(speech!=null)speech.speak(text,lang);});}
        @JavascriptInterface public void stopSpeaking(){if(!onAppPage)return;runOnUiThread(()->{if(speech!=null)speech.stopSpeaking();});}
        /** The page's microphone as a real-time conversation. False when it can't be one (no Gemini key or internet, switched off, no microphone yet): the page then listens and answers in turns. */
        @JavascriptInterface public boolean startTalk(){if(!onAppPage||!PageVoice.canTalk(MainActivity.this))return false;runOnUiThread(()->{if(speech!=null)speech.stopSpeaking();voice.start();});return true;}
        /** The page shows the spoken conversation itself (frontend/live-voice.js). */
        @JavascriptInterface public void showsVoice(){if(!onAppPage)return;runOnUiThread(()->voice.able(true));}
        @JavascriptInterface public void stopTalk(){if(!onAppPage)return;runOnUiThread(()->voice.stop());}
        @JavascriptInterface public void disableWakeWord(){if(!onAppPage)return;runOnUiThread(MainActivity.this::stopWakeService);}
        @JavascriptInterface public void openAssistantSetup(){if(!onAppPage)return;runOnUiThread(()->safeStart(()->startActivity(new Intent(MainActivity.this,AssistantSetupActivity.class))));}
        /** Opens a WhatsApp chat with the message typed. The user still taps Send. */
        @JavascriptInterface public void whatsappToContact(String json){if(!onAppPage)return;runOnUiThread(()->{if(hasContactsPermission())openWhatsAppForCandidates(json);else{boolean asking=pendingCall!=null||pendingWhatsApp!=null;pendingWhatsApp=json;if(!asking)requestPermissions(new String[]{Manifest.permission.READ_CONTACTS},CONTACTS_REQUEST);}});}
        /** The settings page's wake-word switch shows whether "Hey Jarvis" is really on. */
        @JavascriptInterface public boolean isWakeWordEnabled(){if(!onAppPage)return false;return wakeOn();}
        /**
         * Typed phone actions (call, open an app, battery, torch, alarm, timer, volume): {"handled":true,"say":"..."} or
         * {"handled":false} for anything else. A call only opens the dialer with the number; the user taps Call.
         */
        @JavascriptInterface public String runCommand(String text){if(!onAppPage||text==null||text.length()>TypedCommands.MAX_TEXT)return TypedCommands.notHandled();
            String r=TypedCommands.run(MainActivity.this,text,MainActivity.this::startTyped);
            // "call amma" before Contacts is allowed: ask for it, then run the same text again (see onRequestPermissionsResult).
            if(TypedCommands.wantsContacts(r)){final String t=text;runOnUiThread(()->{boolean asking=pendingCall!=null||pendingWhatsApp!=null;pendingCall=t;if(!asking)requestPermissions(new String[]{Manifest.permission.READ_CONTACTS},CONTACTS_REQUEST);});}
            return r;}
        /** The AIs whose keys are saved in Jarvis setup ("Gemini, Groq"), or "": the page's chat then asks the app (see PageChat). Names only, never a key. */
        @JavascriptInterface public String aiNames(){return onAppPage?PageChat.ais(MainActivity.this):"";}
        /** A question of the page's chat for those AIs. The answer comes back in jarvis-native-ai events. */
        @JavascriptInterface public void askAi(String id,String json){if(!onAppPage)return;final Context app=getApplicationContext();new Thread(()->PageChat.ask(app,id,json,r->{if(onAppPage)dispatch("jarvis-native-ai",r);}),"kalki-page-chat").start();}
        /** Typed chat: the phone's own answer for world time, unit conversions and dates, or "" to let the chat carry on. */
        @JavascriptInterface public String offlineAnswer(String text){if(!onAppPage)return "";try{String a=TypedAnswers.answer(text,System.currentTimeMillis(),java.time.ZoneId.systemDefault());return a==null?"":a;}catch(RuntimeException e){return "";}}
    }
    @Override protected void onActivityResult(int req,int result,Intent data){super.onActivityResult(req,result,data);if(req==FILE_REQUEST&&filePicker!=null)filePicker.onResult(result,data);}
    /** Starts a typed phone action's screen (the dialer, an app, the Clock) while KALKI's own page is shown. */
    private void startTyped(Intent i){runOnUiThread(()->{if(!onAppPage)return;try{startActivity(i);}catch(RuntimeException e){ErrorLog.ignored("MainActivity.startTyped",e);Toast.makeText(MainActivity.this,"This phone could not open that",Toast.LENGTH_SHORT).show();}});}
    /** The typed call that waited for Contacts: run again once allowed (contacts are read off the main thread), else say why not. */
    private void finishPendingCall(String text){if(!hasContactsPermission()){Toast.makeText(this,TypedCommands.CONTACTS_DENIED,Toast.LENGTH_LONG).show();return;}
        new Thread(()->{String say;try{say=TypedCommands.sayOf(TypedCommands.run(this,text,this::startTyped));}catch(RuntimeException e){ErrorLog.ignored("MainActivity.finishPendingCall",e);say=null;}
            final String s=say==null?"I couldn't find that name in your contacts.":say;runOnUiThread(()->Toast.makeText(this,s,Toast.LENGTH_LONG).show());},"kalki-typed-call").start();}
    private void safeStart(Runnable r){try{r.run();}catch(Exception e){Toast.makeText(this,"This phone has no such settings screen",Toast.LENGTH_SHORT).show();}}
    private boolean hasContactsPermission(){return checkSelfPermission(Manifest.permission.READ_CONTACTS)==PackageManager.PERMISSION_GRANTED;}
    /** Tries each {to,message} guess; the first name found in contacts wins. Never sends by itself. Contacts are read off the UI thread. */
    private void openWhatsAppForCandidates(String json){
        final JSONArray a;try{a=new JSONArray(json);}catch(org.json.JSONException e){ErrorLog.ignored("MainActivity.openWhatsAppForCandidates",e);Toast.makeText(this,"Could not open WhatsApp",Toast.LENGTH_SHORT).show();return;}
        if(a.length()==0)return;final boolean allowed=hasContactsPermission();
        new Thread(()->{String url=null,note=null;
            try{if(allowed){List<AppMatcher.App> people=Contacts.withNumbers(this);for(int i=0;i<a.length()&&url==null&&note==null;i++){JSONObject o=a.getJSONObject(i);ContactPick p=findContactNumber(o.optString("to"),people);
                    if(p.number!=null)url="https://wa.me/"+p.number+"?text="+Uri.encode(o.optString("message"));else if(p.choices!=null)note=p.choices;}}
                if(url==null){JSONObject first=a.getJSONObject(0);if(note==null)note=allowed?"\""+first.optString("to")+"\" is not in your contacts.":"No contacts permission.";url="whatsapp://send?text="+Uri.encode(first.optString("message"));}
            }catch(org.json.JSONException|RuntimeException e){ErrorLog.ignored("MainActivity.openWhatsAppForCandidates",e);}
            final String go=url,say=note;
            runOnUiThread(()->{if(say!=null)Toast.makeText(this,say+" Pick the chat in WhatsApp.",Toast.LENGTH_LONG).show();if(go!=null)openWhatsAppUrl(go);else Toast.makeText(this,"Could not open WhatsApp",Toast.LENGTH_SHORT).show();});
        },"kalki-wa-contact").start();
    }
    private void openWhatsAppUrl(String url){Intent i=new Intent(Intent.ACTION_VIEW,Uri.parse(url));for(String pkg:new String[]{"com.whatsapp","com.whatsapp.w4b",null}){try{i.setPackage(pkg);startActivity(i);return;}catch(Exception ex){ErrorLog.ignored("MainActivity", ex);}}Toast.makeText(this,"WhatsApp is not installed",Toast.LENGTH_SHORT).show();}
    /** A contact lookup: the number (digits with country code), or which people share the name, or neither. */
    static final class ContactPick{final String number,choices;ContactPick(String number,String choices){this.number=number;this.choices=choices;}}
    /**
     * The number for a name, matched the same way as voice commands ("amma", "ravi work", a name saved in Hindi or Telugu,
     * the default number first). A typed phone number is used as it is. Several people with the name: none is picked.
     */
    static ContactPick findContactNumber(String name,List<AppMatcher.App> people){
        if(name==null)return new ContactPick(null,null);String q=name.trim();
        if(q.matches("\\+?[\\d\\s()-]{8,}"))return new ContactPick(Contacts.normalizePhone(q),null);
        if(q.length()<2||people==null||people.isEmpty())return new ContactPick(null,null);
        List<AppMatcher.App> same=AppMatcher.sameNameChoices(q,people);
        if(!same.isEmpty()){boolean alike=AppMatcher.notNamed(q,same);StringBuilder b=new StringBuilder(alike?"Couldn't find \"":"More than one contact is called \"").append(q).append(alike?"\". Did you mean ":"\": ");for(int i=0;i<same.size();i++)b.append(i==0?"":alike&&i==same.size()-1?" or ":", ").append(same.get(i).label);return new ContactPick(null,b.append(alike?"?":".").toString());}
        AppMatcher.App p=AppMatcher.matchName(q,people);return new ContactPick(p==null?null:p.packageName,null);
    }
    @Override public void onRequestPermissionsResult(int c,String[] p,int[] r){super.onRequestPermissionsResult(c,p,r);if(filePicker!=null)filePicker.onAnswer(c);if(c==CONTACTS_REQUEST){String j=pendingWhatsApp,call=pendingCall;pendingWhatsApp=null;pendingCall=null;if(j!=null)openWhatsAppForCandidates(j);if(call!=null)finishPendingCall(call);return;}if(c==SPEECH_REQUEST){String l=pendingSpeechLang;pendingSpeechLang=null;if(hasRecordAudioPermission())speech.start(l);else dispatch("jarvis-native-speech","{\"type\":\"error\",\"error\":\"not-allowed\"}");return;}if(c==AUDIO_REQUEST&&pendingPermissionRequest!=null){if(hasRecordAudioPermission()&&isTrustedOrigin(pendingPermissionRequest.getOrigin()))pendingPermissionRequest.grant(new String[]{PermissionRequest.RESOURCE_AUDIO_CAPTURE});else pendingPermissionRequest.deny();pendingPermissionRequest=null;}else if(c==WAKE_REQUEST){if(hasRecordAudioPermission()){startWakeService();wakeStateToPage("");askWakeNotifications();}else{Toast.makeText(this,"\u201cHey Jarvis\u201d needs the microphone. It stays off.",Toast.LENGTH_LONG).show();wakeStateToPage("mic-denied");}}
        else if(c==WAKE_NOTIFY_REQUEST&&!hasNotificationPermission()&&WakeWordService.isEnabled(this)){Toast.makeText(this,"\u201cHey Jarvis\u201d is on. Without notifications you won't see its status; turn it off in Jarvis setup or Settings.",Toast.LENGTH_LONG).show();wakeStateToPage("no-notifications");}}
    @Override public void onBackPressed(){if(webView!=null&&webView.canGoBack())webView.goBack();else super.onBackPressed();}
    @Override protected void onDestroy(){ClearHistory.page=null;AgentTyped.page=null;/* Jarvis keeps listening after the app closes; turn it off in Jarvis setup or the notification. */if(netWatch!=null){try{((android.net.ConnectivityManager)getSystemService(CONNECTIVITY_SERVICE)).unregisterNetworkCallback(netWatch);}catch(RuntimeException e){ErrorLog.ignored("MainActivity.onDestroy",e);}netWatch=null;}if(speech!=null)speech.destroy();if(filePicker!=null)filePicker.cancel();if(webView!=null){webView.removeJavascriptInterface("JarvisNative");webView.removeJavascriptInterface("JarvisAutomation");webView.destroy();}super.onDestroy();}
}

