package plp.lib;

import com.ipoxo.plcore.lib.Log;
import org.sqlite.Function;
import org.sqlite.SQLiteConfig;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.security.GeneralSecurityException;
import java.sql.*;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/** The database as a SQLite file. All SQL of plp-admin is here and in db/phraselock.sql (tables). */
public final class DBSqlite implements DB
{
  private static final int    BUSY_TIMEOUT_MS    = 5000;
  private static final String DB_NAME            = "phraselock.db";
  private static final String SCHEMA             = "/db/phraselock.sql";
  private static final int    CURRENT_DB_VERSION = 12;

  static final DateTimeFormatter FMT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");

  private final Path dbPath;

  /** Opens the file, creates or migrates the tables; all of it or nothing. */
  DBSqlite(String dbFile)
  {
    Path own = ownPath();
    dbPath = dbFile.isBlank() ? own : Path.of(dbFile.trim()).toAbsolutePath();
    boolean created = false;
    try
    {
      if (!Files.exists(dbPath))
      {
        // otherwise the program would start without the data that is in the other file
        if (!dbPath.equals(own) && Files.exists(own))
          throw new IOException("the file does not exist, but there is " + own + ". Move it there while the service is stopped");
        createFile();
        created = true;
      }
      try (Connection conn = open())
      {
        conn.setAutoCommit(false);
        int version = version(conn);
        if (version > CURRENT_DB_VERSION)
          throw new SQLException("version " + version + " is newer than this program (" + CURRENT_DB_VERSION + "), update plp-admin");
        if (version == 0) createTables(conn);
        else              migrate(conn, version);
        try (Statement st = conn.createStatement()) { st.execute("PRAGMA user_version = " + CURRENT_DB_VERSION); }
        conn.commit();
      }
    }
    catch (Exception e)
    {
      // an empty file must not look like an existing database at the next start
      if (created) try { Files.deleteIfExists(dbPath); } catch (IOException ignored) {}
      throw new IllegalStateException("Database " + dbPath + " cannot be used: " + e.getMessage(), e);
    }
    Log.i("[DB] " + dbPath + ", version " + CURRENT_DB_VERSION);
  }

  // ── Tables and versions ───────────────────────────────────────────────────

  private static void createTables(Connection conn) throws SQLException, IOException
  {
    String schema;
    try (InputStream in = DBSqlite.class.getResourceAsStream(SCHEMA))
    {
      schema = new String(in.readAllBytes(), StandardCharsets.UTF_8);
    }
    try (Statement st = conn.createStatement())
    {
      for (String sql : schema.split("(?m)^;\\s*$")) st.execute(sql);
    }
  }

  /** One step per version, from the version of the file to CURRENT_DB_VERSION. */
  private static void migrate(Connection conn, int version) throws SQLException
  {
    for (int v = version; v < CURRENT_DB_VERSION; v++)
    {
      Log.i("[DB] Migration from version " + v + " to " + (v + 1));
      switch (v)
      {
        case 1 ->
        {
          update(conn, "ALTER TABLE users ADD COLUMN admin INTEGER NOT NULL DEFAULT 0");
          update(conn, """
            CREATE TABLE admin_sessions (
              id         TEXT PRIMARY KEY,
              user_id    INTEGER REFERENCES users (id) ON DELETE CASCADE,
              expires_at INTEGER NOT NULL
            )
            """);
        }
        case 2 -> update(conn, """
          CREATE TABLE device_certs (
            serial_hex TEXT PRIMARY KEY,
            dev_id     TEXT NOT NULL,
            os         TEXT NOT NULL,
            port       TEXT NOT NULL,
            issued_at  TEXT NOT NULL,
            not_after  TEXT NOT NULL
          )
          """);
        case 3 -> update(conn, """
          CREATE TABLE key_encryption (
            id          INTEGER PRIMARY KEY CHECK (id = 1),
            salt        TEXT NOT NULL,
            memory_kb   INTEGER NOT NULL,
            iterations  INTEGER NOT NULL,
            parallelism INTEGER NOT NULL,
            wrapped_key TEXT NOT NULL,
            changed_at  TEXT NOT NULL
          )
          """);
        case 4 ->   // session ids are stored as a hash: sign in again
        {
          update(conn, "DELETE FROM sessions");
          update(conn, "DELETE FROM admin_sessions");
        }
        case 5 -> update(conn, "DROP TABLE smartcard_tokens");   // in the memory, see SmartCardTokenStore
        case 6 -> update(conn, "DROP TABLE imported");           // databases of earlier versions are not taken over any more
        case 7 -> mergePendingUsers(conn);
        case 8 -> createDevices(conn);
        case 9 -> update(conn, "ALTER TABLE devices ADD COLUMN blocked_at TEXT");
        case 10 -> update(conn, "ALTER TABLE device_certs ADD COLUMN cert_pem TEXT");
        case 11 -> update(conn, "ALTER TABLE devices ADD COLUMN licence_number TEXT");
        default -> throw new SQLException("no migration from version " + v);
      }
    }
  }

  /** The WebAuthn user ID and the registration code move to users, the keys refer to users.id. FIDO sessions are in the memory, see SessionDao. */
  private static void mergePendingUsers(Connection conn) throws SQLException
  {
    update(conn, "ALTER TABLE users ADD COLUMN webauthn_id TEXT");
    update(conn, "ALTER TABLE users ADD COLUMN reg_token TEXT");
    update(conn, "CREATE UNIQUE INDEX users_idx01 ON users (webauthn_id)");
    update(conn, """
      UPDATE users SET webauthn_id = p.user_id, reg_token = CASE WHEN p.used = 0 AND p.reg_token <> '' THEN p.reg_token END
      FROM pending_users p WHERE p.person_id = users.id
      """);
    update(conn, "ALTER TABLE credentials RENAME TO credentials_old");
    update(conn, """
      CREATE TABLE credentials (
        id                INTEGER PRIMARY KEY AUTOINCREMENT,
        user_id           INTEGER NOT NULL REFERENCES users (id) ON DELETE RESTRICT,
        display_name      TEXT DEFAULT NULL,
        domain            TEXT DEFAULT NULL,
        credential_id     TEXT NOT NULL UNIQUE,
        credential_Record TEXT DEFAULT NULL,
        public_key        TEXT DEFAULT NULL,
        signature_counter INTEGER DEFAULT 0,
        discoverable      INTEGER DEFAULT 0,
        created_at        INTEGER DEFAULT (unixepoch()),
        authenticator     TEXT DEFAULT NULL
      )
      """);
    update(conn, """
      INSERT INTO credentials
      SELECT c.id, p.person_id, c.display_name, c.domain, c.credential_id, c.credential_Record, c.public_key, c.signature_counter,
             c.discoverable, c.created_at, c.authenticator
      FROM credentials_old c JOIN pending_users p ON p.user_id = c.user_id
      """);
    update(conn, "DROP TABLE credentials_old");
    update(conn, "CREATE INDEX credentials_idx01 ON credentials (user_id)");
    update(conn, "DROP TABLE sessions");
    update(conn, "DROP TABLE pending_users");
  }

  /** Until version 8 the device ID and the system were stored with each certificate. */
  private static void createDevices(Connection conn) throws SQLException
  {
    update(conn, """
      CREATE TABLE devices (
        id         INTEGER PRIMARY KEY AUTOINCREMENT,
        dev_id     TEXT NOT NULL UNIQUE,
        name       TEXT,
        os         TEXT NOT NULL,
        created_at TEXT NOT NULL,
        updated_at TEXT NOT NULL
      )
      """);
    update(conn, """
      INSERT INTO devices (dev_id, os, created_at, updated_at)
      SELECT dev_id, (SELECT l.os FROM device_certs l WHERE l.dev_id = c.dev_id ORDER BY l.issued_at DESC, l.rowid DESC LIMIT 1),
             MIN(issued_at), MIN(issued_at)
      FROM device_certs c GROUP BY dev_id ORDER BY MIN(issued_at)
      """);
    update(conn, "ALTER TABLE device_certs RENAME TO device_certs_old");
    update(conn, """
      CREATE TABLE device_certs (
        serial_hex TEXT PRIMARY KEY,
        device_id  INTEGER NOT NULL REFERENCES devices (id) ON DELETE RESTRICT,
        port       TEXT NOT NULL,
        issued_at  TEXT NOT NULL,
        not_after  TEXT NOT NULL
      )
      """);
    update(conn, """
      INSERT INTO device_certs
      SELECT c.serial_hex, d.id, c.port, c.issued_at, c.not_after
      FROM device_certs_old c JOIN devices d ON d.dev_id = c.dev_id ORDER BY c.rowid
      """);
    update(conn, "DROP TABLE device_certs_old");
    update(conn, "CREATE INDEX device_certs_idx01 ON device_certs (device_id)");
  }

  private static int version(Connection conn) throws SQLException
  {
    try (Statement st = conn.createStatement(); ResultSet rs = st.executeQuery("PRAGMA user_version"))
    {
      return rs.next() ? rs.getInt(1) : 0;
    }
  }

  // ── File and connection ───────────────────────────────────────────────────

  /** Path without db.file: an existing file as in ConfigPathResolver, a new one next to the JAR. */
  private static Path ownPath()
  {
    Path found = ConfigPathResolver.resolve(DB_NAME, DBSqlite.class);
    if (Files.exists(found)) return found.toAbsolutePath();
    try
    {
      Path jar = Path.of(DBSqlite.class.getProtectionDomain().getCodeSource().getLocation().toURI());
      if (Files.isRegularFile(jar)) return jar.toAbsolutePath().resolveSibling(DB_NAME);
    }
    catch (Exception ignored) {}
    return found.toAbsolutePath();
  }

  /** The file holds private keys: only the service user may read it. The directory has to exist. */
  private void createFile() throws IOException
  {
    if (!Files.isDirectory(dbPath.getParent())) throw new IOException("the directory " + dbPath.getParent() + " does not exist");
    try
    {
      Files.createFile(dbPath, PosixFilePermissions.asFileAttribute(PosixFilePermissions.fromString("rw-------")));
    }
    catch (UnsupportedOperationException e) { Files.createFile(dbPath); }   // Windows
  }

  private Connection open() throws SQLException
  {
    SQLiteConfig config = new SQLiteConfig();
    config.enforceForeignKeys(true);                                  // off by default in SQLite, for each connection
    config.setBusyTimeout(BUSY_TIMEOUT_MS);
    config.setPragma(SQLiteConfig.Pragma.SECURE_DELETE, "true");      // overwrites deleted data, for example private keys
    config.setTransactionMode(SQLiteConfig.TransactionMode.IMMEDIATE);
    return config.createConnection("jdbc:sqlite:" + dbPath);
  }

  // ── Helpers ───────────────────────────────────────────────────────────────

  private interface Mapper<T>
  {
    T map(ResultSet rs) throws SQLException;
  }

  private <T> List<T> list(Mapper<T> mapper, String sql, Object... params) throws SQLException
  {
    try (Connection conn = open(); PreparedStatement ps = conn.prepareStatement(sql))
    {
      for (int i = 0; i < params.length; i++) ps.setObject(i + 1, params[i]);
      List<T> result = new ArrayList<>();
      try (ResultSet rs = ps.executeQuery())
      {
        while (rs.next()) result.add(mapper.map(rs));
      }
      return result;
    }
  }

  private <T> T first(Mapper<T> mapper, String sql, Object... params) throws SQLException
  {
    List<T> l = list(mapper, sql, params);
    return l.isEmpty() ? null : l.get(0);
  }

  /** SQL function CONTAINS_TEXT(text, search): LIKE of SQLite distinguishes upper and lower case of umlauts. */
  private static final class ContainsText extends Function
  {
    private static final String NAME = "CONTAINS_TEXT";

    @Override
    protected void xFunc() throws SQLException
    {
      result(value_text(0).toLowerCase(Locale.ROOT).contains(value_text(1).toLowerCase(Locale.ROOT)) ? 1 : 0);
    }
  }

  /** For a statement with CONTAINS_TEXT, LIMIT and the column total: COUNT(*) OVER (), the number without the limit. */
  private <T> Found<T> search(Mapper<T> mapper, String sql, Object... params) throws SQLException
  {
    try (Connection conn = open())
    {
      Function.create(conn, ContainsText.NAME, new ContainsText());
      List<T> result = new ArrayList<>();
      int total = 0;
      try (PreparedStatement ps = conn.prepareStatement(sql))
      {
        for (int i = 0; i < params.length; i++) ps.setObject(i + 1, params[i]);
        try (ResultSet rs = ps.executeQuery())
        {
          while (rs.next())
          {
            total = rs.getInt("total");
            result.add(mapper.map(rs));
          }
        }
      }
      return new Found<>(result, total);
    }
  }

  /** Returns true if at least one row was changed. */
  private boolean update(String sql, Object... params) throws SQLException
  {
    try (Connection conn = open()) { return update(conn, sql, params); }
  }

  private static boolean update(Connection conn, String sql, Object... params) throws SQLException
  {
    try (PreparedStatement ps = conn.prepareStatement(sql))
    {
      for (int i = 0; i < params.length; i++) ps.setObject(i + 1, params[i]);
      return ps.executeUpdate() > 0;
    }
  }

  private static String now()
  {
    return LocalDateTime.now().format(FMT);
  }

  private static String text(Date date)
  {
    return LocalDateTime.ofInstant(date.toInstant(), ZoneId.systemDefault()).format(FMT);
  }

  private static String emptyToNull(String s)
  {
    return s == null || s.isBlank() ? null : s;
  }

  private static String nullToEmpty(String s)
  {
    return s != null ? s : "";
  }

  private static final Mapper<Integer> ID = rs -> rs.getInt(1);

  // ── Persons ───────────────────────────────────────────────────────────────

  private static final String USER = "SELECT id, name, email, updated_at, archived_at, admin FROM users ";

  private static UserStore.User user(ResultSet rs) throws SQLException
  {
    return new UserStore.User(rs.getInt("id"), rs.getString("name"), nullToEmpty(rs.getString("email")),
                              rs.getString("updated_at"), rs.getString("archived_at"), rs.getInt("admin") != 0);
  }

  @Override
  public int createUser(String name, String email) throws SQLException
  {
    String now = now();
    return first(ID, "INSERT INTO users (name, email, created_at, updated_at) VALUES (?, ?, ?, ?) RETURNING id",
      name, emptyToNull(email), now, now);
  }

  @Override
  public boolean updateUser(int id, String name, String email) throws SQLException
  {
    return update("UPDATE users SET name = ?, email = ?, updated_at = ? WHERE id = ?", name, emptyToNull(email), now(), id);
  }

  @Override
  public Found<UserStore.Listed> searchUsers(String search, boolean archived, int limit) throws SQLException
  {
    return search(rs -> new UserStore.Listed(user(rs), new UserStore.References(rs.getInt("smartcards"), rs.getInt("keepass"), rs.getInt("fido_keys"))), """
      SELECT u.id, u.name, u.email, u.updated_at, u.archived_at, u.admin, COUNT(*) OVER () AS total,
             COALESCE(s.n, 0) AS smartcards, COALESCE(k.n, 0) AS keepass, COALESCE(f.n, 0) AS fido_keys
      FROM users u
      LEFT JOIN (SELECT user_id, COUNT(*) AS n FROM smartcard_users GROUP BY user_id) s ON s.user_id = u.id
      LEFT JOIN (SELECT user_id, COUNT(*) AS n FROM keepass_users   GROUP BY user_id) k ON k.user_id = u.id
      LEFT JOIN (SELECT user_id, COUNT(*) AS n FROM credentials     GROUP BY user_id) f ON f.user_id = u.id
      WHERE (? = 1 OR u.archived_at IS NULL) AND CONTAINS_TEXT(u.name || ' ' || COALESCE(u.email, ''), ?)
      ORDER BY u.name COLLATE NOCASE, u.id LIMIT ?
      """, archived ? 1 : 0, search, limit);
  }

  @Override
  public int countArchivedUsers() throws SQLException
  {
    return first(ID, "SELECT COUNT(*) FROM users WHERE archived_at IS NOT NULL");
  }

  @Override
  public UserStore.User findUserById(int id) throws SQLException
  {
    return first(DBSqlite::user, USER + "WHERE id = ?", id);
  }

  @Override
  public UserStore.User findUserByEmail(String email) throws SQLException
  {
    return first(DBSqlite::user, USER + "WHERE email = ?", email);
  }

  @Override
  public UserStore.References references(int userId) throws SQLException
  {
    return first(rs -> new UserStore.References(rs.getInt(1), rs.getInt(2), rs.getInt(3)), """
      SELECT (SELECT COUNT(*) FROM smartcard_users WHERE user_id = ?),
             (SELECT COUNT(*) FROM keepass_users   WHERE user_id = ?),
             (SELECT COUNT(*) FROM credentials     WHERE user_id = ?)
      """, userId, userId, userId);
  }

  @Override
  public boolean setUserAdmin(int id, boolean admin) throws SQLException
  {
    try (Connection conn = open())
    {
      conn.setAutoCommit(false);
      boolean ok = update(conn, "UPDATE users SET admin = ? WHERE id = ? AND archived_at IS NULL", admin ? 1 : 0, id);
      if (!admin) update(conn, "DELETE FROM admin_sessions WHERE user_id = ?", id);
      conn.commit();
      return ok;
    }
  }

  @Override
  public boolean archiveUser(int id) throws SQLException
  {
    try (Connection conn = open())
    {
      conn.setAutoCommit(false);
      boolean ok = update(conn, "UPDATE users SET archived_at = ?, reg_token = NULL WHERE id = ? AND archived_at IS NULL", now(), id);
      update(conn, "DELETE FROM admin_sessions WHERE user_id = ?", id);
      conn.commit();
      return ok;
    }
  }

  @Override
  public boolean restoreUser(int id) throws SQLException
  {
    return update("UPDATE users SET archived_at = NULL WHERE id = ?", id);
  }

  @Override
  public boolean deleteUser(int id) throws SQLException
  {
    return update("DELETE FROM users WHERE id = ?", id);
  }

  // ── SmartCards ────────────────────────────────────────────────────────────

  private static final String SMARTCARD = "SELECT id, name, username, email, domain, updated_at, user_id FROM smartcard_users ";

  private static SmartCardUserStore.User smartCard(ResultSet rs) throws SQLException
  {
    return new SmartCardUserStore.User(rs.getInt("id"), rs.getString("name"), rs.getString("username"), rs.getString("email"),
                                       rs.getString("domain"), rs.getString("updated_at"), (Integer) rs.getObject("user_id"));
  }

  @Override
  public int saveSmartCard(int id, String name, String username, String email, String domain) throws SQLException
  {
    String now = now();
    Integer saved = id > 0
      ? first(ID, "UPDATE smartcard_users SET name = ?, username = ?, email = ?, domain = ?, updated_at = ? WHERE id = ? RETURNING id",
          name, username, email, domain, now, id)
      : first(ID, "INSERT INTO smartcard_users (name, username, email, domain, updated_at, created_at) VALUES (?, ?, ?, ?, ?, ?) RETURNING id",
          name, username, email, domain, now, now);
    return saved != null ? saved : -1;
  }

  @Override
  public Found<SmartCardUserStore.User> searchSmartCards(String search, boolean unassigned, int limit) throws SQLException
  {
    return search(DBSqlite::smartCard, """
      SELECT s.id, s.name, s.username, s.email, s.domain, s.updated_at, s.user_id, COUNT(*) OVER () AS total
      FROM smartcard_users s LEFT JOIN users u ON u.id = s.user_id
      WHERE u.archived_at IS NULL AND (? = 0 OR s.user_id IS NULL)
        AND CONTAINS_TEXT(s.name || ' ' || s.username || '@' || s.domain || ' ' || s.email, ?)
      ORDER BY s.name COLLATE NOCASE, s.id LIMIT ?
      """, unassigned ? 1 : 0, search, limit);
  }

  @Override
  public List<SmartCardUserStore.User> findSmartCardsByUser(int userId) throws SQLException
  {
    return list(DBSqlite::smartCard, SMARTCARD + "WHERE user_id = ? ORDER BY name COLLATE NOCASE, id", userId);
  }

  @Override
  public SmartCardUserStore.User findSmartCardById(int id) throws SQLException
  {
    return first(DBSqlite::smartCard, SMARTCARD + "WHERE id = ?", id);
  }

  @Override
  public SmartCardUserStore.User findSmartCardByUsername(String username) throws SQLException
  {
    return first(DBSqlite::smartCard, SMARTCARD + "WHERE username = ?", username);
  }

  @Override
  public boolean assignSmartCard(int id, Integer userId) throws SQLException
  {
    return update("UPDATE smartcard_users SET user_id = ? WHERE id = ?", userId, id);
  }

  @Override
  public boolean deleteSmartCard(int id) throws SQLException
  {
    return update("DELETE FROM smartcard_users WHERE id = ?", id);
  }

  // ── Certificates and private keys ─────────────────────────────────────────

  private static final String CERT =
    "SELECT c.serial_hex, s.username, c.upn, c.issued_at, c.not_after, c.status, c.revoked_at, c.key_pem IS NOT NULL, c.guid, c.cert_pem " +
    "FROM smartcard_certs c JOIN smartcard_users s ON s.id = c.smartcard_id ";

  private static SmartCardCertStore.Cert cert(ResultSet rs) throws SQLException
  {
    return new SmartCardCertStore.Cert(rs.getString(1), rs.getString(2), rs.getString(3), rs.getString(4), rs.getString(5),
                                       rs.getString(6), rs.getString(7), rs.getInt(8) == 1, rs.getString(9),
                                       SmartCardCertStore.keyInfo(rs.getString(10)));
  }

  @Override
  public void addCert(String serialHex, String username, String upn, Date notAfter, String keyPem, String certPem, String guid) throws SQLException
  {
    if (!update("""
          INSERT INTO smartcard_certs (serial_hex, smartcard_id, upn, issued_at, not_after, key_pem, cert_pem, guid)
          SELECT ?, id, ?, ?, ?, ?, ?, ? FROM smartcard_users WHERE username = ?
          """, serialHex, upn, now(), text(notAfter), keyPem, certPem, guid, username))
    {
      throw new SQLException("no SmartCard with the username " + username);
    }
  }

  @Override
  public List<SmartCardCertStore.Cert> findCertsByUsername(String username) throws SQLException
  {
    return list(DBSqlite::cert, CERT + "WHERE s.username = ? ORDER BY c.issued_at DESC", username);
  }

  @Override
  public List<SmartCardCertStore.Cert> findRevokedCerts() throws SQLException
  {
    return list(DBSqlite::cert, CERT + "WHERE c.status = 'revoked'");
  }

  @Override
  public SmartCardCertStore.Cert findCertBySerial(String serialHex) throws SQLException
  {
    return first(DBSqlite::cert, CERT + "WHERE c.serial_hex = ?", serialHex);
  }

  @Override
  public SmartCardCertStore.KeyCert findKeyCert(String serialHex) throws SQLException
  {
    return first(rs -> new SmartCardCertStore.KeyCert(rs.getString(1), rs.getString(2)),
      "SELECT key_pem, cert_pem FROM smartcard_certs WHERE serial_hex = ? AND key_pem IS NOT NULL", serialHex);
  }

  @Override
  public void setCertRevoked(String serialHex, boolean revoked) throws SQLException
  {
    update("UPDATE smartcard_certs SET status = ?, revoked_at = ? WHERE serial_hex = ?",
      revoked ? SmartCardCertStore.REVOKED : SmartCardCertStore.ACTIVE, revoked ? now() : null, serialHex);
  }

  @Override
  public boolean deleteRevokedCert(String serialHex) throws SQLException
  {
    return update("DELETE FROM smartcard_certs WHERE serial_hex = ? AND status = 'revoked'", serialHex);
  }

  @Override
  public boolean removeCertKey(String serialHex) throws SQLException
  {
    return update("UPDATE smartcard_certs SET key_pem = NULL WHERE serial_hex = ?", serialHex);
  }

  // ── Encryption of the private keys ────────────────────────────────────────

  @Override
  public int countCertKeys() throws SQLException
  {
    return first(rs -> rs.getInt(1), "SELECT COUNT(key_pem) FROM smartcard_certs");
  }

  @Override
  public KeyEncryption findKeyEncryption() throws SQLException
  {
    return first(rs -> new KeyEncryption(rs.getString(1), rs.getInt(2), rs.getInt(3), rs.getInt(4), rs.getString(5), rs.getString(6)),
      "SELECT salt, memory_kb, iterations, parallelism, wrapped_key, changed_at FROM key_encryption");
  }

  @Override
  public void replaceKeyEncryption(KeyEncryption entry, KeyConverter converter) throws SQLException, GeneralSecurityException
  {
    try (Connection conn = open())
    {
      conn.setAutoCommit(false);
      record StoredKey(String serialHex, String content) {}
      List<StoredKey> keys = new ArrayList<>();
      try (Statement st = conn.createStatement();
           ResultSet rs = st.executeQuery("SELECT serial_hex, key_pem FROM smartcard_certs WHERE key_pem IS NOT NULL"))
      {
        while (rs.next()) keys.add(new StoredKey(rs.getString(1), rs.getString(2)));
      }
      for (StoredKey k : keys)
        update(conn, "UPDATE smartcard_certs SET key_pem = ? WHERE serial_hex = ?", converter.convert(k.serialHex(), k.content()), k.serialHex());
      update(conn, "DELETE FROM key_encryption");
      update(conn, "INSERT INTO key_encryption (id, salt, memory_kb, iterations, parallelism, wrapped_key, changed_at) VALUES (1, ?, ?, ?, ?, ?, ?)",
        entry.salt(), entry.memoryKb(), entry.iterations(), entry.parallelism(), entry.wrappedKey(), entry.changedAt());
      conn.commit();
    }
  }

  @Override
  public void deleteKeyEncryption() throws SQLException
  {
    try (Connection conn = open())
    {
      conn.setAutoCommit(false);
      update(conn, "UPDATE smartcard_certs SET key_pem = NULL");
      update(conn, "DELETE FROM key_encryption");
      conn.commit();
    }
  }

  /** secure_delete overwrites what is deleted now, but earlier versions of plp-admin worked without it. */
  @Override
  public void removeDeletedData() throws SQLException
  {
    update("VACUUM");
  }

  // ── Certificates of the phones and PCs for the MQTT broker ────────────────

  private static final String DEVICE = "SELECT id, dev_id, name, os, created_at, updated_at, blocked_at, licence_number, " +
    "(SELECT COUNT(*) FROM device_certs WHERE device_id = devices.id) AS certs, COUNT(*) OVER () AS total FROM devices ";

  private static DeviceStore.Device device(ResultSet rs) throws SQLException
  {
    return new DeviceStore.Device(rs.getInt("id"), rs.getString("dev_id"), nullToEmpty(rs.getString("name")), rs.getString("os"),
                                  rs.getString("created_at"), rs.getString("updated_at"), rs.getString("blocked_at"), nullToEmpty(rs.getString("licence_number")),
                                  rs.getInt("certs"));
  }

  @Override
  public Found<DeviceStore.Device> searchDevices(String search, int limit) throws SQLException
  {
    return search(DBSqlite::device, DEVICE +
      "WHERE CONTAINS_TEXT(dev_id, ?) OR CONTAINS_TEXT(IFNULL(name, ''), ?) OR CONTAINS_TEXT(IFNULL(licence_number, ''), ?) " +
      "OR id IN (SELECT device_id FROM device_certs WHERE CONTAINS_TEXT(serial_hex, ?)) " +
      "ORDER BY name IS NULL, name COLLATE NOCASE, id DESC LIMIT ?", search, search, search, search, limit);
  }

  @Override
  public DeviceStore.Device findDevice(int id) throws SQLException
  {
    return first(DBSqlite::device, DEVICE + "WHERE id = ?", id);
  }

  @Override
  public boolean renameDevice(int id, String name) throws SQLException
  {
    return update("UPDATE devices SET name = ?, updated_at = ? WHERE id = ?", emptyToNull(name), now(), id);
  }

  @Override
  public void setDeviceLicenceNumber(String devId, String licenceNumber) throws SQLException
  {
    update("UPDATE devices SET licence_number = ? WHERE dev_id = ?", licenceNumber, devId);
  }

  @Override
  public boolean setDeviceBlocked(int id, boolean blocked) throws SQLException
  {
    String now = now();
    return update("UPDATE devices SET blocked_at = ?, updated_at = ? WHERE id = ? AND (blocked_at IS NULL) = ?", blocked ? now : null, now, id, blocked);
  }

  @Override
  public boolean isDeviceBlocked(String devId) throws SQLException
  {
    return first(rs -> true, "SELECT 1 FROM devices WHERE dev_id = ? COLLATE NOCASE AND blocked_at IS NOT NULL", devId) != null;
  }

  @Override
  public List<DeviceCertStore.Revoked> revokedDeviceCerts(String port) throws SQLException
  {
    return list(rs -> new DeviceCertStore.Revoked(rs.getString("serial_hex"), rs.getString("blocked_at")),
      "SELECT serial_hex, blocked_at FROM device_certs JOIN devices ON id = device_id WHERE blocked_at IS NOT NULL AND port = ? ORDER BY serial_hex", port);
  }

  @Override
  public void addDeviceCert(String serialHex, String devId, String os, String port, Date notAfter, String certPem) throws SQLException
  {
    String now = now();
    try (Connection conn = open())
    {
      conn.setAutoCommit(false);
      update(conn, "INSERT INTO devices (dev_id, os, created_at, updated_at) VALUES (?, ?, ?, ?) ON CONFLICT (dev_id) DO UPDATE SET os = excluded.os",
        devId, os, now, now);
      update(conn, "INSERT INTO device_certs (serial_hex, device_id, port, issued_at, not_after, cert_pem) SELECT ?, id, ?, ?, ?, ? FROM devices WHERE dev_id = ?",
        serialHex, port, now, text(notAfter), certPem, devId);
      conn.commit();
    }
  }

  @Override
  public List<DeviceCertStore.Stored> storedDeviceCerts(String devId, String port) throws SQLException
  {
    return list(rs -> new DeviceCertStore.Stored(rs.getString("serial_hex"), rs.getString("cert_pem")),
      "SELECT serial_hex, cert_pem FROM device_certs JOIN devices ON id = device_id WHERE dev_id = ? AND port = ? AND cert_pem IS NOT NULL " +
      "ORDER BY issued_at DESC, device_certs.rowid DESC", devId, port);
  }

  @Override
  public void updateDeviceCert(String serialHex, String os, Date notAfter) throws SQLException
  {
    try (Connection conn = open())
    {
      conn.setAutoCommit(false);
      update(conn, "UPDATE devices SET os = ? WHERE id = (SELECT device_id FROM device_certs WHERE serial_hex = ?)", os, serialHex);
      update(conn, "UPDATE device_certs SET not_after = ? WHERE serial_hex = ?", text(notAfter), serialHex);
      conn.commit();
    }
  }

  @Override
  public boolean renewDeviceCerts(int deviceId) throws SQLException
  {
    return update("UPDATE device_certs SET cert_pem = NULL WHERE device_id = ? AND cert_pem IS NOT NULL", deviceId);
  }

  @Override
  public boolean deleteDeviceCert(int deviceId, String serialHex) throws SQLException
  {
    return update("DELETE FROM device_certs WHERE device_id = ? AND serial_hex = ? AND device_id IN (SELECT id FROM devices WHERE blocked_at IS NULL) " +
      "AND serial_hex <> (SELECT serial_hex FROM device_certs WHERE device_id = ? ORDER BY issued_at DESC, rowid DESC LIMIT 1)", deviceId, serialHex, deviceId);
  }

  @Override
  public List<DeviceCertStore.Cert> deviceCerts(int deviceId) throws SQLException
  {
    return list(rs -> new DeviceCertStore.Cert(rs.getString("serial_hex"), rs.getString("port"), rs.getString("issued_at"), rs.getString("not_after"),
                                                    rs.getString("cert_pem") != null),
      "SELECT * FROM device_certs WHERE device_id = ? ORDER BY issued_at DESC, rowid DESC", deviceId);
  }

  // ── KeePass users ─────────────────────────────────────────────────────────

  private static final String KEEPASS = "SELECT id, name, email, qr_label, tags, updated_at, user_id FROM keepass_users ";

  private static KeePassUserStore.User keePassUser(ResultSet rs) throws SQLException
  {
    return new KeePassUserStore.User(rs.getInt("id"), rs.getString("name"), rs.getString("email"), rs.getString("qr_label"),
                                     rs.getString("tags"), rs.getString("updated_at"), (Integer) rs.getObject("user_id"));
  }

  @Override
  public int saveKeePassUser(int id, String name, String email, String qrLabel, String tags) throws SQLException
  {
    String now = now();
    Integer saved = id > 0
      ? first(ID, "UPDATE keepass_users SET name = ?, email = ?, qr_label = ?, tags = ?, updated_at = ? WHERE id = ? RETURNING id",
          name, email, qrLabel, tags, now, id)
      : first(ID, "INSERT INTO keepass_users (name, email, qr_label, tags, updated_at, created_at) VALUES (?, ?, ?, ?, ?, ?) RETURNING id",
          name, email, qrLabel, tags, now, now);
    return saved != null ? saved : -1;
  }

  @Override
  public Found<KeePassUserStore.User> searchKeePassUsers(String search, boolean unassigned, int limit) throws SQLException
  {
    return search(DBSqlite::keePassUser, """
      SELECT k.id, k.name, k.email, k.qr_label, k.tags, k.updated_at, k.user_id, COUNT(*) OVER () AS total
      FROM keepass_users k LEFT JOIN users u ON u.id = k.user_id
      WHERE u.archived_at IS NULL AND (? = 0 OR k.user_id IS NULL)
        AND CONTAINS_TEXT(k.name || ' ' || k.email || ' ' || k.qr_label || ' ' || k.tags, ?)
      ORDER BY k.name COLLATE NOCASE, k.id LIMIT ?
      """, unassigned ? 1 : 0, search, limit);
  }

  @Override
  public List<KeePassUserStore.User> findKeePassUsersByUser(int userId) throws SQLException
  {
    return list(DBSqlite::keePassUser, KEEPASS + "WHERE user_id = ? ORDER BY name COLLATE NOCASE, id", userId);
  }

  @Override
  public KeePassUserStore.User findKeePassUserByEmail(String email) throws SQLException
  {
    return first(DBSqlite::keePassUser, KEEPASS + "WHERE email = ?", email);
  }

  @Override
  public KeePassUserStore.User findKeePassUserById(int id) throws SQLException
  {
    return first(DBSqlite::keePassUser, KEEPASS + "WHERE id = ?", id);
  }

  @Override
  public boolean assignKeePassUser(int id, Integer userId) throws SQLException
  {
    return update("UPDATE keepass_users SET user_id = ? WHERE id = ?", userId, id);
  }

  @Override
  public boolean deleteKeePassUser(int id) throws SQLException
  {
    return update("DELETE FROM keepass_users WHERE id = ?", id);
  }

  // ── Public keys of the phones ─────────────────────────────────────────────

  @Override
  public void writePeerConfig(String peer, String config) throws SQLException
  {
    update("INSERT INTO peer_config (peer, config) VALUES (?, ?) ON CONFLICT (peer) DO UPDATE SET config = excluded.config", peer, config);
  }

  @Override
  public String readPeerConfig(String peer) throws SQLException
  {
    return first(rs -> rs.getString(1), "SELECT config FROM peer_config WHERE peer = ?", peer);
  }

  @Override
  public Found<PeerConfigStore.Peer> searchPeerConfigs(String search, int limit) throws SQLException
  {
    return search(rs -> new PeerConfigStore.Peer(rs.getString("peer"), rs.getString("config"), nullToEmpty(rs.getString("name"))),
      "SELECT peer, config, name, COUNT(*) OVER () AS total FROM peer_config LEFT JOIN devices ON dev_id = peer " +
      "WHERE CONTAINS_TEXT(peer, ?) OR CONTAINS_TEXT(IFNULL(name, ''), ?) ORDER BY peer LIMIT ?", search, search, limit);
  }

  @Override
  public void deletePeerConfig(String peer) throws SQLException
  {
    update("DELETE FROM peer_config WHERE peer = ?", peer);
  }

  // ── FIDO: WebAuthn user ID and registration code ──────────────────────────

  private static final String PENDING =
    "SELECT u.id, u.name, u.email, u.archived_at, u.webauthn_id, u.reg_token, " +
    "       (SELECT COUNT(*) FROM credentials c WHERE c.user_id = u.id) AS key_count, COUNT(*) OVER () AS total FROM users u ";

  private static PendingUserDao.PendingUser pendingUser(ResultSet rs) throws SQLException
  {
    return new PendingUserDao.PendingUser(rs.getInt("id"), rs.getString("name"), nullToEmpty(rs.getString("email")), rs.getString("webauthn_id"),
                                          nullToEmpty(rs.getString("reg_token")), rs.getInt("key_count"), rs.getString("archived_at"));
  }

  @Override
  public Found<PendingUserDao.PendingUser> searchPendingUsers(String search, int limit) throws SQLException
  {
    return search(DBSqlite::pendingUser, PENDING +
      "WHERE u.archived_at IS NULL AND CONTAINS_TEXT(u.name || ' ' || COALESCE(u.email, '') || ' ' || COALESCE(u.reg_token, ''), ?) " +
      "ORDER BY u.name COLLATE NOCASE, u.id LIMIT ?", search, limit);
  }

  @Override
  public PendingUserDao.PendingUser findPendingUserById(int userId) throws SQLException
  {
    return first(DBSqlite::pendingUser, PENDING + "WHERE u.id = ?", userId);
  }

  @Override
  public PendingUserDao.PendingUser findPendingUserByEmail(String email) throws SQLException
  {
    return first(DBSqlite::pendingUser, PENDING + "WHERE u.email = ?", email);
  }

  @Override
  public boolean setRegToken(int userId, String webAuthnUserId, String token) throws SQLException
  {
    return update("UPDATE users SET webauthn_id = COALESCE(webauthn_id, ?), reg_token = ? WHERE id = ? AND email IS NOT NULL AND archived_at IS NULL",
      webAuthnUserId, token, userId);
  }

  @Override
  public void deleteRegToken(int userId) throws SQLException
  {
    update("UPDATE users SET reg_token = NULL WHERE id = ?", userId);
  }

  @Override
  public boolean isValidRegToken(String email, String token) throws SQLException
  {
    return first(ID, "SELECT id FROM users WHERE email = ? AND archived_at IS NULL AND reg_token = ?", email, token) != null;
  }

  // ── FIDO: registered keys ─────────────────────────────────────────────────

  @Override
  public void addCredential(String webAuthnUserId, String displayName, String domain, String credentialId, String credentialRecord,
                            String publicKey, long signCounter, String authenticator) throws SQLException
  {
    boolean ok = update("""
      INSERT INTO credentials (user_id, display_name, domain, credential_id, credential_Record, public_key, signature_counter, authenticator)
      SELECT id, ?, ?, ?, ?, ?, ?, ? FROM users WHERE webauthn_id = ?
      """, displayName, domain, credentialId, credentialRecord, publicKey, signCounter, authenticator, webAuthnUserId);
    if (!ok) throw new SQLException("no person with the WebAuthn user ID " + webAuthnUserId);
  }

  @Override
  public List<CredentialDao.CredentialSummary> findCredentials(String webAuthnUserId) throws SQLException
  {
    return list(rs -> new CredentialDao.CredentialSummary(rs.getInt(1), rs.getString(2), rs.getString(3), rs.getString(4), rs.getLong(5), rs.getString(6)),
      "SELECT id, credential_id, display_name, domain, created_at, authenticator FROM credentials " +
      "WHERE user_id = (SELECT id FROM users WHERE webauthn_id = ?) ORDER BY id", webAuthnUserId);
  }

  @Override
  public CredentialDao.StoredCredential findCredential(String credentialId) throws SQLException
  {
    return first(rs -> new CredentialDao.StoredCredential(rs.getString(1), rs.getString(2), rs.getString(3), rs.getString(4), rs.getLong(5)), """
      SELECT u.webauthn_id, c.credential_id, c.public_key, c.credential_Record, c.signature_counter FROM credentials c
      JOIN users u ON u.id = c.user_id
      WHERE c.credential_id = ? AND u.archived_at IS NULL
      """, credentialId);
  }

  @Override
  public CredentialDao.UserInfo findUserInfo(String webAuthnUserId) throws SQLException
  {
    return first(rs -> new CredentialDao.UserInfo(rs.getString(1), rs.getString(2), rs.getString(3)), """
      SELECT u.webauthn_id, lower(u.email),
             (SELECT c.display_name FROM credentials c WHERE c.user_id = u.id ORDER BY c.id DESC LIMIT 1)
      FROM users u WHERE u.webauthn_id = ? AND u.archived_at IS NULL
      """, webAuthnUserId);
  }

  @Override
  public void updateSignatureCounter(String credentialId, long counter) throws SQLException
  {
    update("UPDATE credentials SET signature_counter = ? WHERE credential_id = ?", counter, credentialId);
  }

  @Override
  public void updateCredentialName(int id, String displayName) throws SQLException
  {
    update("UPDATE credentials SET display_name = ? WHERE id = ?", displayName, id);
  }

  @Override
  public void deleteCredential(int id) throws SQLException
  {
    update("DELETE FROM credentials WHERE id = ?", id);
  }

  // ── Admin UI: administrators and their sessions ───────────────────────────

  @Override
  public boolean hasAdminKey() throws SQLException
  {
    return first(ID, """
      SELECT u.id FROM users u JOIN credentials c ON c.user_id = u.id
      WHERE u.admin = 1 AND u.archived_at IS NULL LIMIT 1
      """) != null;
  }

  @Override
  public Integer findAdminId(String webAuthnUserId) throws SQLException
  {
    return first(ID, "SELECT id FROM users WHERE webauthn_id = ? AND admin = 1 AND archived_at IS NULL", webAuthnUserId);
  }

  @Override
  public void addAdminSession(String sessionHash, Integer userId, long now, long expiresAt) throws SQLException
  {
    try (Connection conn = open())
    {
      conn.setAutoCommit(false);
      update(conn, "DELETE FROM admin_sessions WHERE expires_at <= ?", now);
      update(conn, "INSERT INTO admin_sessions (id, user_id, expires_at) VALUES (?, ?, ?)", sessionHash, userId, expiresAt);
      conn.commit();
    }
  }

  @Override
  public AdminSessionDao.Session findAdminSession(String sessionHash, long now) throws SQLException
  {
    return first(rs -> new AdminSessionDao.Session((Integer) rs.getObject(1)), """
      SELECT s.user_id FROM admin_sessions s LEFT JOIN users u ON u.id = s.user_id
      WHERE s.id = ? AND s.expires_at > ? AND (s.user_id IS NULL OR u.admin = 1 AND u.archived_at IS NULL)
      """, sessionHash, now);
  }

  @Override
  public void deleteAdminSession(String sessionHash) throws SQLException
  {
    update("DELETE FROM admin_sessions WHERE id = ?", sessionHash);
  }

  // ── The database itself ───────────────────────────────────────────────────

  @Override
  public DatabaseStore.Info info() throws SQLException
  {
    try (Connection conn = open()) { return new DatabaseStore.Info(dbPath.toString(), Files.size(dbPath), version(conn)); }
    catch (IOException e) { throw new SQLException(e); }
  }

  @Override
  public List<DatabaseStore.Table> tables() throws SQLException
  {
    List<DatabaseStore.Table> tables = new ArrayList<>();
    for (String name : list(rs -> rs.getString(1), "SELECT name FROM sqlite_master WHERE type = 'table' AND name NOT LIKE 'sqlite!_%' ESCAPE '!' ORDER BY name"))
    {
      List<String> unique = list(rs -> rs.getString(1), """
        SELECT MIN(c.name) FROM pragma_index_list(?) i, pragma_index_info(i.name) c WHERE i."unique" = 1 GROUP BY i.name HAVING COUNT(*) = 1
        """, name);
      tables.add(new DatabaseStore.Table(name, first(ID, "SELECT COUNT(*) FROM " + quoted(name)),
        list(rs -> new DatabaseStore.Column(rs.getString(1), rs.getString(2), rs.getInt(4) > 0, rs.getInt(3) != 0, unique.contains(rs.getString(1))),
          "SELECT name, type, \"notnull\", pk FROM pragma_table_info(?) ORDER BY cid", name),
        list(rs -> new DatabaseStore.Reference(name, rs.getString(1), rs.getString(2), rs.getString(3), rs.getString(4)),
          "SELECT \"from\", \"table\", \"to\", on_delete FROM pragma_foreign_key_list(?) ORDER BY id", name)));
    }
    return tables;
  }

  @Override
  public Found<List<String>> rows(DatabaseStore.Table table, DatabaseStore.Column filter, String value, int offset, int limit) throws SQLException
  {
    String   from   = " FROM " + quoted(table.name()) + (filter == null ? "" : " WHERE " + quoted(filter.name()) + " = ?");
    Object[] params = filter == null ? new Object[0] : new Object[]{ value };
    int      total  = first(ID, "SELECT COUNT(*)" + from, params);
    List<List<String>> rows = limit == 0 ? List.of() : list(rs ->
    {
      List<String> row = new ArrayList<>();
      for (DatabaseStore.Column c : table.columns()) row.add(rs.getString(c.name()));
      return row;
    }, "SELECT *" + from + " ORDER BY rowid LIMIT " + limit + " OFFSET " + offset, params);
    return new Found<>(rows, total);
  }

  /** Name of a table or column in a statement. */
  private static String quoted(String name)
  {
    return '"' + name.replace("\"", "\"\"") + '"';
  }
}
