package plp.ui;

import org.json.JSONObject;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import plp.config.ConfigKeys;
import plp.config.Paths;
import plp.support.Browser;
import plp.support.FidoKey;
import plp.support.PlpAdmin;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static plp.support.Html.assertContains;
import static plp.support.Html.assertContainsNot;
import static plp.support.PlpAdmin.setting;

/** Registration codes, FIDO keys and the public login. Every test uses a person of its own. */
class WebAuthnTest
{
  private static final String DOMAIN   = "firm.localhost";
  private static final String HOST     = "a." + DOMAIN;
  private static final String HOST_TWO = "b." + DOMAIN;

  private static PlpAdmin plp;

  @BeforeAll
  static void start() throws Exception
  {
    plp = PlpAdmin.started();
  }

  @AfterAll
  static void stop() throws Exception
  {
    plp.close();
  }

  // ── Codes ─────────────────────────────────────────────────────────────────

  @Test
  void codeIsShownOnBothPages() throws Exception
  {
    String id = plp.createUser("Anna O'Neil", "Anna@Example.com");
    Browser.Response r = plp.admin().post(Paths.FIDO_NEW_CODE, "id", id, "back", "user");
    assertContains(r.location(), Paths.select(Paths.USER, Integer.parseInt(id)));
    assertContains(plp.page(Paths.USER, Paths.PARAM_SELECT, id), plp.code(id));

    r = plp.admin().post(Paths.FIDO_NEW_CODE, "id", id, "back", "list");
    assertTrue(r.location().startsWith(Paths.FIDO), r.location());
    assertContains(plp.page(Paths.FIDO), plp.code(id));
  }

  @Test
  void wrongOrUsedCodeIsRefused() throws Exception
  {
    String id = plp.createUser("Bert", "bert@example.com");
    String code = plp.newCode(id);
    assertEquals(403, FidoKey.startRegistration(plp.browser(), "bert@example.com", "AAAAAAAA").status());

    Browser b = plp.browser();
    Browser.Response start = FidoKey.startRegistration(b, "BERT@example.com", code);
    assertEquals(200, new FidoKey("127.0.0.1").finishRegistration(b, start).status());
    assertEquals(403, FidoKey.startRegistration(plp.browser(), "bert@example.com", code).status());
  }

  @Test
  void deletedCodeStopsARunningRegistration() throws Exception
  {
    String id = plp.createUser("Carl", "carl@example.com");
    Browser b = plp.browser();
    Browser.Response start = FidoKey.startRegistration(b, "carl@example.com", plp.newCode(id));
    plp.admin().post(Paths.FIDO_DELETE_CODE, "id", id, "back", "list");
    assertEquals(403, new FidoKey("127.0.0.1").finishRegistration(b, start).status());
  }

  @Test
  void noCodeWithoutEmail() throws Exception
  {
    String id = plp.createUser("No Mail", "");
    assertContains(plp.admin().post(Paths.FIDO_NEW_CODE, "id", id, "back", "list").location(), Paths.PARAM_ERROR + "=" + ErrorCode.FAILED.code);
    assertNull(plp.code(id));
  }

  // ── Keys ──────────────────────────────────────────────────────────────────

  @Test
  void loginAndLogout() throws Exception
  {
    FidoKey key = plp.registerKey(plp.createUser("Dora", "dora@example.com"), "dora@example.com");
    Browser b = plp.browser();
    assertEquals(401, b.get(Paths.WEBAUTHN_SESSION).status());
    Browser.Response r = key.login(b);
    assertEquals(200, r.status());
    assertTrue(new JSONObject(r.body()).getBoolean("success"), r.body());
    assertContains(b.get(Paths.WEBAUTHN_SESSION).body(), "dora@example.com");
    b.post(Paths.WEBAUTHN_LOGOUT);
    assertEquals(401, b.get(Paths.WEBAUTHN_SESSION).status());
  }

  @Test
  void keyIsRenamedAndDeleted() throws Exception
  {
    String id = plp.createUser("Emil", "emil@example.com");
    FidoKey key = plp.registerKey(id, "emil@example.com");
    String keyId = plp.value("SELECT MAX(id) FROM credentials");
    plp.admin().post(Paths.FIDO_KEY_RENAME, "id", keyId, "user", id, "displayName", "<b>Spare</b>");
    for (String path : List.of(Paths.FIDO, Paths.USER))
    {
      String page = plp.page(path, Paths.PARAM_SELECT, id);
      assertContains(page, "&lt;b&gt;Spare");
      assertContainsNot(page, "<b>Spare");
    }

    assertContains(plp.admin().post(Paths.USER_DELETE, "id", id).location(), ErrorCode.IN_USE.code);
    plp.admin().post(Paths.FIDO_KEY_DELETE, "id", keyId, "user", id);
    assertNotEquals(200, key.login(plp.browser()).status());
    assertContainsNot(plp.admin().post(Paths.USER_DELETE, "id", id).location(), Paths.PARAM_ERROR);
    assertNull(plp.value("SELECT id FROM users WHERE id = ?", id));
    assertNull(plp.code(id));
  }

  @Test
  void archivedUserCannotSignIn() throws Exception
  {
    String id = plp.createUser("Fritz", "fritz@example.com");
    FidoKey key = plp.registerKey(id, "fritz@example.com");
    String code = plp.newCode(id);
    Browser b = plp.browser();
    assertEquals(200, key.login(b).status());

    plp.admin().post(Paths.USER_ARCHIVE, "id", id);
    assertEquals(401, b.get(Paths.WEBAUTHN_SESSION).status());
    assertNotEquals(200, key.login(plp.browser()).status());
    assertEquals(403, FidoKey.startRegistration(plp.browser(), "fritz@example.com", code).status());
    for (String path : List.of(Paths.FIDO, Paths.USER))
    {
      assertContainsNot(plp.page(path), "Fritz");
      assertContains(plp.page(path, Paths.PARAM_SELECT, id), "Fritz");
    }

    plp.admin().post(Paths.USER_RESTORE, "id", id);
    assertEquals(200, key.login(plp.browser()).status());
  }

  // ── Pages and settings ────────────────────────────────────────────────────

  @Test
  void publicPagesAreServed()
  {
    for (String file : List.of("register.html", "login.html", "dashboard.html", "img/passkey.png", "img/logo.png"))
      assertEquals(200, plp.browser().get(Paths.WEBAUTHN + "/" + file).status(), file);
  }

  @Test
  void nothingIsServedIfDisabled() throws Exception
  {
    try (PlpAdmin off = PlpAdmin.started(setting(ConfigKeys.WEBAUTHN_ENABLED, false)))
    {
      for (String path : List.of(Paths.WEBAUTHN_SESSION, Paths.WEBAUTHN_DOMAIN, Paths.WEBAUTHN_REGISTER_PAGE))
        assertEquals(404, off.browser().get(path).status(), path);
      assertEquals(404, off.browser().postJson(Paths.WEBAUTHN_LOGIN_OPTIONS, new JSONObject()).status());
      String id = off.createUser("Gerd", "gerd@example.com");
      assertContainsNot(off.page(Paths.FIDO) + off.page(Paths.USER, Paths.PARAM_SELECT, id), Paths.WEBAUTHN_REGISTER_PAGE);
    }
  }

  // ── Domain of the keys ────────────────────────────────────────────────────

  @Test
  void domainIsTheOneOfThePage() throws Exception
  {
    String id = plp.createUser("Hans", "hans@example.com");
    Browser admin = plp.browser().host(HOST);
    admin.signIn(PlpAdmin.TOKEN);
    String link = admin.origin() + Paths.WEBAUTHN_REGISTER_PAGE;
    assertContains(admin.get(Browser.address(Paths.USER, Paths.PARAM_SELECT, id)).body(), link);
    assertContains(admin.get(Paths.FIDO).body(), link);
    assertContains(admin.get(Paths.FIDO, "X-Forwarded-Proto", "https").body(), link.replace("http://", "https://"));

    assertEquals(HOST, domain(admin));
    FidoKey key = plp.registerKey(id, "hans@example.com", plp.browser().host(HOST), HOST);
    assertEquals(HOST, plp.value("SELECT domain FROM credentials ORDER BY id DESC"));
    assertEquals(200, key.login(plp.browser().host(HOST)).status());
    assertNotEquals(200, key.login(plp.browser().host(HOST_TWO)).status());
  }

  @Test
  void domainFromTheSettingIsSharedByItsHosts() throws Exception
  {
    try (PlpAdmin firm = PlpAdmin.started())
    {
      String id = firm.createUser("Ida", "ida@example.com");
      firm.admin().post(Paths.USER_ADMIN, "id", id, "admin", "1");
      FidoKey earlier = firm.registerKey(id, "ida@example.com", firm.browser().host(HOST), HOST);

      firm.restart(setting(ConfigKeys.WEBAUTHN_RPID, " Firm.localhost "));
      assertEquals(DOMAIN, domain(firm.browser().host(HOST)));
      FidoKey key = firm.registerKey(id, "ida@example.com", firm.browser().host(HOST), DOMAIN);
      assertEquals(DOMAIN, firm.value("SELECT domain FROM credentials ORDER BY id DESC"));
      assertEquals(DOMAIN, FidoKey.adminOptions(firm.browser().host(HOST)).getString("rpId"));
      for (String host : List.of(HOST, HOST_TWO))
      {
        assertEquals(200, key.login(firm.browser().host(host)).status(), host);
        assertEquals(200, key.adminLogin(firm.browser().host(host)).status(), host);
      }
      String otherPage = firm.browser().host(HOST_TWO).origin();
      assertEquals(400, key.adminLogin(firm.browser().host(HOST), a -> a.origin = otherPage).status(), "answer of another page");
      assertEquals(400, earlier.adminLogin(firm.browser().host(HOST)).status(), "key of the earlier domain");
    }
  }

  private static String domain(Browser browser)
  {
    return new JSONObject(browser.get(Paths.WEBAUTHN_DOMAIN).body()).getString("domain");
  }
}
