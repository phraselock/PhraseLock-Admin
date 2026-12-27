package plp.admin;

import org.json.JSONObject;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import plp.config.ConfigKeys;
import plp.config.Paths;
import plp.support.Browser;
import plp.support.PlpAdmin;
import plp.support.PlpCore;
import plp.ui.ErrorCode;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.math.BigInteger;
import java.nio.file.Files;
import java.nio.file.StandardOpenOption;
import java.security.KeyStore;
import java.security.cert.CertificateFactory;
import java.security.cert.X509CRL;
import java.security.cert.X509Certificate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static plp.support.Html.assertContains;
import static plp.support.Html.assertContainsNot;

/** Certificates of the SmartCards: issue, QR code, PKCS#12, revoke and delete. */
class SmartCardTest
{
  private static final String PASSWORD = "p12-password";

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

  private static X509CRL crl() throws Exception
  {
    try (InputStream in = Files.newInputStream(plp.crlFile()))
    {
      return (X509CRL) CertificateFactory.getInstance("X.509").generateCRL(in);
    }
  }

  private static Browser.Response qr(String serial)
  {
    return plp.admin().get(Browser.address(Paths.SMARTCARD_QR, "serial", serial));
  }

  @Test
  void p12HoldsTheCertificateAndItsKey() throws Exception
  {
    String serial = plp.issueCertificate(plp.createSmartCard("anna"));
    Browser.Response r = plp.admin().post(Paths.SMARTCARD_CERT_P12, "serial", serial, "password", PASSWORD);
    assertEquals(200, r.status());
    KeyStore store = KeyStore.getInstance("PKCS12");
    store.load(new ByteArrayInputStream(r.bytes()), PASSWORD.toCharArray());
    String alias = store.aliases().nextElement();
    assertNotNull(store.getKey(alias, PASSWORD.toCharArray()));
    assertEquals(new BigInteger(serial, 16), ((X509Certificate) store.getCertificate(alias)).getSerialNumber());
  }

  @Test
  void phoneFetchesTheCardWithTheNewestQrCode() throws Exception
  {
    String serial = plp.issueCertificate(plp.createSmartCard("bert"));
    try (PlpCore core = new PlpCore())
    {
      plp.restart(core.settings());
      JSONObject card = card(serial);
      assertEquals("bert@example.com", card.getString("upn"));
      assertEquals("1", fetch(card).getString("valid"));
      assertEquals("bert@example.com", fetch(card).getString("upn"), "again until it expires");
      JSONObject newer = card(serial);
      assertEquals("0", fetch(card).getString("valid"), "the newer code replaces it");
      assertEquals("1", fetch(newer).getString("valid"));

      Files.writeString(plp.file(ConfigKeys.SMARTCARD_PROPERTIES), "\n" + PlpAdmin.setting(ConfigKeys.CARD_TOKEN_SINGLEUSE, true), StandardOpenOption.APPEND);
      assertEquals("1", fetch(newer).getString("valid"));
      assertEquals("0", fetch(newer).getString("valid"), "used");
      JSONObject last = card(serial);
      plp.restart(core.settings());
      assertEquals("0", fetch(last).getString("valid"), "after a restart a new code is needed");
    }
  }

  private JSONObject card(String serial)
  {
    return new JSONObject(qr(serial).body()).getJSONObject("payload").getJSONObject("smartcard");
  }

  /** The request of a phone after the scan. */
  private JSONObject fetch(JSONObject card)
  {
    return new JSONObject(plp.browser().postJson(Paths.API_VALIDATE + "/smartcard",
      new JSONObject().put("devId", "dev-1").put("qrc", "code").put("token", card.getString("token"))).body());
  }

  @Test
  void certificateIsRevokedBeforeItIsDeleted() throws Exception
  {
    String card = plp.createSmartCard("carl");
    String serial = plp.issueCertificate(card);
    BigInteger number = new BigInteger(serial, 16);

    assertContains(plp.admin().post(Paths.SMARTCARD_DELETE, "id", card).location(), ErrorCode.HAS_CERTS.code);
    assertContains(plp.page(Paths.SMARTCARD, Paths.PARAM_SELECT, card, Paths.PARAM_ERROR, ErrorCode.HAS_CERTS.code), "there are certificates");
    plp.admin().post(Paths.SMARTCARD_CERT_DELETE, "serial", serial, "user", card);
    assertNotNull(plp.value("SELECT 1 FROM smartcard_certs WHERE serial_hex = ?", serial), "an active certificate is not deleted");
    assertNull(crl().getRevokedCertificate(number));

    plp.admin().post(Paths.SMARTCARD_CERT_REVOKE, "serial", serial, "user", card);
    assertNotNull(crl().getRevokedCertificate(number));
    assertEquals(404, qr(serial).status());
    plp.admin().post(Paths.SMARTCARD_CERT_REINSTATE, "serial", serial, "user", card);
    assertNull(crl().getRevokedCertificate(number));

    plp.admin().post(Paths.SMARTCARD_CERT_REVOKE, "serial", serial, "user", card);
    plp.admin().post(Paths.SMARTCARD_CERT_DELETE, "serial", serial, "user", card);
    assertContainsNot(plp.admin().post(Paths.SMARTCARD_DELETE, "id", card).location(), Paths.PARAM_ERROR);
    assertNull(plp.value("SELECT id FROM smartcard_users WHERE id = ?", card));
  }
}
