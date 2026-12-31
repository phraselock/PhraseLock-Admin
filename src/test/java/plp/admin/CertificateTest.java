package plp.admin;

import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.bouncycastle.openssl.PKCS8Generator;
import org.bouncycastle.openssl.jcajce.JcaPEMWriter;
import org.bouncycastle.openssl.jcajce.JcaPKCS8Generator;
import org.bouncycastle.openssl.jcajce.JceOpenSSLPKCS8EncryptorBuilder;
import org.bouncycastle.openssl.jcajce.JcePEMEncryptorBuilder;
import org.json.JSONObject;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.Execution;
import org.junit.jupiter.api.parallel.ExecutionMode;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import plp.api.PLPRequest;
import plp.config.ConfigKeys;
import plp.config.Paths;
import plp.support.Browser;
import plp.support.PlpAdmin;
import plp.support.PlpCore;
import plp.support.TestCa;
import plp.ui.ErrorCode;

import java.io.ByteArrayInputStream;
import java.io.StringWriter;
import java.math.BigInteger;
import java.net.ServerSocket;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyPair;
import java.security.KeyStore;
import java.security.Provider;
import java.security.cert.CertificateFactory;
import java.security.cert.X509CRL;
import java.security.cert.X509Certificate;
import java.time.Duration;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Base64;
import java.util.HexFormat;
import java.util.List;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static plp.support.Html.assertContains;
import static plp.support.Html.assertContainsNot;
import static plp.support.Html.list;
import static plp.support.Html.rows;
import static plp.support.PlpAdmin.setting;

/** Pages Certificate Authorities and Client Certificates: the CAs and their keys, and the certificates that phones and PCs get from the API. */
@Execution(ExecutionMode.CONCURRENT)
class CertificateTest
{
  private static final String   PORT        = "8883";
  private static final String   OID_EXT     = "4711";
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

  /** With a new key each time; iOS and Mac without one, as the apps did up to now. */
  private JSONObject request(String type, String os, String devId, String qrc) throws Exception
  {
    return request(type, os, devId, qrc, os.equals("ios") || os.equals("apple") ? null : TestCa.ecKeys(), "0");
  }

  private JSONObject request(String type, String os, String devId, String qrc, KeyPair keys, String defaultMode) throws Exception
  {
    String pem = keys == null ? "" : "-----BEGIN PUBLIC KEY-----\n" + Base64.getMimeEncoder().encodeToString(keys.getPublic().getEncoded()) + "\n-----END PUBLIC KEY-----\n";
    JSONObject json = new JSONObject().put(PLPRequest.DEV_ID, devId).put(PLPRequest.QRC, qrc).put(PLPRequest.OS, os).put(PLPRequest.TLS, "example.com")
      .put(PLPRequest.PORT, PORT).put(PLPRequest.DEFAULT_MODE, defaultMode).put(PLPRequest.OID_EXT, OID_EXT)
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

    List<List<String>> stored = plp.sql("SELECT serial_hex, dev_id, os, port, substr(not_after, 1, 10) FROM device_certs JOIN devices ON devices.id = device_id");
    assertEquals(1, stored.size());
    String serial = stored.get(0).get(0);
    assertEquals(cert.getSerialNumber(), new BigInteger(serial, 16));
    // the certificate itself is valid for longer than its CA
    assertEquals(List.of("<dev>-1", os, PORT, CA_END), stored.get(0).subList(1, 5));

    assertContains(list(plp.page(Paths.DEVICE), "device-list"), "&lt;dev&gt;-1", label + " · 1 certificate<");
    String page = plp.page(Paths.DEVICE, Paths.PARAM_SELECT, plp.value("SELECT id FROM devices"));
    assertContains(page, "value=\"&lt;dev&gt;-1\"");
    assertContains(list(page, "certificate-list"), "Issued " + LocalDate.now(), serial.substring(0, 16), "Until " + CA_END);
    assertEquals(1, rows(plp.page(Paths.DEVICE, Paths.PARAM_SEARCH, serial.substring(5, 25).toUpperCase()), "device-list"));
    assertContains(plp.page(Paths.DEVICE, Paths.PARAM_SEARCH, "dev-2"), "Nothing found.");
  }

  /** A phone without a key of its own gets another certificate each time and keeps its entry. */
  /** From the CA, for Mac, iOS and the .p12 of the page. */
  @Test
  void companyIsTheOneOfTheCa() throws Exception
  {
    String company = "O=Müller & Söhne GmbH";
    String mqtt = "mqtt_8883," + company;
    TestCa.write(plp.file("service/ca.mqtt_8883.pem"), TestCa.certificate(mqtt, caKeys.getPublic(), mqtt, caKeys, CA_VALIDITY));
    assertEquals("CN=com.phraselock.cc.c," + company, certificate(request("clientcertios", "ios", "dev-1", "qrc")).getSubjectX500Principal().getName());
    assertEquals("CN=com.phraselock.cc.c," + company, certificate(request("clientcert", "apple", "mac-1", "qrc")).getSubjectX500Principal().getName());

    KeyPair api  = TestCa.ecKeys();
    String  name = "server.example.com CA," + company;
    TestCa.write(plp.file("service/" + API_FILE), TestCa.certificate(name, api.getPublic(), name, api, CA_VALIDITY));
    TestCa.write(plp.file("service/ca.server.example.com.key"), api.getPrivate());
    KeyStore p12 = KeyStore.getInstance("PKCS12");
    p12.load(new ByteArrayInputStream(p12("pc", "geheim").bytes()), "geheim".toCharArray());
    X509Certificate cert = (X509Certificate) p12.getCertificate(p12.aliases().nextElement());
    assertEquals("CN=pc," + company, cert.getSubjectX500Principal().getName());
  }

  /** A CA without a company. */
  @Test
  void companyMayBeMissing() throws Exception
  {
    assertEquals("CN=com.phraselock.cc.c", certificate(request("clientcertios", "ios", "dev-1", "qrc")).getSubjectX500Principal().getName());
  }

  @Test
  void nameOfADeviceStays() throws Exception
  {
    certificate(request("clientcertios", "ios", "dev-1", "qrc"));
    certificate(request("clientcertand", "android", "dev-2", "qrc"));
    String id = plp.value("SELECT id FROM devices WHERE dev_id = 'dev-1'");
    assertEquals(Paths.select(Paths.DEVICE, Integer.parseInt(id)), plp.admin().post(Paths.DEVICE_SAVE, "id", id, "name", " Anna's <iPhone> ").location());
    certificate(request("clientcertios", "ios", "dev-1", "qrc"));
    assertEquals(List.of(List.of("dev-1", "Anna's <iPhone>", "2"), List.of("dev-2", "NULL", "1")),
      plp.sql("SELECT dev_id, IFNULL(name, 'NULL'), COUNT(*) FROM devices JOIN device_certs ON device_id = id GROUP BY id ORDER BY id"));

    String list = list(plp.page(Paths.DEVICE), "device-list");
    assertContains(list, "Anna&#x27;s &lt;iPhone&gt;", "iOS · 2 certificates", "dev-2");
    assertTrue(list.indexOf("Anna") < list.indexOf("dev-2"), "devices with a name are first");
    assertEquals(1, rows(plp.page(Paths.DEVICE, Paths.PARAM_SEARCH, "anna"), "device-list"));

    plp.update("INSERT INTO peer_config VALUES ('dev-1', '{}'), ('dev-9', '{}')");
    assertContains(list(plp.page(Paths.KEEPASS_DEVICE), "device-list"), "<b>Anna&#x27;s &lt;iPhone&gt;</b>", ">dev-1<", "<b>dev-9</b>");
    assertEquals(1, rows(plp.page(Paths.KEEPASS_DEVICE, Paths.PARAM_SEARCH, "iphone"), "device-list"));

    plp.admin().post(Paths.DEVICE_SAVE, "id", id, "name", " ");
    assertEquals("dev-1", plp.value("SELECT dev_id FROM devices WHERE name IS NULL ORDER BY id"));
    assertContains(plp.admin().post(Paths.DEVICE_SAVE, "id", "99", "name", "x").location(), ErrorCode.FAILED.code);
  }

  /** Also if the existing certificate is delivered again. An older plp-core sends no number: the known one stays. */
  @ParameterizedTest
  @ValueSource(strings = {"win", "linux", "apple"})
  void licenceNumberOfAPcIsShown(String os) throws Exception
  {
    KeyPair keys = TestCa.ecKeys();
    certificate(request("clientcert", os, "pc-1", PlpCore.OLD_CORE_QRC, keys, "0"));
    String id = deviceId("pc-1");
    assertContains(plp.page(Paths.DEVICE, Paths.PARAM_SELECT, id), "Licence No.", "Set with the next request of the device");
    assertContainsNot(list(plp.page(Paths.DEVICE), "device-list"), "Licence No.");

    for (String qrc : List.of("first", "<second>", PlpCore.OLD_CORE_QRC)) certificate(request("clientcert", os, "pc-1", qrc, keys, "0"));
    assertEquals(1, plp.count("device_certs"));
    assertEquals(PlpCore.LICENCE + "<second>", plp.value("SELECT licence_number FROM devices"));
    assertContains(plp.page(Paths.DEVICE, Paths.PARAM_SELECT, id), "value=\"" + PlpCore.LICENCE + "&lt;second&gt;\"");
    assertContains(list(plp.page(Paths.DEVICE), "device-list"), "<span>Licence No. " + PlpCore.LICENCE + "&lt;second&gt;</span>");
    assertEquals(1, rows(plp.page(Paths.DEVICE, Paths.PARAM_SEARCH, PlpCore.LICENCE), "device-list"));

    // a new certificate and one without a public key (Mac)
    certificate(request("clientcert", os, "pc-1", "third", os.equals("apple") ? null : TestCa.ecKeys(), "0"));
    assertEquals(PlpCore.LICENCE + "third", plp.value("SELECT licence_number FROM devices"));
  }

  @ParameterizedTest
  @CsvSource({"clientcertios,ios", "clientcertand,android"})
  void phoneHasNoLicenceNumber(String type, String os) throws Exception
  {
    certificate(request(type, os, "dev-1", "qrc"));
    assertEquals("0", plp.value("SELECT COUNT(licence_number) FROM devices"));
    assertContainsNot(plp.page(Paths.DEVICE, Paths.PARAM_SELECT, deviceId("dev-1")), "Licence No.");
  }

  // ── Delivering a certificate again ────────────────────────────────────────

  /** Serial number of the certificate for this key. */
  private BigInteger serial(String type, String os, KeyPair keys, String defaultMode) throws Exception
  {
    X509Certificate cert = certificate(request(type, os, "dev-1", "qrc", keys, defaultMode));
    cert.verify(caKeys.getPublic());
    assertArrayEquals(keys.getPublic().getEncoded(), cert.getPublicKey().getEncoded());
    return cert.getSerialNumber();
  }

  @ParameterizedTest
  @CsvSource({"clientcert,win,13", "clientcert,linux,13", "clientcert,apple,13", "clientcertand,android,13", "clientcertios,ios,1." + OID_EXT})
  void validCertificateIsDeliveredAgain(String type, String os, String purpose) throws Exception
  {
    KeyPair    keys  = TestCa.ecKeys();
    JSONObject first = request(type, os, "dev-1", "qrc", keys, "1");
    assertFalse(first.has("crt"), "no private key is sent");
    assertArrayEquals(keys.getPublic().getEncoded(), certificate(first).getPublicKey().getEncoded());
    assertTrue(certificate(first).getExtendedKeyUsage().contains("1.3.6.1.4.1.59269.100." + purpose));
    for (int i = 0; i < 3; i++) assertEquals(first.toMap(), request(type, os, "dev-1", "qrc", keys, "1").toMap());
    assertEquals(1, plp.count("device_certs"));

    // another purpose, another key or another device: a certificate of its own
    BigInteger serial = certificate(first).getSerialNumber();
    BigInteger other  = serial(type, os, keys, "0");
    assertNotEquals(serial, other);
    assertNotEquals(serial, serial(type, os, TestCa.ecKeys(), "1"));
    assertNotEquals(serial, certificate(request(type, os, "dev-2", "qrc", keys, "1")).getSerialNumber());
    assertEquals(4, plp.count("device_certs"));
    assertEquals(serial, serial(type, os, keys, "1"));
    assertEquals(other, serial(type, os, keys, "0"));
    assertEquals(4, plp.count("device_certs"));
  }

  @Test
  void deviceGetsANewCertificateOnRequest() throws Exception
  {
    KeyPair    keys  = TestCa.ecKeys();
    BigInteger first = serial("clientcertand", "android", keys, "0");
    String     id    = deviceId("dev-1");
    assertContains(list(plp.page(Paths.DEVICE, Paths.PARAM_SELECT, id), "renewal"), "gets its existing certificate again", Paths.DEVICE_RENEW);

    assertEquals(Paths.select(Paths.DEVICE, Integer.parseInt(id)), plp.admin().post(Paths.DEVICE_RENEW, "id", id).location());
    String renewal = list(plp.page(Paths.DEVICE, Paths.PARAM_SELECT, id), "renewal");
    assertContains(renewal, "The device gets a new certificate.");
    assertContainsNot(renewal, Paths.DEVICE_RENEW);
    assertContains(plp.admin().post(Paths.DEVICE_RENEW, "id", id).location(), ErrorCode.FAILED.code);

    BigInteger second = serial("clientcertand", "android", keys, "0");
    assertNotEquals(first, second);
    assertEquals(second, serial("clientcertand", "android", keys, "0"));
    assertEquals(2, plp.count("device_certs"));
  }

  /** Only from the list and not the newest one; the device gets another one with its next request. */
  @Test
  void singleCertificateIsDeleted() throws Exception
  {
    KeyPair    keys  = TestCa.ecKeys();
    BigInteger first = serial("clientcertand", "android", keys, "0");
    serial("clientcertand", "android", TestCa.ecKeys(), "0");
    String id     = deviceId("dev-1");
    String serial = plp.value("SELECT serial_hex FROM device_certs ORDER BY rowid");
    assertEquals(first, new BigInteger(serial, 16));
    assertContains(list(plp.page(Paths.DEVICE, Paths.PARAM_SELECT, id), "certificate-list"), Paths.DEVICE_CERT_DELETE, "value=\"" + serial + "\"",
      "The broker still accepts it");

    // of another device, unknown or of a blocked device: nothing is deleted
    certificate(request("clientcertand", "android", "dev-2", "qrc"));
    assertContains(plp.admin().post(Paths.DEVICE_CERT_DELETE, "id", deviceId("dev-2"), "serial", serial).location(), ErrorCode.FAILED.code);
    assertContains(plp.admin().post(Paths.DEVICE_CERT_DELETE, "id", id).location(), ErrorCode.FAILED.code);
    plp.admin().post(Paths.DEVICE_BLOCK, "id", id);
    assertContainsNot(plp.page(Paths.DEVICE, Paths.PARAM_SELECT, id), Paths.DEVICE_CERT_DELETE);
    assertContains(plp.admin().post(Paths.DEVICE_CERT_DELETE, "id", id, "serial", serial).location(), ErrorCode.FAILED.code);
    assertEquals(3, plp.count("device_certs"));
    plp.admin().post(Paths.DEVICE_UNBLOCK, "id", id);

    assertEquals(Paths.select(Paths.DEVICE, Integer.parseInt(id)), plp.admin().post(Paths.DEVICE_CERT_DELETE, "id", id, "serial", serial).location());
    assertEquals(2, plp.count("device_certs"));
    assertNotEquals(first, serial("clientcertand", "android", keys, "0"));

    // the newest one stays, also if all were issued in the same second
    for (List<String> c : plp.sql("SELECT serial_hex FROM device_certs WHERE device_id = " + id + " ORDER BY rowid DESC"))
      plp.admin().post(Paths.DEVICE_CERT_DELETE, "id", id, "serial", c.get(0));
    assertContains(list(plp.page(Paths.DEVICE), "device-list"), "dev-1", "Android · 1 certificate<");
    assertEquals(serial("clientcertand", "android", keys, "0"), new BigInteger(plp.value("SELECT serial_hex FROM device_certs WHERE device_id = " + id), 16));
    assertContainsNot(plp.page(Paths.DEVICE, Paths.PARAM_SELECT, id), Paths.DEVICE_CERT_DELETE);
  }

  /** A renewed CA has the same key and name: nothing changes for the devices. With another key they need a new certificate. */
  @Test
  void newCertificateOnlyForAnotherCa() throws Exception
  {
    KeyPair    keys  = TestCa.ecKeys();
    BigInteger first = serial("clientcertand", "android", keys, "0");
    TestCa.write(plp.file("service/ca.mqtt_8883.pem"), TestCa.certificate("mqtt_8883", caKeys.getPublic(), "mqtt_8883", caKeys, CA_VALIDITY.plusDays(100)));
    Files.delete(plp.file("service/ca.mqtt_8883.key"));   // not needed for it
    assertEquals(first, serial("clientcertand", "android", keys, "0"));
    assertEquals(LocalDate.now().plusDays(CA_VALIDITY.toDays() + 100).toString(), plp.value("SELECT substr(not_after, 1, 10) FROM device_certs"));

    caKeys = TestCa.ecKeys();
    TestCa.write(plp.file("service/ca.mqtt_8883.pem"), TestCa.certificate("mqtt_8883", caKeys.getPublic(), "mqtt_8883", caKeys, CA_VALIDITY));
    TestCa.write(plp.file("service/ca.mqtt_8883.key"), new JcaPKCS8Generator(caKeys.getPrivate(), null));
    assertNotEquals(first, serial("clientcertand", "android", keys, "0"));
  }

  /** The certificate ends in 300 days, the CA later. */
  @Test
  void certificateThatEndsSoonIsReplaced() throws Exception
  {
    KeyPair keys = TestCa.ecKeys();
    serial("clientcertand", "android", keys, "0");
    for (int days : new int[]{300, 400})
    {
      TestCa.write(plp.file("device.pem"), TestCa.deviceCertificate(keys.getPublic(), "1.3.6.1.4.1.59269.100.12", "mqtt_8883", caKeys, Duration.ofDays(days)));
      plp.update("DELETE FROM device_certs WHERE serial_hex <> (SELECT MIN(serial_hex) FROM device_certs)");
      plp.update("UPDATE device_certs SET cert_pem = ?", Files.readString(plp.file("device.pem")));
      serial("clientcertand", "android", keys, "0");
      assertEquals(days < 365 ? 2 : 1, plp.count("device_certs"));
    }
  }

  // ── Blocked devices ───────────────────────────────────────────────────────

  private static final String CRL = "crl/mqtt.crl.pem";

  /** Starts plp-admin again with mqtt.crl.file. */
  private void startWithCrl(String... mqttSettings) throws Exception
  {
    plp.stop();
    List<String> lines = new ArrayList<>(List.of(setting(ConfigKeys.MQTT_CRL_FILE, plp.file(CRL))));
    lines.addAll(List.of(mqttSettings));
    Files.write(plp.file(ConfigKeys.MQTT_PROPERTIES), lines);
    plp.start(settings());
  }

  /** Serial numbers in the list; it is signed by the CA and ends with it. */
  private List<BigInteger> blockedSerials() throws Exception
  {
    X509CRL crl;
    try (var in = Files.newInputStream(plp.file(CRL))) { crl = (X509CRL) CertificateFactory.getInstance("X.509").generateCRL(in); }
    crl.verify(caKeys.getPublic());
    assertEquals(CA_END, LocalDate.ofInstant(crl.getNextUpdate().toInstant(), ZoneId.systemDefault()).toString());
    return crl.getRevokedCertificates() == null ? List.of() : crl.getRevokedCertificates().stream().map(c -> c.getSerialNumber()).sorted().toList();
  }

  private String deviceId(String devId) throws Exception
  {
    return plp.value("SELECT id FROM devices WHERE dev_id = ?", devId);
  }

  @Test
  void blockedDeviceGetsNoCertificateAndIsInTheList() throws Exception
  {
    startWithCrl();
    assertEquals(List.of(), blockedSerials());

    List<BigInteger> serials = Stream.of(certificate(request("clientcertios", "ios", "Dev-1", "qrc")), certificate(request("clientcertios", "ios", "Dev-1", "qrc")))
      .map(X509Certificate::getSerialNumber).sorted().toList();
    certificate(request("clientcertand", "android", "dev-2", "qrc"));
    String id = deviceId("Dev-1");
    assertContains(plp.page(Paths.DEVICE, Paths.PARAM_SELECT, id), "Allowed", "sudo systemctl restart mosquitto", Paths.DEVICE_BLOCK);

    assertEquals(Paths.select(Paths.DEVICE, Integer.parseInt(id)), plp.admin().post(Paths.DEVICE_BLOCK, "id", id).location());
    assertEquals(serials, blockedSerials());
    for (String[] r : new String[][]{{"clientcertios", "ios", "Dev-1"}, {"clientcertand", "android", "DEV-1"}, {"clientcert", "win", "dev-1"}, {"clientcert", "linux", "dev-1"}, {"clientcert", "apple", "Dev-1"}})
      assertEquals("0", request(r[0], r[1], r[2], "qrc").getString("valid"));
    assertEquals("1", request("clientcertand", "android", "dev-2", "qrc").getString("valid"));
    assertEquals(4, plp.count("device_certs"));
    assertContains(list(plp.page(Paths.DEVICE), "device-list"), "Blocked · iOS · 2 certificates", ">Android · 2 certificates");
    assertContains(plp.page(Paths.DEVICE, Paths.PARAM_SELECT, id), Paths.DEVICE_UNBLOCK, "The device gets no new certificate");

    // still blocked after a restart, and the list is there again if it was deleted
    Files.delete(plp.file(CRL));
    startWithCrl();
    assertEquals(serials, blockedSerials());

    plp.admin().post(Paths.DEVICE_UNBLOCK, "id", id);
    assertEquals(List.of(), blockedSerials());
    assertEquals("1", request("clientcertios", "ios", "Dev-1", "qrc").getString("valid"));
    assertContains(plp.admin().post(Paths.DEVICE_UNBLOCK, "id", id).location(), ErrorCode.FAILED.code);
    assertContains(plp.admin().post(Paths.DEVICE_BLOCK, "id", "99").location(), ErrorCode.FAILED.code);
  }

  /** Without the key the device is blocked at once, the list follows when the key is entered. */
  @Test
  void listIsWrittenWhenTheKeyIsEntered() throws Exception
  {
    BigInteger serial = certificate(request("clientcertios", "ios", "dev-1", "qrc")).getSerialNumber();
    startWithCrl();
    Files.delete(plp.file("service/ca.mqtt_8883.key"));
    assertContains(plp.admin().post(Paths.DEVICE_BLOCK, "id", deviceId("dev-1")).location(), "error=" + ErrorCode.DEVICE_CRL_FAILED.code);
    assertContains(plp.log(), "Revocation list not written");
    assertEquals(List.of(), blockedSerials(), "the earlier list stays");
    assertEquals(1, plp.sql("SELECT 1 FROM devices WHERE blocked_at IS NOT NULL").size());

    assertEquals(Paths.AUTHORITY, enter(MQTT, pem(caKeys, "pkcs8", "geheim"), "geheim"));
    assertEquals(List.of(serial), blockedSerials());
  }

  /** A list signed with the wrong key would lock out all devices. */
  @Test
  void listIsNotSignedWithAWrongKey() throws Exception
  {
    certificate(request("clientcertios", "ios", "dev-1", "qrc"));
    startWithCrl();
    TestCa.write(plp.file("service/ca.mqtt_8883.key"), new JcaPKCS8Generator(TestCa.ecKeys().getPrivate(), null));
    assertContains(plp.admin().post(Paths.DEVICE_BLOCK, "id", deviceId("dev-1")).location(), ErrorCode.DEVICE_CRL_FAILED.code);
    assertEquals(List.of(), blockedSerials());
  }

  /** The test does the work of systemd: it deletes the file, as the script does after the restart. */
  @Test
  void brokerIsRestarted() throws Exception
  {
    certificate(request("clientcertios", "ios", "dev-1", "qrc"));
    String id = deviceId("dev-1");
    startWithCrl();
    assertContains(plp.page(Paths.DEVICE, Paths.PARAM_SELECT, id), "systemctl restart mosquitto");
    assertContains(plp.admin().post(Paths.BROKER_RESTART, "id", id).location(), ErrorCode.BROKER_RESTART.code);

    Path request = plp.file("restart.request");
    try (ServerSocket broker = new ServerSocket(0))
    {
      startWithCrl(setting(ConfigKeys.BROKER_RESTART_FILE, request), setting(ConfigKeys.BROKER_URL, "ssl://localhost:" + broker.getLocalPort()));
      String page = plp.page(Paths.DEVICE, Paths.PARAM_SELECT, id);
      assertContains(page, Paths.BROKER_RESTART, "Restart Mosquitto");
      assertContainsNot(page, "systemctl restart mosquitto");

      Thread systemd = Thread.ofVirtual().start(() -> { while (!request.toFile().delete()) Thread.onSpinWait(); });
      String location = plp.admin().post(Paths.BROKER_RESTART, "id", id).location();
      systemd.join();
      assertContains(plp.admin().get(location).body(), "Mosquitto was restarted");
    }
  }

  @Test
  void deviceIsBlockedWithoutAList() throws Exception
  {
    certificate(request("clientcertios", "ios", "dev-1", "qrc"));
    String id = deviceId("dev-1");
    assertEquals(Paths.select(Paths.DEVICE, Integer.parseInt(id)), plp.admin().post(Paths.DEVICE_BLOCK, "id", id).location());
    assertContains(plp.page(Paths.DEVICE, Paths.PARAM_SELECT, id), "still accepts the existing certificates: mqtt.crl.file is not set in mqtt.properties");
    assertEquals("0", request("clientcertios", "ios", "dev-1", "qrc").getString("valid"));
  }

  // ── Requests that are refused, end of the certificates ────────────────────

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
    plp.update("INSERT INTO devices (id, dev_id, os, created_at, updated_at) VALUES (1, 'dev', 'ios', '2026', '2026')");
    for (int days : new int[]{-1, 0, 1, 89, 90})
      plp.update("INSERT INTO device_certs VALUES (?, 1, '8883', '2026-01-01 10:00:00', datetime('now', 'localtime', ?, '+1 minute'), NULL)", "abcd" + days, days + " days");
    String certs = list(plp.page(Paths.DEVICE, Paths.PARAM_SELECT, "1"), "certificate-list");
    assertContains(certs, "state bad\">Expired ", "state\">Expires within a day<", "state\">Expires in 1 day<", "state\">Expires in 89 days<",
      "state ok\">Until ");
  }

  // ── CAs ───────────────────────────────────────────────────────────────────

  @Test
  void authoritiesAreShownWithTheirIssuer() throws Exception
  {
    String cas = authorities();
    assertContains(cas, "<b>mqtt_8883</b>", "phones and PCs · No intermediate", "Until " + CA_END, "<b>Test CA</b>");
    assertContainsNot(cas, "id=\"API");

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
    assertContains(authority("API-ca.server.example.com.pem"), "<b>My Root</b>", "No intermediate");
    assertContains(authority("SMARTCARD-inter.crt"), "<b>My Intermediate</b>", "card certificates · Issued by My Root", "<b>My Root</b>", "Signs the intermediate · Root");
  }

  /** As PhraseLock-Bridge creates them: ca.*.pem contains the intermediate and the root, ca.directory only links to it. */
  @Test
  void devicesGetCertificatesFromAnIntermediate() throws Exception
  {
    createIntermediate(CA_VALIDITY);
    assertContains(authorities(), "<b>mqtt_8883 CA</b>", "phones and PCs · Issued by mqtt_8883 Root CA", "<b>mqtt_8883 Root CA</b>", "Signs the intermediate · Root");
    assertContainsNot(authorities(), "To renew it");

    for (String[] device : new String[][]{{"clientcertios", "ios"}, {"clientcertand", "android"}})
    {
      JSONObject answer = request(device[0], device[1], "dev-1", "qrc");
      X509Certificate cert = certificate(answer);
      cert.verify(caKeys.getPublic());
      assertEquals("CN=mqtt_8883 CA", cert.getIssuerX500Principal().getName());
    }
    assertEquals(2, plp.count("device_certs"));
  }

  @Test
  void commandsToRenewAreShown() throws Exception
  {
    Path area = createIntermediate(Duration.ofDays(30));
    assertContainsNot(authorities(), "To renew it");   // without the script there is nothing to call
    Files.createFile(area.resolve("make_intermediate.sh"));
    assertContains(authorities(), "Expires in 29 days", "then restart plp-admin, Mosquitto:", "cd " + area + " &amp;&amp; ./make_intermediate.sh 8883 &lt;root key file&gt;");

    // the certificate of plp-admin: a link to the file of the script
    KeyPair keys = TestCa.ecKeys();
    Files.createDirectory(area.resolve("mqtt_8883"));
    TestCa.write(area.resolve("mqtt_8883/mqtt_8883.crt"), TestCa.certificate("mqtt_8883", keys.getPublic(), "mqtt_8883 CA", caKeys, CA_VALIDITY));
    Files.createSymbolicLink(plp.file("own.crt"), area.resolve("mqtt_8883/mqtt_8883.crt"));
    Files.write(plp.file(ConfigKeys.MQTT_PROPERTIES), List.of("broker.url=ssl://localhost:8883", PlpAdmin.setting(ConfigKeys.TLS_CLIENT_CERT, plp.file("own.crt"))));
    assertContainsNot(authorities(), "make_client.sh");
    Files.createFile(area.resolve("make_client.sh"));
    assertContains(authorities(), "then restart plp-admin:", "cd " + area + " &amp;&amp; ./make_client.sh 8883<");
  }

  // ── Keys of the CAs, client certificate for the API ───────────────────────

  private static final Provider BC       = new BouncyCastleProvider();
  private static final String   API_FILE = "ca.server.example.com.pem";
  private static final String   API      = "API-" + API_FILE;
  private static final String   MQTT     = "MQTT-ca.mqtt_8883.pem";
  private static final String   INTERMEDIATE = "MQTT-ca.intermediate.mqtt_8883.pem";
  private static final String   CARD     = "SMARTCARD-ca.crt";

  @Test
  void rootKeyDoesNotBelongOnTheServer() throws Exception
  {
    Path area = createIntermediate(CA_VALIDITY);
    assertContains(authority(INTERMEDIATE), "Read from file", area.resolve("CA/ca.intermediate.mqtt_8883.key") + "<", "Private key of mqtt_8883 CA", "Its private key is not on this server");
    assertContainsNot(authority(INTERMEDIATE), "rm /");
    Files.createFile(area.resolve("CA/root.mqtt_8883.key"));
    assertContains(authority(INTERMEDIATE), "Its private key is still on this server. Copy it", "rm " + area.resolve("CA/root.mqtt_8883.key") + "<");
  }

  @Test
  void stateOfTheKeyIsNamed() throws Exception
  {
    Path file = plp.file("service/ca.mqtt_8883.key");
    assertContains(authority(MQTT), "Read from file", "Needed to register new phones and PCs");
    assertContains(authority(CARD), "Read from file");
    assertContainsNot(authorities(), "Use this key", "Forget key");

    for (String content : new String[]{"no key", pem(caKeys, "pkcs8", "geheim"), pem(TestCa.ecKeys(), "pkcs8", null)})
    {
      Files.writeString(file, content);
      assertContains(authority(MQTT), ">Missing<", "Has a password or does not belong to this CA: ", "Use this key");
    }
    if (file.toFile().setReadable(false) && !Files.isReadable(file)) assertContains(authority(MQTT), "no right to read ");
    Files.delete(file);
    assertContains(authority(MQTT), ">Missing<", "No file " + file.getParent().toRealPath());
  }

  /** The key next to the intermediate signs, also if the files of the single CA are still there. */
  @Test
  void intermediateGoesBeforeTheSingleCa() throws Exception
  {
    KeyPair single = TestCa.ecKeys();
    createIntermediate(CA_VALIDITY);
    TestCa.write(plp.file("service/ca.mqtt_8883.pem"), TestCa.certificate("mqtt_8883", single.getPublic(), "mqtt_8883", single, CA_VALIDITY));
    TestCa.write(plp.file("service/ca.mqtt_8883.key"), single.getPrivate());
    certificate(request("clientcertand", "android", "dev", "qrc")).verify(caKeys.getPublic());
    assertContains(authority(INTERMEDIATE), "<b>mqtt_8883 CA</b>", "Read from file");
    assertContains(authority(MQTT), "No intermediate");
  }

  @Test
  void apiIntermediateIsNamedAfterTheServer() throws Exception
  {
    KeyPair api = createApi();
    Files.move(plp.file("service/" + API_FILE), plp.file("service/ca.intermediate.server.example.com.pem"));
    TestCa.write(plp.file("service/ca.intermediate.server.example.com.key"), api.getPrivate());
    assertContains(authority("API-ca.intermediate.server.example.com.pem"), "Read from file");
    assertContains(plp.page(Paths.CERTIFICATE), "value=\"server.example.com\"");
  }

  /** Linux clients up to 1.1.6 send win: the system changes with the next request, the name stays. */
  @Test
  void linuxIsShownWithTheNextRequest() throws Exception
  {
    KeyPair keys = TestCa.ecKeys();
    certificate(request("clientcert", "win", "pc-1", "qrc", keys, "0")).verify(caKeys.getPublic());
    String id = deviceId("pc-1");
    plp.admin().post(Paths.DEVICE_SAVE, "id", id, "name", "Server room");
    assertContains(list(plp.page(Paths.DEVICE), "device-list"), "Server room", "Windows · 1 certificate");
    certificate(request("clientcert", "linux", "pc-1", "qrc", keys, "0")).verify(caKeys.getPublic());
    assertContains(list(plp.page(Paths.DEVICE), "device-list"), "Server room", "Linux · 1 certificate<");
  }

  /** The case of a server without the key: only while it is entered, new devices are registered. */
  @Test
  void devicesAreRegisteredWithAnEnteredKey() throws Exception
  {
    Files.delete(plp.file("service/ca.mqtt_8883.key"));
    String[][] devices = {{"clientcertios", "ios"}, {"clientcertand", "android"}, {"clientcert", "win"}, {"clientcert", "linux"}, {"clientcert", "apple"}};
    for (String[] d : devices) assertNotEquals("1", request(d[0], d[1], "dev", "qrc").optString("valid"));
    assertEquals(0, plp.count("device_certs"));

    assertEquals(Paths.AUTHORITY, enter(MQTT, pem(caKeys, "pkcs8", "geheim"), "geheim"));
    assertContains(authority(MQTT), "Entered, in memory only", "Forget key");
    for (String[] d : devices) certificate(request(d[0], d[1], "dev", "qrc")).verify(caKeys.getPublic());
    assertEquals(5, plp.count("device_certs"));

    forget(MQTT);
    assertContains(authority(MQTT), "Use this key");
    assertNotEquals("1", request("clientcertios", "ios", "dev", "qrc").optString("valid"));
  }

  @Test
  void smartCardsWithAnEnteredKey() throws Exception
  {
    String card   = plp.createSmartCard("anna");
    String serial = plp.issueCertificate(card);
    String key    = Files.readString(plp.file("ca.key"));   // RSA
    Files.delete(plp.file("ca.key"));

    assertContains(plp.admin().post(Paths.SMARTCARD_CERT_ISSUE, "user", card).location(), "error=cert");
    assertEquals(1, plp.count("smartcard_certs"));
    assertEquals(200, plp.admin().post(Paths.SMARTCARD_CERT_P12, "serial", serial, "password", "x").status());   // needs no key of the CA
    assertContains(plp.admin().post(Paths.SMARTCARD_CERT_REVOKE, "serial", serial, "user", card).location(), "error=crl");
    assertContains(plp.page(Paths.SMARTCARD, Paths.PARAM_SELECT, card, Paths.PARAM_ERROR, "crl"), "revocation list was not written");
    assertEquals(0, revoked());

    assertEquals(Paths.AUTHORITY, enter(CARD, key, ""));
    assertEquals(1, revoked());   // made up for
    assertContains(authority(CARD), "Entered, in memory only");
    assertContainsNot(plp.admin().post(Paths.SMARTCARD_CERT_ISSUE, "user", card).location(), "error");
    assertEquals(2, plp.count("smartcard_certs"));
  }

  private int revoked() throws Exception
  {
    try (var in = Files.newInputStream(plp.crlFile()))
    {
      var entries = ((X509CRL) CertificateFactory.getInstance("X.509").generateCRL(in)).getRevokedCertificates();
      return entries == null ? 0 : entries.size();
    }
  }

  @Test
  void clientCertificateWithTheKeyOnTheServer() throws Exception
  {
    KeyPair api = createApi();
    TestCa.write(plp.file("service/ca.server.example.com.key"), api.getPrivate());
    assertContains(authority(API), "Read from file", "rm " + plp.file("service/ca.server.example.com.key") + "<");
    assertContains(plp.page(Paths.CERTIFICATE), "Create .p12");
    assertClientCertificate(api);
  }

  @ParameterizedTest
  @CsvSource({"openssl,", "pkcs8,", "pkcs8,geheim $1", "legacy,geheim"})
  void clientCertificateWithAnEnteredKey(String format, String password) throws Exception
  {
    KeyPair api = createApi();
    assertContains(authority(API), "Use this key");
    assertContains(plp.page(Paths.CERTIFICATE), "The private key of the API CA is missing");
    assertEquals(303, p12("x", "y").status());

    assertEquals(Paths.AUTHORITY, enter(API, pem(api, format, password), password == null ? "" : password));
    assertClientCertificate(api);
    forget(API);
    assertEquals(303, p12("x", "y").status());
  }

  @Test
  void enteredKeyIsOnlyInMemory() throws Exception
  {
    KeyPair api = createApi();
    String  pem = pem(api, "pkcs8", null);
    enter(API, pem, "");
    p12("pc", "p12-password");
    String secret = pem.split("\n")[1];
    try (var files = Files.walk(plp.file("")))
    {
      for (Path f : files.filter(Files::isRegularFile).toList())
        assertContainsNot(Files.readString(f, StandardCharsets.ISO_8859_1), secret, "p12-password");
    }
    assertContainsNot(authorities(), secret);
    plp.restart(settings());
    assertContains(authority(API), "Use this key");
  }

  @Test
  void wrongKeysAreRefused() throws Exception
  {
    KeyPair api = createApi();
    String unreadable = Paths.AUTHORITY + "?error=key-unreadable";
    String wrong      = Paths.AUTHORITY + "?error=key-wrong";
    assertEquals(unreadable, enter(API, "", ""));
    assertEquals(unreadable, enter(API, "no key", ""));
    assertEquals(unreadable, enter(API, pem(api, "pkcs8", "right"), "wrong"));
    assertEquals(unreadable, enter(API, pem(api, "pkcs8", "right"), ""));
    assertEquals(unreadable, enter(API, Files.readString(plp.file("service/" + API_FILE)), ""));   // the certificate
    assertEquals(wrong, enter(API, pem(caKeys, "pkcs8", null), ""));
    assertEquals(wrong, enter(API, Files.readString(plp.file("ca.key")), ""));   // RSA for EC
    assertEquals(wrong, enter(CARD, pem(api, "pkcs8", null), ""));               // EC for RSA
    assertEquals(Paths.AUTHORITY + "?error=save", enter("API-../ca.crt", "x", ""));
    assertContains(plp.page(Paths.AUTHORITY, Paths.PARAM_ERROR, "key-wrong"), "does not belong to this CA");
    assertContainsNot(authorities(), "Entered, in memory only");
  }

  /** The key of the MQTT CA must not sign certificates for the API. */
  @Test
  void p12IsOnlyForTheApi()
  {
    assertEquals(303, plp.admin().post(Paths.CERTIFICATE_P12, "ca", MQTT, "name", "x", "password", "y").status());
  }

  @Test
  void keysAndCertificatesNeedALogin() throws Exception
  {
    KeyPair api = createApi();
    for (String path : new String[]{Paths.AUTHORITY, Paths.AUTHORITY_KEY, Paths.AUTHORITY_KEY_FORGET, Paths.CERTIFICATE_P12})
    {
      Browser.Response r = plp.browser().post(path, "ca", API, "name", "x", "password", "", "key", pem(api, "pkcs8", null));
      assertContains(r.location().isEmpty() ? String.valueOf(r.status()) : r.location(), r.location().isEmpty() ? "40" : Paths.LOGIN);
    }
    assertContains(plp.browser().get(Paths.AUTHORITY).location(), Paths.LOGIN);
    assertContains(authority(API), "Use this key");
  }

  /** Root and intermediate as from PhraseLock-Bridge, without the key. Returns the keys of the intermediate. */
  private KeyPair createApi() throws Exception
  {
    KeyPair root = TestCa.ecKeys();
    KeyPair api  = TestCa.ecKeys();
    TestCa.write(plp.file("service/" + API_FILE),
      TestCa.certificate("server.example.com CA", api.getPublic(), "server.example.com Root CA", root, CA_VALIDITY),
      TestCa.certificate("server.example.com Root CA", root.getPublic(), "server.example.com Root CA", root, CA_VALIDITY));
    return api;
  }

  private static String pem(KeyPair keys, String format, String password) throws Exception
  {
    StringWriter text = new StringWriter();
    try (JcaPEMWriter writer = new JcaPEMWriter(text))
    {
      switch (format)
      {
        case "openssl" -> writer.writeObject(keys.getPrivate());
        case "legacy"  -> writer.writeObject(keys.getPrivate(), new JcePEMEncryptorBuilder("AES-256-CBC").setProvider(BC).build(password.toCharArray()));
        default        -> writer.writeObject(new JcaPKCS8Generator(keys.getPrivate(), password == null ? null
          : new JceOpenSSLPKCS8EncryptorBuilder(PKCS8Generator.AES_256_CBC).setProvider(BC).setPassword(password.toCharArray()).build()));
      }
    }
    return text.toString();
  }

  /** Returns the address that is shown then. */
  private String enter(String ca, String pem, String password)
  {
    return plp.admin().post(Paths.AUTHORITY_KEY, "ca", ca, "key", pem, "password", password).location();
  }

  private void forget(String ca)
  {
    plp.admin().post(Paths.AUTHORITY_KEY_FORGET, "ca", ca);
  }

  private Browser.Response p12(String name, String password)
  {
    return plp.admin().post(Paths.CERTIFICATE_P12, "ca", API, "name", name, "password", password);
  }

  private void assertClientCertificate(KeyPair api) throws Exception
  {
    Browser.Response r = p12("PC \"1\"/Büro", "geheim");
    assertEquals(200, r.status());
    assertEquals("attachment; filename=\"PC__1__B_ro.p12\"", r.header("Content-Disposition"));
    KeyStore p12 = KeyStore.getInstance("PKCS12");
    p12.load(new ByteArrayInputStream(r.bytes()), "geheim".toCharArray());
    String alias = p12.aliases().nextElement();
    X509Certificate cert = (X509Certificate) p12.getCertificate(alias);
    cert.verify(api.getPublic());
    assertContains(cert.getSubjectX500Principal().getName(), "Büro");
    assertEquals(List.of("1.3.6.1.5.5.7.3.2", "1.3.6.1.4.1.59269.100.14"), cert.getExtendedKeyUsage());
    assertEquals(3, p12.getCertificateChain(alias).length);
    assertEquals("EC", p12.getKey(alias, "geheim".toCharArray()).getAlgorithm());
  }

  /** Returns the directory of the area, with the CA in CA/. */
  private Path createIntermediate(Duration validity) throws Exception
  {
    Path area = Files.createDirectories(plp.file("pki")).toRealPath();
    Files.createDirectory(area.resolve("CA"));
    KeyPair root = TestCa.ecKeys();
    TestCa.write(area.resolve("CA/ca.intermediate.mqtt_8883.pem"),
      TestCa.certificate("mqtt_8883 CA", caKeys.getPublic(), "mqtt_8883 Root CA", root, validity),
      TestCa.certificate("mqtt_8883 Root CA", root.getPublic(), "mqtt_8883 Root CA", root, CA_VALIDITY));
    Files.delete(plp.file("service/ca.mqtt_8883.pem"));
    Files.move(plp.file("service/ca.mqtt_8883.key"), area.resolve("CA/ca.intermediate.mqtt_8883.key"));
    for (String end : new String[]{".pem", ".key"})
      Files.createSymbolicLink(plp.file("service/ca.intermediate.mqtt_8883" + end), area.resolve("CA/ca.intermediate.mqtt_8883" + end));
    return area;
  }

  @Test
  void missingOrDamagedFilesAreNamed() throws Exception
  {
    Files.delete(plp.file("service/ca.mqtt_8883.pem"));
    Files.writeString(plp.file("service/ca.server.example.com.pem"), "no certificate");
    Files.delete(plp.file("ca.crt"));
    assertContains(authorities(), "No ca.intermediate.mqtt_&lt;port&gt;.pem in ", "Cannot be read: ", "File not found: ");
  }

  @Test
  void ownCertificateIsOnlyNeededWithTls() throws Exception
  {
    assertContains(authorities(), "Certificate of plp-admin", "File not found: ");   // bundled mqtt.properties: ssl://
    KeyPair keys = TestCa.ecKeys();
    TestCa.write(plp.file("own.crt"), TestCa.certificate("own", keys.getPublic(), "mqtt_8883", caKeys, CA_VALIDITY));
    Files.write(plp.file(ConfigKeys.MQTT_PROPERTIES), List.of("broker.url=ssl://localhost:8883", PlpAdmin.setting(ConfigKeys.TLS_CLIENT_CERT, plp.file("own.crt"))));
    String page = authorities();
    assertContains(page, "<b>own</b>", "<b>Test CA</b>", "Certificate of plp-admin for the MQTT broker · Issued by mqtt_8883");
    // Test CA: the one of the SmartCards, the last CA on the page
    assertTrue(page.indexOf("<b>own</b>") < page.indexOf("<b>Test CA</b>"), "in the group of the MQTT CA");
    assertFalse(plp.page(Paths.CERTIFICATE).contains("<b>own</b>"));

    // issued by a CA that is not in ca.directory: a group of its own
    TestCa.write(plp.file("own.crt"), TestCa.certificate("own", keys.getPublic(), "another CA", caKeys, CA_VALIDITY));
    page = authorities();
    assertTrue(page.indexOf("<b>own</b>") > page.indexOf("<b>Test CA</b>"), "after the CAs");
    assertContains(page, "Issued by another CA");

    Files.write(plp.file(ConfigKeys.MQTT_PROPERTIES), List.of("broker.url=tcp://localhost:1883"));
    assertFalse(authorities().contains("Certificate of plp-admin"));
  }

  private String authorities()
  {
    return plp.page(Paths.AUTHORITY);
  }

  /** The part of a CA on the page. */
  private String authority(String id)
  {
    String page = authorities();
    int start = page.indexOf("id=\"" + id + "\"");
    if (start < 0) throw new AssertionError("No CA " + id);
    int end = page.indexOf("group-title", start);
    return page.substring(start, end < 0 ? page.length() : end);
  }
}
