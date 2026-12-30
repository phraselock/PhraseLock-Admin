package plp.handler;

import com.ipoxo.plcore.lib.Log;
import io.javalin.config.JavalinConfig;
import io.javalin.http.HttpStatus;
import plp.config.Paths;
import plp.service.Setup;
import plp.ui.Page;
import plp.ui.SetupPage;

import java.nio.file.Files;
import java.nio.file.Path;

/** What is still to be done after the installation, the .p12 of the installation and the restart of plp-admin. */
public class SetupHandler
{
  public void registerRoutes(JavalinConfig config)
  {
    config.routes.get(Paths.SETUP, ctx ->
    {
      ctx.contentType(Page.CONTENT_TYPE);
      ctx.result(SetupPage.render(LoginHandler.visitor(ctx), Setup.current(), LoginHandler.hasClientCertificate(ctx),
        ctx.queryParam(Paths.PARAM_DONE) != null));
    });

    config.routes.get(Paths.SETUP_P12, ctx ->
    {
      Path file = Setup.p12();
      if (file == null)
      {
        ctx.status(HttpStatus.NOT_FOUND);
        return;
      }
      Log.i("[SetupHandler] Client certificate of the installation downloaded: " + file.getFileName());
      CertificateHandler.sendP12(ctx, file.getFileName().toString(), Files.readAllBytes(file));
    });

    config.routes.post(Paths.SETUP_RESTART, ctx ->
    {
      if (!Setup.canRestart())
      {
        ctx.redirect(Paths.SETUP, HttpStatus.SEE_OTHER);
        return;
      }
      ctx.contentType(Page.CONTENT_TYPE);
      ctx.result(SetupPage.renderRestarting(LoginHandler.visitor(ctx)));
      Setup.restart();
    });
  }
}
