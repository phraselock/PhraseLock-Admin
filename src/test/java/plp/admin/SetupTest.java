package plp.admin;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import plp.config.ConfigKeys;
import plp.config.Paths;
import plp.support.Browser;
import plp.support.PlpAdmin;

import java.nio.file.Files;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static plp.support.Html.assertContains;
import static plp.support.Html.assertContainsNot;
import static plp.support.PlpAdmin.setting;

/** Page Setup: open steps, .p12 of the installation, summary, restart; the switch for the client certificate. */
class SetupTest
{
  private static final String P12       = "server.example.com.p12";
  private static final byte[] P12_BYTES = {0x30, 1, 2, 3};
  private static final String TOKEN_HEX = "0123456789abcdef".repeat(4);
  private static final String DOWNLOAD  = "href=\"" + Paths.SETUP_P12 + "\"";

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

  @Test
  void stepsAreOpenUntilTheyAreDone() throws Exception
  {
    plp.start();
    assertContains(plp.page(Paths.SETUP), "Administrator with a FIDO key", "Revocation list", "This browser has no client certificate");
    assertContains(plp.page(Paths.CONFIG), "Open steps: 4");

    String id = plp.createUser("Jane", "jane@example.com");
    plp.registerKey(id, "jane@example.com");
    plp.admin().post(Paths.USER_ADMIN, "id", id, "admin", "1");
    assertContains(plp.page(Paths.CONFIG), "Open steps: 3");
    assertContains(plp.admin().get(Paths.SETUP, "X-Client-Verify", "SUCCESS").body(), "This browser has a client certificate");
  }

  @Test
  void p12OfTheInstallationCanBeDownloaded() throws Exception
  {
    Files.write(plp.file(P12), P12_BYTES);
    plp.start(setting(ConfigKeys.API_P12_FILE, plp.file(P12)));
    assertContains(plp.page(Paths.SETUP), DOWNLOAD);
    assertContains(plp.page(Paths.CERTIFICATE), DOWNLOAD);

    Browser.Response r = plp.admin().get(Paths.SETUP_P12);
    assertEquals(200, r.status());
    assertArrayEquals(P12_BYTES, r.bytes());
    assertContains(r.header("Content-Disposition"), P12);
    assertEquals("no-store", r.header("Cache-Control"));

    assertEquals(Paths.LOGIN, plp.browser().get(Paths.SETUP_P12).location(), "only after the login");
  }

  @Test
  void withoutP12ThereIsNoDownload() throws Exception
  {
    plp.start(setting(ConfigKeys.API_P12_FILE, plp.file("missing.p12")));
    assertContainsNot(plp.page(Paths.SETUP), DOWNLOAD);
    assertContainsNot(plp.page(Paths.CERTIFICATE), DOWNLOAD);
    assertEquals(404, plp.admin().get(Paths.SETUP_P12).status());
  }

  @Test
  void summaryIsShownWithoutTheToken() throws Exception
  {
    Files.writeString(plp.file("admin-setup.txt"), "Installation Summary\n\nAdmin token:\n  " + TOKEN_HEX + "\n\nLog: /var/log/plp-admin.log\n");
    plp.start();
    String page = plp.page(Paths.SETUP);
    assertContains(page, "Installation Summary", "Log: /var/log/plp-admin.log", "********");
    assertContainsNot(page, TOKEN_HEX);
  }

  @Test
  void restartEndsWithAnErrorCodeForSystemd() throws Exception
  {
    plp.start();
    assertEquals(Paths.LOGIN, plp.browser().post(Paths.SETUP_RESTART).location(), "only after the login");
    assertContains(plp.admin().post(Paths.SETUP_RESTART).body(), "id=\"restarting\"", "setup.js");
    assertEquals(3, plp.waitForEnd());
  }

  /** Otherwise nobody could take it back in the browser. */
  @Test
  void requiringACertificateIsNotSavedWithoutOne() throws Exception
  {
    plp.start();
    String line = setting(ConfigKeys.ADMIN_CLIENT_CERTIFICATE, true);
    assertContains(plp.admin().postFromInternet(Paths.APPLICATION_CONFIG, "content", line).body(), "Not saved");
    assertFalse(Files.readString(plp.file(ConfigKeys.APPLICATION_PROPERTIES)).contains(line));

    assertContains(plp.admin().post(Paths.APPLICATION_CONFIG, "content", line).body(), "Saved");
    assertTrue(Files.readString(plp.file(ConfigKeys.APPLICATION_PROPERTIES)).contains(line));
  }
}
