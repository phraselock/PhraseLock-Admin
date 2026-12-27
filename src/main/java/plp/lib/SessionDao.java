package plp.lib;

import java.security.SecureRandom;
import java.util.Base64;
import java.util.HashMap;
import java.util.Map;

/**
 * Login sessions of FIDO users (cookie plp_fido2_session). They are only in the memory: after a restart of the program the
 * users sign in again.
 */
public final class SessionDao
{
  public static final int SESSION_MAX_AGE_S = 60 * 60 * 24 * 30;   // 30 days

  private static final int  SESSION_BYTES = 32;
  private static final long MS_PER_SECOND = 1000L;

  private record Session(String userId, long expiresAt)
  {
    boolean expired()
    {
      return expiresAt <= System.currentTimeMillis();
    }
  }

  private static final Map<String, Session> SESSIONS = new HashMap<>();

  /** Returns the session id. userId: WebAuthn user ID (hex) of the person, see PendingUserDao. */
  public static String create(String userId)
  {
    return create(userId, SESSION_MAX_AGE_S);
  }

  static synchronized String create(String userId, int maxAgeS)
  {
    SESSIONS.values().removeIf(Session::expired);
    String sessionId = generateId();
    SESSIONS.put(sessionId, new Session(userId, System.currentTimeMillis() + maxAgeS * MS_PER_SECOND));
    return sessionId;
  }

  /** Null if the session is unknown or expired. */
  public static synchronized String findUserId(String sessionId)
  {
    Session session = SESSIONS.get(sessionId);
    return session == null || session.expired() ? null : session.userId();
  }

  public static synchronized void delete(String sessionId)
  {
    SESSIONS.remove(sessionId);
  }

  /** Ends all sessions of a person. */
  static synchronized void deleteByUserId(String userId)
  {
    SESSIONS.values().removeIf(s -> s.userId().equals(userId));
  }

  static String generateId()
  {
    byte[] bytes = new byte[SESSION_BYTES];
    new SecureRandom().nextBytes(bytes);
    return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
  }
}
