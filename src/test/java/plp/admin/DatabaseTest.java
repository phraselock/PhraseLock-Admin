package plp.admin;

import org.json.JSONObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import plp.config.Paths;
import plp.crypto.Hash;
import plp.support.Browser;
import plp.support.PlpAdmin;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static plp.support.Html.assertContains;
import static plp.support.Html.assertContainsNot;

/** The page Database, and which values are in the database only as a hash. */
class DatabaseTest
{
  private PlpAdmin plp;

  @BeforeEach
  void start() throws Exception
  {
    plp = PlpAdmin.started();
  }

  @AfterEach
  void close() throws Exception
  {
    plp.close();
  }

  private String table(String name)
  {
    return plp.page(Paths.DATABASE, Paths.PARAM_TABLE, name);
  }

  private String rows(String table, String column, String value)
  {
    return plp.page(Paths.DATABASE, Paths.PARAM_TABLE, table, Paths.PARAM_COLUMN, column, Paths.PARAM_VALUE, value);
  }

  // ── Page ──────────────────────────────────────────────────────────────────

  @Test
  void everyTableIsShownWithItsPurpose() throws Exception
  {
    String page = plp.page(Paths.DATABASE);
    assertContains(page, plp.database().toString(), "Version " + plp.value("PRAGMA user_version"));
    assertContainsNot(page, ">Other<", "sqlite_sequence");
    for (List<String> t : plp.sql("SELECT name FROM sqlite_master WHERE type = 'table' AND name <> 'sqlite_sequence'"))
    {
      assertContains(page, "<b>" + t.get(0) + "</b>");
      String table = table(t.get(0));
      for (List<String> c : plp.sql("SELECT name FROM pragma_table_info(?)", t.get(0))) assertContains(table, "<b>" + c.get(0) + "</b>");
    }
  }

  @Test
  void structureShowsRulesAndReferences()
  {
    assertContains(table("smartcard_certs"), "Primary key", "smartcard_users.id</a>, which cannot be deleted then");
    assertContains(table("users"), "Unique", "Referred to by", "smartcard_users.user_id</a>", "admin_sessions.user_id</a>");
  }

  @Test
  void rowShowsAllValuesAndLeadsToTheOthers() throws Exception
  {
    String card   = plp.createSmartCard("anna");
    String serial = plp.issueCertificate(card);
    assertContains(table("smartcard_certs"), "-----BEGIN PRIVATE KEY----- ", "…</td>");

    String cert = rows("smartcard_certs", "serial_hex", serial);
    assertContains(cert, plp.value("SELECT key_pem FROM smartcard_certs").trim(), plp.value("SELECT cert_pem FROM smartcard_certs").trim(), "NULL",
      "table=smartcard_users&amp;column=id&amp;value=" + card);
    assertContains(rows("smartcard_users", "id", card), "anna@example.com", "1 row with this smartcard_id");
    assertContains(rows("smartcard_certs", "smartcard_id", card), "Only rows with smartcard_id = " + card, "Show all", serial);
  }

  @Test
  void longTablesHavePages() throws Exception
  {
    plp.update("INSERT INTO devices (id, dev_id, os, created_at, updated_at) VALUES (7, 'dev', 'win', '2026', '2026')");
    plp.update("WITH RECURSIVE n(i) AS (SELECT 1 UNION ALL SELECT i + 1 FROM n WHERE i < 120) " +
      "INSERT INTO device_certs SELECT 'serial' || i, 7, '8883', '2026', '2036', NULL FROM n");
    String first = table("device_certs");
    assertContains(first, "Page 1 of 3, 120 rows", ">serial50<", "Next");
    assertContainsNot(first, ">serial51<", "Previous");
    String last = plp.page(Paths.DATABASE, Paths.PARAM_TABLE, "device_certs", Paths.PARAM_PAGE, "3");
    assertContains(last, ">serial120<", "Previous");
    assertContainsNot(last, "Next");
    assertEquals(200, plp.admin().get(Browser.address(Paths.DATABASE, Paths.PARAM_TABLE, "device_certs", Paths.PARAM_PAGE, "99999999")).status());
    assertContains(plp.page(Paths.DATABASE, Paths.PARAM_TABLE, "device_certs", Paths.PARAM_COLUMN, "device_id", Paths.PARAM_VALUE, "7", Paths.PARAM_PAGE, "2"),
      "Page 2 of 3", ">serial51<");
  }

  @Test
  void valuesAndNamesAreNotExecuted() throws Exception
  {
    String id = plp.createUser("<script>alert(1)</script>", "x@example.com");
    assertContainsNot(table("users"), "<script>alert");
    assertContainsNot(rows("users", "id", id), "<script>alert");
    assertContains(rows("users", "name", "' OR 1=1 --"), "No rows.");
    assertContains(table("users\"; DROP TABLE users"), "Version ");
    assertContains(rows("users", "id\" = 1 OR \"id", "0"), "x@example.com");   // unknown column: all rows
    assertEquals(1, plp.count("users"));
  }

  @Test
  void onlyForAdministrators()
  {
    assertEquals(Paths.LOGIN, plp.browser().get(Paths.DATABASE).location());
    assertEquals("no-store", plp.admin().get(Paths.DATABASE).header("Cache-Control"));
  }

  // ── Hashes ────────────────────────────────────────────────────────────────

  @Test
  void databaseHoldsNoSessionIdsAndTokens() throws Exception
  {
    String cookie  = plp.browser().signIn(PlpAdmin.TOKEN).header("Set-Cookie");
    String session = cookie.substring(cookie.indexOf('=') + 1, cookie.indexOf(';'));
    String serial  = plp.issueCertificate(plp.createSmartCard("anna"));
    String token   = new JSONObject(plp.admin().get(Browser.address(Paths.SMARTCARD_QR, "serial", serial)).body())
      .getJSONObject("payload").getJSONObject("smartcard").getString("token");
    String user    = plp.createUser("Bert", "bert@example.com");
    Browser fido   = plp.browser();
    String login   = plp.registerKey(user, "bert@example.com").login(fido).header("Set-Cookie");
    String fidoId  = login.substring(login.indexOf('=') + 1, login.indexOf(';'));

    assertEquals(1, plp.sql("SELECT 1 FROM admin_sessions WHERE id = ?", Hash.of(session)).size());
    String file = Files.readString(plp.database(), StandardCharsets.ISO_8859_1);
    for (String secret : List.of(session, token, fidoId)) assertFalse(file.contains(secret));

    // what is in the database does not open anything
    assertEquals(Paths.LOGIN, plp.browser().get(Paths.USER, "Cookie", "plp_admin_session=" + Hash.of(session)).location());
    assertEquals(200, plp.browser().get(Paths.USER, "Cookie", "plp_admin_session=" + session).status());
    assertEquals(200, plp.browser().get(Paths.WEBAUTHN_SESSION, "Cookie", "plp_fido2_session=" + fidoId).status());
  }
}
