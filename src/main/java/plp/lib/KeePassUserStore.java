package plp.lib;

import com.ipoxo.plcore.lib.Log;

import java.sql.SQLException;
import java.util.List;

/** user_id: person this entry belongs to (UserStore), null if it is not assigned. */
public class KeePassUserStore
{
  private static KeePassUserStore instance;

  public static synchronized KeePassUserStore getInstance()
  {
    if (instance == null) instance = new KeePassUserStore();
    return instance;
  }

  public record User(int id, String name, String email, String qrLabel, String tags, String updatedAt, Integer userId) {}

  private KeePassUserStore() {}

  /** Inserts (id 0) or updates an entry. Returns the row id, or -1 on error (e.g. email already used). */
  public int upsert(int id, String name, String email, String qrLabel, String tags)
  {
    try { return db().saveKeePassUser(id, name, email, qrLabel, tags); }
    catch (SQLException e) { Log.e("[KeePassUserStore] upsert: " + e.getMessage()); return -1; }
  }

  /** The first entries that match, sorted by name, without those of archived persons. */
  public Found<User> search(String search)
  {
    try { return db().searchKeePassUsers(search, false, Found.LIST_LIMIT); }
    catch (SQLException e) { Log.e("[KeePassUserStore] search: " + e.getMessage()); return Found.none(); }
  }

  /** The first entries that match and belong to nobody. */
  public Found<User> searchUnassigned(String search)
  {
    try { return db().searchKeePassUsers(search, true, Found.SELECT_LIMIT); }
    catch (SQLException e) { Log.e("[KeePassUserStore] search: " + e.getMessage()); return Found.none(); }
  }

  /** The entries of a person. */
  public List<User> findByUser(int userId)
  {
    try { return db().findKeePassUsersByUser(userId); }
    catch (SQLException e) { Log.e("[KeePassUserStore] findByUser: " + e.getMessage()); return List.of(); }
  }

  public User findByEmail(String email)
  {
    try { return db().findKeePassUserByEmail(email); }
    catch (SQLException e) { Log.e("[KeePassUserStore] findByEmail: " + e.getMessage()); return null; }
  }

  public User findById(int id)
  {
    try { return db().findKeePassUserById(id); }
    catch (SQLException e) { Log.e("[KeePassUserStore] findById: " + e.getMessage()); return null; }
  }

  /** Assigns the entry to a person (UserStore id), null: to nobody. */
  public boolean assign(int id, Integer userId)
  {
    try { return db().assignKeePassUser(id, userId); }
    catch (SQLException e) { Log.e("[KeePassUserStore] assign: " + e.getMessage()); return false; }
  }

  public void deleteById(int id)
  {
    try { db().deleteKeePassUser(id); }
    catch (SQLException e) { Log.e("[KeePassUserStore] deleteById: " + e.getMessage()); }
  }

  private static DB db()
  {
    return DBFactory.getInstance();
  }
}
