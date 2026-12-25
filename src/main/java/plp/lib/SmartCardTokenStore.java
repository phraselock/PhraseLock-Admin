package plp.lib;

import com.ipoxo.plcore.lib.Log;

import java.security.SecureRandom;
import java.sql.SQLException;
import java.util.Base64;

/**
 * Enrollment tokens: the QR code shown in the admin UI carries one, the phone sends it back
 * to /api/mqtt/v1/validate/smartcard. A token is bound to one issued certificate (serial) and
 * limits the time window in which the phone may fetch it. Only one token per user exists.
 */
public class SmartCardTokenStore
{
  private static final int TOKEN_BYTES = 32;

  private static SmartCardTokenStore instance;

  public static synchronized SmartCardTokenStore getInstance()
  {
    if (instance == null) instance = new SmartCardTokenStore();
    return instance;
  }

  /** What a valid token points to. */
  public record Entry(String username, String serialHex) {}

  private SmartCardTokenStore() {}

  /** Creates the token for a certificate (replacing any earlier token of the user). Null on error. */
  public String create(String username, String serialHex, int ttlMinutes)
  {
    byte[] raw = new byte[TOKEN_BYTES];
    new SecureRandom().nextBytes(raw);
    String token = Base64.getUrlEncoder().withoutPadding().encodeToString(raw);
    long now = System.currentTimeMillis();
    try
    {
      // one token per user: the newest replaces all older ones; expired tokens of anyone are purged
      db().replaceSmartCardToken(token, serialHex, now, now + ttlMinutes * 60_000L);
      return token;
    }
    catch (SQLException e) { Log.e("[SmartCardTokenStore] create: " + e.getMessage()); }
    return null;
  }

  /**
   * Returns the user and certificate serial the token points to, or null when the token is
   * unknown, expired or already used (see markUsed; only with card.token.singleuse=true).
   */
  public Entry resolve(String token)
  {
    try
    {
      DB.SmartCardToken t = db().findSmartCardToken(token);
      if (t == null || t.expiresAt() < System.currentTimeMillis() || t.usedAt() != null) return null;
      return new Entry(t.username(), t.serialHex());
    }
    catch (SQLException e) { Log.e("[SmartCardTokenStore] resolve: " + e.getMessage()); }
    return null;
  }

  /** Marks the token as used, so resolve() refuses it from now on (single-use tokens). */
  public void markUsed(String token)
  {
    try { db().markSmartCardTokenUsed(token, System.currentTimeMillis()); }
    catch (SQLException e) { Log.e("[SmartCardTokenStore] markUsed: " + e.getMessage()); }
  }

  private static DB db()
  {
    return DBFactory.getInstance();
  }
}
