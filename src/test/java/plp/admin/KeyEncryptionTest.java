package plp.admin;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import plp.config.Paths;
import plp.support.Browser;
import plp.support.PlpAdmin;
import plp.ui.ErrorCode;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.security.KeyStore;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static plp.support.Html.assertContains;
import static plp.support.Html.assertContainsNot;

/** The password for the private keys in the database: set, unlock, forget, change, lose. */
class KeyEncryptionTest
{
  private static final String FIRST  = "first passwörd";
  private static final String SECOND = "second password";
  private static final String P12    = "p12-password";
  private static final String KEY    = "SELECT key_pem FROM smartcard_certs WHERE serial_hex = ?";

  private PlpAdmin plp;
  private String   card;
  private String   serial;

  @BeforeEach
  void start() throws Exception
  {
    plp    = PlpAdmin.started();
    card   = plp.createSmartCard("anna");
    serial = plp.issueCertificate(card);
  }

  @AfterEach
  void stop() throws Exception
  {
    plp.close();
  }

  /** Returns the address of the page that follows. */
  private String set(String password)
  {
    return plp.admin().post(Paths.KEY_ENCRYPTION_SET, "next", password, "repeat", password).location();
  }

  private String unlock(String password)
  {
    return plp.admin().post(Paths.KEY_ENCRYPTION_UNLOCK, "current", password).location();
  }

  private String change(String current, String next)
  {
    return plp.admin().post(Paths.KEY_ENCRYPTION_CHANGE, "current", current, "next", next, "repeat", next).location();
  }

  private Browser.Response p12(String serial)
  {
    return plp.admin().post(Paths.SMARTCARD_CERT_P12, "serial", serial, "password", P12);
  }

  private void assertKeyWorks(String serial) throws Exception
  {
    Browser.Response r = p12(serial);
    assertEquals(200, r.status(), r.body());
    KeyStore store = KeyStore.getInstance("PKCS12");
    store.load(new ByteArrayInputStream(r.bytes()), P12.toCharArray());
    assertNotNull(store.getKey(store.aliases().nextElement(), P12.toCharArray()));
  }

  private boolean fileContains(String text) throws Exception
  {
    return new String(Files.readAllBytes(plp.database()), StandardCharsets.ISO_8859_1).contains(text);
  }

  @Test
  void existingAndNewKeysAreEncrypted() throws Exception
  {
    // the rest of a key that an earlier version has deleted without overwriting it
    String line = plp.value(KEY, serial).split("\n")[5];
    String old  = plp.issueCertificate(card);
    String gone = plp.value(KEY, old).split("\n")[5];
    plp.update("UPDATE smartcard_certs SET key_pem = NULL WHERE serial_hex = ?", old);
    assertTrue(fileContains(line));
    assertTrue(fileContains(gone));
    assertContains(plp.page(Paths.KEY_ENCRYPTION), "1 private key", "Not encrypted");

    assertEquals(Paths.KEY_ENCRYPTION, set(FIRST));
    assertContains(plp.page(Paths.KEY_ENCRYPTION), "state ok", "Change password");
    assertFalse(fileContains(line));
    assertFalse(fileContains(gone));
    assertFalse(fileContains("PRIVATE KEY"));
    assertKeyWorks(serial);
    assertNull(plp.value(KEY, old));

    String second = plp.issueCertificate(card);
    assertContains(plp.value(KEY, second), "enc1:");
    assertKeyWorks(second);
    assertContainsNot(plp.log(), FIRST);
  }

  @Test
  void lockedAfterARestart() throws Exception
  {
    set(FIRST);
    plp.restart();
    assertEquals(409, p12(serial).status());
    assertEquals(409, plp.admin().get(Browser.address(Paths.SMARTCARD_QR, "serial", serial)).status());
    assertContains(plp.admin().post(Paths.SMARTCARD_CERT_ISSUE, "user", card).location(), ErrorCode.KEYS_LOCKED.code);
    assertEquals(1, plp.count("smartcard_certs"));
    String page = plp.page(Paths.SMARTCARD, Paths.PARAM_SELECT, card);
    assertContains(page, "state bad\">Locked", "Revoke");
    assertContainsNot(page, "cert-qr", "cert-p12", "Issue new certificate");

    // revoking needs no private key of a card
    plp.admin().post(Paths.SMARTCARD_CERT_REVOKE, "serial", serial, "user", card);
    plp.admin().post(Paths.SMARTCARD_CERT_REINSTATE, "serial", serial, "user", card);

    assertContains(unlock(SECOND), ErrorCode.PASSWORD_WRONG.code);
    assertEquals(409, p12(serial).status());
    assertEquals(Paths.KEY_ENCRYPTION, unlock("first passwo\u0308rd"), "the same umlaut from another keyboard");
    assertKeyWorks(serial);
    page = plp.page(Paths.SMARTCARD, Paths.PARAM_SELECT, card);
    assertContains(page, "state ok\">Encrypted", "cert-qr");
    assertContainsNot(page, "Locked");
  }

  @Test
  void forgetLocksWithoutARestart() throws Exception
  {
    set(FIRST);
    String stored = plp.value(KEY, serial);
    assertContains(plp.page(Paths.KEY_ENCRYPTION), "Forget password");
    assertEquals(Paths.KEY_ENCRYPTION, plp.admin().post(Paths.KEY_ENCRYPTION_FORGET).location());
    String page = plp.page(Paths.KEY_ENCRYPTION);
    assertContains(page, "state bad\">Locked", "Unlock");
    assertContainsNot(page, "Forget password");
    assertEquals(409, p12(serial).status());
    assertEquals(stored, plp.value(KEY, serial));
    unlock(FIRST);
    assertKeyWorks(serial);
  }

  @Test
  void changeReplacesPasswordAndKey() throws Exception
  {
    set(FIRST);
    String stored = plp.value(KEY, serial);
    assertContains(change(SECOND, SECOND), ErrorCode.PASSWORD_WRONG.code);
    assertEquals(stored, plp.value(KEY, serial));

    assertEquals(Paths.KEY_ENCRYPTION, change(FIRST, SECOND));
    assertNotEquals(stored, plp.value(KEY, serial));
    assertFalse(fileContains(stored));
    assertKeyWorks(serial);
    plp.restart();
    assertContains(unlock(FIRST), ErrorCode.PASSWORD_WRONG.code);
    unlock(SECOND);
    assertKeyWorks(serial);
  }

  @Test
  void nothingChangesIfOneKeyCannotBeConverted() throws Exception
  {
    set(FIRST);
    String second = plp.issueCertificate(card);
    String stored = plp.value(KEY, serial);
    // a key belongs to its certificate, it cannot be moved to another one
    plp.update("UPDATE smartcard_certs SET key_pem = ? WHERE serial_hex = ?", stored, second);
    assertNotEquals(200, p12(second).status());
    assertContains(change(FIRST, SECOND), ErrorCode.FAILED.code);
    assertEquals(stored, plp.value(KEY, serial));
    assertKeyWorks(serial);
    plp.restart();
    unlock(FIRST);
    assertKeyWorks(serial);
  }

  @Test
  void newPasswordIsChecked() throws Exception
  {
    assertContains(set("1234567"), ErrorCode.PASSWORD_SHORT.code);
    assertContains(plp.admin().post(Paths.KEY_ENCRYPTION_SET, "next", FIRST, "repeat", SECOND).location(), ErrorCode.PASSWORDS_DIFFER.code);
    assertEquals(0, plp.count("key_encryption"));
    set(FIRST);
    assertContains(set(SECOND), ErrorCode.FAILED.code);
    plp.restart();
    assertEquals(Paths.KEY_ENCRYPTION, unlock(FIRST), "the second password has not replaced the first");
  }

  @ParameterizedTest
  @ValueSource(strings = {"12345678", "aaaaaaaa", "        ", " +%&=\"<ß", "пароль€✓"})
  void allCharactersAreAllowed(String password) throws Exception
  {
    assertEquals(Paths.KEY_ENCRYPTION, set(password));
    plp.restart();
    assertEquals(Paths.KEY_ENCRYPTION, unlock(password));
    assertKeyWorks(serial);
  }

  @Test
  void lostPassword() throws Exception
  {
    set(FIRST);
    plp.restart();
    assertContains(plp.page(Paths.KEY_ENCRYPTION), "Lost password", "Delete the private key and the password?");
    assertEquals(Paths.KEY_ENCRYPTION, plp.admin().post(Paths.KEY_ENCRYPTION_RESET).location());
    assertNull(plp.value(KEY, serial));
    assertEquals(1, plp.count("smartcard_certs"));
    assertContains(plp.page(Paths.KEY_ENCRYPTION), "Not encrypted");
    assertKeyWorks(plp.issueCertificate(card));
  }

  @Test
  void onlyForAdministrators() throws Exception
  {
    Browser stranger = plp.browser();
    for (String path : new String[]{ Paths.KEY_ENCRYPTION_SET, Paths.KEY_ENCRYPTION_RESET })
      stranger.post(path, "next", FIRST, "repeat", FIRST);
    assertEquals(0, plp.count("key_encryption"));
    assertNotNull(plp.value(KEY, serial));
  }
}
