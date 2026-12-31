package plp.admin;

import com.ipoxo.plcore.lib.Log;
import io.javalin.Javalin;
import io.javalin.http.HttpStatus;
import org.eclipse.jetty.util.thread.QueuedThreadPool;
import plp.api.PLPHandler;
import plp.config.AppConfig;
import plp.config.Paths;
import plp.crypto.ClientCert;
import plp.crypto.IClientCertIssuer;
import plp.handler.AuthorityHandler;
import plp.handler.CertificateHandler;
import plp.handler.ConfigHandler;
import plp.handler.DatabaseHandler;
import plp.handler.DeviceHandler;
import plp.handler.FidoHandler;
import plp.handler.KeePassHandler;
import plp.handler.KeyEncryptionHandler;
import plp.handler.LicenceHandler;
import plp.handler.LoginHandler;
import plp.handler.SetupHandler;
import plp.handler.SmartCardHandler;
import plp.handler.UserHandler;
import plp.handler.WebAuthnHandler;
import plp.ui.Text;

/**
 * Starts a single Javalin instance that serves the PLP API (port 7070),
 * the admin UI (/admin/*) and the FIDO2 login (/webauthn/*).
 */
public class Application
{
  private static final int JETTY_IDLE_TIMEOUT_MS = 60_000;

  /** The browser runs only the scripts in resources/public/js, none that is written into a page. */
  private static final String ADMIN_SCRIPT_POLICY = "script-src 'self'; object-src 'none'; base-uri 'none'";

  private static Javalin web;

  public static void start()
  {
    Text.load(AppConfig.uiLanguage());

    var threadPool = new QueuedThreadPool(
      AppConfig.jettyMaxThreads(),
      AppConfig.jettyMinThreads(),
      JETTY_IDLE_TIMEOUT_MS);
    threadPool.setName("jetty");

    IClientCertIssuer certIssuer = new ClientCert(AppConfig.caDirectory());

    web = Javalin.create(config ->
    {
      config.jetty.threadPool = threadPool;

      config.staticFiles.add(sf ->
      {
        sf.hostedPath = Paths.IMG;
        sf.directory  = "/public/img";
      });
      config.staticFiles.add(sf ->
      {
        sf.hostedPath = Paths.CSS;
        sf.directory  = "/public/css";
      });
      config.staticFiles.add(sf ->
      {
        sf.hostedPath = Paths.JS;
        sf.directory  = "/public/js";
      });
      if (AppConfig.isWebAuthnEnabled())
      {
        config.staticFiles.add(sf ->
        {
          sf.hostedPath = Paths.WEBAUTHN;
          sf.directory  = "/public/webauthn";
        });
      }

      config.routes.before(ctx ->
      {
        if (!AppConfig.allowedIps().contains(ctx.ip()))
        {
          ctx.status(HttpStatus.FORBIDDEN).result("Forbidden");
          ctx.skipRemainingHandlers();
          return;
        }

        if (ctx.path().startsWith(Paths.ADMIN + "/")) ctx.header("Content-Security-Policy", ADMIN_SCRIPT_POLICY);

        if (ctx.path().startsWith(Paths.ADMIN + "/") && !ctx.path().startsWith(Paths.IMG + "/")
          && !ctx.path().startsWith(Paths.CSS + "/") && !ctx.path().startsWith(Paths.JS + "/"))
        {
          LoginHandler.check(ctx);
        }
      });

      // ── API routes (from plp-custom) ──────────────────────────────────────
      config.routes.get("/", ctx -> ctx.result("plp-admin is running"));
      new PLPHandler(certIssuer).registerRoutes(config);

      // ── Admin UI routes (from plp-backend) ────────────────────────────────
      new LoginHandler().registerRoutes(config);
      new UserHandler().registerRoutes(config);
      new KeePassHandler().registerRoutes(config);
      new SmartCardHandler().registerRoutes(config);
      new FidoHandler().registerRoutes(config);
      new AuthorityHandler().registerRoutes(config);
      new CertificateHandler().registerRoutes(config);
      new DeviceHandler().registerRoutes(config);
      new KeyEncryptionHandler().registerRoutes(config);
      new DatabaseHandler().registerRoutes(config);
      new ConfigHandler().registerRoutes(config);
      new LicenceHandler().registerRoutes(config);
      new SetupHandler().registerRoutes(config);

      // ── FIDO2 login ───────────────────────────────────────────────────────
      if (AppConfig.isWebAuthnEnabled()) new WebAuthnHandler().registerRoutes(config);
    });

    // creates the list if it does not exist yet: Mosquitto does not start without it
    DeviceHandler.updateCrl();

    String host = AppConfig.host();
    if (host == null) web.start(AppConfig.port());
    else              web.start(host, AppConfig.port());
    Log.i("[Application] Started on port " + AppConfig.port() + (host == null ? ", all addresses" : ", only " + host));
  }

  public static void stop()
  {
    if (web != null) web.stop();
  }
}
