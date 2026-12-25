package com.growthos.jarvis;

import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyPermanentlyInvalidatedException;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.security.UnrecoverableEntryException;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

/** Encrypts the owner's AI keys with a key in the Android Keystore, which never leaves the phone's secure hardware. */
final class KeySafe {
    private final String alias;

    /** alias: the name of the Keystore key. Changing it makes everything encrypted before unreadable. */
    KeySafe(String alias) { this.alias = alias; }

    private static KeyStore store() throws Exception {
        KeyStore ks = KeyStore.getInstance("AndroidKeyStore");
        ks.load(null);
        return ks;
    }

    private SecretKey key() throws Exception {
        KeyStore ks = store();
        if (ks.containsAlias(alias)) return ((KeyStore.SecretKeyEntry) ks.getEntry(alias, null)).getSecretKey();
        KeyGenerator g = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
        g.init(new KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(256).build());
        return g.generateKey();
    }

    /** The text encrypted, or null when this phone can't. A Keystore key that broke (a system update can do that) is replaced once. */
    String sealed(String plain) {
        try { return encrypt(plain); }
        catch (UnrecoverableEntryException | KeyPermanentlyInvalidatedException broken) {
            try { store().deleteEntry(alias); return encrypt(plain); }
            catch (Exception ex) { ErrorLog.ignored("KeySafe.sealed", ex); return null; }
        } catch (Exception ex) { ErrorLog.ignored("KeySafe.sealed", ex); return null; }
    }

    String encrypt(String plain) throws Exception {
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.ENCRYPT_MODE, key());
        byte[] ct = c.doFinal(plain.getBytes(StandardCharsets.UTF_8));
        return Base64.encodeToString(c.getIV(), Base64.NO_WRAP) + ":" + Base64.encodeToString(ct, Base64.NO_WRAP);
    }

    String decrypt(String enc) throws Exception {
        String[] parts = enc.split(":", 2);
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.DECRYPT_MODE, key(), new GCMParameterSpec(128, Base64.decode(parts[0], Base64.NO_WRAP)));
        return new String(c.doFinal(Base64.decode(parts[1], Base64.NO_WRAP)), StandardCharsets.UTF_8);
    }
}
