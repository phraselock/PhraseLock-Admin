package plp.lib;

import com.ipoxo.plcore.lib.Log;

import java.sql.SQLException;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * The persons: one entry each, with name and email only. What a person uses (SmartCard, KeePass, FIDO)
 * is kept in tables of its own that refer to the id here.
 */
public class UserStore
{
  /** Kinds of entries that can be assigned to a person. */
  public static final String SMARTCARD = "smartcard";
  public static final String KEEPASS   = "keepass";

  private static UserStore instance;

  public static synchronized UserStore getInstance()
  {
    if (instance == null) instance = new UserStore();
    return instance;
  }

  /** archivedAt: null if the person is not archived. admin: may sign in to the admin UI with a FIDO key. */
  public record User(int id, String name, String email, String updatedAt, String archivedAt, boolean admin)
  {
    public boolean archived() { return archivedAt != null; }
  }

  /** Number of entries that belong to a person. */
  public record References(int smartcards, int keepass, int fidoKeys)
  {
    public boolean isEmpty() { return smartcards + keepass + fidoKeys == 0; }

    /** For example "SmartCard, 2 KeePass users, 5 FIDO keys"; empty if there are none. */
    public String text()
    {
      return Stream.of(count(smartcards, "SmartCard", "SmartCards"), count(keepass, "KeePass user", "KeePass users"),
          count(fidoKeys, "FIDO key", "FIDO keys"))
        .filter(s -> !s.isEmpty()).collect(Collectors.joining(", "));
    }

    private static String count(int n, String one, String many)
    {
      return n == 0 ? "" : n + " " + (n == 1 ? one : many);
    }
  }

  /** A person in the list. */
  public record Listed(User user, References references) {}

  private UserStore() {}

  /** Creates a user. Returns the row id, or -1 on error. */
  public int create(String name, String email)
  {
    try { return db().createUser(name, email); }
    catch (SQLException e) { Log.e("[UserStore] create: " + e.getMessage()); return -1; }
  }

  public boolean update(int id, String name, String email)
  {
    try { return db().updateUser(id, name, email); }
    catch (SQLException e) { Log.e("[UserStore] update: " + e.getMessage()); return false; }
  }

  /** The first persons that match, sorted by name. archived: the archived ones too. */
  public Found<Listed> search(String search, boolean archived)
  {
    try { return db().searchUsers(search, archived, Found.LIST_LIMIT); }
    catch (SQLException e) { Log.e("[UserStore] search: " + e.getMessage()); return Found.none(); }
  }

  public int countArchived()
  {
    try { return db().countArchivedUsers(); }
    catch (SQLException e) { Log.e("[UserStore] countArchived: " + e.getMessage()); return 0; }
  }

  public User findById(int id)
  {
    try { return db().findUserById(id); }
    catch (SQLException e) { Log.e("[UserStore] findById: " + e.getMessage()); return null; }
  }

  public User findByEmail(String email)
  {
    if (email == null || email.isBlank()) return null;
    try { return db().findUserByEmail(email); }
    catch (SQLException e) { Log.e("[UserStore] findByEmail: " + e.getMessage()); return null; }
  }

  public References references(int id)
  {
    try { return db().references(id); }
    catch (SQLException e) { Log.e("[UserStore] references: " + e.getMessage()); return new References(0, 0, 0); }
  }

  public boolean setAdmin(int id, boolean admin)
  {
    try { return db().setUserAdmin(id, admin); }
    catch (SQLException e) { Log.e("[UserStore] setAdmin: " + e.getMessage()); return false; }
  }

  /**
   * Hides the person and everything that belongs to it; nothing is deleted except the open registration code and the
   * FIDO login sessions.
   */
  public boolean archive(int id)
  {
    try
    {
      PendingUserDao.PendingUser fido = PendingUserDao.findById(id);
      boolean ok = db().archiveUser(id);
      if (ok && fido != null && fido.userId() != null) SessionDao.deleteByUserId(fido.userId());
      return ok;
    }
    catch (SQLException e) { Log.e("[UserStore] archive: " + e.getMessage()); return false; }
  }

  public boolean restore(int id)
  {
    try { return db().restoreUser(id); }
    catch (SQLException e) { Log.e("[UserStore] restore: " + e.getMessage()); return false; }
  }

  /** Deletes a person. The database refuses it while a SmartCard, KeePass user or FIDO key belongs to the person. */
  public boolean deleteById(int id)
  {
    try { return db().deleteUser(id); }
    catch (SQLException e) { Log.e("[UserStore] deleteById: " + e.getMessage()); return false; }
  }

  private static DB db()
  {
    return DBFactory.getInstance();
  }
}
