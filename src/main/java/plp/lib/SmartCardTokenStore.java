package plp.lib;

import java.security.SecureRandom;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;

/**
 * Enrollment tokens: the QR code shown in the admin UI carries one, the phone sends it back
 * to /api/mqtt/v1/validate/smartcard. A token is bound to one issued certificate (serial) and
 * limits the time window in which the phone may fetch it. Only one token per user exists.
 * The tokens are only in the memory: they are valid for minutes, after a restart a new QR code is needed.
 */
public class SmartCardTokenStore
{
  private static final int  TOKEN_BYTES   = 32;
  private static final long MS_PER_MINUTE = 60_000L;

  private static SmartCardTokenStore instance;

  public static synchronized SmartCardTokenStore getInstance()
  {
    if (instance == null) instance = new SmartCardTokenStore();
    return instance;
  }

  /** What a valid token points to. */
  public record Entry(String username, String serialHex) {}

  private record Token(Entry entry, long expiresAt)
  {
    boolean expired()
    {
      return expiresAt <= System.currentTimeMillis();
    }
  }

  private final Map<String, Token> tokens = new HashMap<>();

  SmartCardTokenStore() {}

  /** Creates the token for a certificate (replacing any earlier token of the user). */
  public synchronized String create(String username, String serialHex, int ttlMinutes)
  {
    byte[] raw = new byte[TOKEN_BYTES];
    new SecureRandom().nextBytes(raw);
    String token = Base64.getUrlEncoder().withoutPadding().encodeToString(raw);
    // one token per user: the newest replaces all older ones; expired tokens of anyone are purged
    tokens.values().removeIf(t -> t.expired() || t.entry().username().equals(username));
    tokens.put(token, new Token(new Entry(username, serialHex), System.currentTimeMillis() + ttlMinutes * MS_PER_MINUTE));
    return token;
  }

  /**
   * Returns the user and certificate serial the token points to, or null when the token is
   * unknown, expired or already used (see markUsed; only with card.token.singleuse=true).
   */
  public synchronized Entry resolve(String token)
  {
    Token t = tokens.get(token);
    return t == null || t.expired() ? null : t.entry();
  }

  /** The token has been used, so resolve() refuses it from now on (single-use tokens). */
  public synchronized void markUsed(String token)
  {
    tokens.remove(token);
  }
}
