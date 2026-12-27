package plp.admin;

import org.json.JSONObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import plp.config.ConfigKeys;
import plp.config.Paths;
import plp.support.Browser;
import plp.support.FidoKey;
import plp.support.PlpAdmin;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static plp.support.Html.assertContains;
import static plp.support.Html.assertContainsNot;
import static plp.support.PlpAdmin.TOKEN;
import static plp.support.PlpAdmin.setting;

/** Login to the admin UI with the FIDO key of an administrator. */
class AdministratorTest
{
  private static final String FIDO_BUTTON = "id=\"login-fido\"";
  private static final String TOKEN_FIELD = "name=\"token\"";

  private PlpAdmin plp;
  private String   adminId;
  private FidoKey  adminKey;
  private FidoKey  userKey;

  @BeforeEach
  void start() throws Exception
  {
    plp = PlpAdmin.started();
    adminId  = plp.createUser("Ada <b>Min</b>", "ada@example.com");
    adminKey = plp.registerKey(adminId, "ada@example.com");
    userKey  = plp.registerKey(plp.createUser("User", "user@example.com"), "user@example.com");
  }

  @AfterEach
  void stop() throws Exception
  {
    plp.close();
  }

  private void setAdmin(boolean admin)
  {
    plp.admin().post(Paths.USER_ADMIN, "id", adminId, "admin", admin ? "1" : "0");
  }

  private Browser signedIn()
  {
    Browser b = plp.browser();
    assertEquals(200, adminKey.adminLogin(b).status());
    assertTrue(b.isSignedIn());
    return b;
  }

  @Test
  void keyAloneIsNotEnough()
  {
    assertEquals(403, adminKey.adminLogin(plp.browser()).status());
  }

  @Test
  void switchNeedsASession() throws Exception
  {
    assertEquals(Paths.LOGIN, plp.browser().post(Paths.USER_ADMIN, "id", adminId, "admin", "1").location());
    assertEquals("0", plp.value("SELECT admin FROM users WHERE id = ?", adminId));
  }

  @Test
  void administratorSignsIn()
  {
    setAdmin(true);
    assertContains(plp.page(Paths.USER), "Administrator · ");
    assertContains(plp.page(Paths.USER, Paths.PARAM_SELECT, adminId), "Remove");
    assertContains(plp.browser().get(Paths.LOGIN).body(), FIDO_BUTTON, TOKEN_FIELD);

    Browser b = signedIn();
    assertEquals(401, b.get(Paths.WEBAUTHN_SESSION).status(), "no session of the public login");

    for (String path : new String[]{Paths.CONFIG, Paths.USER, Paths.SMARTCARD, Paths.KEEPASS, Paths.KEEPASS_DEVICE, Paths.FIDO})
      assertContains(b.get(path).body(), "ada@example.com");
    String page = b.get(Paths.CONFIG).body();
    assertContains(page, "Ada &lt;b&gt;Min", Paths.select(Paths.USER, Integer.parseInt(adminId)));
    assertContainsNot(page, "<b>Min", "Admin token");
    assertContains(plp.page(Paths.CONFIG), "Admin token");
  }

  @Test
  void refusedLogins()
  {
    setAdmin(true);
    assertEquals(403, userKey.adminLogin(plp.browser()).status(), "not an administrator");
    assertEquals(400, adminKey.adminLogin(plp.browser(), a -> a.flags = FidoKey.USER_PRESENT).status(), "without fingerprint or PIN");
    assertEquals(400, adminKey.adminLogin(plp.browser(), a -> a.challenge = FidoKey.randomChallenge()).status(), "other challenge");
    assertEquals(400, adminKey.adminLogin(plp.browser(), a -> a.origin = "https://other.example").status(), "page of another site");
    assertEquals(400, adminKey.adminLogin(plp.browser(), a -> a.signer = userKey).status(), "signature of another key");
    signedIn();   // the refused logins do not lock the key
  }

  @Test
  void challengeCountsOnlyOnce()
  {
    setAdmin(true);
    Browser b = plp.browser();
    JSONObject options = FidoKey.adminOptions(b);
    assertEquals("required", options.getString("userVerification"));
    assertEquals(200, b.postJson(Paths.LOGIN_VERIFY, adminKey.answer(b, options, a -> {})).status());
    // signed again, so that the sign counter is not the reason for the refusal
    assertEquals(400, b.postJson(Paths.LOGIN_VERIFY, adminKey.answer(b, options, a -> {})).status());
  }

  @Test
  void loginOfTheUsersIsNoLoginToTheAdminUi()
  {
    setAdmin(true);
    for (FidoKey key : new FidoKey[]{userKey, adminKey})
    {
      Browser b = plp.browser();
      assertEquals(200, key.login(b).status());
      assertEquals(200, b.get(Paths.WEBAUTHN_SESSION).status());
      assertFalse(b.isSignedIn());
    }
  }

  @Test
  void removedAdministratorLosesTheSession()
  {
    setAdmin(true);
    Browser b = signedIn();
    setAdmin(false);
    assertFalse(b.isSignedIn());
    assertEquals(403, adminKey.adminLogin(plp.browser()).status());
  }

  @Test
  void archivedAdministratorLosesTheSession()
  {
    setAdmin(true);
    Browser b = signedIn();
    plp.admin().post(Paths.USER_ARCHIVE, "id", adminId);
    assertFalse(b.isSignedIn());
    assertEquals(400, adminKey.adminLogin(plp.browser()).status());

    plp.admin().post(Paths.USER_RESTORE, "id", adminId);
    assertFalse(b.isSignedIn(), "the old session does not come back");
    signedIn();
  }

  @Test
  void tokenCanBeSwitchedOffWhileThereIsAKey() throws Exception
  {
    setAdmin(true);
    plp.restart(setting(ConfigKeys.ADMIN_LOGIN_TOKEN, false), setting(ConfigKeys.WEBAUTHN_ENABLED, false));

    String page = plp.browser().get(Paths.LOGIN).body();
    assertContains(page, FIDO_BUTTON);
    assertContainsNot(page, TOKEN_FIELD);
    Browser b = plp.browser();
    assertEquals(403, b.signIn(TOKEN).status());
    assertEquals(Paths.LOGIN, b.get(Browser.address(Paths.CONFIG, Paths.PARAM_TOKEN, TOKEN)).location());

    // the key works although webauthn.enabled=false; without it the token is the way back in
    Browser admin = signedIn();
    String keyId = plp.value("SELECT id FROM credentials WHERE user_id = ?", adminId);
    admin.post(Paths.FIDO_KEY_DELETE, "id", keyId, "user", adminId);
    assertEquals(303, b.signIn(TOKEN).status());
    assertTrue(b.isSignedIn());
  }

  @Test
  void tokenSessionEndsWhenTheTokenIsSwitchedOff() throws Exception
  {
    setAdmin(true);
    String cookie  = plp.browser().signIn(TOKEN).header("Set-Cookie");
    String session = cookie.substring(cookie.indexOf('=') + 1, cookie.indexOf(';'));
    plp.restart(setting(ConfigKeys.ADMIN_LOGIN_TOKEN, false));
    assertEquals(Paths.LOGIN, plp.browser().get(Paths.USER, "Cookie", "plp_admin_session=" + session).location());
    plp.restart();
    assertEquals(200, plp.browser().get(Paths.USER, "Cookie", "plp_admin_session=" + session).status(), "the session itself is still valid");
  }
}
