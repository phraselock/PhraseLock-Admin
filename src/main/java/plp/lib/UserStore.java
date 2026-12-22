package plp.lib;

import com.ipoxo.plcore.lib.Log;

import java.nio.file.Path;
import java.sql.*;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/**
 * The persons: one entry each, with name and email only. What a person uses (SmartCard, KeePass)
 * is kept in SmartCardUserStore and KeePassUserStore and refers to the id here (column user_id).
 */
public class UserStore
{
  private static final String DB_FILE = "users.db";
  private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

  private final String dbUrl;

  private static UserStore instance;

  public static synchronized UserStore getInstance()
  {
    if (instance == null) instance = new UserStore();
    return instance;
  }

  public record User(int id, String name, String email, String updatedAt) {}

  private UserStore()
  {
    Path dbPath = ConfigPathResolver.resolve(DB_FILE, UserStore.class);
    dbUrl = "jdbc:sqlite:" + dbPath.toAbsolutePath();
    initTable();
    Log.i("[UserStore] SQLite: " + dbPath.toAbsolutePath());
  }

  private void initTable()
  {
    try (Connection conn = DriverManager.getConnection(dbUrl);
         Statement stmt = conn.createStatement())
    {
      // email is unique if there is one; NULL may occur more than once
      stmt.execute("""
        CREATE TABLE IF NOT EXISTS users (
          id         INTEGER PRIMARY KEY AUTOINCREMENT,
          name       TEXT NOT NULL,
          email      TEXT UNIQUE COLLATE NOCASE,
          created_at TEXT NOT NULL,
          updated_at TEXT NOT NULL
        )
      """);
    }
    catch (Exception e) { Log.e("[UserStore] initTable: " + e.getMessage()); }
  }

  /** Creates a user. Returns the row id, or -1 on error. */
  public int create(String name, String email)
  {
    String now = LocalDateTime.now().format(FMT);
    try (Connection conn = DriverManager.getConnection(dbUrl);
         PreparedStatement ps = conn.prepareStatement(
           "INSERT INTO users (name, email, created_at, updated_at) VALUES (?, ?, ?, ?) RETURNING id"))
    {
      ps.setString(1, name);
      ps.setString(2, email == null || email.isBlank() ? null : email);
      ps.setString(3, now);
      ps.setString(4, now);
      try (ResultSet rs = ps.executeQuery())
      {
        if (rs.next()) return rs.getInt(1);
      }
    }
    catch (Exception e) { Log.e("[UserStore] create: " + e.getMessage()); }
    return -1;
  }

  public boolean update(int id, String name, String email)
  {
    try (Connection conn = DriverManager.getConnection(dbUrl);
         PreparedStatement ps = conn.prepareStatement(
           "UPDATE users SET name = ?, email = ?, updated_at = ? WHERE id = ?"))
    {
      ps.setString(1, name);
      ps.setString(2, email == null || email.isBlank() ? null : email);
      ps.setString(3, LocalDateTime.now().format(FMT));
      ps.setInt(4, id);
      return ps.executeUpdate() > 0;
    }
    catch (Exception e) { Log.e("[UserStore] update: " + e.getMessage()); return false; }
  }

  public List<User> findAll()
  {
    return query("ORDER BY name COLLATE NOCASE", null);
  }

  public User findById(int id)
  {
    List<User> l = query("WHERE id = ?", id);
    return l.isEmpty() ? null : l.get(0);
  }

  public User findByEmail(String email)
  {
    if (email == null || email.isBlank()) return null;
    List<User> l = query("WHERE email = ?", email);
    return l.isEmpty() ? null : l.get(0);
  }

  public void deleteById(int id)
  {
    try (Connection conn = DriverManager.getConnection(dbUrl);
         PreparedStatement ps = conn.prepareStatement("DELETE FROM users WHERE id = ?"))
    {
      ps.setInt(1, id);
      ps.executeUpdate();
    }
    catch (Exception e) { Log.e("[UserStore] deleteById: " + e.getMessage()); }
  }

  private List<User> query(String where, Object param)
  {
    List<User> list = new ArrayList<>();
    try (Connection conn = DriverManager.getConnection(dbUrl);
         PreparedStatement ps = conn.prepareStatement("SELECT id, name, email, updated_at FROM users " + where))
    {
      if (param != null) ps.setObject(1, param);
      try (ResultSet rs = ps.executeQuery())
      {
        while (rs.next())
        {
          String email = rs.getString("email");
          list.add(new User(rs.getInt("id"), rs.getString("name"), email != null ? email : "", rs.getString("updated_at")));
        }
      }
    }
    catch (Exception e) { Log.e("[UserStore] query: " + e.getMessage()); }
    return list;
  }
}
