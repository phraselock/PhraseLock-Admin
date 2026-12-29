package plp.ui;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import plp.config.Paths;
import plp.lib.Found;
import plp.lib.UserStore;
import plp.support.Browser;
import plp.support.PlpAdmin;

import java.sql.SQLException;
import java.time.Duration;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTimeout;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static plp.support.Html.assertContains;
import static plp.support.Html.assertContainsNot;
import static plp.support.Html.list;
import static plp.support.Html.rows;

/** Search, limit and assignment in the lists of the admin UI, with many entries. */
class ListTest
{
  /** Persons "User 1" ... with a KeePass user, a device and a SmartCard, which belongs to every second person only. */
  private static final int USERS      = 5000;
  private static final int FREE_CARDS = USERS / 2;

  private static final String USER_LIST = "user-list";
  private static final int    MAX_PAGE  = 300_000;
  private static final String QUOTED    = "<b>\"Q\" & 'x'";

  private static PlpAdmin plp;
  private static String   quotedId;

  @BeforeAll
  static void start() throws Exception
  {
    plp = PlpAdmin.started();
    plp.createUser("Özgür Müller", "oe@example.org");
    quotedId = plp.createUser(QUOTED, "q@example.org");
    fill();
  }

  @AfterAll
  static void stop() throws Exception
  {
    plp.close();
  }

  private static void fill() throws SQLException
  {
    plp.update("""
      WITH RECURSIVE n(i) AS (SELECT 1 UNION ALL SELECT i + 1 FROM n WHERE i < ?)
      INSERT INTO users (name, email, created_at, updated_at) SELECT 'User ' || i, 'u' || i || '@example.com', '2026', '2026' FROM n
      """, USERS);
    plp.update("""
      INSERT INTO smartcard_users (name, username, email, domain, created_at, updated_at, user_id)
      SELECT name, 'card' || substr(name, 6), email, 'example.com', '2026', '2026', CASE WHEN substr(name, 6) % 2 = 0 THEN id END
      FROM users WHERE name LIKE 'User %'
      """);
    plp.update("""
      INSERT INTO keepass_users (name, email, created_at, updated_at, user_id) SELECT name, email, '2026', '2026', id FROM users WHERE name LIKE 'User %'
      """);
    plp.update("UPDATE users SET webauthn_id = hex(randomblob(16)) WHERE name LIKE 'User %'");
    plp.update("INSERT INTO peer_config SELECT 'dev-' || substr(name, 6), '{\"publ_x\":\"00\"}' FROM users WHERE name LIKE 'User %'");
    plp.update("""
      INSERT INTO devices (dev_id, os, created_at, updated_at) SELECT 'dev-' || substr(name, 6), 'ios', '2026', '2026' FROM users WHERE name LIKE 'User %'
      """);
    plp.update("""
      INSERT INTO device_certs SELECT 'ab' || hex(randomblob(16)), id, '8883', '2026-01-01 10:00:00', '2036-01-01 10:00:00', NULL FROM devices
      """);
  }

  private static String more(int limit, String total)
  {
    return limit + " of " + total + ", use the search";
  }

  // ── Search ────────────────────────────────────────────────────────────────

  @ParameterizedTest
  @CsvSource(quoteCharacter = '`', value = {"öz,1", "ÖZ,1", "MÜLLER,1", "müller oe@,1", "%,0", "_,0", "',1", "<b>\"q\",1", "example.org,2", "u4998@,1"})
  void searchInUsers(String search, int expected)
  {
    assertEquals(expected, rows(plp.page(Paths.USER, Paths.PARAM_SEARCH, search), USER_LIST));
  }

  @Test
  void searchWithoutResult()
  {
    assertContains(plp.page(Paths.USER, Paths.PARAM_SEARCH, "nobody"), "Nothing found.");
  }

  @Test
  void searchIsEscapedAndKeptInTheLinks()
  {
    String page = plp.page(Paths.USER, Paths.PARAM_SEARCH, "<b>\"Q\" &");
    assertContains(page, "value=\"&lt;b&gt;&quot;Q&quot; &amp;\"", "q=%3Cb%3E%22Q%22+%26");
  }

  @ParameterizedTest
  @CsvSource({
    Paths.USER           + ",user-list,u4998@,'5,002'",
    Paths.SMARTCARD      + ",user-list,card4998,'5,000'",
    Paths.KEEPASS        + ",user-list,u4998@,'5,000'",
    Paths.FIDO           + ",fido-list,u4998@,'5,002'",
    Paths.KEEPASS_DEVICE + ",device-list,dev-4998,'5,000'",
    Paths.DEVICE         + ",device-list,dev-4998,'5,000'"})
  void listIsLimitedAndSearchFindsTheRest(String path, String listId, String search, String total)
  {
    String page = assertTimeout(Duration.ofSeconds(3), () -> plp.page(path));
    assertTrue(page.length() < MAX_PAGE, "size of the page: " + page.length());
    assertEquals(Found.LIST_LIMIT, rows(page, listId));
    assertContains(page, more(Found.LIST_LIMIT, total));

    String found = plp.page(path, Paths.PARAM_SEARCH, search);
    assertEquals(1, rows(found, listId));
    assertContainsNot(list(found, listId), "use the search");
  }

  @Test
  void listShowsWhatBelongsToAUser()
  {
    assertContains(list(plp.page(Paths.USER, Paths.PARAM_SEARCH, "u4998@"), USER_LIST), "1 SmartCard, 1 KeePass user");
  }

  @Test
  void emptyLists() throws Exception
  {
    try (PlpAdmin empty = PlpAdmin.started())
    {
      assertContains(empty.page(Paths.USER), "No users yet.");
      assertContains(empty.page(Paths.SMARTCARD), "No SmartCards yet.");
      assertContains(empty.page(Paths.KEEPASS), "No KeePass users yet.");
      assertContains(empty.page(Paths.FIDO), "No users yet. Create them");
      assertContains(empty.page(Paths.KEEPASS_DEVICE), "No devices yet.");
      assertContains(empty.page(Paths.DEVICE), "No devices yet.");
    }
  }

  // ── Assign ────────────────────────────────────────────────────────────────

  @Test
  void selectionIsLimitedAndHasASearch() throws Exception
  {
    String page = plp.page(Paths.USER, Paths.PARAM_SELECT, quotedId);
    assertContains(page, "(" + more(Found.SELECT_LIMIT, String.format(Locale.ENGLISH, "%,d", FREE_CARDS)) + ")", "Search SmartCard to assign");
    assertContainsNot(page, "Search KeePass");   // none is free
    assertEquals(Found.SELECT_LIMIT + 1, options(page));

    String cardId = plp.value("SELECT id FROM smartcard_users WHERE username = 'card4997'");
    page = plp.page(Paths.USER, Paths.PARAM_SELECT, quotedId, UserStore.SMARTCARD, "u4997@");
    assertContains(page, "value=\"" + cardId + "\"");
    assertEquals(2, options(page));

    page = plp.page(Paths.USER, Paths.PARAM_SELECT, quotedId, UserStore.SMARTCARD, "nobody");
    assertContains(page, "Nothing found", "value=\"nobody\"");
  }

  /** With an instance of its own: the numbers in the other tests must not change. */
  @Test
  void assignArchiveAndRestore() throws Exception
  {
    try (PlpAdmin own = PlpAdmin.started())
    {
      String userId = own.createUser("Owner", "owner@example.com");
      String cardId = own.createSmartCard("card");
      assertContains(own.page(Paths.SMARTCARD, Paths.PARAM_SELECT, cardId), "Create user");
      Browser.Response r = own.admin().post(Paths.USER_ASSIGN, "type", UserStore.SMARTCARD, "id", cardId, "user", userId);
      assertContainsNot(r.location(), Paths.PARAM_ERROR);
      assertEquals(userId, own.value("SELECT user_id FROM smartcard_users WHERE id = ?", cardId));
      assertContains(own.page(Paths.USER, Paths.PARAM_SELECT, userId), "Unassign");
      String page = own.page(Paths.SMARTCARD, Paths.PARAM_SELECT, cardId);
      assertContains(page, "User:", Paths.select(Paths.USER, Integer.parseInt(userId)));
      assertContainsNot(page, "Create user");

      own.admin().post(Paths.USER_ARCHIVE, "id", userId);
      page = own.page(Paths.USER);
      assertEquals(0, rows(page, USER_LIST));
      assertContains(page, "Show archived (1)");
      assertEquals(0, rows(own.page(Paths.SMARTCARD), USER_LIST));
      assertContainsNot(own.page(Paths.FIDO), "owner@example.com");
      assertContains(list(own.page(Paths.USER, Paths.PARAM_ARCHIVED, 1), USER_LIST), "Archived 20");
      assertContains(own.page(Paths.SMARTCARD, Paths.PARAM_SELECT, cardId), "(archived)");
      page = own.page(Paths.USER, Paths.PARAM_SELECT, userId);
      assertContains(page, "Restore");
      assertContainsNot(page, "Unassign");

      own.admin().post(Paths.USER_RESTORE, "id", userId);
      assertEquals(1, rows(own.page(Paths.USER), USER_LIST));
      assertEquals(1, rows(own.page(Paths.SMARTCARD), USER_LIST));
    }
  }

  private static int options(String page)
  {
    return page.split("<option", -1).length - 1;
  }

  // ── KeePass Users ─────────────────────────────────────────────────────────

  @Test
  void keePassEmailIsUnique() throws Exception
  {
    assertContains(saveKeePass("", "Second", "u5@example.com").location(), ErrorCode.EMAIL_TAKEN.code);
    String id = plp.value("SELECT id FROM keepass_users WHERE email = 'u5@example.com'");
    assertContainsNot(saveKeePass(id, "User 5", "u5@example.com").location(), Paths.PARAM_ERROR);
    assertEquals("a,b", plp.value("SELECT tags FROM keepass_users WHERE id = ?", id));
  }

  private static Browser.Response saveKeePass(String id, String name, String email)
  {
    return plp.admin().post(Paths.KEEPASS_SAVE, "id", id, "name", name, "email", email, "qr_label", "Label", "tags", "a\nb");
  }

  // ── Scripts ───────────────────────────────────────────────────────────────

  @Test
  void pagesContainNoScripts()
  {
    Pattern inline = Pattern.compile("<script>|<script [^>]*>[^<]| on[a-z]+=\"");
    Pattern file   = Pattern.compile("src=\"(" + Paths.JS + "/[^\"]+)");
    for (String path : new String[]{Paths.LOGIN, Paths.CONFIG, Paths.USER, Paths.select(Paths.USER, Integer.parseInt(quotedId)), Paths.SMARTCARD,
      Paths.KEEPASS, Paths.FIDO, Paths.select(Paths.FIDO, Integer.parseInt(quotedId)), Paths.KEEPASS_DEVICE, Paths.AUTHORITY, Paths.CERTIFICATE, Paths.APPLICATION_CONFIG})
    {
      // the login page is only shown without a session
      Browser.Response r = (path.equals(Paths.LOGIN) ? plp.browser() : plp.admin()).get(path);
      assertEquals(200, r.status(), path);
      Matcher m = inline.matcher(r.body());
      assertFalse(m.find(), path);
      assertContains(r.header("Content-Security-Policy"), "script-src 'self'");
      Matcher files = file.matcher(r.body());
      while (files.find()) assertContains(plp.browser().get(files.group(1)).header("Content-Type"), "javascript");
    }
    assertEquals("", plp.browser().get(Paths.WEBAUTHN + "/login.html").header("Content-Security-Policy"));
  }

  @Test
  void questionIsEscaped()
  {
    assertContains(plp.page(Paths.USER, Paths.PARAM_SELECT, quotedId), "data-confirm=\"Delete &lt;b&gt;&quot;Q&quot; &amp; &#x27;x&#x27;?\"");
  }
}
