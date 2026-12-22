package plp.lib;

import com.ipoxo.plcore.lib.Log;

import java.nio.file.Path;
import java.sql.*;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;

/** user_id: person this entry belongs to (UserStore), NULL if it is not assigned. */
public class KeePassUserStore
{
  private static final String DB_FILE = "keepass-users.db";
  private static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

  private final String dbUrl;

  private static KeePassUserStore instance;

  public static synchronized KeePassUserStore getInstance()
  {
    if (instance == null) instance = new KeePassUserStore();
    return instance;
  }

  public record User(int id, String name, String email, String qrLabel, String tags, String updatedAt, Integer userId) {}

  private KeePassUserStore()
  {
    Path dbPath = ConfigPathResolver.resolve(DB_FILE, KeePassUserStore.class);
    dbUrl = "jdbc:sqlite:" + dbPath.toAbsolutePath();
    initTable();
    Log.i("[KeePassUserStore] SQLite: " + dbPath.toAbsolutePath());
  }

  private void initTable()
  {
    try (Connection conn = DriverManager.getConnection(dbUrl);
         Statement stmt = conn.createStatement())
    {
      stmt.execute("""
        CREATE TABLE IF NOT EXISTS keepass_users (
          id         INTEGER PRIMARY KEY AUTOINCREMENT,
          name       TEXT NOT NULL,
          email      TEXT NOT NULL UNIQUE,
          qr_label   TEXT NOT NULL DEFAULT '',
          tags       TEXT NOT NULL DEFAULT '',
          created_at TEXT NOT NULL,
          updated_at TEXT NOT NULL
        )
      """);
      // migrate: person this entry belongs to (NULL: not assigned yet)
      try { stmt.execute("ALTER TABLE keepass_users ADD COLUMN user_id INTEGER"); }
      catch (SQLException ignored) {}
    }
    catch (Exception e) { Log.e("[KeePassUserStore] initTable: " + e.getMessage()); }
  }

  /** Inserts (id 0) or updates an entry. Returns the row id, or -1 on error (e.g. email already used). */
  public int upsert(int id, String name, String email, String qrLabel, String tags)
  {
    String now = LocalDateTime.now().format(FMT);
    String sql = id > 0
      ? "UPDATE keepass_users SET name = ?, email = ?, qr_label = ?, tags = ?, updated_at = ? WHERE id = ? RETURNING id"
      : "INSERT INTO keepass_users (name, email, qr_label, tags, updated_at, created_at) VALUES (?, ?, ?, ?, ?, ?) RETURNING id";
    try (Connection conn = DriverManager.getConnection(dbUrl);
         PreparedStatement ps = conn.prepareStatement(sql))
    {
      ps.setString(1, name);
      ps.setString(2, email);
      ps.setString(3, qrLabel);
      ps.setString(4, tags);
      ps.setString(5, now);
      if (id > 0) ps.setInt(6, id);
      else        ps.setString(6, now);
      try (ResultSet rs = ps.executeQuery())
      {
        if (rs.next()) return rs.getInt(1);
      }
    }
    catch (Exception e) { Log.e("[KeePassUserStore] upsert: " + e.getMessage()); }
    return -1;
  }

  public List<User> findAll()
  {
    List<User> list = new ArrayList<>();
    try (Connection conn = DriverManager.getConnection(dbUrl);
         PreparedStatement ps = conn.prepareStatement(
           "SELECT id, name, email, qr_label, tags, updated_at, user_id FROM keepass_users ORDER BY name"))
    {
      try (ResultSet rs = ps.executeQuery())
      {
        while (rs.next())
          list.add(new User(rs.getInt("id"), rs.getString("name"), rs.getString("email"),
                            rs.getString("qr_label"), rs.getString("tags"), rs.getString("updated_at"), (Integer) rs.getObject("user_id")));
      }
    }
    catch (Exception e) { Log.e("[KeePassUserStore] findAll: " + e.getMessage()); }
    return list;
  }

  public User findById(int id)
  {
    try (Connection conn = DriverManager.getConnection(dbUrl);
         PreparedStatement ps = conn.prepareStatement(
           "SELECT id, name, email, qr_label, tags, updated_at, user_id FROM keepass_users WHERE id = ?"))
    {
      ps.setInt(1, id);
      try (ResultSet rs = ps.executeQuery())
      {
        if (rs.next())
          return new User(rs.getInt("id"), rs.getString("name"), rs.getString("email"),
                          rs.getString("qr_label"), rs.getString("tags"), rs.getString("updated_at"), (Integer) rs.getObject("user_id"));
      }
    }
    catch (Exception e) { Log.e("[KeePassUserStore] findById: " + e.getMessage()); }
    return null;
  }

  /** Assigns the entry to a person (UserStore id), null: to nobody. */
  public boolean assign(int id, Integer userId)
  {
    try (Connection conn = DriverManager.getConnection(dbUrl);
         PreparedStatement ps = conn.prepareStatement("UPDATE keepass_users SET user_id = ? WHERE id = ?"))
    {
      ps.setObject(1, userId);
      ps.setInt(2, id);
      return ps.executeUpdate() > 0;
    }
    catch (Exception e) { Log.e("[KeePassUserStore] assign: " + e.getMessage()); return false; }
  }

  public void deleteById(int id)
  {
    try (Connection conn = DriverManager.getConnection(dbUrl);
         PreparedStatement ps = conn.prepareStatement("DELETE FROM keepass_users WHERE id = ?"))
    {
      ps.setInt(1, id);
      ps.executeUpdate();
    }
    catch (Exception e) { Log.e("[KeePassUserStore] deleteById: " + e.getMessage()); }
  }
}
