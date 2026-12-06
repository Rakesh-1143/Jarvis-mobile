package com.growthos.jarvis;

import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.Bundle;
import android.os.RemoteException;
import android.provider.Settings;
import android.speech.RecognitionListener;
import android.speech.RecognitionService;
import android.speech.SpeechRecognizer;
import java.util.ArrayList;
import java.util.List;

/**
 * Android requires every assistant to name a speech recognition service, and when the user
 * picks KALKI as assistant Android may also make it the phone's default voice input.
 * KALKI has no speech engine of its own, so this passes every request on to the phone's
 * real recognizer (usually the Google app). Without it, voice typing on the phone would break.
 */
public final class JarvisRecognitionService extends RecognitionService {
    private SpeechRecognizer inner;

    /** The recognizer that last started listening for Jarvis; tried first next time. */
    private static volatile ComponentName lastWorked;

    static void worked(ComponentName cn) { if (cn != null) lastWorked = cn; }

    /**
     * The phone's real speech recognizers (never this app), best first: the one that worked last time, the Google app,
     * the phone's own default voice input (on some phones, like the moto g31, that is "Speech Services by Google"),
     * then any other. Jarvis falls back down this list when one doesn't start.
     */
    static List<ComponentName> delegates(Context c) {
        List<String> all = new ArrayList<>();
        for (ResolveInfo r : c.getPackageManager().queryIntentServices(new Intent(RecognitionService.SERVICE_INTERFACE), PackageManager.GET_META_DATA)) {
            if (r.serviceInfo == null || c.getPackageName().equals(r.serviceInfo.packageName)) continue;
            all.add(r.serviceInfo.packageName + "/" + r.serviceInfo.name);
        }
        String def = null;
        try { def = Settings.Secure.getString(c.getContentResolver(), "voice_recognition_service"); } catch (RuntimeException ex) { ErrorLog.ignored("JarvisRecognitionService.delegates", ex); }
        ComponentName last = lastWorked, d = def == null || def.isEmpty() ? null : ComponentName.unflattenFromString(def);
        List<ComponentName> out = new ArrayList<>();
        for (String s : order(all, last == null ? null : last.getPackageName() + "/" + last.getClassName(), d == null ? null : d.getPackageName() + "/" + d.getClassName())) {
            int slash = s.indexOf('/');
            out.add(new ComponentName(s.substring(0, slash), s.substring(slash + 1)));
        }
        return out;
    }

    /** Plain ordering of "package/class" names (unit-tested): last worked, Google app, phone default, then the rest; only installed ones, no repeats. */
    static List<String> order(List<String> installed, String last, String phoneDefault) {
        List<String> out = new ArrayList<>();
        if (last != null && installed.contains(last)) out.add(last);
        for (String cn : installed) if (cn.startsWith(GOOGLE_APP + "/") && !out.contains(cn)) out.add(cn);
        if (phoneDefault != null && installed.contains(phoneDefault) && !out.contains(phoneDefault)) out.add(phoneDefault);
        for (String cn : installed) if (!out.contains(cn)) out.add(cn);
        return out;
    }

    private static final String GOOGLE_APP = "com.google.android.googlequicksearchbox";

    /** The phone's real speech recognizer (never this app), best first. */
    static ComponentName findDelegate(Context c) {
        List<ComponentName> d = delegates(c);
        return d.isEmpty() ? null : d.get(0);
    }

    @Override protected void onStartListening(Intent intent, Callback callback) {
        release();
        ComponentName delegate = findDelegate(this);
        if (delegate == null) { send(() -> callback.error(SpeechRecognizer.ERROR_CLIENT)); return; }
        inner = SpeechRecognizer.createSpeechRecognizer(this, delegate);
        inner.setRecognitionListener(new RecognitionListener() {
            @Override public void onReadyForSpeech(Bundle b) { send(() -> callback.readyForSpeech(b)); }
            @Override public void onBeginningOfSpeech() { send(callback::beginningOfSpeech); }
            @Override public void onRmsChanged(float v) { send(() -> callback.rmsChanged(v)); }
            @Override public void onBufferReceived(byte[] b) { send(() -> callback.bufferReceived(b)); }
            @Override public void onEndOfSpeech() { send(callback::endOfSpeech); }
            @Override public void onError(int e) { send(() -> callback.error(e)); release(); }
            @Override public void onResults(Bundle b) { send(() -> callback.results(b)); release(); }
            @Override public void onPartialResults(Bundle b) { send(() -> callback.partialResults(b)); }
            @Override public void onEvent(int t, Bundle b) { }
        });
        try { inner.startListening(intent); }
        catch (Exception e) { send(() -> callback.error(SpeechRecognizer.ERROR_CLIENT)); release(); }
    }

    @Override protected void onStopListening(Callback callback) { if (inner != null) { try { inner.stopListening(); } catch (Exception ex) { ErrorLog.ignored("JarvisRecognitionService.onStartListening", ex); } } }
    @Override protected void onCancel(Callback callback) { release(); }
    @Override public void onDestroy() { release(); super.onDestroy(); }

    private void release() { SpeechRecognizer r = inner; inner = null; if (r != null) { try { r.destroy(); } catch (Exception ex) { ErrorLog.ignored("JarvisRecognitionService.onStartListening", ex); } } }

    private interface Call { void run() throws RemoteException; }
    private static void send(Call c) { try { c.run(); } catch (RemoteException | RuntimeException ex) { ErrorLog.ignored("JarvisRecognitionService.onStartListening", ex); } }
}
