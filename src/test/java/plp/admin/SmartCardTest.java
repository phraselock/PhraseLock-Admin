package plp.admin;

import org.json.JSONObject;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import plp.config.Paths;
import plp.support.Browser;
import plp.support.PlpAdmin;
import plp.ui.ErrorCode;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.math.BigInteger;
import java.nio.file.Files;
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
  void qrCodeCarriesTheNewestToken() throws Exception
  {
    String serial = plp.issueCertificate(plp.createSmartCard("bert"));
    JSONObject card = new JSONObject(qr(serial).body()).getJSONObject("payload").getJSONObject("smartcard");
    assertEquals("bert@example.com", card.getString("upn"));
    assertEquals(serial, plp.value("SELECT serial_hex FROM smartcard_tokens WHERE token = ?", card.getString("token")));

    qr(serial);
    assertNull(plp.value("SELECT serial_hex FROM smartcard_tokens WHERE token = ?", card.getString("token")), "the newer token replaces it");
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
