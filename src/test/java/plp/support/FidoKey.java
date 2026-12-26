package plp.support;

import org.json.JSONObject;
import plp.config.Paths;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.security.Signature;
import java.security.interfaces.ECPublicKey;
import java.security.spec.ECGenParameterSpec;
import java.util.Base64;
import java.util.HexFormat;
import java.util.function.Consumer;

/** A FIDO key in software (ES256, without attestation), together with the part of the browser. */
public final class FidoKey
{
  /** Flags in the authenticator data */
  public static final int USER_PRESENT  = 0x01;
  public static final int USER_VERIFIED = 0x04;
  public static final int KEY_ATTACHED  = 0x40;

  private static final int ID_BYTES         = 32;
  private static final int AAGUID_BYTES     = 16;
  private static final int COORDINATE_BYTES = 32;

  // CBOR: {1: 2, 3: -7, -1: 1, -2: x, -3: y} and {"fmt": "none", "attStmt": {}, "authData": ...}
  private static final byte[] COSE_X      = HexFormat.of().parseHex("a5010203262001215820");
  private static final byte[] COSE_Y      = HexFormat.of().parseHex("225820");
  private static final byte[] ATTESTATION = concat(new byte[]{(byte) 0xa3, 0x63}, utf8("fmt"), new byte[]{0x64}, utf8("none"),
    new byte[]{0x67}, utf8("attStmt"), new byte[]{(byte) 0xa0, 0x68}, utf8("authData"), new byte[]{0x58});

  /** What the key signs at a login; a test can change it before. */
  public static final class Attempt
  {
    public String  challenge;
    public String  origin;
    public int     flags = USER_PRESENT | USER_VERIFIED;
    public FidoKey signer;
  }

  private final String  domain;
  private final byte[]  id = random(ID_BYTES);
  private final KeyPair keys;
  private       String  userHandle;
  private       int     counter;

  public FidoKey(String domain)
  {
    this.domain = domain;
    try
    {
      KeyPairGenerator generator = KeyPairGenerator.getInstance("EC");
      generator.initialize(new ECGenParameterSpec("secp256r1"));
      keys = generator.generateKeyPair();
    }
    catch (GeneralSecurityException e) { throw new IllegalStateException(e); }
  }

  // ── Registration ──────────────────────────────────────────────────────────

  public static Browser.Response startRegistration(Browser browser, String email, String code)
  {
    return browser.postJson(Paths.WEBAUTHN_REGISTER_START, new JSONObject()
      .put("displayname", "Test key").put("user", email).put("device", "test").put("token", code));
  }

  /** start: the answer to startRegistration(). */
  public Browser.Response finishRegistration(Browser browser, Browser.Response start)
  {
    JSONObject options = new JSONObject(start.body());
    userHandle = options.getJSONObject("user").getString("id");
    ECPublicKey publicKey = (ECPublicKey) keys.getPublic();
    byte[] authData = concat(authenticatorData(USER_PRESENT | USER_VERIFIED | KEY_ATTACHED), new byte[AAGUID_BYTES],
      new byte[]{0, ID_BYTES}, id,
      COSE_X, coordinate(publicKey.getW().getAffineX().toByteArray()), COSE_Y, coordinate(publicKey.getW().getAffineY().toByteArray()));
    byte[] clientData = clientData("webauthn.create", options.getString("challenge"), browser.origin());
    return browser.postJson(Paths.WEBAUTHN_REGISTER_FINISH, credential(new JSONObject()
      .put("attestationObject", base64(concat(ATTESTATION, new byte[]{(byte) authData.length}, authData)))
      .put("clientDataJSON", base64(clientData))));
  }

  // ── Login ─────────────────────────────────────────────────────────────────

  /** Login of a user on /webauthn. */
  public Browser.Response login(Browser browser)
  {
    return browser.postJson(Paths.WEBAUTHN_LOGIN_VERIFY, answer(browser, options(browser, Paths.WEBAUTHN_LOGIN_OPTIONS), a -> {}));
  }

  /** Login of an administrator to the admin UI. */
  public Browser.Response adminLogin(Browser browser)
  {
    return adminLogin(browser, a -> {});
  }

  public Browser.Response adminLogin(Browser browser, Consumer<Attempt> change)
  {
    return browser.postJson(Paths.LOGIN_VERIFY, answer(browser, adminOptions(browser), change));
  }

  public static JSONObject adminOptions(Browser browser)
  {
    return options(browser, Paths.LOGIN_OPTIONS);
  }

  private static JSONObject options(Browser browser, String path)
  {
    return new JSONObject(browser.postJson(path, new JSONObject()).body());
  }

  /** The signed answer to the options of a login. */
  public JSONObject answer(Browser browser, JSONObject options, Consumer<Attempt> change)
  {
    Attempt a = new Attempt();
    a.challenge = options.getString("challenge");
    a.origin    = browser.origin();
    a.signer    = this;
    change.accept(a);
    counter++;
    byte[] authData   = authenticatorData(a.flags);
    byte[] clientData = clientData("webauthn.get", a.challenge, a.origin);
    return credential(new JSONObject()
      .put("authenticatorData", base64(authData)).put("clientDataJSON", base64(clientData))
      .put("signature", base64(a.signer.sign(concat(authData, sha256(clientData))))).put("userHandle", userHandle));
  }

  // ── Helpers ───────────────────────────────────────────────────────────────

  private JSONObject credential(JSONObject response)
  {
    return new JSONObject().put("id", base64(id)).put("rawId", base64(id)).put("type", "public-key").put("response", response);
  }

  private byte[] authenticatorData(int flags)
  {
    return concat(sha256(utf8(domain)), new byte[]{(byte) flags}, ByteBuffer.allocate(Integer.BYTES).putInt(counter).array());
  }

  private static byte[] clientData(String type, String challenge, String origin)
  {
    return utf8(new JSONObject().put("type", type).put("challenge", challenge).put("origin", origin).put("crossOrigin", false).toString());
  }

  private byte[] sign(byte[] data)
  {
    try
    {
      Signature s = Signature.getInstance("SHA256withECDSA");
      s.initSign(keys.getPrivate());
      s.update(data);
      return s.sign();
    }
    catch (GeneralSecurityException e) { throw new IllegalStateException(e); }
  }

  /** Exactly 32 bytes: BigInteger adds a zero in front or leaves zeros out. */
  private static byte[] coordinate(byte[] number)
  {
    byte[] result = new byte[COORDINATE_BYTES];
    int length = Math.min(number.length, COORDINATE_BYTES);
    System.arraycopy(number, number.length - length, result, COORDINATE_BYTES - length, length);
    return result;
  }

  public static String randomChallenge()
  {
    return base64(random(ID_BYTES));
  }

  private static byte[] random(int length)
  {
    byte[] bytes = new byte[length];
    new SecureRandom().nextBytes(bytes);
    return bytes;
  }

  private static byte[] sha256(byte[] data)
  {
    try { return MessageDigest.getInstance("SHA-256").digest(data); }
    catch (GeneralSecurityException e) { throw new IllegalStateException(e); }
  }

  private static String base64(byte[] data)
  {
    return Base64.getUrlEncoder().withoutPadding().encodeToString(data);
  }

  private static byte[] utf8(String text)
  {
    return text.getBytes(StandardCharsets.UTF_8);
  }

  private static byte[] concat(byte[]... parts)
  {
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    for (byte[] p : parts) out.writeBytes(p);
    return out.toByteArray();
  }
}
