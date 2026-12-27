package plp.lib;

import com.ipoxo.plcore.lib.Log;
import plp.crypto.Hash;

import java.sql.SQLException;

/**
 * Administrators and the sessions of the admin UI (cookie plp_admin_session). Separate from the FIDO login of the users.
 * The database only gets the hash of the session id.
 */
public final class AdminSessionDao
{
  public static final int SESSION_MAX_AGE_S = 60 * 60 * 8;   // 8 hours

  /** userId: null if signed in with the token. */
  public record Session(Integer userId) {}

  /** Returns the session id, null if the session could not be stored. userId null: signed in with the token. */
  public static String create(Integer userId)
  {
    String sessionId = SessionDao.generateId();
    try { db().addAdminSession(Hash.of(sessionId), userId, now(), now() + SESSION_MAX_AGE_S); return sessionId; }
    catch (SQLException e) { Log.e("[AdminSessionDao] create: " + e.getMessage()); return null; }
  }

  public static Session find(String sessionId)
  {
    if (sessionId == null || sessionId.isBlank()) return null;
    try { return db().findAdminSession(Hash.of(sessionId), now()); }
    catch (SQLException e) { Log.e("[AdminSessionDao] find: " + e.getMessage()); return null; }
  }

  public static void delete(String sessionId)
  {
    if (sessionId == null || sessionId.isBlank()) return;
    try { db().deleteAdminSession(Hash.of(sessionId)); }
    catch (SQLException e) { Log.e("[AdminSessionDao] delete: " + e.getMessage()); }
  }

  /** Is there an administrator who can sign in with a FIDO key? If the database fails, true: the admin UI stays closed. */
  public static boolean hasAdminKey()
  {
    try { return db().hasAdminKey(); }
    catch (SQLException e) { Log.e("[AdminSessionDao] hasAdminKey: " + e.getMessage()); return true; }
  }

  /** Id of the administrator, null if the FIDO user is none. */
  public static Integer findAdminId(String webAuthnUserId)
  {
    try { return db().findAdminId(webAuthnUserId); }
    catch (SQLException e) { Log.e("[AdminSessionDao] findAdminId: " + e.getMessage()); return null; }
  }

  private static long now()
  {
    return System.currentTimeMillis() / 1000;
  }

  private static DB db()
  {
    return DBFactory.getInstance();
  }
}
