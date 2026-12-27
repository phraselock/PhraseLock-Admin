package plp.handler;

import io.javalin.config.JavalinConfig;
import plp.config.Paths;
import plp.ui.Page;
import plp.ui.PublicPage;
import plp.ui.WebAuthn;

/**
 * Registers the FIDO2 protocol endpoints. They are public (no admin token, no client certificate), like the pages
 * register.html, login.html and dashboard.html in resources/public/webauthn. The admin UI is not reachable below this path.
 */
public class WebAuthnHandler
{
  public void registerRoutes(JavalinConfig config)
  {
    for (String file : PublicPage.FILES)
    {
      config.routes.get(Paths.WEBAUTHN + "/" + file, ctx ->
      {
        ctx.contentType(Page.CONTENT_TYPE);
        ctx.header("Cache-Control", "no-cache");
        ctx.result(PublicPage.render(file));
      });
    }

    config.routes.get(Paths.WEBAUTHN_DOMAIN, WebAuthn::domain);

    config.routes.post(Paths.WEBAUTHN_REGISTER_START,  ctx ->
    {
      ctx.contentType("application/json; charset=UTF-8");
      WebAuthn.registerStart(ctx);
    });

    config.routes.post(Paths.WEBAUTHN_REGISTER_FINISH, ctx ->
    {
      ctx.contentType("application/json; charset=UTF-8");
      WebAuthn.registerFinish(ctx);
    });

    config.routes.post(Paths.WEBAUTHN_LOGIN_OPTIONS,   ctx ->
    {
      ctx.contentType("application/json; charset=UTF-8");
      WebAuthn.loginOptions(ctx);
    });

    config.routes.post(Paths.WEBAUTHN_LOGIN_VERIFY,    ctx ->
    {
      ctx.contentType("application/json; charset=UTF-8");
      WebAuthn.loginVerify(ctx);
    });

    config.routes.get(Paths.WEBAUTHN_SESSION, ctx ->
    {
      ctx.contentType("application/json; charset=UTF-8");
      WebAuthn.getSession(ctx);
    });

    config.routes.post(Paths.WEBAUTHN_LOGOUT, ctx ->
    {
      WebAuthn.logout(ctx);
    });
  }
}
