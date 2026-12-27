package plp.crypto;

import org.bouncycastle.crypto.generators.Argon2BytesGenerator;
import org.bouncycastle.crypto.params.Argon2Parameters;

import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.text.Normalizer;
import java.util.Arrays;
import java.util.Base64;

/** Encrypts texts with AES-256-GCM and derives a key from a password (Argon2id). */
public final class KeyCipher
{
  /** Cost of a try to guess the password. Stored with the salt, so that new values do not affect existing databases. */
  public static final int MEMORY_KB   = 64 * 1024;
  public static final int ITERATIONS  = 3;
  public static final int PARALLELISM = 1;

  /** In front of an encrypted text: format 1 = nonce and AES-GCM output in Base64. */
  private static final String PREFIX = "enc1:";

  private static final String ALGORITHM   = "AES";
  private static final String CIPHER      = "AES/GCM/NoPadding";
  private static final int    KEY_BYTES   = 32;
  private static final int    SALT_BYTES  = 16;
  private static final int    NONCE_BYTES = 12;
  private static final int    TAG_BITS    = 128;

  private static final SecureRandom RANDOM = new SecureRandom();

  private KeyCipher() {}

  public static SecretKey newKey()
  {
    return key(random(KEY_BYTES));
  }

  /** Base64 */
  public static String newSalt()
  {
    return Base64.getEncoder().encodeToString(random(SALT_BYTES));
  }

  public static SecretKey fromPassword(String password, String salt, int memoryKb, int iterations, int parallelism)
  {
    Argon2BytesGenerator argon2 = new Argon2BytesGenerator();
    argon2.init(new Argon2Parameters.Builder(Argon2Parameters.ARGON2_id)
      .withVersion(Argon2Parameters.ARGON2_VERSION_13)
      .withSalt(Base64.getDecoder().decode(salt))
      .withMemoryAsKB(memoryKb).withIterations(iterations).withParallelism(parallelism).build());
    byte[] result = new byte[KEY_BYTES];
    // an umlaut can be one or two characters, depending on the keyboard
    argon2.generateBytes(Normalizer.normalize(password, Normalizer.Form.NFC).getBytes(StandardCharsets.UTF_8), result);
    return key(result);
  }

  /** name: what the text belongs to. decrypt() needs the same, so an encrypted text cannot be moved to another entry. */
  public static String encrypt(SecretKey key, String text, String name) throws GeneralSecurityException
  {
    return PREFIX + Base64.getEncoder().encodeToString(encrypt(key, text.getBytes(StandardCharsets.UTF_8), name));
  }

  /** Throws if the key or the name is wrong or the text has been changed. */
  public static String decrypt(SecretKey key, String encrypted, String name) throws GeneralSecurityException
  {
    if (!isEncrypted(encrypted)) throw new GeneralSecurityException("not encrypted");
    return new String(decrypt(key, Base64.getDecoder().decode(encrypted.substring(PREFIX.length())), name), StandardCharsets.UTF_8);
  }

  public static boolean isEncrypted(String text)
  {
    return text.startsWith(PREFIX);
  }

  /** Encrypts a key with another one. */
  public static String wrap(SecretKey key, SecretKey secret, String name) throws GeneralSecurityException
  {
    return Base64.getEncoder().encodeToString(encrypt(key, secret.getEncoded(), name));
  }

  public static SecretKey unwrap(SecretKey key, String wrapped, String name) throws GeneralSecurityException
  {
    return key(decrypt(key, Base64.getDecoder().decode(wrapped), name));
  }

  private static byte[] encrypt(SecretKey key, byte[] data, String name) throws GeneralSecurityException
  {
    byte[] nonce  = random(NONCE_BYTES);
    byte[] secret = cipher(Cipher.ENCRYPT_MODE, key, nonce, name).doFinal(data);
    byte[] result = Arrays.copyOf(nonce, nonce.length + secret.length);
    System.arraycopy(secret, 0, result, nonce.length, secret.length);
    return result;
  }

  private static byte[] decrypt(SecretKey key, byte[] data, String name) throws GeneralSecurityException
  {
    if (data.length < NONCE_BYTES) throw new GeneralSecurityException("too short");
    return cipher(Cipher.DECRYPT_MODE, key, Arrays.copyOf(data, NONCE_BYTES), name)
      .doFinal(data, NONCE_BYTES, data.length - NONCE_BYTES);
  }

  private static Cipher cipher(int mode, SecretKey key, byte[] nonce, String name) throws GeneralSecurityException
  {
    Cipher cipher = Cipher.getInstance(CIPHER);
    cipher.init(mode, key, new GCMParameterSpec(TAG_BITS, nonce));
    cipher.updateAAD(name.getBytes(StandardCharsets.UTF_8));
    return cipher;
  }

  private static SecretKey key(byte[] bytes)
  {
    return new SecretKeySpec(bytes, ALGORITHM);
  }

  private static byte[] random(int length)
  {
    byte[] bytes = new byte[length];
    RANDOM.nextBytes(bytes);
    return bytes;
  }
}
