package plp.handler;

import com.ipoxo.plcore.lib.Log;
import io.javalin.config.JavalinConfig;
import io.javalin.http.Context;
import plp.config.Paths;
import plp.crypto.RevocationList;
import plp.lib.BrokerRestart;
import plp.lib.DeviceCertStore;
import plp.lib.DeviceStore;
import plp.ui.DevicePage;
import plp.ui.ErrorCode;
import plp.ui.Page;

import java.util.List;
import java.util.Properties;

public class DeviceHandler
{
  private static final String PAGE = Paths.DEVICE;

  public void registerRoutes(JavalinConfig config)
  {
    config.routes.get(PAGE, ctx ->
    {
      ctx.contentType(Page.CONTENT_TYPE);
      DeviceStore.Device selected = DeviceStore.getInstance().findById(UserHandler.intParam(ctx.queryParam(Paths.PARAM_SELECT)));
      String search = UserHandler.searchParam(ctx, Paths.PARAM_SEARCH);
      Properties mqtt = MqttService.loadConfig();
      ctx.result(DevicePage.render(LoginHandler.visitor(ctx), DeviceStore.getInstance().search(search), search, selected,
        selected != null ? DeviceCertStore.getInstance().ofDevice(selected.id()) : List.of(),
        RevocationList.isConfigured(mqtt), BrokerRestart.isConfigured(mqtt), ctx.queryParam(Paths.PARAM_DONE) != null, ErrorCode.of(ctx.queryParam(Paths.PARAM_ERROR))));
    });

    config.routes.post(Paths.DEVICE_SAVE, ctx ->
    {
      int     id   = UserHandler.intParam(ctx.formParam("id"));
      String  name = ctx.formParam("name") != null ? ctx.formParam("name").trim() : "";
      boolean ok   = DeviceStore.getInstance().rename(id, name);
      Log.i("[DeviceHandler] Name " + (ok ? "saved" : "NOT saved") + ": id=" + id);
      UserHandler.redirect(ctx, PAGE, id, ok ? null : ErrorCode.FAILED);
    });

    config.routes.post(Paths.DEVICE_BLOCK,   ctx -> setBlocked(ctx, true));
    config.routes.post(Paths.DEVICE_UNBLOCK, ctx -> setBlocked(ctx, false));

    config.routes.post(Paths.DEVICE_RENEW, ctx ->
    {
      int     id = UserHandler.intParam(ctx.formParam("id"));
      boolean ok = DeviceCertStore.getInstance().renew(id);
      Log.i("[DeviceHandler] New certificate with the next request: id=" + id + (ok ? "" : " NOT changed"));
      UserHandler.redirect(ctx, PAGE, id, ok ? null : ErrorCode.FAILED);
    });

    config.routes.post(Paths.BROKER_RESTART, ctx ->
    {
      int id = UserHandler.intParam(ctx.formParam("id"));
      if (BrokerRestart.run(MqttService.loadConfig())) ctx.redirect(Paths.select(PAGE, id) + "&" + Paths.PARAM_DONE + "=1");
      else                                             UserHandler.redirect(ctx, PAGE, id, ErrorCode.BROKER_RESTART);
    });

    config.routes.post(Paths.DEVICE_CERT_DELETE, ctx ->
    {
      int     id     = UserHandler.intParam(ctx.formParam("id"));
      String  serial = ctx.formParam("serial") != null ? ctx.formParam("serial") : "";
      boolean ok     = DeviceCertStore.getInstance().delete(id, serial);
      Log.i("[DeviceHandler] Certificate " + (ok ? "deleted: " + serial : "NOT deleted") + ", device id=" + id);
      UserHandler.redirect(ctx, PAGE, id, ok ? null : ErrorCode.FAILED);
    });
  }

  private static void setBlocked(Context ctx, boolean blocked)
  {
    int       id    = UserHandler.intParam(ctx.formParam("id"));
    boolean   ok    = DeviceStore.getInstance().setBlocked(id, blocked);
    ErrorCode error = ok ? null : ErrorCode.FAILED;
    Log.i("[DeviceHandler] Device " + (ok ? "" : "NOT ") + (blocked ? "blocked" : "unblocked") + ": id=" + id);
    if (ok && !updateCrl()) error = ErrorCode.DEVICE_CRL_FAILED;
    UserHandler.redirect(ctx, PAGE, id, error);
  }

  /** Writes the revocation list for the broker. Returns false if that is not possible, for example without the key of the CA. */
  public static boolean updateCrl()
  {
    try
    {
      RevocationList.write(MqttService.loadConfig());
      return true;
    }
    catch (Exception e)
    {
      Log.e("[DeviceHandler] Revocation list not written: " + e.getMessage());
      return false;
    }
  }
}
