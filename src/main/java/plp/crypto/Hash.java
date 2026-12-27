package plp.crypto;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

/**
 * Hash of a session id. Only the hash is in the database, so nobody can sign in with a copy of the database.
 * A plain SHA-256 is enough because the ids are long and random. Not for passwords, see KeyProtection.
 */
public final class Hash
{
  private Hash() {}

  /** SHA-256 in hex. */
  public static String of(String secret)
  {
    try
    {
      return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(secret.getBytes(StandardCharsets.UTF_8)));
    }
    catch (NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
  }
}
