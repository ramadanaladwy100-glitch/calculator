package com.simplecalc.app;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.security.SecureRandom;

import javax.crypto.Cipher;
import javax.crypto.CipherInputStream;
import javax.crypto.CipherOutputStream;
import javax.crypto.SecretKey;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;

/** AES-GCM helpers. Every blob is [12-byte random IV][ciphertext+tag]. */
public final class Crypto {
    private static final SecureRandom RNG = new SecureRandom();
    private static final int ITERATIONS = 120000;
    private static final int IV = 12;
    private static final int TAG_BITS = 128;

    private Crypto() {}

    public static byte[] random(int n) {
        byte[] b = new byte[n];
        RNG.nextBytes(b);
        return b;
    }

    public static SecretKey deriveKey(char[] code, byte[] salt) throws Exception {
        SecretKeyFactory f = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256");
        PBEKeySpec spec = new PBEKeySpec(code, salt, ITERATIONS, 256);
        try {
            byte[] raw = f.generateSecret(spec).getEncoded();
            return new SecretKeySpec(raw, "AES");
        } finally {
            spec.clearPassword();
        }
    }

    public static byte[] seal(SecretKey key, byte[] plain) throws Exception {
        byte[] iv = random(IV);
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, iv));
        byte[] ct = c.doFinal(plain);
        byte[] out = new byte[IV + ct.length];
        System.arraycopy(iv, 0, out, 0, IV);
        System.arraycopy(ct, 0, out, IV, ct.length);
        return out;
    }

    public static byte[] open(SecretKey key, byte[] blob) throws Exception {
        if (blob == null || blob.length <= IV) throw new IllegalArgumentException("short blob");
        byte[] iv = new byte[IV];
        System.arraycopy(blob, 0, iv, 0, IV);
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, iv));
        return c.doFinal(blob, IV, blob.length - IV);
    }

    public static void encryptStream(InputStream in, File outFile, SecretKey key) throws Exception {
        byte[] iv = random(IV);
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.ENCRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, iv));
        FileOutputStream fos = new FileOutputStream(outFile);
        fos.write(iv);
        CipherOutputStream cos = new CipherOutputStream(fos, c);
        byte[] buf = new byte[64 * 1024];
        int n;
        while ((n = in.read(buf)) > 0) cos.write(buf, 0, n);
        cos.close();
    }

    public static void decryptStream(File inFile, OutputStream out, SecretKey key) throws Exception {
        InputStream raw = new FileInputStream(inFile);
        byte[] iv = new byte[IV];
        int got = 0;
        while (got < IV) {
            int n = raw.read(iv, got, IV - got);
            if (n <= 0) throw new IllegalStateException("truncated");
            got += n;
        }
        Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
        c.init(Cipher.DECRYPT_MODE, key, new GCMParameterSpec(TAG_BITS, iv));
        CipherInputStream cis = new CipherInputStream(raw, c);
        byte[] buf = new byte[64 * 1024];
        int n;
        while ((n = cis.read(buf)) > 0) out.write(buf, 0, n);
        cis.close();
        out.flush();
    }

    public static void decryptToFile(File inFile, File outFile, SecretKey key) throws Exception {
        FileOutputStream fos = new FileOutputStream(outFile);
        try {
            decryptStream(inFile, fos, key);
        } finally {
            fos.close();
        }
    }

    public static byte[] decryptBytes(File inFile, SecretKey key) throws Exception {
        ByteArrayOutputStream bos = new ByteArrayOutputStream();
        decryptStream(inFile, bos, key);
        return bos.toByteArray();
    }

    public static void encryptBytes(byte[] data, File outFile, SecretKey key) throws Exception {
        encryptStream(new ByteArrayInputStream(data), outFile, key);
    }

    public static byte[] readAll(File f) throws Exception {
        FileInputStream fis = new FileInputStream(f);
        try {
            ByteArrayOutputStream bos = new ByteArrayOutputStream();
            byte[] buf = new byte[32 * 1024];
            int n;
            while ((n = fis.read(buf)) > 0) bos.write(buf, 0, n);
            return bos.toByteArray();
        } finally {
            fis.close();
        }
    }
}
