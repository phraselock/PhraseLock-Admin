package plp.lib;

import com.ipoxo.plcore.lib.Log;

import java.security.SecureRandom;
import java.sql.SQLException;
import java.util.Base64;

/** Login sessions of FIDO users (cookie plp_fido2_session). */
public final class SessionDao
{
  private static final int SESSION_BYTES = 32;

  public static String create(String userId)
  {
    String sessionId = generateId();
    try { db().addSession(sessionId, userId); }
    catch (SQLException e) { Log.e("[SessionDao] create: " + e.getMessage()); }
    return sessionId;
  }

  public static String findUserId(String sessionId)
  {
    if (sessionId == null || sessionId.isBlank()) return null;
    try { return db().findSessionUserId(sessionId); }
    catch (SQLException e) { Log.e("[SessionDao] findUserId: " + e.getMessage()); return null; }
  }

  public static void delete(String sessionId)
  {
    if (sessionId == null || sessionId.isBlank()) return;
    try { db().deleteSession(sessionId); }
    catch (SQLException e) { Log.e("[SessionDao] delete: " + e.getMessage()); }
  }

  private static String generateId()
  {
    byte[] bytes = new byte[SESSION_BYTES];
    new SecureRandom().nextBytes(bytes);
    return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
  }

  private static DB db()
  {
    return DBFactory.getInstance();
  }
}
