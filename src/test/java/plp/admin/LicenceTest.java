package plp.admin;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import plp.config.ConfigKeys;
import plp.config.Paths;
import plp.support.Browser;
import plp.support.PlpAdmin;
import plp.support.PlpCore;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static plp.support.Html.assertContains;
import static plp.support.Html.assertContainsNot;
import static plp.support.PlpAdmin.setting;

/** Page Licence: the token of this server and the request for it. */
class LicenceTest
{
  private PlpCore  core;
  private PlpAdmin plp;

  @BeforeEach
  void start() throws Exception
  {
    core = new PlpCore();
    List<String> lines = new ArrayList<>(List.of(core.settings()));
    lines.removeIf(line -> line.startsWith(ConfigKeys.PL_CORE_JWT + "="));
    lines.add(setting(ConfigKeys.PL_CORE_JWT, "<placeholder>"));
    plp = PlpAdmin.started(lines.toArray(new String[0]));
  }

  @AfterEach
  void close() throws Exception
  {
    plp.close();
    core.close();
  }

  private Browser.Response request(String domain)
  {
    return plp.admin().post(Paths.LICENCE_REQUEST, "organisation", "Müller & <Co>", "email", "a@example.com", "domain", domain);
  }

  @Test
  void requestedTokenIsOnlyShown() throws Exception
  {
    Path   file   = plp.file(ConfigKeys.APPLICATION_PROPERTIES);
    String before = Files.readString(file);

    String page = request("127.0.0.1:" + plp.port()).body();
    assertContains(page, "Müller &amp; &lt;Co&gt;", "CE · max. 3 PCs · Key k1 · Valid until 2046-01-02", ConfigKeys.PL_CORE_JWT + "=eyJ",
      ConfigKeys.PL_CORE_JWT_EC_PUB_X + "=", ConfigKeys.PL_CORE_JWT_EC_PUB_Y + "=", "licence-copy");
    assertContains(page, "No valid token");
    assertEquals(before, Files.readString(file), "nothing is saved");
    assertContains(plp.page(Paths.LICENCE), "No valid token");
    assertContainsNot(plp.page(Paths.LICENCE), "eyJ");
    assertContainsNot(plp.log(), "eyJ");
  }

  @Test
  void refusalIsShownAndKeepsTheInput()
  {
    String page = request("PROOF").body();
    assertContains(page, Paths.CORE_CHALLENGE, "No valid token", "value=\"a@example.com\"", "value=\"PROOF\"");
    assertContains(request("EMAIL").body(), "email address is not valid");
    assertContains(request("unknown").body(), "did not answer as expected");
  }

  @Test
  void challengeIsOnlyThereDuringTheRequestAndTheLoginIsNeeded()
  {
    assertEquals(404, plp.browser().get(Paths.CORE_CHALLENGE).status());
    request("127.0.0.1:" + plp.port());
    assertEquals(404, plp.browser().get(Paths.CORE_CHALLENGE).status());
    assertTrue(plp.browser().post(Paths.LICENCE_REQUEST, "domain", "x").status() != 200);
    assertTrue(plp.browser().get(Paths.LICENCE).status() != 200);
  }

  /** The three lines together, although the key is another one than before. */
  @Test
  void copiedLinesAreAccepted() throws Exception
  {
    Matcher lines = Pattern.compile("licence-lines[^>]*>([^<]+)</textarea>").matcher(request("127.0.0.1:" + plp.port()).body());
    assertTrue(lines.find());
    plp.restart(lines.group(1).trim().split("\\s+"));
    assertContains(plp.page(Paths.LICENCE), "CE · max. 3 PCs · Key k1");
    assertContainsNot(plp.page(Paths.CONFIG), "note warn");
  }

  @Test
  void overviewWarnsBeforeTheEnd() throws Exception
  {
    assertContains(plp.page(Paths.CONFIG), "There is no valid licence token");
    plp.restart(with(core.jwt(59)));
    assertContains(plp.page(Paths.CONFIG), "The licence token ends on");
    plp.restart(with(core.jwt(62)));
    assertContainsNot(plp.page(Paths.CONFIG), "note warn");
  }

  private String[] with(String jwt)
  {
    List<String> lines = new ArrayList<>(List.of(core.settings()));
    lines.removeIf(line -> line.startsWith(ConfigKeys.PL_CORE_JWT + "="));
    lines.add(setting(ConfigKeys.PL_CORE_JWT, jwt));
    return lines.toArray(new String[0]);
  }
}
