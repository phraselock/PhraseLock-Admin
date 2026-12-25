package plp.lib;

import com.ipoxo.plcore.lib.Log;
import org.sqlite.SQLiteConfig;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.*;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.HashMap;
import java.util.Map;

/**
 * Takes over the SQLite databases of earlier versions, each one once (table imported). The old files are only read.
 * <p>
 * plp-admin: users.db, smartcard-users.db, keepass-users.db and peer-config.db next to the JAR.
 * plp-fido2: the file that webauthn.import in application.properties names (phraselockWebAuthn.db of version 1.4.0).
 */
final class DBImport
{
  private static final String ADMIN = "plp-admin";
  private static final String FIDO2 = "plp-fido2";

  /** Runs inside of the transaction that creates the tables. */
  static void run(Connection conn, String fido2DbFile) throws SQLException, IOException
  {
    if (!isImported(conn, ADMIN))
    {
      importAdmin(conn);
      setImported(conn, ADMIN);
    }
    if (!fido2DbFile.isBlank() && !isImported(conn, FIDO2)) importFido2(conn, Path.of(fido2DbFile.trim()));
  }

  // ── plp-admin ─────────────────────────────────────────────────────────────

  private static void importAdmin(Connection conn) throws SQLException
  {
    Map<Integer, Integer> ids = new HashMap<>();   // old id -> id in this database
    int users = 0, smartcards = 0, certs = 0, keepass = 0, peers = 0;
    try (Connection old = openOld(ConfigPathResolver.resolve("users.db", DBImport.class)))
    {
      if (hasColumn(old, "users", "id")) users = importUsers(conn, old, ids);
    }
    try (Connection old = openOld(ConfigPathResolver.resolve("smartcard-users.db", DBImport.class)))
    {
      if (hasColumn(old, "smartcard_users", "id"))
        smartcards = importEntries(conn, old, "smartcard_users", new String[]{"name", "username", "email", "domain", "created_at", "updated_at"}, ids);
      if (hasColumn(old, "smartcard_certs", "serial_hex")) certs = importCerts(conn, old);
      if (hasColumn(old, "smartcard_tokens", "serial_hex")) importTokens(conn, old);
    }
    try (Connection old = openOld(ConfigPathResolver.resolve("keepass-users.db", DBImport.class)))
    {
      if (hasColumn(old, "keepass_users", "id"))
        keepass = importEntries(conn, old, "keepass_users", new String[]{"name", "email", "qr_label", "tags", "created_at", "updated_at"}, ids);
    }
    try (Connection old = openOld(ConfigPathResolver.resolve("peer-config.db", DBImport.class)))
    {
      if (hasColumn(old, "peer_config", "peer"))
        peers = copy(conn, old, "SELECT peer, config FROM peer_config", "INSERT INTO peer_config (peer, config) VALUES (?, ?)");
    }
    if (users + smartcards + certs + keepass + peers == 0) return;
    Log.i("[DBImport] Taken over: " + users + " users, " + smartcards + " SmartCards, " + certs + " certificates, " +
      keepass + " KeePass users, " + peers + " KeePass devices");
  }

  private static int importUsers(Connection conn, Connection old, Map<Integer, Integer> ids) throws SQLException
  {
    try (Statement st = old.createStatement();
         ResultSet rs = st.executeQuery("SELECT id, name, email, created_at, updated_at FROM users ORDER BY id"))
    {
      while (rs.next()) ids.put(rs.getInt(1), mergeUser(conn, rs.getString(2), rs.getString(3), rs.getString(4), rs.getString(5)));
    }
    return ids.size();
  }

  private static int importEntries(Connection conn, Connection old, String table, String[] columns, Map<Integer, Integer> ids) throws SQLException
  {
    // columns that were added later may be missing in an old file
    String owner = hasColumn(old, table, "user_id") ? "user_id" : "NULL";
    StringBuilder select = new StringBuilder("SELECT ").append(owner);
    for (String c : columns) select.append(", ").append(hasColumn(old, table, c) ? c : "''");
    int count = 0;
    try (Statement st = old.createStatement();
         ResultSet rs = st.executeQuery(select + " FROM " + table + " ORDER BY id");
         PreparedStatement ps = conn.prepareStatement("INSERT INTO " + table + " (user_id, " + String.join(", ", columns)
           + ") VALUES (?" + ", ?".repeat(columns.length) + ")"))
    {
      while (rs.next())
      {
        Integer person = (Integer) rs.getObject(1);
        ps.setObject(1, person != null ? ids.get(person) : null);
        for (int i = 0; i < columns.length; i++) ps.setString(i + 2, rs.getString(i + 2));
        ps.executeUpdate();
        count++;
      }
    }
    return count;
  }

  private static int importCerts(Connection conn, Connection old) throws SQLException
  {
    String key  = hasColumn(old, "smartcard_certs", "key_pem")  ? "key_pem"  : "NULL";
    String cert = hasColumn(old, "smartcard_certs", "cert_pem") ? "cert_pem" : "NULL";
    String guid = hasColumn(old, "smartcard_certs", "guid")     ? "guid"     : "NULL";
    int count = 0;
    try (Statement st = old.createStatement();
         ResultSet rs = st.executeQuery("SELECT username, serial_hex, upn, issued_at, not_after, status, revoked_at, " +
           key + ", " + cert + ", " + guid + " FROM smartcard_certs ORDER BY issued_at");
         PreparedStatement ps = conn.prepareStatement("INSERT INTO smartcard_certs (smartcard_id, serial_hex, upn, issued_at, not_after, " +
           "status, revoked_at, key_pem, cert_pem, guid) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)"))
    {
      while (rs.next())
      {
        ps.setInt(1, smartCardId(conn, rs.getString("username"), rs.getString("upn"), rs.getString("issued_at")));
        for (int i = 2; i <= 10; i++) ps.setString(i, rs.getString(i));
        ps.executeUpdate();
        count++;
      }
    }
    return count;
  }

  /**
   * SmartCard with this username. Earlier versions could delete a SmartCard and leave its certificates behind, valid but
   * not visible any more: such a SmartCard is created again, so that they can be revoked.
   */
  private static int smartCardId(Connection conn, String username, String upn, String createdAt) throws SQLException
  {
    Integer id = id(conn, "SELECT id FROM smartcard_users WHERE username = ?", username);
    if (id != null) return id;
    Log.i("[DBImport] SmartCard " + username + " created again, there are certificates for it");
    String domain = upn.contains("@") ? upn.substring(upn.indexOf('@') + 1) : "";
    return id(conn, "INSERT INTO smartcard_users (name, username, email, domain, created_at, updated_at) VALUES (?, ?, '', ?, ?, ?) RETURNING id",
      username, username, domain, createdAt, createdAt);
  }

  private static void importTokens(Connection conn, Connection old) throws SQLException
  {
    copy(conn, old,
      "SELECT token, serial_hex, created_at, expires_at, used_at FROM smartcard_tokens WHERE serial_hex IN (SELECT serial_hex FROM smartcard_certs)",
      "INSERT INTO smartcard_tokens (token, serial_hex, created_at, expires_at, used_at) VALUES (?, ?, ?, ?, ?)");
  }

  // ── plp-fido2 ─────────────────────────────────────────────────────────────

  private static void importFido2(Connection conn, Path file) throws SQLException, IOException
  {
    if (!Files.exists(file)) throw new IOException("webauthn.import: " + file + " does not exist");
    try (Connection old = openOld(file))
    {
      if (oldVersion(old) < 4)
      {
        Log.e("[DBImport] webauthn.import: " + file + " is not a database of plp-fido2 1.4.0, nothing taken over");
        return;
      }
      int users = importFidoUsers(conn, old);
      String authenticator = hasColumn(old, "credentials", "authenticator") ? "authenticator" : "NULL";
      int keys = copy(conn, old,
        "SELECT user_id, display_name, domain, credential_id, credential_Record, public_key, signature_counter, " +
        "discoverable, created_at, " + authenticator + " FROM credentials " +
        "WHERE user_id IN (SELECT user_id FROM pending_users) ORDER BY id",
        "INSERT INTO credentials (user_id, display_name, domain, credential_id, credential_Record, public_key, " +
        "signature_counter, discoverable, created_at, authenticator) VALUES (?,?,?,?,?,?,?,?,?,?)");
      int sessions = copy(conn, old,
        "SELECT id, user_id, created_at FROM sessions WHERE user_id IN (SELECT user_id FROM pending_users)",
        "INSERT INTO sessions (id, user_id, created_at) VALUES (?,?,?)");
      setImported(conn, FIDO2);
      Log.i("[DBImport] Taken over from " + file + ": " + users + " FIDO users, " + keys + " keys, " + sessions + " sessions");
    }
  }

  private static int oldVersion(Connection old) throws SQLException
  {
    if (!hasColumn(old, "dbversion", "dbv")) return 0;
    Integer version = id(old, "SELECT dbv FROM dbversion WHERE idx = 1");
    return version != null ? version : 0;
  }

  /** plp-fido2 had only the email. A user with the same email as a person that is already there becomes one with it. */
  private static int importFidoUsers(Connection conn, Connection old) throws SQLException
  {
    int count = 0;
    try (Statement st = old.createStatement();
         ResultSet rs = st.executeQuery("SELECT email, user_id, reg_token, created_at, used FROM pending_users ORDER BY id");
         PreparedStatement ps = conn.prepareStatement(
           "INSERT INTO pending_users (person_id, user_id, reg_token, created_at, used) VALUES (?, ?, ?, ?, ?)"))
    {
      while (rs.next())
      {
        String created = LocalDateTime.ofInstant(Instant.ofEpochSecond(rs.getLong(4)), ZoneId.systemDefault()).format(DBSqlite.FMT);
        ps.setInt(1, mergeUser(conn, rs.getString(1), rs.getString(1), created, created));
        ps.setString(2, rs.getString(2));
        ps.setString(3, rs.getString(3));
        ps.setLong(4, rs.getLong(4));
        ps.setInt(5, rs.getInt(5));
        ps.executeUpdate();
        count++;
      }
    }
    return count;
  }

  // ── Helpers ───────────────────────────────────────────────────────────────

  private static boolean isImported(Connection conn, String program) throws SQLException
  {
    return id(conn, "SELECT 1 FROM imported WHERE program = ?", program) != null;
  }

  private static void setImported(Connection conn, String program) throws SQLException
  {
    try (PreparedStatement ps = conn.prepareStatement("INSERT INTO imported (program, imported_at) VALUES (?, ?)"))
    {
      ps.setString(1, program);
      ps.setString(2, LocalDateTime.now().format(DBSqlite.FMT));
      ps.executeUpdate();
    }
  }

  /** Id of the person with this email, or of a new one. */
  private static int mergeUser(Connection conn, String name, String email, String createdAt, String updatedAt) throws SQLException
  {
    String mail = email == null || email.isBlank() ? null : email.trim();
    Integer id = mail == null ? null : id(conn, "SELECT id FROM users WHERE email = ?", mail);
    return id != null ? id
      : id(conn, "INSERT INTO users (name, email, created_at, updated_at) VALUES (?, ?, ?, ?) RETURNING id", name, mail, createdAt, updatedAt);
  }

  /** First column of the first row, null if there is no row. */
  private static Integer id(Connection conn, String sql, String... params) throws SQLException
  {
    try (PreparedStatement ps = conn.prepareStatement(sql))
    {
      for (int i = 0; i < params.length; i++) ps.setString(i + 1, params[i]);
      try (ResultSet rs = ps.executeQuery()) { return rs.next() ? rs.getInt(1) : null; }
    }
  }

  private static int copy(Connection conn, Connection old, String select, String insert) throws SQLException
  {
    int count = 0;
    try (Statement st = old.createStatement();
         ResultSet rs = st.executeQuery(select);
         PreparedStatement ps = conn.prepareStatement(insert))
    {
      int columns = rs.getMetaData().getColumnCount();
      while (rs.next())
      {
        for (int i = 1; i <= columns; i++) ps.setObject(i, rs.getObject(i));
        ps.executeUpdate();
        count++;
      }
    }
    return count;
  }

  /** Opens an earlier database for reading only, null if the file does not exist. */
  private static Connection openOld(Path file) throws SQLException
  {
    if (!Files.exists(file)) return null;
    SQLiteConfig config = new SQLiteConfig();
    config.setReadOnly(true);
    return config.createConnection("jdbc:sqlite:" + file.toAbsolutePath());
  }

  private static boolean hasColumn(Connection old, String table, String column) throws SQLException
  {
    if (old == null) return false;
    try (PreparedStatement ps = old.prepareStatement("SELECT 1 FROM pragma_table_info(?) WHERE name = ? COLLATE NOCASE"))
    {
      ps.setString(1, table);
      ps.setString(2, column);
      try (ResultSet rs = ps.executeQuery()) { return rs.next(); }
    }
  }
}
