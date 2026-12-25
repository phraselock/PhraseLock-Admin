package plp.lib;

import com.ipoxo.plcore.lib.Log;

import java.sql.SQLException;
import java.util.List;

/** The registered FIDO keys (credentials). userId: WebAuthn user ID (hex) of the person, see PendingUserDao. */
public final class CredentialDao
{
  public record StoredCredential(String userId, String credentialId, String publicKey, String credentialRecord, long signCount) {}

  public record UserInfo(String userId, String user, String displayName) {}

  public record CredentialSummary(int id, String credentialId, String displayName,
                                  String domain, long createdAt, String authenticator) {}

  /** Stores one registered key for a user. Returns false on error (e.g. the same credential ID is already registered). */
  public static boolean insert(String userid, String displayname, String domain,
                               String credentialId, String credentialRecord,
                               String publicKey, long signCounter, String authenticator)
  {
    try
    {
      db().addCredential(userid, displayname, domain, credentialId, credentialRecord, publicKey, signCounter, authenticator);
      return true;
    }
    catch (SQLException e) { Log.e("[CredentialDao] insert: " + e.getMessage()); return false; }
  }

  public static void updateSignatureCounter(String credentialId, long newCounter)
  {
    try { db().updateSignatureCounter(credentialId, newCounter); }
    catch (SQLException e) { Log.e("[CredentialDao] updateSignatureCounter: " + e.getMessage()); }
  }

  /** For the login session: archived persons are not found. */
  public static UserInfo findUserInfoById(String userId)
  {
    try { return db().findUserInfo(userId); }
    catch (SQLException e) { Log.e("[CredentialDao] findUserInfoById: " + e.getMessage()); return null; }
  }

  public static List<CredentialSummary> findByUserId(String userId)
  {
    try { return db().findCredentials(userId); }
    catch (SQLException e) { Log.e("[CredentialDao] findByUserId: " + e.getMessage()); return List.of(); }
  }

  public static void updateDisplayName(int id, String displayName)
  {
    try { db().updateCredentialName(id, displayName); }
    catch (SQLException e) { Log.e("[CredentialDao] updateDisplayName: " + e.getMessage()); }
  }

  public static void deleteById(int id)
  {
    try { db().deleteCredential(id); }
    catch (SQLException e) { Log.e("[CredentialDao] deleteById: " + e.getMessage()); }
  }

  /** For the login: keys of archived persons are not found. */
  public static StoredCredential findByCredentialId(String credentialId)
  {
    try { return db().findCredential(credentialId); }
    catch (SQLException e) { Log.e("[CredentialDao] findByCredentialId: " + e.getMessage()); return null; }
  }

  private static DB db()
  {
    return DBFactory.getInstance();
  }
}
