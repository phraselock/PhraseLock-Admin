package plp.lib;

import com.ipoxo.plcore.lib.Log;

import java.sql.SQLException;
import java.util.List;

/** user_id: person this entry belongs to (UserStore), null if it is not assigned. */
public class SmartCardUserStore
{
  private static SmartCardUserStore instance;

  public static synchronized SmartCardUserStore getInstance()
  {
    if (instance == null) instance = new SmartCardUserStore();
    return instance;
  }

  public record User(int id, String name, String username, String email, String domain, String updatedAt, Integer userId) {}

  private SmartCardUserStore() {}

  /** Inserts (id 0) or updates an entry. Returns the row id, or -1 on error (e.g. username already used). */
  public int upsert(int id, String name, String username, String email, String domain)
  {
    try { return db().saveSmartCard(id, name, username, email, domain); }
    catch (SQLException e) { Log.e("[SmartCardUserStore] upsert: " + e.getMessage()); return -1; }
  }

  /** The first entries that match, sorted by name, without those of archived persons. */
  public Found<User> search(String search)
  {
    try { return db().searchSmartCards(search, false, Found.LIST_LIMIT); }
    catch (SQLException e) { Log.e("[SmartCardUserStore] search: " + e.getMessage()); return Found.none(); }
  }

  /** The first entries that match and belong to nobody. */
  public Found<User> searchUnassigned(String search)
  {
    try { return db().searchSmartCards(search, true, Found.SELECT_LIMIT); }
    catch (SQLException e) { Log.e("[SmartCardUserStore] search: " + e.getMessage()); return Found.none(); }
  }

  /** The entries of a person. */
  public List<User> findByUser(int userId)
  {
    try { return db().findSmartCardsByUser(userId); }
    catch (SQLException e) { Log.e("[SmartCardUserStore] findByUser: " + e.getMessage()); return List.of(); }
  }

  public User findById(int id)
  {
    try { return db().findSmartCardById(id); }
    catch (SQLException e) { Log.e("[SmartCardUserStore] findById: " + e.getMessage()); return null; }
  }

  public User findByUsername(String username)
  {
    try { return db().findSmartCardByUsername(username); }
    catch (SQLException e) { Log.e("[SmartCardUserStore] findByUsername: " + e.getMessage()); return null; }
  }

  /** Assigns the entry to a person (UserStore id), null: to nobody. */
  public boolean assign(int id, Integer userId)
  {
    try { return db().assignSmartCard(id, userId); }
    catch (SQLException e) { Log.e("[SmartCardUserStore] assign: " + e.getMessage()); return false; }
  }

  /** The database refuses it while there are certificates for the SmartCard. */
  public boolean deleteById(int id)
  {
    try { return db().deleteSmartCard(id); }
    catch (SQLException e) { Log.e("[SmartCardUserStore] deleteById: " + e.getMessage()); return false; }
  }

  private static DB db()
  {
    return DBFactory.getInstance();
  }
}
