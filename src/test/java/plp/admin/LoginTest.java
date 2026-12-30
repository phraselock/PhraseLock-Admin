package plp.admin;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import plp.config.ConfigKeys;
import plp.config.Paths;
import plp.support.Browser;
import plp.support.PlpAdmin;

import java.io.InputStream;
import java.net.Socket;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static plp.support.Html.assertContains;
import static plp.support.Html.assertContainsNot;
import static plp.support.PlpAdmin.TOKEN;
import static plp.support.PlpAdmin.setting;

/** Login to the admin UI with the token, session and access without a login. */
class LoginTest
{
  private static final String FIDO_BUTTON = "id=\"login-fido\"";
  private static final String TOKEN_FIELD = "name=\"token\"";

  /** Headers that nginx adds. */
  private static final String[] FROM_INTERNET    = {"X-Forwarded-For", "192.0.2.1", "X-Client-Verify", "NONE"};
  private static final String[] WITH_CERTIFICATE = {"X-Forwarded-For", "192.0.2.1", "X-Client-Verify", "SUCCESS"};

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

  // ── Without a session ─────────────────────────────────────────────────────

  @Test
  void pageLeadsToLogin()
  {
    Browser.Response r = plp.browser().get(Paths.USER);
    assertEquals(303, r.status());
    assertEquals(Paths.LOGIN, r.location());
  }

  @Test
  void scriptOrImageGetsAnErrorInsteadOfTheLoginPage()
  {
    assertEquals(401, plp.browser().get(Paths.USER, "Sec-Fetch-Dest", "empty").status());
  }

  @Test
  void loginPageOffersOnlyTheToken()
  {
    Browser.Response r = plp.browser().get(Paths.LOGIN);
    assertEquals(200, r.status());
    assertContains(r.body(), TOKEN_FIELD);
    assertContainsNot(r.body(), FIDO_BUTTON, "Overview");
  }

  @ParameterizedTest
  @ValueSource(strings = {Paths.CSS + "/plp-admin.css", Paths.IMG + "/logo.png", Paths.JS + "/login.js"})
  void filesOfTheLoginPageAreOpen(String path)
  {
    assertEquals(200, plp.browser().get(path).status());
  }

  /** The admin UI must not be reachable below the public path or with an unusual spelling. */
  @ParameterizedTest
  @ValueSource(strings = {"/webauthn/admin/user", "/webauthn/../admin/user", "/webauthn/..;/admin/user", "/webauthn/%2e%2e/admin/user",
    "/webauthn/..%2fadmin/user", "/webauthn/;/../admin/user", "//admin/user", "/webauthn//admin/user", "/admin;x/user", "/%61dmin/user"})
  void noPageWithAnotherSpelling(String path) throws Exception
  {
    // not with Browser: it would change the address before it is sent
    String answer;
    try (Socket socket = new Socket("127.0.0.1", plp.port()); InputStream in = socket.getInputStream())
    {
      socket.getOutputStream().write(("GET " + path + " HTTP/1.1\r\nHost: 127.0.0.1\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
      answer = new String(in.readAllBytes(), StandardCharsets.UTF_8);
    }
    int status = Integer.parseInt(answer.split(" ")[1]);
    assertTrue(status == 400 || status == 403 || status == 404 || status == 303 && answer.contains("Location: " + Paths.LOGIN), answer);
    assertContainsNot(answer, "id=\"user-list\"");
  }

  // ── Token ─────────────────────────────────────────────────────────────────

  @Test
  void wrongTokenIsRefused()
  {
    Browser b = plp.browser();
    Browser.Response r = b.signIn("wrong");
    assertEquals(403, r.status());
    assertContains(r.body(), "Wrong token");
    assertFalse(b.isSignedIn());
  }

  @Test
  void wrongTokenInTheAddressIsRefused()
  {
    Browser b = plp.browser();
    assertEquals(Paths.LOGIN, b.get(withToken("wrong")).location());
    assertFalse(b.isSignedIn());
  }

  @Test
  void formWithTheTokenInTheAddressDoesNotSignIn() throws Exception
  {
    Browser.Response r = plp.browser().post(Browser.address(Paths.USER_SAVE, Paths.PARAM_TOKEN, TOKEN), "id", "", "name", "Intruder", "email", "");
    assertEquals(Paths.LOGIN, r.location());
    assertNull(plp.value("SELECT id FROM users WHERE name = 'Intruder'"));
  }

  @Test
  void tokenInTheAddressSignsInAndDisappearsFromIt()
  {
    Browser b = plp.browser();
    Browser.Response r = b.get(withToken(TOKEN));
    assertEquals(303, r.status());
    assertEquals(Paths.CONFIG, r.location());
    assertTrue(b.isSignedIn());
  }

  @Test
  void tokenInTheAddressOfTheLoginPageSignsIn()
  {
    Browser b = plp.browser();
    assertEquals(200, b.get(Browser.address(Paths.LOGIN, Paths.PARAM_TOKEN, "wrong")).status());
    assertFalse(b.isSignedIn());

    assertEquals(Paths.CONFIG, b.get(Browser.address(Paths.LOGIN, Paths.PARAM_TOKEN, TOKEN)).location());
    assertTrue(b.isSignedIn());
  }

  @Test
  void tokenOnTheLoginPageSignsIn()
  {
    Browser b = plp.browser();
    Browser.Response r = b.signIn(TOKEN);
    assertEquals(303, r.status());
    assertEquals(Paths.CONFIG, r.location());
    assertTrue(b.isSignedIn());
    assertEquals(Paths.CONFIG, b.get(Paths.LOGIN).location(), "login page is skipped");

    String page = b.get(Paths.USER).body();
    assertContains(page, "Sign out");
    assertContainsNot(page, TOKEN);
  }

  // ── Session ───────────────────────────────────────────────────────────────

  @Test
  void cookieIsProtected()
  {
    String cookie = plp.browser().signIn(TOKEN).header("Set-Cookie");
    assertContains(cookie, "plp_admin_session", "Path=/admin", "HttpOnly", "SameSite=Lax", "Max-Age=28800");
    assertContainsNot(cookie, "Secure");
    assertContains(plp.browser().get(withToken(TOKEN), "X-Forwarded-Proto", "https").header("Set-Cookie"), "Secure");
  }

  @Test
  void signOutEndsOnlyTheOwnSession()
  {
    Browser a = plp.browser(), b = plp.browser();
    a.signIn(TOKEN);
    b.signIn(TOKEN);
    assertEquals(Paths.LOGIN, a.post(Paths.LOGOUT).location());
    assertFalse(a.isSignedIn());
    assertTrue(b.isSignedIn());
  }

  @Test
  void expiredSessionIsRefusedAndRemoved() throws Exception
  {
    Browser b = plp.browser();
    b.signIn(TOKEN);
    plp.update("UPDATE admin_sessions SET expires_at = unixepoch() - 1");
    assertFalse(b.isSignedIn());
    plp.admin().signIn(TOKEN);
    assertEquals(1, plp.count("admin_sessions"));
  }

  // ── Other settings ────────────────────────────────────────────────────────

  @Test
  void adminUiIsOpenWithoutTokenAndKey() throws Exception
  {
    try (PlpAdmin open = PlpAdmin.started(setting(ConfigKeys.ADMIN_TOKEN, "")))
    {
      Browser b = open.browser();
      assertTrue(b.isSignedIn());
      assertContainsNot(b.get(Paths.USER).body(), "Sign out");

      // through the web server: not for everybody on the internet
      assertEquals(Paths.LOGIN, b.get(Paths.USER, FROM_INTERNET).location());
      assertContains(b.get(Paths.LOGIN, FROM_INTERNET).body(), "Set admin.token");
      assertEquals(200, b.get(Paths.USER, WITH_CERTIFICATE).status());
    }
  }

  @Test
  void clientCertificateCanBeRequired() throws Exception
  {
    try (PlpAdmin strict = PlpAdmin.started(setting(ConfigKeys.ADMIN_CLIENT_CERTIFICATE, true)))
    {
      Browser b = strict.admin();
      for (String page : new String[] {Paths.USER, Paths.LOGIN, withToken(TOKEN)})
      {
        Browser.Response r = b.get(page, FROM_INTERNET);
        assertEquals(403, r.status(), page);
        assertContains(r.body(), "client certificate");
      }
      assertEquals(403, b.get(Paths.USER, "X-Forwarded-For", "192.0.2.1", "X-Client-Verify", "FAILED:expired").status());
      assertEquals(200, b.get(Paths.USER, WITH_CERTIFICATE).status());
      assertEquals(Paths.LOGIN, strict.browser().get(Paths.USER, WITH_CERTIFICATE).location(), "the certificate does not replace the login");
      assertTrue(b.isSignedIn(), "on the server itself");
    }
  }

  @Test
  void clientCertificateIsNotRequiredByDefault()
  {
    assertEquals(200, plp.admin().get(Paths.USER, FROM_INTERNET).status());
    assertEquals(Paths.LOGIN, plp.browser().get(Paths.USER, FROM_INTERNET).location());
  }

  @Test
  void placeholderFromTheBundledFileIsNoToken() throws Exception
  {
    String placeholder = "<your login token>";
    try (PlpAdmin fresh = PlpAdmin.started(setting(ConfigKeys.ADMIN_TOKEN, placeholder)))
    {
      Browser b = fresh.browser();
      assertEquals(403, b.signIn(placeholder).status());
      assertFalse(b.isSignedIn());
    }
  }

  private static String withToken(String token)
  {
    return Browser.address(Paths.CONFIG, Paths.PARAM_TOKEN, token);
  }
}
