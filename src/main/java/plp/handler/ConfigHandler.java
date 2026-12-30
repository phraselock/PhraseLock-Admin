package plp.handler;

import com.ipoxo.plcore.lib.Log;
import io.javalin.config.JavalinConfig;
import plp.config.AppConfig;
import plp.config.ConfigKeys;
import plp.config.DbType;
import plp.config.Paths;
import plp.lib.ConfigPathResolver;
import plp.lib.AdminSessionDao;
import plp.service.CoreLicence;
import plp.service.Setup;
import plp.ui.ConfigPage;
import plp.ui.Page;
import plp.ui.Text;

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
      ctx.result(ConfigPage.renderHub(LoginHandler.visitor(ctx), CoreLicence.current(), Setup.current().open()));
    });

    // ── application.properties ────────────────────────────────────────────

    config.routes.get(Paths.APPLICATION_CONFIG, ctx ->
    {
      ctx.contentType(Page.CONTENT_TYPE);
      ctx.result(ConfigPage.renderEditor(
        LoginHandler.visitor(ctx), Text.APPLICATION.of(), ConfigKeys.APPLICATION_PROPERTIES, Paths.APPLICATION_CONFIG, Paths.APPLICATION_CONFIG,
        readFile(ConfigKeys.APPLICATION_PROPERTIES), List.of(), exists(ConfigKeys.APPLICATION_PROPERTIES), false));
    });

    config.routes.post(Paths.APPLICATION_CONFIG, ctx ->
    {
      String content = ctx.formParam("content");
      List<String> w = new ArrayList<>();
      boolean saved  = false;

      if (content != null && AppConfig.isClientCertificateRequired(parse(content)) && !LoginHandler.isLocalOrWithCertificate(ctx))
      {
        // nobody without a certificate could take it back in the browser
        w.add(Text.CONFIG_NO_CERTIFICATE.of(ConfigKeys.ADMIN_CLIENT_CERTIFICATE));
      }
      else if (content != null)
      {
        w.addAll(validateApplication(parse(content)));
        writeFile(ConfigKeys.APPLICATION_PROPERTIES, content);
        saved = true;
        Log.i("[ConfigHandler] application.properties saved");
      }

      ctx.contentType(Page.CONTENT_TYPE);
      ctx.result(ConfigPage.renderEditor(
        LoginHandler.visitor(ctx), Text.APPLICATION.of(), ConfigKeys.APPLICATION_PROPERTIES, Paths.APPLICATION_CONFIG, Paths.APPLICATION_CONFIG,
        content != null ? content : "", w, true, saved));
    });

    // ── keepass.properties ────────────────────────────────────────────────

    config.routes.get(Paths.KEEPASS_CONFIG, ctx ->
    {
      ctx.contentType(Page.CONTENT_TYPE);
      ctx.result(ConfigPage.renderEditor(
        LoginHandler.visitor(ctx), Text.KEEPASS.of(), ConfigKeys.KEEPASS_PROPERTIES, Paths.KEEPASS_CONFIG, Paths.KEEPASS_CONFIG,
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
        LoginHandler.visitor(ctx), Text.KEEPASS.of(), ConfigKeys.KEEPASS_PROPERTIES, Paths.KEEPASS_CONFIG, Paths.KEEPASS_CONFIG,
        content != null ? content : "", w, true, saved));
    });

    // ── smartcard.properties ──────────────────────────────────────────────

    config.routes.get(Paths.SMARTCARD_CONFIG, ctx ->
    {
      ctx.contentType(Page.CONTENT_TYPE);
      ctx.result(ConfigPage.renderEditor(
        LoginHandler.visitor(ctx), Text.SMARTCARD.of(), ConfigKeys.SMARTCARD_PROPERTIES, Paths.SMARTCARD_CONFIG, Paths.SMARTCARD_CONFIG,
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
        LoginHandler.visitor(ctx), Text.SMARTCARD.of(), ConfigKeys.SMARTCARD_PROPERTIES, Paths.SMARTCARD_CONFIG, Paths.SMARTCARD_CONFIG,
        content != null ? content : "", w, true, saved));
    });

    // ── mqtt.properties ───────────────────────────────────────────────────

    config.routes.get(Paths.MQTT_CONFIG, ctx ->
    {
      ctx.contentType(Page.CONTENT_TYPE);
      ctx.result(ConfigPage.renderEditor(
        LoginHandler.visitor(ctx), Text.MQTT.of(), ConfigKeys.MQTT_PROPERTIES, Paths.MQTT_CONFIG, Paths.MQTT_CONFIG,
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
        LoginHandler.visitor(ctx), Text.MQTT.of(), ConfigKeys.MQTT_PROPERTIES, Paths.MQTT_CONFIG, Paths.MQTT_CONFIG,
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
      w.add(Text.CONFIG_PORT.of(ConfigKeys.SERVER_PORT, String.valueOf(MAX_PORT)));

    String ips = p.getProperty(ConfigKeys.SERVER_ALLOWED_IPS, "").trim();
    if (ips.isBlank())
      w.add(Text.CONFIG_NO_IPS.of(ConfigKeys.SERVER_ALLOWED_IPS));

    String minT = p.getProperty(ConfigKeys.JETTY_MIN_THREADS, "").trim();
    String maxT = p.getProperty(ConfigKeys.JETTY_MAX_THREADS, "").trim();
    if (minT.matches("\\d+") && maxT.matches("\\d+") && Integer.parseInt(minT) > Integer.parseInt(maxT))
      w.add(Text.CONFIG_THREADS.of(ConfigKeys.JETTY_MIN_THREADS, minT, ConfigKeys.JETTY_MAX_THREADS, maxT));

    if (p.getProperty(ConfigKeys.ADMIN_TOKEN, "").trim().isEmpty() && !AdminSessionDao.hasAdminKey())
      w.add(Text.CONFIG_NO_TOKEN.of(ConfigKeys.ADMIN_TOKEN));

    String language = p.getProperty(ConfigKeys.UI_LANGUAGE, ConfigKeys.DEFAULT_UI_LANGUAGE).trim();
    if (!Text.isAvailable(language))
      w.add(Text.CONFIG_LANGUAGE.of(ConfigKeys.UI_LANGUAGE, Text.file(language)));

    String type = p.getProperty(ConfigKeys.DB_TYPE, DbType.SQLITE.value).trim();
    if (DbType.of(type) == null)
      w.add(Text.CONFIG_DB_TYPE.of(ConfigKeys.DB_TYPE, type));

    String rpId = p.getProperty(ConfigKeys.WEBAUTHN_RPID, "").trim();
    if (!rpId.isEmpty() && !rpId.matches(DOMAIN))
      w.add(Text.CONFIG_DOMAIN.of(ConfigKeys.WEBAUTHN_RPID));

    String db = p.getProperty(ConfigKeys.DB_FILE, "").trim();
    if (!db.isEmpty() && !Path.of(db).isAbsolute())
      w.add(Text.CONFIG_DB_PATH.of(ConfigKeys.DB_FILE));
    else if (!db.isEmpty() && !Files.isDirectory(Path.of(db).getParent()))
      w.add(Text.CONFIG_DB_DIRECTORY.of(ConfigKeys.DB_FILE, Path.of(db).getParent()));

    String caDir = p.getProperty(ConfigKeys.CA_DIRECTORY, "").trim();
    if (caDir.isBlank())
      w.add(Text.CONFIG_MISSING.of(ConfigKeys.CA_DIRECTORY));

    if (isMissing(p, ConfigKeys.PL_CORE_JWT))
      w.add(Text.CONFIG_MISSING.of(ConfigKeys.PL_CORE_JWT));

    String pubX = p.getProperty(ConfigKeys.PL_CORE_JWT_EC_PUB_X, "").trim();
    String pubY = p.getProperty(ConfigKeys.PL_CORE_JWT_EC_PUB_Y, "").trim();
    if (pubX.isBlank() || pubY.isBlank())
      w.add(Text.CONFIG_CORE_KEY.of(ConfigKeys.PL_CORE_JWT_EC_PUB_X + "/y"));

    return w;
  }

  private List<String> validateKeepass(Properties p)
  {
    List<String> w = new ArrayList<>();

    if (isMissing(p, ConfigKeys.KEEPASS_FILE))
      w.add(Text.CONFIG_MISSING.of(ConfigKeys.KEEPASS_FILE));

    if (isMissing(p, ConfigKeys.KEEPASS_PASSWORD))
      w.add(Text.CONFIG_MISSING.of(ConfigKeys.KEEPASS_PASSWORD));

    String uuid = p.getProperty(ConfigKeys.SERVICE_UUID, "").trim();
    if (!uuid.matches(UUID_PATTERN))
      w.add(Text.CONFIG_UUID.of(ConfigKeys.SERVICE_UUID));

    return w;
  }

  private List<String> validateSmartCard(Properties p)
  {
    List<String> w = new ArrayList<>();

    String caCert = p.getProperty(ConfigKeys.CA_CERT, "").trim();
    if (caCert.isBlank())
      w.add(Text.CONFIG_CA_CERT.of(ConfigKeys.CA_CERT));

    String caKey = p.getProperty(ConfigKeys.CA_KEY, "").trim();
    if (caKey.isBlank())
      w.add(Text.CONFIG_CA_KEY.of(ConfigKeys.CA_KEY));

    String domain = p.getProperty(ConfigKeys.CARD_DOMAIN, "").trim();
    if (domain.isBlank())
      w.add(Text.CONFIG_CARD_DOMAIN.of(ConfigKeys.CARD_DOMAIN));

    String certType = p.getProperty(ConfigKeys.CARD_CERT_TYPE, "").trim().toLowerCase();
    if (!certType.equals("rsa") && !certType.equals("ecc"))
      w.add(Text.CONFIG_CERT_TYPE.of(ConfigKeys.CARD_CERT_TYPE, certType));

    String bits = p.getProperty(ConfigKeys.CARD_CERT_BITS, "").trim();
    if (!bits.matches("\\d+"))
      w.add(Text.CONFIG_CERT_BITS.of(ConfigKeys.CARD_CERT_BITS));

    return w;
  }

  private List<String> validateMqtt(Properties p)
  {
    List<String> w = new ArrayList<>();

    String url = p.getProperty(ConfigKeys.BROKER_URL, "").trim();
    if (isMissing(p, ConfigKeys.BROKER_URL))
      w.add(Text.CONFIG_MISSING.of(ConfigKeys.BROKER_URL));

    // both empty: the broker is used without a login
    for (String key : List.of(ConfigKeys.AUTH_USERNAME, ConfigKeys.AUTH_PASSWORD))
      if (isPlaceholder(p, key)) w.add(Text.CONFIG_MISSING.of(key));

    String xpubl = p.getProperty(ConfigKeys.BES_ID_XPUBL, "").trim();
    String ypubl = p.getProperty(ConfigKeys.BES_ID_YPUBL, "").trim();
    String dpriv = p.getProperty(ConfigKeys.BES_ID_DPRIV, "").trim();

    if (!xpubl.matches(KEY_PATTERN))
      w.add(Text.CONFIG_HEX_KEY.of(ConfigKeys.BES_ID_XPUBL));
    if (!ypubl.matches(KEY_PATTERN))
      w.add(Text.CONFIG_HEX_KEY.of(ConfigKeys.BES_ID_YPUBL));
    if (!dpriv.matches(KEY_PATTERN))
      w.add(Text.CONFIG_HEX_KEY.of(ConfigKeys.BES_ID_DPRIV));

    if (url.startsWith("ssl://"))
    {
      if (isMissing(p, ConfigKeys.TLS_CLIENT_CERT))
        w.add(Text.CONFIG_TLS.of(ConfigKeys.TLS_CLIENT_CERT));
      if (isMissing(p, ConfigKeys.TLS_CLIENT_KEY))
        w.add(Text.CONFIG_TLS.of(ConfigKeys.TLS_CLIENT_KEY));
    }

    return w;
  }
}
