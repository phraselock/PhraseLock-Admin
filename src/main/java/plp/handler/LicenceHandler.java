package plp.handler;

import io.javalin.config.JavalinConfig;
import io.javalin.http.Context;
import plp.config.Paths;
import plp.service.CoreLicence;
import plp.ui.LicencePage;
import plp.ui.Page;
import plp.ui.Visitor;

import java.net.URI;

public class LicenceHandler
{
  public void registerRoutes(JavalinConfig config)
  {
    config.routes.get(Paths.LICENCE, ctx ->
    {
      Visitor visitor = LoginHandler.visitor(ctx);
      String  email   = visitor.user() == null ? "" : visitor.user().email();
      ctx.contentType(Page.CONTENT_TYPE);
      ctx.result(LicencePage.render(visitor, CoreLicence.current(), "", email, host(visitor), null, null));
    });

    config.routes.post(Paths.LICENCE_REQUEST, ctx ->
    {
      String organisation = param(ctx, "organisation");
      String email        = param(ctx, "email");
      String domain       = param(ctx, "domain");
      CoreLicence.Result result = CoreLicence.request(organisation, email, domain);
      ctx.contentType(Page.CONTENT_TYPE);
      ctx.result(LicencePage.render(LoginHandler.visitor(ctx), CoreLicence.current(), organisation, email, domain, result.token(), result.error()));
    });
  }

  /** Domain in the address of the page, a suggestion for the form. */
  private static String host(Visitor visitor)
  {
    try
    {
      String host = URI.create(visitor.origin()).getHost();
      return host == null ? "" : host;
    }
    catch (IllegalArgumentException e) { return ""; }
  }

  private static String param(Context ctx, String name)
  {
    String value = ctx.formParam(name);
    return value == null ? "" : value.trim();
  }
}
