package plp.admin;

import org.bouncycastle.openssl.jcajce.JcaPKCS8Generator;
import org.json.JSONObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import plp.api.PLPRequest;
import plp.config.ConfigKeys;
import plp.config.Paths;
import plp.support.PlpAdmin;
import plp.support.PlpCore;
import plp.support.TestCa;

import java.io.ByteArrayInputStream;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.KeyPair;
import java.security.KeyStore;
import java.security.cert.CertificateFactory;
import java.security.cert.X509Certificate;
import java.time.Duration;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static plp.support.Html.assertContains;
import static plp.support.Html.assertContainsNot;
import static plp.support.Html.list;
import static plp.support.Html.rows;

/** Page Certificates: the CAs, and the certificates that phones and PCs get from the API. */
class CertificateTest
{
  private static final String   PORT        = "8883";
  private static final Duration CA_VALIDITY = Duration.ofDays(1000);
  private static final String   CA_END      = LocalDate.now().plusDays(CA_VALIDITY.toDays()).toString();

  private PlpCore  core;
  private PlpAdmin plp;
  private KeyPair  caKeys;

  @BeforeEach
  void start() throws Exception
  {
    core   = new PlpCore();
    plp    = new PlpAdmin();
    caKeys = TestCa.ecKeys();
    Files.createDirectory(plp.file("service"));
    TestCa.write(plp.file("service/ca.mqtt_8883.pem"), TestCa.certificate("mqtt_8883", caKeys.getPublic(), "mqtt_8883", caKeys, CA_VALIDITY));
    TestCa.write(plp.file("service/ca.mqtt_8883.key"), new JcaPKCS8Generator(caKeys.getPrivate(), null));
    plp.start(settings());
  }

  @AfterEach
  void stop() throws Exception
  {
    plp.close();
    core.close();
  }

  private String[] settings()
  {
    String[] settings = Arrays.copyOf(core.settings(), core.settings().length + 1);
    settings[settings.length - 1] = PlpAdmin.setting(ConfigKeys.CA_DIRECTORY, plp.file("service"));
    return settings;
  }

  private JSONObject request(String type, String os, String devId, String qrc) throws Exception
  {
    String pem = "-----BEGIN PUBLIC KEY-----\n" + Base64.getMimeEncoder().encodeToString(TestCa.ecKeys().getPublic().getEncoded()) + "\n-----END PUBLIC KEY-----\n";
    JSONObject json = new JSONObject().put(PLPRequest.DEV_ID, devId).put(PLPRequest.QRC, qrc).put(PLPRequest.OS, os).put(PLPRequest.TLS, "example.com")
      .put(PLPRequest.PORT, PORT).put(PLPRequest.DEFAULT_MODE, "0")
      .put(PLPRequest.PUBPEMB64, Base64.getEncoder().encodeToString(pem.getBytes(StandardCharsets.US_ASCII)));
    return new JSONObject(plp.browser().postJson(Paths.API_VALIDATE + "/" + type, json).body());
  }

  /** The certificate from the answer: alone, or in a PKCS#12. */
  private static X509Certificate certificate(JSONObject answer) throws Exception
  {
    if (answer.has("certb64"))
      return (X509Certificate) CertificateFactory.getInstance("X.509")
        .generateCertificate(new ByteArrayInputStream(Base64.getDecoder().decode(answer.getString("certb64"))));
    KeyStore p12 = KeyStore.getInstance("PKCS12");
    p12.load(new ByteArrayInputStream(HexFormat.of().parseHex(answer.getString("crt"))), answer.getString("pwd").toCharArray());
    return (X509Certificate) p12.getCertificate(p12.aliases().nextElement());
  }

  // ── Certificates of the devices ───────────────────────────────────────────

  @ParameterizedTest
  @CsvSource({"clientcert,win,Windows", "clientcert,apple,Mac", "clientcertios,ios,iOS", "clientcertand,android,Android"})
  void issuedCertificateIsInTheList(String type, String os, String label) throws Exception
  {
    JSONObject answer = request(type, os, "<dev>-1", "qrc");
    assertEquals("1", answer.getString("valid"));
    X509Certificate cert = certificate(answer);
    cert.verify(caKeys.getPublic());

    List<List<String>> stored = plp.sql("SELECT serial_hex, dev_id, os, port, substr(not_after, 1, 10) FROM device_certs");
    assertEquals(1, stored.size());
    String serial = stored.get(0).get(0);
    assertEquals(cert.getSerialNumber(), new BigInteger(serial, 16));
    // the certificate itself is valid for longer than its CA
    assertEquals(List.of("<dev>-1", os, PORT, CA_END), stored.get(0).subList(1, 5));

    String certs = list(plp.page(Paths.CERTIFICATE), "certificate-list");
    assertContains(certs, "&lt;dev&gt;-1", label + " · Issued " + LocalDate.now(), serial.substring(0, 16), "Until " + CA_END);
    assertEquals(1, rows(plp.page(Paths.CERTIFICATE, Paths.PARAM_SEARCH, serial.substring(5, 25).toUpperCase()), "certificate-list"));
    assertContains(plp.page(Paths.CERTIFICATE, Paths.PARAM_SEARCH, "dev-2"), "Nothing found.");
  }

  @Test
  void refusedRequestIsNotInTheList() throws Exception
  {
    assertEquals("0", request("clientcertios", "ios", "dev-1", PlpCore.INVALID_QRC).getString("valid"));
    assertEquals("0", request("clientcertand", "unknown", "dev-1", "qrc").getString("valid"));
    assertEquals(0, plp.count("device_certs"));
  }

  @Test
  void endOfACertificateIsMarked() throws Exception
  {
    for (int days : new int[]{-1, 0, 1, 89, 90})
      plp.update("INSERT INTO device_certs VALUES (?, ?, 'ios', '8883', '2026-01-01 10:00:00', datetime('now', 'localtime', ?, '+1 minute'))",
        "abcd" + days, "dev" + days, days + " days");
    String certs = list(plp.page(Paths.CERTIFICATE), "certificate-list");
    assertContains(certs, "state bad\">Expired ", "state\">Expires within a day<", "state\">Expires in 1 day<", "state\">Expires in 89 days<",
      "state ok\">Until ");
  }

  // ── CAs ───────────────────────────────────────────────────────────────────

  @Test
  void authoritiesAreShownWithTheirIssuer() throws Exception
  {
    String cas = authorities();
    assertContains(cas, "MQTT: mqtt_8883", "phones and PCs · No intermediate", "Until " + CA_END, "SmartCard: Test CA");
    assertContainsNot(cas, "API");

    KeyPair root  = TestCa.ecKeys();
    KeyPair inter = TestCa.ecKeys();
    var rootCert  = TestCa.certificate("My Root", root.getPublic(), "My Root", root, CA_VALIDITY);
    var interCert = TestCa.certificate("My Intermediate", inter.getPublic(), "My Root", root, CA_VALIDITY);
    TestCa.write(plp.file("service/ca.server.example.com.pem"), rootCert);
    TestCa.write(plp.file("inter.crt"), interCert);
    TestCa.write(plp.file("chain.pem"), interCert, rootCert);
    Files.write(plp.file(ConfigKeys.SMARTCARD_PROPERTIES), List.of(PlpAdmin.setting(ConfigKeys.CA_CERT, plp.file("inter.crt")),
      PlpAdmin.setting(ConfigKeys.CA_CHAIN, plp.file("chain.pem"))));
    cas = authorities();
    assertContains(cas, "API: My Root", "SmartCard: My Intermediate", "card certificates · Issued by My Root", "SmartCard: My Root", "Signs the intermediate · Root");
    assertEquals(4, rows(cas, "ca-list"));
  }

  @Test
  void missingOrDamagedFilesAreNamed() throws Exception
  {
    Files.delete(plp.file("service/ca.mqtt_8883.pem"));
    Files.writeString(plp.file("service/ca.server.example.com.pem"), "no certificate");
    Files.delete(plp.file("ca.crt"));
    assertContains(authorities(), "No ca.mqtt_&lt;port&gt;.pem in ", "Cannot be read: ", "File not found: ");
  }

  @Test
  void ownCertificateIsOnlyNeededWithTls() throws Exception
  {
    assertContains(plp.page(Paths.CERTIFICATE), "File not found: ");   // bundled mqtt.properties: ssl://
    KeyPair keys = TestCa.ecKeys();
    TestCa.write(plp.file("own.crt"), TestCa.certificate("own", keys.getPublic(), "mqtt_8883", caKeys, CA_VALIDITY));
    Files.write(plp.file(ConfigKeys.MQTT_PROPERTIES), List.of("broker.url=ssl://localhost:8883", PlpAdmin.setting(ConfigKeys.TLS_CLIENT_CERT, plp.file("own.crt"))));
    assertContains(plp.page(Paths.CERTIFICATE), "<b>own</b>", "For the MQTT broker · Issued by mqtt_8883");
    Files.write(plp.file(ConfigKeys.MQTT_PROPERTIES), List.of("broker.url=tcp://localhost:1883"));
    assertContains(plp.page(Paths.CERTIFICATE), "used without TLS");
  }

  /** The group with the CAs only. */
  private String authorities()
  {
    String page = plp.page(Paths.CERTIFICATE);
    return page.substring(page.indexOf("id=\"ca-list\""), page.indexOf("Certificate of plp-admin"));
  }
}
