package plp.config;

import org.bouncycastle.jce.ECNamedCurveTable;
import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.bouncycastle.jce.spec.ECNamedCurveParameterSpec;
import org.bouncycastle.jce.spec.ECPublicKeySpec;
import org.bouncycastle.math.ec.ECPoint;

import java.io.IOException;
import java.io.InputStream;
import java.math.BigInteger;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.KeyFactory;
import java.security.PublicKey;
import java.security.Security;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.Properties;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Reads src/main/resources/application.properties.
 * <p>
 * An external application.properties next to the JAR (or the path given via
 * the "app.config" system property) overrides the bundled defaults.
 */
public class AppConfig
{
  private static final String CONFIG_PARAM = "app.config";

  private static final Properties PROPS;

  static
  {
    Security.addProvider(new BouncyCastleProvider());
    PROPS = load();
  }

  private static Properties load()
  {
    Properties props = new Properties();

    // 1. Bundled defaults from JAR
    try (InputStream in = AppConfig.class.getResourceAsStream("/" + ConfigKeys.APPLICATION_PROPERTIES))
    {
      if (in != null)
      {
        props.load(in);
      }
    }
    catch (IOException e)
    {
      throw new RuntimeException("Failed to load " + ConfigKeys.APPLICATION_PROPERTIES, e);
    }

    // 2. External file overrides defaults
    String sysProp = System.getProperty(CONFIG_PARAM);
    Path external = sysProp != null ? Path.of(sysProp) : Path.of(ConfigKeys.APPLICATION_PROPERTIES);

    if (Files.exists(external))
    {
      try (InputStream in = Files.newInputStream(external))
      {
        props.load(in);
      }
      catch (IOException e)
      {
        throw new RuntimeException("Failed to load " + external.toAbsolutePath(), e);
      }
    }

    return props;
  }

  public static int port()
  {
    return Integer.parseInt(PROPS.getProperty(ConfigKeys.SERVER_PORT, ConfigKeys.DEFAULT_SERVER_PORT));
  }

  /** Address of this computer plp-admin listens on, null: all of them. */
  public static String host()
  {
    String host = PROPS.getProperty(ConfigKeys.SERVER_HOST, "").trim();
    return host.isEmpty() ? null : host;
  }

  /** IP addresses allowed to call this service. Comma-separated. */
  public static Set<String> allowedIps()
  {
    return Arrays.stream(PROPS.getProperty(ConfigKeys.SERVER_ALLOWED_IPS, ConfigKeys.DEFAULT_SERVER_ALLOWED_IPS).split(","))
      .map(String::trim)
      .filter(ip -> !ip.isEmpty())
      .collect(Collectors.toSet());
  }

  /**
   * Directory containing the customer-provided CA files
   * ca.intermediate.mqtt_&lt;port&gt;.pem / .key (single CA: ca.mqtt_&lt;port&gt;.pem / .key).
   */
  public static String caDirectory()
  {
    return PROPS.getProperty(ConfigKeys.CA_DIRECTORY, ConfigKeys.DEFAULT_CA_DIRECTORY);
  }

  // ── plp-core connection ───────────────────────────────────────────────────

  /** JWT used to authenticate requests to plp-core. */
  public static String plCoreJwt()  { return PROPS.getProperty(ConfigKeys.PL_CORE_JWT, ""); }

  /** Base URL of the plp-core service. */
  public static String plCoreUrl()  { return PROPS.getProperty(ConfigKeys.PL_CORE_URL, ConfigKeys.DEFAULT_PL_CORE_URL); }

  /** EC P-256 public key of plp-core for verifying JWTs issued by plp-core. */
  public static PublicKey plCorePublicKey() { return plCorePublicKey(plCorePublicKeyX(), plCorePublicKeyY()); }

  public static String plCorePublicKeyX() { return PROPS.getProperty(ConfigKeys.PL_CORE_JWT_EC_PUB_X, "").trim(); }
  public static String plCorePublicKeyY() { return PROPS.getProperty(ConfigKeys.PL_CORE_JWT_EC_PUB_Y, "").trim(); }

  /** x, y: hex. */
  public static PublicKey plCorePublicKey(String x, String y)
  {
    try
    {
      ECNamedCurveParameterSpec spec = ECNamedCurveTable.getParameterSpec("P-256");
      ECPoint point = spec.getCurve().createPoint(
        new BigInteger(1, HexFormat.of().parseHex(x)),
        new BigInteger(1, HexFormat.of().parseHex(y)));
      return KeyFactory.getInstance("EC", "BC").generatePublic(new ECPublicKeySpec(point, spec));
    }
    catch (Exception e) { throw new RuntimeException("Cannot build plp-core public key", e); }
  }

  public static int jettyMaxThreads()
  {
    return Integer.parseInt(PROPS.getProperty(ConfigKeys.JETTY_MAX_THREADS, ConfigKeys.DEFAULT_JETTY_MAX_THREADS));
  }

  public static int jettyMinThreads()
  {
    return Integer.parseInt(PROPS.getProperty(ConfigKeys.JETTY_MIN_THREADS, ConfigKeys.DEFAULT_JETTY_MIN_THREADS));
  }

  /** Kind of database, see DBFactory. */
  public static String dbType()
  {
    return PROPS.getProperty(ConfigKeys.DB_TYPE, DbType.SQLITE.value).trim();
  }

  /** Database file; empty: phraselock.db next to the JAR. */
  public static String dbFile()
  {
    return PROPS.getProperty(ConfigKeys.DB_FILE, "").trim();
  }

  // ── FIDO2 login ───────────────────────────────────────────────────────────

  public static boolean isWebAuthnEnabled()
  {
    return Boolean.parseBoolean(PROPS.getProperty(ConfigKeys.WEBAUTHN_ENABLED, ConfigKeys.DEFAULT_WEBAUTHN_ENABLED).trim());
  }

  /** Domain the FIDO keys belong to (relying party ID); empty: the domain of the page that is open. */
  public static String webAuthnRpId()
  {
    return PROPS.getProperty(ConfigKeys.WEBAUTHN_RPID, "").trim().toLowerCase();
  }

  /** Sign counter check (FIDO "signCount"). Read on every call, so a change in application.properties takes effect without restart. */
  public static boolean signCountCheck()
  {
    return !load().getProperty(ConfigKeys.WEBAUTHN_SIGNCOUNT_CHECK, ConfigKeys.DEFAULT_WEBAUTHN_SIGNCOUNT_CHECK).trim().equalsIgnoreCase("false");
  }

  // ── Admin UI settings (plp-admin additions) ───────────────────────────────

  /** Language of the admin UI, see Text. */
  public static String uiLanguage()
  {
    return PROPS.getProperty(ConfigKeys.UI_LANGUAGE, ConfigKeys.DEFAULT_UI_LANGUAGE).trim();
  }

  public static String adminToken()
  {
    return PROPS.getProperty(ConfigKeys.ADMIN_TOKEN, "").trim();
  }

  /** false: the admin UI accepts only FIDO keys, as soon as there is an administrator with one. */
  public static boolean isTokenLoginEnabled()
  {
    return Boolean.parseBoolean(PROPS.getProperty(ConfigKeys.ADMIN_LOGIN_TOKEN, ConfigKeys.DEFAULT_ADMIN_LOGIN_TOKEN).trim());
  }

  /** true: the admin UI is open only for browsers with a client certificate, see LoginHandler. */
  public static boolean isClientCertificateRequired()
  {
    return isClientCertificateRequired(PROPS);
  }

  public static boolean isClientCertificateRequired(Properties application)
  {
    return Boolean.parseBoolean(application.getProperty(ConfigKeys.ADMIN_CLIENT_CERTIFICATE, ConfigKeys.DEFAULT_ADMIN_CLIENT_CERTIFICATE).trim());
  }

  /** The client certificate for the API that was created during the installation; empty: no download in the admin UI. */
  public static String p12File()
  {
    return PROPS.getProperty(ConfigKeys.API_P12_FILE, "").trim();
  }

  public static boolean isKeePassEnabled()
  {
    return Boolean.parseBoolean(PROPS.getProperty(ConfigKeys.BES_KEEPASS_ENABLED, ConfigKeys.DEFAULT_BES_KEEPASS_ENABLED));
  }
}
