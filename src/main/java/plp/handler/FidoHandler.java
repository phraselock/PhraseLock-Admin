package plp.handler;

import com.ipoxo.plcore.lib.Log;
import io.javalin.config.JavalinConfig;
import io.javalin.http.Context;
import plp.config.Paths;
import plp.lib.CredentialDao;
import plp.lib.PendingUserDao;
import plp.ui.ErrorCode;
import plp.ui.FidoPage;
import plp.ui.Page;

/** Admin UI of the FIDO keys and registration codes. */
public class FidoHandler
{
  private static final String PAGE = Paths.FIDO;

  public void registerRoutes(JavalinConfig config)
  {
    config.routes.get(PAGE, ctx ->
    {
      PendingUserDao.PendingUser u = PendingUserDao.findById(UserHandler.intParam(ctx.queryParam(Paths.PARAM_SELECT)));
      String search = UserHandler.searchParam(ctx, Paths.PARAM_SEARCH);
      ctx.contentType(Page.CONTENT_TYPE);
      ctx.result(u != null
        ? FidoPage.renderUser(LoginHandler.visitor(ctx), u, CredentialDao.findByUserId(u.userId()))
        : FidoPage.renderUsers(LoginHandler.visitor(ctx), PendingUserDao.search(search), search, ctx.queryParam(Paths.PARAM_ERROR)));
    });

    // ── Registration codes ──────────────────────────────────────────────────

    config.routes.post(Paths.FIDO_NEW_CODE, ctx ->
    {
      int id = UserHandler.intParam(ctx.formParam("id"));
      boolean ok = PendingUserDao.newToken(id);
      Log.i("[FidoHandler] " + (ok ? "New registration code: id=" : "NO new registration code: id=") + id);
      back(ctx, id, ok ? null : ErrorCode.FAILED);
    });

    config.routes.post(Paths.FIDO_DELETE_CODE, ctx ->
    {
      int id = UserHandler.intParam(ctx.formParam("id"));
      PendingUserDao.deleteToken(id);
      Log.i("[FidoHandler] Registration code deleted: id=" + id);
      back(ctx, id, null);
    });

    // ── Keys of a user ──────────────────────────────────────────────────────

    config.routes.post(Paths.FIDO_KEY_RENAME, ctx ->
    {
      int    id          = UserHandler.intParam(ctx.formParam("id"));
      String displayName = ctx.formParam("displayName");
      CredentialDao.updateDisplayName(id, displayName != null ? displayName : "");
      Log.i("[FidoHandler] Display name updated: credential id=" + id);
      UserHandler.redirect(ctx, PAGE, UserHandler.intParam(ctx.formParam("user")), null);
    });

    config.routes.post(Paths.FIDO_KEY_DELETE, ctx ->
    {
      int id = UserHandler.intParam(ctx.formParam("id"));
      CredentialDao.deleteById(id);
      Log.i("[FidoHandler] Credential deleted: id=" + id);
      UserHandler.redirect(ctx, PAGE, UserHandler.intParam(ctx.formParam("user")), null);
    });
  }

  /** Back to the page with the button: the user (UserPage) or the list. */
  private static void back(Context ctx, int id, ErrorCode error)
  {
    if (FidoPage.BACK_USER.equals(ctx.formParam("back"))) UserHandler.redirect(ctx, Paths.USER, id, error);
    else                                      UserHandler.redirect(ctx, PAGE, 0, error);
  }
}
