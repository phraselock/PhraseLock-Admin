package plp.lib;

import com.ipoxo.plcore.lib.Log;
import plp.crypto.KeyCipher;

import javax.crypto.SecretKey;
import java.security.GeneralSecurityException;
import java.sql.SQLException;
import java.time.LocalDateTime;

/**
 * Encryption of the private keys in the database. A random AES key encrypts them. It is stored too, but only encrypted with
 * the password of the administrator, and is in memory from unlock() until lock() or the end of the program.
 * <p>
 * All methods are synchronized, and SmartCardCertStore uses this object as its lock: no key is stored with the old AES key
 * while the password is being changed.
 */
public final class KeyProtection
{
  /** The only rule for the password, all characters are allowed. */
  public static final int MIN_PASSWORD_LENGTH = 8;

  /** Name of the AES key for KeyCipher, the private keys have their serial number. */
  private static final String AES_KEY_NAME = "key_encryption";

  public enum State
  {
    /** No password has been set, private keys are stored as they are. */
    OFF,
    /** The password has not been entered since the start, or has been forgotten with lock(): private keys can neither be read nor stored. */
    LOCKED,
    OPEN
  }

  private static final KeyProtection INSTANCE = new KeyProtection();

  /** The AES key and the entry of the database it was taken from. */
  private SecretKey        key;
  private DB.KeyEncryption opened;

  private KeyProtection() {}

  public static KeyProtection getInstance()
  {
    return INSTANCE;
  }

  public synchronized State state() throws SQLException
  {
    DB.KeyEncryption stored = db().findKeyEncryption();
    return stored == null ? State.OFF : key != null && stored.equals(opened) ? State.OPEN : State.LOCKED;
  }

  /** For the pages and the API: LOCKED if the database cannot be read. */
  public boolean isLocked()
  {
    try { return state() == State.LOCKED; }
    catch (SQLException e) { Log.e("[KeyProtection] state: " + e.getMessage()); return true; }
  }

  /** When the password was set, null without one. */
  public String changedAt() throws SQLException
  {
    DB.KeyEncryption stored = db().findKeyEncryption();
    return stored == null ? null : stored.changedAt();
  }

  // ── Password ──────────────────────────────────────────────────────────────

  /** Returns false if the password is wrong. */
  public synchronized boolean unlock(String password) throws SQLException
  {
    DB.KeyEncryption stored = db().findKeyEncryption();
    if (stored == null) return false;
    SecretKey found = open(stored, password);
    if (found == null) return false;
    key    = found;
    opened = stored;
    return true;
  }

  /** Removes the AES key from the memory. The private keys stay encrypted, the password is needed again. */
  public synchronized void lock()
  {
    key    = null;
    opened = null;
  }

  /** Sets the first password and encrypts all private keys, in one transaction. */
  public synchronized void encrypt(String password) throws SQLException, GeneralSecurityException
  {
    if (state() != State.OFF) throw new IllegalStateException("there is a password already");
    replace(password, null);
  }

  /** Creates a new AES key and encrypts all private keys with it, in one transaction. Returns false if the current password is wrong. */
  public synchronized boolean change(String current, String next) throws SQLException, GeneralSecurityException
  {
    if (!unlock(current)) return false;
    replace(next, key);
    return true;
  }

  /** For a lost password: deletes the private keys and the encryption. The certificates stay. */
  public synchronized void reset() throws SQLException
  {
    db().deleteKeyEncryption();
    lock();
  }

  /** After encrypt(), change() and reset(): the previous private keys must not remain in the files of the database. */
  public synchronized boolean removePrevious()
  {
    try
    {
      db().removeDeletedData();
      return true;
    }
    catch (SQLException e) { Log.e("[KeyProtection] removePrevious: " + e.getMessage()); return false; }
  }

  private void replace(String password, SecretKey previous) throws SQLException, GeneralSecurityException
  {
    SecretKey next = KeyCipher.newKey();
    String    salt = KeyCipher.newSalt();
    SecretKey lock = KeyCipher.fromPassword(password, salt, KeyCipher.MEMORY_KB, KeyCipher.ITERATIONS, KeyCipher.PARALLELISM);
    DB.KeyEncryption entry = new DB.KeyEncryption(salt, KeyCipher.MEMORY_KB, KeyCipher.ITERATIONS, KeyCipher.PARALLELISM,
      KeyCipher.wrap(lock, next, AES_KEY_NAME), LocalDateTime.now().format(DBSqlite.FMT));
    db().replaceKeyEncryption(entry, (serialHex, stored) ->
      KeyCipher.encrypt(next, previous == null ? stored : KeyCipher.decrypt(previous, stored, serialHex), serialHex));
    key    = next;
    opened = entry;
  }

  /** Null if the password is wrong. */
  private static SecretKey open(DB.KeyEncryption stored, String password)
  {
    SecretKey lock = KeyCipher.fromPassword(password, stored.salt(), stored.memoryKb(), stored.iterations(), stored.parallelism());
    try { return KeyCipher.unwrap(lock, stored.wrappedKey(), AES_KEY_NAME); }
    catch (GeneralSecurityException e) { return null; }
  }

  // ── Private keys ──────────────────────────────────────────────────────────

  /** The private key as it is stored. */
  synchronized String toStored(String serialHex, String keyPem) throws SQLException, GeneralSecurityException
  {
    return switch (state())
    {
      case OFF    -> keyPem;
      case LOCKED -> throw new GeneralSecurityException("the keys are locked");
      case OPEN   -> KeyCipher.encrypt(key, keyPem, serialHex);
    };
  }

  synchronized String fromStored(String serialHex, String stored) throws SQLException, GeneralSecurityException
  {
    return switch (state())
    {
      case OFF    -> stored;
      case LOCKED -> throw new GeneralSecurityException("the keys are locked");
      case OPEN   -> KeyCipher.decrypt(key, stored, serialHex);
    };
  }

  private static DB db()
  {
    return DBFactory.getInstance();
  }
}
