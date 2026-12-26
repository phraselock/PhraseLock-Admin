package plp.lib;

import com.ipoxo.plcore.lib.Log;

import java.security.SecureRandom;
import java.sql.SQLException;

/**
 * FIDO part of the persons in UserStore: each one has a fixed WebAuthn user ID (created with the first registration
 * code); every key (credential) registered with a code is stored under that ID.
 */
public final class PendingUserDao
{
  private static final int USER_ID_BYTES = 32;

  private static final String TOKEN_CHARS = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
  private static final SecureRandom RNG   = new SecureRandom();

  /** id: person (UserStore). userId is null, used true and regToken empty as long as there was no code. */
  public record PendingUser(int id, String name, String email, String userId, String regToken,
                            boolean used, int keyCount, String archivedAt)
  {
    public boolean archived() { return archivedAt != null; }
  }

  /** The first persons that match, sorted by name, without the archived ones. */
  public static Found<PendingUser> search(String search)
  {
    try { return db().searchPendingUsers(search, Found.LIST_LIMIT); }
    catch (SQLException e) { Log.e("[PendingUserDao] search: " + e.getMessage()); return Found.none(); }
  }

  public static PendingUser findById(int id)
  {
    try { return db().findPendingUserById(id); }
    catch (SQLException e) { Log.e("[PendingUserDao] findById: " + e.getMessage()); return null; }
  }

  public static PendingUser findByEmail(String email)
  {
    try { return db().findPendingUserByEmail(email.trim()); }
    catch (SQLException e) { Log.e("[PendingUserDao] findByEmail: " + e.getMessage()); return null; }
  }

  /**
   * New registration code for a person (the first one, or e.g. to add a reserve key).
   * Without an email or if the person is archived nothing is created.
   */
  public static boolean newToken(int id)
  {
    try { return db().setRegToken(id, PLTool.byteArrayToHexString(PLTool.generateRandom(USER_ID_BYTES)), generateToken()); }
    catch (SQLException e) { Log.e("[PendingUserDao] newToken: " + e.getMessage()); return false; }
  }

  /** Deletes the registration code: nobody can register a key until a new code is created. */
  public static void deleteToken(int id)
  {
    try { db().deleteRegToken(id); }
    catch (SQLException e) { Log.e("[PendingUserDao] deleteToken: " + e.getMessage()); }
  }

  public static boolean isValidToken(String email, String token)
  {
    try { return db().isValidRegToken(email.trim(), token.trim().toUpperCase()); }
    catch (SQLException e) { Log.e("[PendingUserDao] isValidToken: " + e.getMessage()); return false; }
  }

  public static void markUsed(String email)
  {
    try { db().markRegTokenUsed(email.trim()); }
    catch (SQLException e) { Log.e("[PendingUserDao] markUsed: " + e.getMessage()); }
  }

  private static String generateToken()
  {
    StringBuilder sb = new StringBuilder(8);
    for (int i = 0; i < 8; i++)
      sb.append(TOKEN_CHARS.charAt(RNG.nextInt(TOKEN_CHARS.length())));
    return sb.toString();
  }

  private static DB db()
  {
    return DBFactory.getInstance();
  }
}
