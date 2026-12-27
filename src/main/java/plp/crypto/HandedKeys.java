package plp.crypto;

import java.security.PrivateKey;
import java.security.cert.X509Certificate;
import java.util.Base64;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/** Private keys of CAs that were entered on the page Certificate Authorities. Only in memory, until they are forgotten or plp-admin ends. */
public final class HandedKeys
{
  /** The public key of the CA and its private key. */
  private static final Map<String, PrivateKey> KEYS = new ConcurrentHashMap<>();

  private HandedKeys() {}

  public static void keep(X509Certificate ca, PrivateKey key)
  {
    KEYS.put(id(ca), key);
  }

  /** null if there is none. */
  public static PrivateKey of(X509Certificate ca)
  {
    return KEYS.get(id(ca));
  }

  public static void forget(X509Certificate ca)
  {
    KEYS.remove(id(ca));
  }

  private static String id(X509Certificate ca)
  {
    return Base64.getEncoder().encodeToString(ca.getPublicKey().getEncoded());
  }
}
