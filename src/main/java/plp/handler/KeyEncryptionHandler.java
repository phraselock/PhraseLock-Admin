package plp.handler;

import com.ipoxo.plcore.lib.Log;
import io.javalin.config.JavalinConfig;
import io.javalin.http.Context;
import io.javalin.http.HttpStatus;
import plp.config.Paths;
import plp.lib.DBFactory;
import plp.lib.KeyProtection;
import plp.ui.ErrorCode;
import plp.ui.KeyEncryptionPage;
import plp.ui.Page;

/** Password for the private keys in the database: set, enter after a start, forget, change, or give up. */
public class KeyEncryptionHandler
{
  private interface Action
  {
    /** Returns null if it worked. */
    ErrorCode run(KeyProtection protection) throws Exception;
  }

  public void registerRoutes(JavalinConfig config)
  {
    config.routes.get(Paths.KEY_ENCRYPTION, ctx ->
    {
      KeyProtection protection = KeyProtection.getInstance();
      ctx.contentType(Page.CONTENT_TYPE);
      ctx.result(KeyEncryptionPage.render(LoginHandler.visitor(ctx), protection.state(), DBFactory.getInstance().countCertKeys(),
        protection.changedAt(), ErrorCode.of(ctx.queryParam(Paths.PARAM_ERROR))));
    });

    config.routes.post(Paths.KEY_ENCRYPTION_SET, ctx -> run(ctx, "Private keys encrypted", protection ->
    {
      ErrorCode error = checkNew(ctx);
      if (error != null) return error;
      protection.encrypt(param(ctx, "next"));
      return protection.removePrevious() ? null : ErrorCode.KEYS_REMAIN;
    }));

    config.routes.post(Paths.KEY_ENCRYPTION_UNLOCK, ctx -> run(ctx, "Private keys unlocked", protection ->
      protection.unlock(param(ctx, "current")) ? null : ErrorCode.PASSWORD_WRONG));

    config.routes.post(Paths.KEY_ENCRYPTION_FORGET, ctx -> run(ctx, "Password forgotten, private keys locked", protection ->
    {
      protection.lock();
      return null;
    }));

    config.routes.post(Paths.KEY_ENCRYPTION_CHANGE, ctx -> run(ctx, "Password changed, private keys encrypted again", protection ->
    {
      ErrorCode error = checkNew(ctx);
      if (error != null) return error;
      if (!protection.change(param(ctx, "current"), param(ctx, "next"))) return ErrorCode.PASSWORD_WRONG;
      return protection.removePrevious() ? null : ErrorCode.KEYS_REMAIN;
    }));

    config.routes.post(Paths.KEY_ENCRYPTION_RESET, ctx -> run(ctx, "Private keys and their encryption deleted", protection ->
    {
      protection.reset();
      return protection.removePrevious() ? null : ErrorCode.KEYS_REMAIN;
    }));
  }

  private static void run(Context ctx, String done, Action action)
  {
    ErrorCode error;
    try { error = action.run(KeyProtection.getInstance()); }
    catch (Exception e)
    {
      Log.e("[KeyEncryptionHandler] " + ctx.path() + ": " + e.getMessage());
      error = ErrorCode.FAILED;
    }
    Log.i("[KeyEncryptionHandler] " + (error == null ? done : ctx.path() + ": " + error.code));
    ctx.redirect(Paths.KEY_ENCRYPTION + (error == null ? "" : "?" + Paths.PARAM_ERROR + "=" + error.code), HttpStatus.SEE_OTHER);
  }

  private static ErrorCode checkNew(Context ctx)
  {
    String next = param(ctx, "next");
    if (next.length() < KeyProtection.MIN_PASSWORD_LENGTH) return ErrorCode.PASSWORD_SHORT;
    return next.equals(param(ctx, "repeat")) ? null : ErrorCode.PASSWORDS_DIFFER;
  }

  private static String param(Context ctx, String name)
  {
    String value = ctx.formParam(name);
    return value == null ? "" : value;
  }
}
