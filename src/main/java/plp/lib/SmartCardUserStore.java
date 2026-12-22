package plp.lib;

import com.ipoxo.plcore.lib.Log;

import java.nio.file.Path;
import java.sql.*;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/** user_id: person this entry belongs to (UserStore), NULL if it is not assigned. */
public class SmartCardUserStore
{
  private static final String DB_FILE = "smartcard-users.db";
  private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

  private final String dbUrl;

  private static SmartCardUserStore instance;

  public static synchronized SmartCardUserStore getInstance()
  {
    if (instance == null) instance = new SmartCardUserStore();
    return instance;
  }

  public record User(int id, String name, String username, String email, String domain, String updatedAt, Integer userId) {}

  private SmartCardUserStore()
  {
    Path dbPath = ConfigPathResolver.resolve(DB_FILE, SmartCardUserStore.class);
    dbUrl = "jdbc:sqlite:" + dbPath.toAbsolutePath();
    initTable();
    Log.i("[SmartCardUserStore] SQLite: " + dbPath.toAbsolutePath());
  }

  private void initTable()
  {
    try (Connection conn = DriverManager.getConnection(dbUrl);
         Statement stmt = conn.createStatement())
    {
      stmt.execute("""
        CREATE TABLE IF NOT EXISTS smartcard_users (
          id         INTEGER PRIMARY KEY AUTOINCREMENT,
          name       TEXT NOT NULL,
          username   TEXT NOT NULL UNIQUE,
          email      TEXT NOT NULL,
          domain     TEXT NOT NULL DEFAULT '',
          created_at TEXT NOT NULL,
          updated_at TEXT NOT NULL
        )
      """);
      // migrate: add domain column if missing (existing databases)
      try { stmt.execute("ALTER TABLE smartcard_users ADD COLUMN domain TEXT NOT NULL DEFAULT ''"); }
      catch (SQLException ignored) {}
      // migrate: person this entry belongs to (NULL: not assigned yet)
      try { stmt.execute("ALTER TABLE smartcard_users ADD COLUMN user_id INTEGER"); }
      catch (SQLException ignored) {}
    }
    catch (Exception e) { Log.e("[SmartCardUserStore] initTable: " + e.getMessage()); }
  }

  /** Inserts (id 0) or updates an entry. Returns the row id, or -1 on error (e.g. username already used). */
  public int upsert(int id, String name, String username, String email, String domain)
  {
    String now = LocalDateTime.now().format(FMT);
    String sql = id > 0
      ? "UPDATE smartcard_users SET name = ?, username = ?, email = ?, domain = ?, updated_at = ? WHERE id = ? RETURNING id"
      : "INSERT INTO smartcard_users (name, username, email, domain, updated_at, created_at) VALUES (?, ?, ?, ?, ?, ?) RETURNING id";
    try (Connection conn = DriverManager.getConnection(dbUrl);
         PreparedStatement ps = conn.prepareStatement(sql))
    {
      ps.setString(1, name);
      ps.setString(2, username);
      ps.setString(3, email);
      ps.setString(4, domain);
      ps.setString(5, now);
      if (id > 0) ps.setInt(6, id);
      else        ps.setString(6, now);
      try (ResultSet rs = ps.executeQuery())
      {
        if (rs.next()) return rs.getInt(1);
      }
    }
    catch (Exception e) { Log.e("[SmartCardUserStore] upsert: " + e.getMessage()); }
    return -1;
  }

  public List<User> findAll()
  {
    List<User> list = new ArrayList<>();
    try (Connection conn = DriverManager.getConnection(dbUrl);
         PreparedStatement ps = conn.prepareStatement(
           "SELECT id, name, username, email, domain, updated_at, user_id FROM smartcard_users ORDER BY name"))
    {
      try (ResultSet rs = ps.executeQuery())
      {
        while (rs.next())
          list.add(new User(rs.getInt("id"), rs.getString("name"),
                            rs.getString("username"), rs.getString("email"),
                            rs.getString("domain"), rs.getString("updated_at"), (Integer) rs.getObject("user_id")));
      }
    }
    catch (Exception e) { Log.e("[SmartCardUserStore] findAll: " + e.getMessage()); }
    return list;
  }

  public User findById(int id)
  {
    try (Connection conn = DriverManager.getConnection(dbUrl);
         PreparedStatement ps = conn.prepareStatement(
           "SELECT id, name, username, email, domain, updated_at, user_id FROM smartcard_users WHERE id = ?"))
    {
      ps.setInt(1, id);
      try (ResultSet rs = ps.executeQuery())
      {
        if (rs.next())
          return new User(rs.getInt("id"), rs.getString("name"),
                          rs.getString("username"), rs.getString("email"),
                          rs.getString("domain"), rs.getString("updated_at"), (Integer) rs.getObject("user_id"));
      }
    }
    catch (Exception e) { Log.e("[SmartCardUserStore] findById: " + e.getMessage()); }
    return null;
  }

  public User findByUsername(String username)
  {
    try (Connection conn = DriverManager.getConnection(dbUrl);
         PreparedStatement ps = conn.prepareStatement(
           "SELECT id, name, username, email, domain, updated_at, user_id FROM smartcard_users WHERE username = ?"))
    {
      ps.setString(1, username);
      try (ResultSet rs = ps.executeQuery())
      {
        if (rs.next())
          return new User(rs.getInt("id"), rs.getString("name"),
                          rs.getString("username"), rs.getString("email"),
                          rs.getString("domain"), rs.getString("updated_at"), (Integer) rs.getObject("user_id"));
      }
    }
    catch (Exception e) { Log.e("[SmartCardUserStore] findByUsername: " + e.getMessage()); }
    return null;
  }

  /** Assigns the entry to a person (UserStore id), null: to nobody. */
  public boolean assign(int id, Integer userId)
  {
    try (Connection conn = DriverManager.getConnection(dbUrl);
         PreparedStatement ps = conn.prepareStatement("UPDATE smartcard_users SET user_id = ? WHERE id = ?"))
    {
      ps.setObject(1, userId);
      ps.setInt(2, id);
      return ps.executeUpdate() > 0;
    }
    catch (Exception e) { Log.e("[SmartCardUserStore] assign: " + e.getMessage()); return false; }
  }

  public void deleteById(int id)
  {
    try (Connection conn = DriverManager.getConnection(dbUrl);
         PreparedStatement ps = conn.prepareStatement("DELETE FROM smartcard_users WHERE id = ?"))
    {
      ps.setInt(1, id);
      ps.executeUpdate();
    }
    catch (Exception e) { Log.e("[SmartCardUserStore] deleteById: " + e.getMessage()); }
  }
}
