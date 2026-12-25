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
import plp.handler.ConfigHandler;
import plp.handler.FidoHandler;
import plp.handler.KeePassHandler;
import plp.handler.SmartCardHandler;
import plp.handler.UserHandler;
import plp.handler.WebAuthnHandler;

/**
 * Starts a single Javalin instance that serves the PLP API (port 7070),
 * the admin UI (/admin/*) and the FIDO2 login (/webauthn/*).
 */
public class Application
{
  private static final int JETTY_IDLE_TIMEOUT_MS = 60_000;

  private static Javalin web;

  public static void start()
  {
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

        if (ctx.path().startsWith(Paths.ADMIN + "/") && !ctx.path().startsWith(Paths.IMG + "/")
          && !ctx.path().startsWith(Paths.CSS + "/"))
        {
          String token = AppConfig.adminToken();
          if (token.isEmpty() || token.equals(ctx.queryParam(Paths.PARAM_TOKEN))) return;

          ctx.status(HttpStatus.FORBIDDEN).result("Admin token required");
          ctx.skipRemainingHandlers();
        }
      });

      // ── API routes (from plp-custom) ──────────────────────────────────────
      config.routes.get("/", ctx -> ctx.result("plp-admin is running"));
      new PLPHandler(certIssuer).registerRoutes(config);

      // ── Admin UI routes (from plp-backend) ────────────────────────────────
      new UserHandler().registerRoutes(config);
      new KeePassHandler().registerRoutes(config);
      new SmartCardHandler().registerRoutes(config);
      new FidoHandler().registerRoutes(config);
      new ConfigHandler().registerRoutes(config);

      // ── FIDO2 login ───────────────────────────────────────────────────────
      if (AppConfig.isWebAuthnEnabled()) new WebAuthnHandler().registerRoutes(config);
    });

    web.start(AppConfig.port());
    Log.i("[Application] Started on port " + AppConfig.port());
  }

  public static void stop()
  {
    if (web != null) web.stop();
  }
}
