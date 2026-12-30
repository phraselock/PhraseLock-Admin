package plp.support;

import org.sqlite.SQLiteConfig;
import plp.config.ConfigKeys;
import plp.config.Paths;

import java.io.File;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

/**
 * A plp-admin of its own for the tests: process, port, configuration, CA and database in a temporary directory, which
 * close() deletes. The files of the project folder are not used.
 */
public final class PlpAdmin implements AutoCloseable
{
  public static final String TOKEN = "test-token";

  private static final Duration START_TIMEOUT = Duration.ofSeconds(60);
  private static final long     POLL_MS       = 50;
  private static final int      BUSY_MS       = 5000;
  private static final String   LISTENING     = "Listening on http";      // in the log of plp-admin
  private static final String   PORT_IN_USE   = "Port already in use";
  private static final int      FIRST_PORT    = 20000;   // below the ports that Linux and macOS assign themselves
  private static final int      LAST_PORT     = 30000;

  private final Path directory;
  private       Path database;
  private       int     port;
  private       Process process;
  private       Browser admin;

  public PlpAdmin() throws Exception
  {
    directory = Files.createTempDirectory("plp-admin-test").toRealPath();
    database  = file("phraselock.db");
    TestCa.create(file("ca.crt"), file("ca.key"));
    // all settings are given here: the bundled defaults name directories outside of the temporary one
    Files.write(file(ConfigKeys.SMARTCARD_PROPERTIES), List.of(
      setting(ConfigKeys.CA_CERT, file("ca.crt")),
      setting(ConfigKeys.CA_KEY, file("ca.key")),
      setting(ConfigKeys.CA_CHAIN, ""),
      setting(ConfigKeys.CARD_DOMAIN, "example.com"),
      setting(ConfigKeys.CARD_CRL_FILE, crlFile())));
  }

  /** A running instance. settings: see setting(). */
  public static PlpAdmin started(String... settings) throws Exception
  {
    PlpAdmin plp = new PlpAdmin();
    plp.start(settings);
    return plp;
  }

  /** A line for application.properties. */
  public static String setting(String key, Object value)
  {
    return key + "=" + value.toString().replace("\\", "\\\\");
  }

  // ── Process ───────────────────────────────────────────────────────────────

  public void start(String... settings) throws Exception
  {
    if (!tryStart(settings)) throw new IllegalStateException("plp-admin does not start:\n" + log());
  }

  /** Returns false if the program ends instead of starting. The settings are added to the port and the token. */
  public boolean tryStart(String... settings) throws Exception
  {
    if (process != null) throw new IllegalStateException("already running");
    // the tests run in parallel: another plp-admin may take the port before this one does
    do port = freePort(); while (!startOnPort(settings) && log().contains(PORT_IN_USE));
    if (process == null) return false;
    admin = browser();
    admin.signIn(TOKEN);
    return true;
  }

  /** Returns false if the program does not run on this port; the reason is in the log. */
  private boolean startOnPort(String... settings) throws Exception
  {
    List<String> lines = new ArrayList<>(List.of(setting(ConfigKeys.SERVER_PORT, port), setting(ConfigKeys.ADMIN_TOKEN, TOKEN)));
    lines.addAll(List.of(settings));
    Files.write(file(ConfigKeys.APPLICATION_PROPERTIES), lines);

    ProcessBuilder builder = new ProcessBuilder(Path.of(System.getProperty("java.home"), "bin", "java").toString(), "--enable-native-access=ALL-UNNAMED",
      "-cp", classPath(), TestServer.class.getName())
      .directory(directory.toFile()).redirectErrorStream(true)
      .redirectOutput(ProcessBuilder.Redirect.to(logFile().toFile()));
    builder.environment().put("PLP_ADMIN_RESTART", "true");   // as in plp-admin.service
    process = builder.start();

    long end = System.nanoTime() + START_TIMEOUT.toNanos();
    while (!log().contains(LISTENING))
    {
      if (!process.isAlive() || log().contains(PORT_IN_USE))
      {
        stop();
        return false;
      }
      if (System.nanoTime() > end)
      {
        stop();
        throw new IllegalStateException("no answer from plp-admin:\n" + log());
      }
      Thread.sleep(POLL_MS);
    }
    return true;
  }

  public void restart(String... settings) throws Exception
  {
    stop();
    start(settings);
  }

  public void stop() throws InterruptedException
  {
    if (process == null) return;
    process.destroy();
    process.waitFor();
    process = null;
  }

  /** Waits until the program has ended by itself. Returns its exit code. */
  public int waitForEnd() throws InterruptedException
  {
    if (!process.waitFor(START_TIMEOUT.toSeconds(), TimeUnit.SECONDS)) throw new IllegalStateException("plp-admin is still running");
    return process.exitValue();
  }

  @Override
  public void close() throws Exception
  {
    stop();
    try (Stream<Path> files = Files.walk(directory))
    {
      for (Path f : files.sorted(Comparator.reverseOrder()).toList()) Files.delete(f);
    }
  }

  /**
   * Not a port from the operating system: it could give the same one to another program on 127.0.0.1 before plp-admin has
   * started. macOS allows both, and the requests of the tests would go to the other program.
   */
  private static int freePort()
  {
    while (true)
    {
      int candidate = ThreadLocalRandom.current().nextInt(FIRST_PORT, LAST_PORT);
      if (isFree(new InetSocketAddress("127.0.0.1", candidate)) && isFree(new InetSocketAddress(candidate))) return candidate;
    }
  }

  private static boolean isFree(InetSocketAddress address)
  {
    try (ServerSocket s = new ServerSocket())
    {
      s.bind(address);
      return true;
    }
    catch (IOException e) { return false; }
  }

  /** With absolute paths: the process runs in another directory. */
  private static String classPath()
  {
    return Stream.of(System.getProperty("java.class.path").split(File.pathSeparator))
      .map(p -> Path.of(p).toAbsolutePath().toString()).reduce((a, b) -> a + File.pathSeparator + b).orElseThrow();
  }

  // ── Browsers ──────────────────────────────────────────────────────────────

  /** Signed in with the token since the start. */
  public Browser admin()
  {
    return admin;
  }

  /** A new browser without cookies. */
  public Browser browser()
  {
    return new Browser(port);
  }

  public int port()
  {
    return port;
  }

  /** Source of a page of the admin UI. params: name, value, name, value ... */
  public String page(String path, Object... params)
  {
    return admin.get(Browser.address(path, params)).body();
  }

  // ── Files ─────────────────────────────────────────────────────────────────

  public Path file(String name)
  {
    return directory.resolve(name);
  }

  public Path crlFile()
  {
    return file("test.crl");
  }

  /** What the program has written since the last start. */
  public String log() throws IOException
  {
    return Files.readString(logFile());
  }

  private Path logFile()
  {
    return file("plp-admin.log");
  }

  // ── Database ──────────────────────────────────────────────────────────────

  public Path database()
  {
    return database;
  }

  /** The file that sql(), value() and update() use from now on. */
  public void database(Path file)
  {
    database = file;
  }

  /** All rows; NULL is null, everything else text. */
  public List<List<String>> sql(String sql, Object... params) throws SQLException
  {
    try (Connection conn = open(); PreparedStatement ps = prepare(conn, sql, params); ResultSet rs = ps.executeQuery())
    {
      List<List<String>> rows = new ArrayList<>();
      while (rs.next())
      {
        List<String> row = new ArrayList<>();
        for (int i = 1; i <= rs.getMetaData().getColumnCount(); i++) row.add(rs.getString(i));
        rows.add(row);
      }
      return rows;
    }
  }

  /** First column of the first row, null if there is no row. */
  public String value(String sql, Object... params) throws SQLException
  {
    List<List<String>> rows = sql(sql, params);
    return rows.isEmpty() ? null : rows.get(0).get(0);
  }

  public int count(String table) throws SQLException
  {
    return Integer.parseInt(value("SELECT COUNT(*) FROM " + table));
  }

  public void update(String sql, Object... params) throws SQLException
  {
    try (Connection conn = open(); PreparedStatement ps = prepare(conn, sql, params)) { ps.executeUpdate(); }
  }

  private Connection open() throws SQLException
  {
    SQLiteConfig config = new SQLiteConfig();
    config.setBusyTimeout(BUSY_MS);
    return config.createConnection("jdbc:sqlite:" + database);
  }

  private static PreparedStatement prepare(Connection conn, String sql, Object... params) throws SQLException
  {
    PreparedStatement ps = conn.prepareStatement(sql);
    for (int i = 0; i < params.length; i++) ps.setObject(i + 1, params[i]);
    return ps;
  }

  // ── Entries ───────────────────────────────────────────────────────────────

  /** Creates a person on the page Users. Returns the id. */
  public String createUser(String name, String email) throws SQLException
  {
    admin.post(Paths.USER_SAVE, "id", "", "name", name, "email", email);
    return value("SELECT id FROM users WHERE name = ? ORDER BY id DESC", name);
  }

  /** Creates a SmartCard for username@example.com. Returns the id. */
  public String createSmartCard(String username) throws SQLException
  {
    admin.post(Paths.SMARTCARD_SAVE, "id", "", "name", username, "username", username, "email", username + "@example.com", "domain", "example.com");
    return value("SELECT id FROM smartcard_users WHERE username = ?", username);
  }

  /** Issues a certificate. Returns the serial number. */
  public String issueCertificate(String smartCardId) throws SQLException
  {
    admin.post(Paths.SMARTCARD_CERT_ISSUE, "user", smartCardId);
    return value("SELECT serial_hex FROM smartcard_certs WHERE smartcard_id = ? ORDER BY rowid DESC", smartCardId);
  }

  /** The registration code of a person, null if there is none. */
  public String code(String userId) throws SQLException
  {
    return value("SELECT reg_token FROM users WHERE id = ?", userId);
  }

  public String newCode(String userId) throws SQLException
  {
    admin.post(Paths.FIDO_NEW_CODE, "id", userId, "back", "list");
    return code(userId);
  }

  /** Registers a new FIDO key for a person, on the domain of the test browser. */
  public FidoKey registerKey(String userId, String email) throws SQLException
  {
    return registerKey(userId, email, browser(), "127.0.0.1");
  }

  public FidoKey registerKey(String userId, String email, Browser browser, String domain) throws SQLException
  {
    Browser.Response start = FidoKey.startRegistration(browser, email, newCode(userId));
    if (start.status() != 200) throw new IllegalStateException("registration refused: " + start.body());
    FidoKey key = new FidoKey(domain);
    Browser.Response finish = key.finishRegistration(browser, start);
    if (finish.status() != 200) throw new IllegalStateException("registration refused: " + finish.body());
    return key;
  }
}
