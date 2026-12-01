package com.parcelpath.pickup.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import javax.crypto.Cipher;
import javax.crypto.Mac;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.Base64;
import java.util.HexFormat;

@Component
public class PickupCryptography {
    private final byte[] otpKey, encryptionKey, fingerprintKey;
    private final SecureRandom random;
    public PickupCryptography(@Value("${parcelpath.pickup.otp.hmac-secret-base64}") String otpKey,
                              @Value("${parcelpath.pickup.otp.encryption-key-base64}") String encryptionKey,
                              @Value("${parcelpath.pickup.idempotency.hmac-secret-base64}") String fingerprintKey,
                              SecureRandom random) {
        this.otpKey=decode(otpKey,"PICKUP_OTP_HMAC_SECRET_BASE64",32);
        this.encryptionKey=decode(encryptionKey,"PICKUP_OTP_ENCRYPTION_KEY_BASE64",32);
        this.fingerprintKey=decode(fingerprintKey,"PICKUP_IDEMPOTENCY_HMAC_SECRET_BASE64",32);
        this.random=random;
    }
    private byte[] decode(String value,String name,int minimum){try{byte[] b=Base64.getDecoder().decode(value);if(b.length<minimum)throw new IllegalStateException(name+" must decode to at least "+minimum+" bytes");return b;}catch(IllegalArgumentException e){throw new IllegalStateException(name+" must be valid Base64");}}
    public byte[] otpDigest(String otp){return hmac(otpKey,otp);}
    public boolean matches(String otp,byte[] digest){return MessageDigest.isEqual(otpDigest(otp),digest);}
    public String fingerprint(String value){return HexFormat.of().formatHex(hmac(fingerprintKey,value));}
    private byte[] hmac(byte[] key,String value){try{Mac mac=Mac.getInstance("HmacSHA256");mac.init(new SecretKeySpec(key,"HmacSHA256"));return mac.doFinal(value.getBytes(StandardCharsets.UTF_8));}catch(Exception e){throw new IllegalStateException("HMAC operation failed",e);}}
    public byte[] encrypt(String plain){try{byte[] nonce=new byte[12];random.nextBytes(nonce);Cipher c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.ENCRYPT_MODE,new SecretKeySpec(Arrays.copyOf(encryptionKey,32),"AES"),new GCMParameterSpec(128,nonce));byte[] encrypted=c.doFinal(plain.getBytes(StandardCharsets.UTF_8));byte[] result=Arrays.copyOf(nonce,nonce.length+encrypted.length);System.arraycopy(encrypted,0,result,nonce.length,encrypted.length);return result;}catch(Exception e){throw new IllegalStateException("OTP response encryption failed",e);}}
    public String decrypt(byte[] encrypted){try{byte[] nonce=Arrays.copyOf(encrypted,12);Cipher c=Cipher.getInstance("AES/GCM/NoPadding");c.init(Cipher.DECRYPT_MODE,new SecretKeySpec(Arrays.copyOf(encryptionKey,32),"AES"),new GCMParameterSpec(128,nonce));return new String(c.doFinal(Arrays.copyOfRange(encrypted,12,encrypted.length)),StandardCharsets.UTF_8);}catch(Exception e){throw new IllegalStateException("OTP response could not be recovered",e);}}
}
