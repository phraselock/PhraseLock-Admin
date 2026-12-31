package plp.admin;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import plp.config.AppVersion;
import plp.config.ConfigKeys;
import plp.config.Paths;
import plp.support.FidoKey;
import plp.support.PlpAdmin;

import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Field;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.NetworkInterface;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileStore;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;
import static plp.support.Html.assertContains;
import static plp.support.Html.assertContainsNot;
import static plp.support.PlpAdmin.setting;

/** Start of the program with its settings; creating, migrating and moving the database. */
class StartTest
{
  /** Tables of an earlier version, %d: its number. */
  private static final String EARLIER_VERSION = "/db/phraselock-v%d.sql";

  private static final String LOCALHOST          = "127.0.0.1";
  private static final int    CONNECT_TIMEOUT_MS = 2_000;

  private PlpAdmin plp;

  @BeforeEach
  void create() throws Exception
  {
    plp = new PlpAdmin();
  }

  @AfterEach
  void close() throws Exception
  {
    plp.close();
  }

  /** The program ends with a message and leaves no empty database behind. */
  private void assertRefused(String message, String setting) throws Exception
  {
    assertFalse(plp.tryStart(setting));
    assertContains(plp.log(), message);
    assertFalse(Files.exists(plp.file("phraselock.db")));
  }

  @Test
  void versionIsOnlyShownAfterTheLogin() throws Exception
  {
    plp.start();
    assertTrue(AppVersion.NAME_AND_VERSION.matches("plp-admin \\d+\\.\\d+\\.\\d+"), AppVersion.NAME_AND_VERSION);
    assertContains(plp.page(Paths.CONFIG), AppVersion.NAME_AND_VERSION);
    assertContainsNot(plp.browser().get(Paths.LOGIN).body(), AppVersion.NAME_AND_VERSION);
  }

  /** An address of this computer that others can reach. */
  private static InetAddress outerAddress() throws Exception
  {
    return NetworkInterface.networkInterfaces().flatMap(NetworkInterface::inetAddresses)
      .filter(a -> a instanceof Inet4Address && !a.isLoopbackAddress() && !a.isLinkLocalAddress()).findFirst().orElse(null);
  }

  private boolean isReachable(InetAddress address)
  {
    try (Socket socket = new Socket())
    {
      socket.connect(new InetSocketAddress(address, plp.port()), CONNECT_TIMEOUT_MS);
      return true;
    }
    catch (IOException e)
    {
      return false;
    }
  }

  @Test
  void hostLimitsTheAddresses() throws Exception
  {
    InetAddress outer = outerAddress();
    assumeTrue(outer != null, "no network");

    plp.start();
    assertTrue(isReachable(outer));
    plp.restart(setting(ConfigKeys.SERVER_HOST, LOCALHOST));
    assertFalse(isReachable(outer));
    assertTrue(isReachable(InetAddress.getByName(LOCALHOST)));
    plp.restart(setting(ConfigKeys.SERVER_HOST, ""));
    assertTrue(isReachable(outer));
  }

  @Test
  void wrongSettingsAreRefused() throws Exception
  {
    assertRefused("expected: sqlite", setting(ConfigKeys.DB_TYPE, "postgres"));
    assertRefused("missing does not exist", setting(ConfigKeys.DB_FILE, plp.file("missing").resolve("x.db")));
  }

  @Test
  void newDatabase() throws Exception
  {
    plp.start();
    assertEquals("ok", plp.value("PRAGMA integrity_check"));
    FileStore store = Files.getFileStore(plp.database());
    assumeTrue(store.supportsFileAttributeView("posix"));
    assertEquals("rw-------", PosixFilePermissions.toString(Files.getPosixFilePermissions(plp.database())));
  }

  @Test
  void dataIsThereAfterARestart() throws Exception
  {
    plp.start();
    plp.createUser("Anna", "anna@example.com");
    plp.restart();
    assertContains(plp.page(Paths.USER), "Anna");
    assertEquals(1, plp.count("users"));
  }

  @Test
  void databaseIsMovedWithTheSetting() throws Exception
  {
    plp.start();
    plp.createUser("Anna", "anna@example.com");
    plp.stop();
    Path moved = Files.createDirectory(plp.file("data")).resolve("moved.db");
    String setting = setting(ConfigKeys.DB_FILE, moved);

    assertFalse(plp.tryStart(setting), "the data is still in the other file");
    assertContains(plp.log(), "Move it there");
    assertFalse(Files.exists(moved));

    Files.move(plp.database(), moved);
    plp.database(moved);
    plp.start(setting);
    assertContains(plp.page(Paths.USER), "Anna");
  }

  @Test
  void databaseOfANewerVersionIsRefused() throws Exception
  {
    plp.start();
    int version = Integer.parseInt(plp.value("PRAGMA user_version"));
    plp.stop();
    plp.update("PRAGMA user_version = " + (version + 1));
    assertFalse(plp.tryStart());
    assertContains(plp.log(), "newer than this program");
  }

  // ── Migration ─────────────────────────────────────────────────────────────

  @ParameterizedTest
  @ValueSource(ints = {1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11})
  void migratedDatabaseIsLikeANewOne(int version) throws Exception
  {
    for (String sql : schema(version).split("(?m)^;\\s*$")) plp.update(sql);
    plp.update("INSERT INTO users (name, email, created_at, updated_at) VALUES ('Anna', 'anna@example.com', '2026', '2026')");
    plp.update("INSERT INTO smartcard_users (name, username, email, created_at, updated_at) VALUES ('Anna', 'anna', '', '2026', '2026')");
    plp.update("INSERT INTO smartcard_certs (serial_hex, smartcard_id, upn, issued_at, not_after) VALUES ('01', 1, 'anna@example.com', '2026', '2028')");
    if (version < 6) plp.update("INSERT INTO smartcard_tokens (token, serial_hex, created_at, expires_at) VALUES ('token', '01', 0, 0)");
    plp.update("PRAGMA user_version = " + version);
    plp.start();

    assertContains(plp.log(), "Migration from version " + version + " to " + (version + 1), "Migration from version 11 to 12");
    assertEquals(List.of(List.of("Anna", "anna@example.com", "0")), plp.sql("SELECT name, email, admin FROM users"));
    try (PlpAdmin fresh = PlpAdmin.started())
    {
      assertEquals(fresh.value("PRAGMA user_version"), plp.value("PRAGMA user_version"));
      assertEquals(columns(fresh), columns(plp));
    }
  }

  /** Until version 7 the user ID of the FIDO keys and the registration code were in the table pending_users. */
  @Test
  void keyOfAnEarlierVersionStillWorks() throws Exception
  {
    plp.start();
    String id = plp.createUser("Anna", "anna@example.com");
    FidoKey key = plp.registerKey(id, "anna@example.com");
    String userId = plp.value("SELECT webauthn_id FROM users WHERE id = ?", id);
    List<String> k = plp.sql("SELECT domain, credential_id, credential_Record, public_key, signature_counter FROM credentials").get(0);
    plp.stop();

    // the same key in a database of version 7; there the ids of the tables differ
    Files.delete(plp.database());
    for (String sql : schema(7).split("(?m)^;\\s*$")) plp.update(sql);
    plp.update("INSERT INTO users (id, name, email, created_at, updated_at, admin) VALUES (5, 'Bert', 'bert@example.com', '2026', '2026', 0), (7, 'Anna', 'anna@example.com', '2026', '2026', 1)");
    plp.update("INSERT INTO pending_users (person_id, user_id, reg_token, used) VALUES (7, ?, 'USEDCODE', 1), (5, 'ab', 'OPENCODE', 0)", userId);
    plp.update("INSERT INTO credentials (id, user_id, display_name, domain, credential_id, credential_Record, public_key, signature_counter) VALUES (9, ?, 'Key', ?, ?, ?, ?, ?)",
      userId, k.get(0), k.get(1), k.get(2), k.get(3), k.get(4));
    plp.update("INSERT INTO sessions (id, user_id) VALUES ('x', ?)", userId);
    plp.update("PRAGMA user_version = 7");
    plp.start();

    assertEquals(List.of(List.of("9", "7", "Key")), plp.sql("SELECT id, user_id, display_name FROM credentials"));
    assertEquals(List.of(), plp.sql("PRAGMA foreign_key_check"));
    assertNull(plp.code("7"), "a used code is not taken over");
    assertEquals("OPENCODE", plp.code("5"));
    assertEquals(200, FidoKey.startRegistration(plp.browser(), "bert@example.com", "OPENCODE").status());
    assertEquals(200, key.login(plp.browser()).status());
    assertEquals(200, key.adminLogin(plp.browser()).status());
    plp.newCode("7");
    assertEquals(userId, plp.value("SELECT webauthn_id FROM users WHERE id = 7"), "a new code keeps the user ID");
  }

  /** Until version 8 the device ID and the system were stored with each certificate. */
  @Test
  void devicesAreCreatedFromTheCertificates() throws Exception
  {
    for (String sql : schema(8).split("(?m)^;\\s*$")) plp.update(sql);
    plp.update("INSERT INTO device_certs VALUES ('01', 'B', 'ios', '8883', '2026-01-02', '2036'), ('02', 'A', 'win', '8883', '2026-01-03', '2036'), " +
      "('03', 'B', 'android', '8884', '2026-01-04', '2037')");
    plp.update("PRAGMA user_version = 8");
    plp.start();

    assertEquals(List.of(List.of("1", "B", "android", "2026-01-02"), List.of("2", "A", "win", "2026-01-03")), plp.sql("SELECT id, dev_id, os, created_at FROM devices ORDER BY id"));
    assertEquals(List.of(List.of("01", "1", "8883", "2026-01-02", "2036"), List.of("02", "2", "8883", "2026-01-03", "2036"), List.of("03", "1", "8884", "2026-01-04", "2037")),
      plp.sql("SELECT serial_hex, device_id, port, issued_at, not_after FROM device_certs ORDER BY serial_hex"));
    assertEquals(List.of(), plp.sql("PRAGMA foreign_key_check"));
  }

  private static String schema(int version) throws Exception
  {
    try (InputStream in = StartTest.class.getResourceAsStream(EARLIER_VERSION.formatted(version)))
    {
      return new String(in.readAllBytes(), StandardCharsets.UTF_8);
    }
  }

  private static Map<String, List<List<String>>> columns(PlpAdmin plp) throws Exception
  {
    Map<String, List<List<String>>> result = new TreeMap<>();
    for (List<String> table : plp.sql("SELECT name FROM sqlite_master WHERE type = 'table'"))
    {
      result.put(table.get(0), plp.sql("SELECT name, type, \"notnull\", dflt_value, pk FROM pragma_table_info(?)", table.get(0)));
      result.put(table.get(0) + " references", plp.sql("SELECT \"from\", \"table\", \"to\", on_delete FROM pragma_foreign_key_list(?) ORDER BY 1", table.get(0)));
      result.put(table.get(0) + " indexes", plp.sql("SELECT i.\"unique\", c.name FROM pragma_index_list(?) i, pragma_index_info(i.name) c ORDER BY 2, 1", table.get(0)));
    }
    assertTrue(result.containsKey("users"));
    return result;
  }

  // ── Configuration pages ───────────────────────────────────────────────────

  /** Every setting that the program knows is in a bundled file, with the value the program uses without it. */
  @Test
  void bundledFilesMatchTheProgram() throws Exception
  {
    Properties bundled = new Properties();
    for (String file : List.of(ConfigKeys.APPLICATION_PROPERTIES, ConfigKeys.SMARTCARD_PROPERTIES, ConfigKeys.KEEPASS_PROPERTIES,
      ConfigKeys.MQTT_PROPERTIES))
      try (InputStream in = StartTest.class.getResourceAsStream("/" + file)) { bundled.load(in); }

    Set<String> known = new TreeSet<>();
    for (Field f : ConfigKeys.class.getFields())
    {
      String value = (String) f.get(null);
      if (f.getName().startsWith("DEFAULT_"))
        assertEquals(bundled.getProperty((String) ConfigKeys.class.getField(f.getName().substring("DEFAULT_".length())).get(null)), value, f.getName());
      else if (!value.endsWith(".properties")) known.add(value);
    }
    assertEquals(known, new TreeSet<>(bundled.stringPropertyNames()));
  }

  @Test
  void missingFileIsShownWithTheDefaultsAndCreated() throws Exception
  {
    plp.start();
    Path file = plp.file(ConfigKeys.MQTT_PROPERTIES);
    assertContains(plp.page(Paths.MQTT_CONFIG), "does not exist yet", "broker.url=ssl://changeme:8883");
    assertFalse(Files.exists(file));

    String content = "broker.url=tcp://broker.example.com:1883";
    plp.admin().post(Paths.MQTT_CONFIG, "content", content);
    assertEquals(content, Files.readString(file));
    String page = plp.page(Paths.MQTT_CONFIG);
    assertContains(page, content);
    assertContainsNot(page, "does not exist yet");
  }

  @Test
  void configPagesWarnOfPlaceholders() throws Exception
  {
    plp.start();
    String page = plp.admin().post(Paths.MQTT_CONFIG, "content", bundled(ConfigKeys.MQTT_PROPERTIES)).body();
    assertContains(page, "broker.url: not configured", "auth.username: not configured", "auth.password: not configured",
      "tls.client.cert is missing", "tls.client.key is missing", "bes.id.dpriv: not a valid");
    page = plp.admin().post(Paths.KEEPASS_CONFIG, "content", bundled(ConfigKeys.KEEPASS_PROPERTIES)).body();
    assertContains(page, "keepass.file: not configured", "keepass.password: not configured", "service.uuid: not a valid");
    page = plp.admin().post(Paths.APPLICATION_CONFIG, "content", bundled(ConfigKeys.APPLICATION_PROPERTIES)).body();
    assertContains(page, "pl.core.jwt: not configured");
    page = plp.admin().post(Paths.SMARTCARD_CONFIG, "content", "ca.cert=ca.crt").body();
    assertContains(page, "ca.key: CA key path not configured");

    // no broker login and no TLS: allowed
    page = plp.admin().post(Paths.MQTT_CONFIG, "content", "broker.url=tcp://broker.example.com:1883").body();
    assertContainsNot(page, "broker.url: not", "auth.username: not", "tls.client");
  }

  private static String bundled(String file) throws Exception
  {
    try (InputStream in = StartTest.class.getResourceAsStream("/" + file)) { return new String(in.readAllBytes(), StandardCharsets.UTF_8); }
  }

  @Test
  void configPageWarnsOfAnAddressAsDomain() throws Exception
  {
    plp.start();
    String content = Files.readString(plp.file(ConfigKeys.APPLICATION_PROPERTIES)) + setting(ConfigKeys.WEBAUTHN_RPID, "https://example.com/");
    assertContains(plp.admin().post(Paths.APPLICATION_CONFIG, "content", content).body(), "webauthn.rpid: enter only the domain");
    assertEquals(content, Files.readString(plp.file(ConfigKeys.APPLICATION_PROPERTIES)));
  }
}
