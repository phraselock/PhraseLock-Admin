package plp.handler;

import com.ipoxo.plcore.lib.Log;
import io.javalin.config.JavalinConfig;
import io.javalin.http.Context;
import io.javalin.http.Cookie;
import io.javalin.http.HandlerType;
import io.javalin.http.HttpStatus;
import io.javalin.http.SameSite;
import plp.config.AppConfig;
import plp.config.Paths;
import plp.lib.AdminSessionDao;
import plp.lib.UserStore;
import plp.ui.LoginPage;
import plp.ui.Page;
import plp.ui.Text;
import plp.ui.Visitor;
import plp.ui.WebAuthn;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Map;

/** Login to the admin UI: FIDO key of an administrator (see UserPage) or admin.token. Afterwards a session cookie is used. */
public class LoginHandler
{
  private static final String SESSION_COOKIE = "plp_admin_session";
  private static final String FIELD_TOKEN    = "token";

  /** Set by the web server in front of plp-admin, also if the browser has sent them itself. */
  private static final String HEADER_FORWARDED_FOR = "X-Forwarded-For";
  private static final String HEADER_CLIENT_VERIFY = "X-Client-Verify";
  private static final String CLIENT_VERIFIED      = "SUCCESS";

  public void registerRoutes(JavalinConfig config)
  {
    config.routes.get(Paths.LOGIN, ctx ->
    {
      // /admin/login?token=...: signs in, see also check
      if (isSignedIn(ctx) || isValidToken(ctx.queryParam(Paths.PARAM_TOKEN)) && startSession(ctx, null)) ctx.redirect(Paths.CONFIG);
      else                                                                                               page(ctx, false);
    });

    // ── Token ───────────────────────────────────────────────────────────────

    config.routes.post(Paths.LOGIN, ctx ->
    {
      if (isValidToken(ctx.formParam(FIELD_TOKEN)) && startSession(ctx, null))
      {
        ctx.redirect(Paths.CONFIG, HttpStatus.SEE_OTHER);
        return;
      }
      Log.i("[LoginHandler] Sign-in with a wrong token refused");
      ctx.status(HttpStatus.FORBIDDEN);
      page(ctx, true);
    });

    // ── FIDO key ────────────────────────────────────────────────────────────

    config.routes.post(Paths.LOGIN_OPTIONS, WebAuthn::adminLoginOptions);

    config.routes.post(Paths.LOGIN_VERIFY, ctx ->
    {
      String webAuthnUserId = WebAuthn.adminLoginVerify(ctx);
      if (webAuthnUserId == null) return;
      Integer id = AdminSessionDao.findAdminId(webAuthnUserId);
      if (id == null || !startSession(ctx, id))
      {
        Log.i("[LoginHandler] Sign-in refused, not an administrator");
        ctx.status(HttpStatus.FORBIDDEN).result(Text.LOGIN_NOT_ADMIN.of());
        return;
      }
      Log.i("[LoginHandler] Administrator signed in: id=" + id);
      ctx.json(Map.of("success", true));
    });

    config.routes.post(Paths.LOGOUT, ctx ->
    {
      AdminSessionDao.delete(ctx.cookie(SESSION_COOKIE));
      ctx.removeCookie(SESSION_COOKIE, Paths.ADMIN);
      ctx.redirect(Paths.LOGIN, HttpStatus.SEE_OTHER);
    });
  }

  // ── Check before every request to the admin UI ────────────────────────────

  /** Lets the request pass if it is signed in; otherwise the response is set and the request ends here. */
  public static void check(Context ctx)
  {
    String path = ctx.path();
    if (AppConfig.isClientCertificateRequired() && !isLocalOrWithCertificate(ctx))
    {
      ctx.status(HttpStatus.FORBIDDEN).result(Text.LOGIN_NEEDS_CERTIFICATE.of());
      ctx.skipRemainingHandlers();
      return;
    }
    if (path.equals(Paths.LOGIN) || path.equals(Paths.LOGIN_OPTIONS) || path.equals(Paths.LOGIN_VERIFY)) return;
    if (isSignedIn(ctx))
    {
      // the token is not needed in the address any more
      if (ctx.method() == HandlerType.GET && ctx.queryParam(Paths.PARAM_TOKEN) != null) end(ctx, path);
      return;
    }

    // /admin/config?token=...: signs in, then the same page without the token
    if (ctx.method() == HandlerType.GET && isValidToken(ctx.queryParam(Paths.PARAM_TOKEN)) && startSession(ctx, null))
    {
      end(ctx, path);
      return;
    }

    // script or image of a page whose session has expired
    String dest = ctx.header("Sec-Fetch-Dest");
    if (dest != null && !dest.equals("document"))
    {
      ctx.status(HttpStatus.UNAUTHORIZED).result(Text.LOGIN_EXPIRED.of());
      ctx.skipRemainingHandlers();
      return;
    }
    end(ctx, Paths.LOGIN);
  }

  private static void end(Context ctx, String location)
  {
    ctx.redirect(location, HttpStatus.SEE_OTHER);
    ctx.skipRemainingHandlers();
  }

  /** The web server has checked the client certificate of the browser. */
  public static boolean hasClientCertificate(Context ctx)
  {
    return CLIENT_VERIFIED.equals(ctx.header(HEADER_CLIENT_VERIFY));
  }

  /** Local: the request did not come through the web server but from this computer, for example through an SSH tunnel. */
  public static boolean isLocalOrWithCertificate(Context ctx)
  {
    return ctx.header(HEADER_FORWARDED_FOR) == null || hasClientCertificate(ctx);
  }

  /**
   * Without a token and without an administrator's key there is nothing to sign in with: the admin UI is open, but only on this
   * computer and with a client certificate, never for everybody on the internet.
   */
  public static boolean isLoginRequired()
  {
    return !AppConfig.adminToken().isEmpty() || AdminSessionDao.hasAdminKey();
  }

  private static boolean isSignedIn(Context ctx)
  {
    if (!isLoginRequired()) return isLocalOrWithCertificate(ctx);
    AdminSessionDao.Session session = AdminSessionDao.find(ctx.cookie(SESSION_COOKIE));
    return session != null && (session.userId() != null || isTokenAllowed());
  }

  /** For the pages: who is signed in. */
  public static Visitor visitor(Context ctx)
  {
    AdminSessionDao.Session session = isLoginRequired() ? AdminSessionDao.find(ctx.cookie(SESSION_COOKIE)) : null;
    UserStore.User user = session != null && session.userId() != null ? UserStore.getInstance().findById(session.userId()) : null;
    return new Visitor(user, session != null && session.userId() == null, scheme(ctx) + "://" + ctx.host());
  }

  // ── Helpers ───────────────────────────────────────────────────────────────

  /** admin.login.token=false counts only if somebody can sign in with a FIDO key. */
  private static boolean isTokenAllowed()
  {
    String token = AppConfig.adminToken();
    if (token.isEmpty() || token.startsWith("<")) return false;   // "<your login token>" in the bundled file is known to everybody
    return AppConfig.isTokenLoginEnabled() || !AdminSessionDao.hasAdminKey();
  }

  private static boolean isValidToken(String token)
  {
    return token != null && isTokenAllowed()
      && MessageDigest.isEqual(token.trim().getBytes(StandardCharsets.UTF_8), AppConfig.adminToken().getBytes(StandardCharsets.UTF_8));
  }

  private static boolean startSession(Context ctx, Integer userId)
  {
    String sessionId = AdminSessionDao.create(userId);
    if (sessionId == null) return false;
    Cookie cookie = new Cookie(SESSION_COOKIE, sessionId);
    cookie.setPath(Paths.ADMIN);
    cookie.setMaxAge(AdminSessionDao.SESSION_MAX_AGE_S);
    cookie.setHttpOnly(true);
    cookie.setSecure("https".equals(scheme(ctx)));
    cookie.setSameSite(SameSite.LAX);   // not sent with a POST from another site
    ctx.cookie(cookie);
    return true;
  }

  private static String scheme(Context ctx)
  {
    String forwarded = ctx.header("X-Forwarded-Proto");
    return forwarded != null ? forwarded : ctx.scheme();
  }

  private static void page(Context ctx, boolean wrongToken)
  {
    ctx.contentType(Page.CONTENT_TYPE);
    ctx.result(LoginPage.render(AdminSessionDao.hasAdminKey(), isTokenAllowed(), wrongToken));
  }
}
