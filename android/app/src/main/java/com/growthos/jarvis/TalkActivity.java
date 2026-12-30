package com.growthos.jarvis;

import android.app.Activity;
import android.content.Intent;
import android.os.Bundle;
import android.widget.Toast;

/**
 * The "Talk to KALKI" launcher shortcut: says "Yes Boss?" and takes commands until a minute has passed without one, like the assist gesture
 * ({@link JarvisSessionService}), even when "Hey Jarvis" is off. Shows nothing and closes at once. While it is on
 * screen KALKI is in the foreground, so Android lets it start the microphone service.
 */
public final class TalkActivity extends Activity {
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (!WakeWordService.start(this, WakeWordService.ACTION_LISTEN_NOW)) {
            // No microphone permission yet (or Android refused): the setup screen asks for it.
            Toast.makeText(this, "Allow the microphone under Basics to get started in Jarvis setup first, Boss", Toast.LENGTH_LONG).show();
            try { startActivity(new Intent(this, AssistantSetupActivity.class)); } catch (Exception ex) { ErrorLog.ignored("TalkActivity.onCreate", ex); }
        }
        finish();
    }
}
