package com.simplecalc.app;

import android.content.Context;
import android.content.SharedPreferences;
import android.util.Base64;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;

/** Stores the salt and the wrapped master key. The code itself is never stored. */
public class VaultPrefs {
    private static final String FILE = "calc_state";
    private final SharedPreferences sp;

    public VaultPrefs(Context c) {
        sp = c.getSharedPreferences(FILE, Context.MODE_PRIVATE);
    }

    public boolean isCodeSet() {
        return sp.contains("salt") && sp.contains("wrapped");
    }

    public void setCode(String code) throws Exception {
        byte[] salt = Crypto.random(16);
        SecretKey kek = Crypto.deriveKey(code.toCharArray(), salt);
        byte[] master = Crypto.random(32);
        byte[] wrapped = Crypto.seal(kek, master);
        sp.edit()
                .putString("salt", Base64.encodeToString(salt, Base64.NO_WRAP))
                .putString("wrapped", Base64.encodeToString(wrapped, Base64.NO_WRAP))
                .apply();
    }

    /** Returns the master key when the code is right, null otherwise. */
    public SecretKey unwrap(String code) {
        if (!isCodeSet()) return null;
        try {
            byte[] salt = Base64.decode(sp.getString("salt", ""), Base64.NO_WRAP);
            byte[] wrapped = Base64.decode(sp.getString("wrapped", ""), Base64.NO_WRAP);
            SecretKey kek = Crypto.deriveKey(code.toCharArray(), salt);
            byte[] master = Crypto.open(kek, wrapped);
            return new SecretKeySpec(master, "AES");
        } catch (Exception e) {
            return null;
        }
    }

    /** Re-wraps the existing master key with a new code. Data stays readable. */
    public void changeCode(SecretKey master, String newCode) throws Exception {
        byte[] salt = Crypto.random(16);
        SecretKey kek = Crypto.deriveKey(newCode.toCharArray(), salt);
        byte[] wrapped = Crypto.seal(kek, master.getEncoded());
        sp.edit()
                .putString("salt", Base64.encodeToString(salt, Base64.NO_WRAP))
                .putString("wrapped", Base64.encodeToString(wrapped, Base64.NO_WRAP))
                .apply();
    }
}
