package plp.handler;

import com.ipoxo.plcore.lib.Log;
import io.javalin.config.JavalinConfig;
import plp.config.ConfigKeys;
import plp.config.DbType;
import plp.config.Paths;
import plp.lib.ConfigPathResolver;
import plp.lib.AdminSessionDao;
import plp.ui.ConfigPage;
import plp.ui.Page;

import java.io.InputStream;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Properties;

public class ConfigHandler
{
  private static final String DOMAIN = "[A-Za-z0-9-]+(\\.[A-Za-z0-9-]+)*";

  /** Parts of the values that the bundled files contain as an example. */
  private static final List<String> PLACEHOLDERS = List.of("<", "changeme", "/path/to/", "/your/");

  private static final int    MAX_PORT     = 65535;
  private static final String KEY_PATTERN  = "[0-9a-fA-F]{64}";
  private static final String UUID_PATTERN = "[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}";

  public void registerRoutes(JavalinConfig config)
  {
    config.routes.get(Paths.CONFIG, ctx ->
    {
      ctx.contentType(Page.CONTENT_TYPE);
      ctx.result(ConfigPage.renderHub(LoginHandler.visitor(ctx)));
    });

    // ── application.properties ────────────────────────────────────────────

    config.routes.get(Paths.APPLICATION_CONFIG, ctx ->
    {
      ctx.contentType(Page.CONTENT_TYPE);
      ctx.result(ConfigPage.renderEditor(
        LoginHandler.visitor(ctx), "Application", ConfigKeys.APPLICATION_PROPERTIES, Paths.APPLICATION_CONFIG, Paths.APPLICATION_CONFIG,
        readFile(ConfigKeys.APPLICATION_PROPERTIES), List.of(), exists(ConfigKeys.APPLICATION_PROPERTIES), false));
    });

    config.routes.post(Paths.APPLICATION_CONFIG, ctx ->
    {
      String content = ctx.formParam("content");
      List<String> w = new ArrayList<>();
      boolean saved  = false;

      if (content != null)
      {
        w.addAll(validateApplication(parse(content)));
        writeFile(ConfigKeys.APPLICATION_PROPERTIES, content);
        saved = true;
        Log.i("[ConfigHandler] application.properties saved");
      }

      ctx.contentType(Page.CONTENT_TYPE);
      ctx.result(ConfigPage.renderEditor(
        LoginHandler.visitor(ctx), "Application", ConfigKeys.APPLICATION_PROPERTIES, Paths.APPLICATION_CONFIG, Paths.APPLICATION_CONFIG,
        content != null ? content : "", w, true, saved));
    });

    // ── keepass.properties ────────────────────────────────────────────────

    config.routes.get(Paths.KEEPASS_CONFIG, ctx ->
    {
      ctx.contentType(Page.CONTENT_TYPE);
      ctx.result(ConfigPage.renderEditor(
        LoginHandler.visitor(ctx), "KeePass", ConfigKeys.KEEPASS_PROPERTIES, Paths.KEEPASS_CONFIG, Paths.KEEPASS_CONFIG,
        readFile(ConfigKeys.KEEPASS_PROPERTIES), List.of(), exists(ConfigKeys.KEEPASS_PROPERTIES), false));
    });

    config.routes.post(Paths.KEEPASS_CONFIG, ctx ->
    {
      String content = ctx.formParam("content");
      List<String> w = new ArrayList<>();
      boolean saved  = false;

      if (content != null)
      {
        w.addAll(validateKeepass(parse(content)));
        writeFile(ConfigKeys.KEEPASS_PROPERTIES, content);
        saved = true;
        Log.i("[ConfigHandler] keepass.properties saved");
      }

      ctx.contentType(Page.CONTENT_TYPE);
      ctx.result(ConfigPage.renderEditor(
        LoginHandler.visitor(ctx), "KeePass", ConfigKeys.KEEPASS_PROPERTIES, Paths.KEEPASS_CONFIG, Paths.KEEPASS_CONFIG,
        content != null ? content : "", w, true, saved));
    });

    // ── smartcard.properties ──────────────────────────────────────────────

    config.routes.get(Paths.SMARTCARD_CONFIG, ctx ->
    {
      ctx.contentType(Page.CONTENT_TYPE);
      ctx.result(ConfigPage.renderEditor(
        LoginHandler.visitor(ctx), "SmartCard", ConfigKeys.SMARTCARD_PROPERTIES, Paths.SMARTCARD_CONFIG, Paths.SMARTCARD_CONFIG,
        readFile(ConfigKeys.SMARTCARD_PROPERTIES), List.of(), exists(ConfigKeys.SMARTCARD_PROPERTIES), false));
    });

    config.routes.post(Paths.SMARTCARD_CONFIG, ctx ->
    {
      String content = ctx.formParam("content");
      List<String> w = new ArrayList<>();
      boolean saved  = false;

      if (content != null)
      {
        w.addAll(validateSmartCard(parse(content)));
        writeFile(ConfigKeys.SMARTCARD_PROPERTIES, content);
        saved = true;
        Log.i("[ConfigHandler] smartcard.properties saved");
      }

      ctx.contentType(Page.CONTENT_TYPE);
      ctx.result(ConfigPage.renderEditor(
        LoginHandler.visitor(ctx), "SmartCard", ConfigKeys.SMARTCARD_PROPERTIES, Paths.SMARTCARD_CONFIG, Paths.SMARTCARD_CONFIG,
        content != null ? content : "", w, true, saved));
    });

    // ── mqtt.properties ───────────────────────────────────────────────────

    config.routes.get(Paths.MQTT_CONFIG, ctx ->
    {
      ctx.contentType(Page.CONTENT_TYPE);
      ctx.result(ConfigPage.renderEditor(
        LoginHandler.visitor(ctx), "MQTT", ConfigKeys.MQTT_PROPERTIES, Paths.MQTT_CONFIG, Paths.MQTT_CONFIG,
        readFile(ConfigKeys.MQTT_PROPERTIES), List.of(), exists(ConfigKeys.MQTT_PROPERTIES), false));
    });

    config.routes.post(Paths.MQTT_CONFIG, ctx ->
    {
      String content = ctx.formParam("content");
      List<String> w = new ArrayList<>();
      boolean saved  = false;

      if (content != null)
      {
        w.addAll(validateMqtt(parse(content)));
        writeFile(ConfigKeys.MQTT_PROPERTIES, content);
        saved = true;
        Log.i("[ConfigHandler] mqtt.properties saved");
      }

      ctx.contentType(Page.CONTENT_TYPE);
      ctx.result(ConfigPage.renderEditor(
        LoginHandler.visitor(ctx), "MQTT", ConfigKeys.MQTT_PROPERTIES, Paths.MQTT_CONFIG, Paths.MQTT_CONFIG,
        content != null ? content : "", w, true, saved));
    });
  }

  // ── File I/O ──────────────────────────────────────────────────────────────

  private static boolean exists(String filename)
  {
    return Files.exists(ConfigPathResolver.resolve(filename, ConfigHandler.class));
  }

  /** The file, or the defaults bundled in the JAR as long as it does not exist: these are the values in use then. */
  private String readFile(String filename)
  {
    Path path = ConfigPathResolver.resolve(filename, ConfigHandler.class);
    try
    {
      if (Files.exists(path)) return Files.readString(path);
      try (InputStream in = ConfigHandler.class.getResourceAsStream("/" + filename))
      {
        if (in != null) return new String(in.readAllBytes(), StandardCharsets.UTF_8);
      }
    }
    catch (Exception e) { Log.e("[ConfigHandler] Read failed: " + e.getMessage()); }
    return "";
  }

  private void writeFile(String filename, String content)
  {
    Path path = ConfigPathResolver.resolve(filename, ConfigHandler.class);
    try { Files.writeString(path, content); }
    catch (Exception e) { Log.e("[ConfigHandler] Write failed: " + e.getMessage()); }
  }

  // ── Parsing ───────────────────────────────────────────────────────────────

  private Properties parse(String content)
  {
    Properties p = new Properties();
    try { p.load(new StringReader(content)); }
    catch (Exception ignored) {}
    return p;
  }

  // ── Validation ────────────────────────────────────────────────────────────

  private static boolean isPlaceholder(Properties p, String key)
  {
    String value = p.getProperty(key, "");
    return PLACEHOLDERS.stream().anyMatch(value::contains);
  }

  private static boolean isMissing(Properties p, String key)
  {
    return p.getProperty(key, "").isBlank() || isPlaceholder(p, key);
  }

  private List<String> validateApplication(Properties p)
  {
    List<String> w = new ArrayList<>();

    String port = p.getProperty(ConfigKeys.SERVER_PORT, "").trim();
    if (!port.matches("\\d+") || Integer.parseInt(port) < 1 || Integer.parseInt(port) > MAX_PORT)
      w.add(ConfigKeys.SERVER_PORT + ": not a valid port number (1–65535)");

    String ips = p.getProperty(ConfigKeys.SERVER_ALLOWED_IPS, "").trim();
    if (ips.isBlank())
      w.add(ConfigKeys.SERVER_ALLOWED_IPS + ": no IPs configured — all requests will be rejected");

    String minT = p.getProperty(ConfigKeys.JETTY_MIN_THREADS, "").trim();
    String maxT = p.getProperty(ConfigKeys.JETTY_MAX_THREADS, "").trim();
    if (minT.matches("\\d+") && maxT.matches("\\d+") && Integer.parseInt(minT) > Integer.parseInt(maxT))
      w.add(ConfigKeys.JETTY_MIN_THREADS + " (" + minT + ") > jetty.maxThreads (" + maxT + ")");

    if (p.getProperty(ConfigKeys.ADMIN_TOKEN, "").trim().isEmpty() && !AdminSessionDao.hasAdminKey())
      w.add(ConfigKeys.ADMIN_TOKEN + ": not set — /admin/* routes are unprotected");

    String type = p.getProperty(ConfigKeys.DB_TYPE, DbType.SQLITE.value).trim();
    if (DbType.of(type) == null)
      w.add(ConfigKeys.DB_TYPE + ": unknown value \"" + type + "\", expected: sqlite. The service will not start with this value.");

    String rpId = p.getProperty(ConfigKeys.WEBAUTHN_RPID, "").trim();
    if (!rpId.isEmpty() && !rpId.matches(DOMAIN))
      w.add(ConfigKeys.WEBAUTHN_RPID + ": enter only the domain, without https://, port and path");
    String imp = p.getProperty(ConfigKeys.WEBAUTHN_IMPORT, "").trim();
    if (!imp.isEmpty() && !Files.exists(Path.of(imp)))
      w.add(ConfigKeys.WEBAUTHN_IMPORT + ": " + imp + " does not exist. The service will not start with this path unless the data has already been taken over.");

    String db = p.getProperty(ConfigKeys.DB_FILE, "").trim();
    if (!db.isEmpty() && !Path.of(db).isAbsolute())
      w.add(ConfigKeys.DB_FILE + ": enter an absolute path");
    else if (!db.isEmpty() && !Files.isDirectory(Path.of(db).getParent()))
      w.add(ConfigKeys.DB_FILE + ": the directory " + Path.of(db).getParent() + " does not exist. The service will not start with this path.");

    String caDir = p.getProperty(ConfigKeys.CA_DIRECTORY, "").trim();
    if (caDir.isBlank())
      w.add(ConfigKeys.CA_DIRECTORY + ": not configured");

    if (isMissing(p, ConfigKeys.PL_CORE_JWT))
      w.add(ConfigKeys.PL_CORE_JWT + ": not configured");

    String pubX = p.getProperty(ConfigKeys.PL_CORE_JWT_EC_PUB_X, "").trim();
    String pubY = p.getProperty(ConfigKeys.PL_CORE_JWT_EC_PUB_Y, "").trim();
    if (pubX.isBlank() || pubY.isBlank())
      w.add("pl.core.jwt.ec.pub.x/y: plp-core public key not configured");

    return w;
  }

  private List<String> validateKeepass(Properties p)
  {
    List<String> w = new ArrayList<>();

    if (isMissing(p, ConfigKeys.KEEPASS_FILE))
      w.add(ConfigKeys.KEEPASS_FILE + ": not configured");

    if (isMissing(p, ConfigKeys.KEEPASS_PASSWORD))
      w.add(ConfigKeys.KEEPASS_PASSWORD + ": not configured");

    String uuid = p.getProperty(ConfigKeys.SERVICE_UUID, "").trim();
    if (!uuid.matches(UUID_PATTERN))
      w.add(ConfigKeys.SERVICE_UUID + ": not a valid UUID");

    return w;
  }

  private List<String> validateSmartCard(Properties p)
  {
    List<String> w = new ArrayList<>();

    String caCert = p.getProperty(ConfigKeys.CA_CERT, "").trim();
    if (caCert.isBlank())
      w.add(ConfigKeys.CA_CERT + ": CA certificate path not configured");

    String caKey = p.getProperty(ConfigKeys.CA_KEY, "").trim();
    if (caKey.isBlank())
      w.add(ConfigKeys.CA_KEY + ": CA key path not configured");

    String domain = p.getProperty(ConfigKeys.CARD_DOMAIN, "").trim();
    if (domain.isBlank())
      w.add(ConfigKeys.CARD_DOMAIN + ": default domain not set — UPN pre-fill will be empty");

    String certType = p.getProperty(ConfigKeys.CARD_CERT_TYPE, "").trim().toLowerCase();
    if (!certType.equals("rsa") && !certType.equals("ecc"))
      w.add(ConfigKeys.CARD_CERT_TYPE + ": expected 'rsa' or 'ecc', got: \"" + certType + "\"");

    String bits = p.getProperty(ConfigKeys.CARD_CERT_BITS, "").trim();
    if (!bits.matches("\\d+"))
      w.add(ConfigKeys.CARD_CERT_BITS + ": must be a number (e.g. 256 for ECC, 2048 for RSA)");

    return w;
  }

  private List<String> validateMqtt(Properties p)
  {
    List<String> w = new ArrayList<>();

    String url = p.getProperty(ConfigKeys.BROKER_URL, "").trim();
    if (isMissing(p, ConfigKeys.BROKER_URL))
      w.add(ConfigKeys.BROKER_URL + ": not configured");

    // both empty: the broker is used without a login
    for (String key : List.of(ConfigKeys.AUTH_USERNAME, ConfigKeys.AUTH_PASSWORD))
      if (isPlaceholder(p, key)) w.add(key + ": not configured");

    String xpubl = p.getProperty(ConfigKeys.BES_ID_XPUBL, "").trim();
    String ypubl = p.getProperty(ConfigKeys.BES_ID_YPUBL, "").trim();
    String dpriv = p.getProperty(ConfigKeys.BES_ID_DPRIV, "").trim();

    if (!xpubl.matches(KEY_PATTERN))
      w.add(ConfigKeys.BES_ID_XPUBL + ": not a valid 64-character hex value");
    if (!ypubl.matches(KEY_PATTERN))
      w.add(ConfigKeys.BES_ID_YPUBL + ": not a valid 64-character hex value");
    if (!dpriv.matches(KEY_PATTERN))
      w.add(ConfigKeys.BES_ID_DPRIV + ": not a valid 64-character hex value");

    if (url.startsWith("ssl://"))
    {
      if (isMissing(p, ConfigKeys.TLS_CLIENT_CERT))
        w.add("SSL connection: tls.client.cert is missing");
      if (isMissing(p, ConfigKeys.TLS_CLIENT_KEY))
        w.add("SSL connection: tls.client.key is missing");
    }

    return w;
  }
}
