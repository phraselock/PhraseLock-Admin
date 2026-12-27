package plp.handler;

import com.ipoxo.plcore.lib.Log;
import io.javalin.config.JavalinConfig;
import io.javalin.http.Context;
import io.javalin.http.HttpStatus;
import plp.config.ConfigKeys;
import plp.config.Paths;
import plp.crypto.CaKeyStore;
import plp.crypto.CertificateFile;
import plp.crypto.ClientCert;
import plp.lib.DeviceCertStore;
import plp.ui.CertificatePage;
import plp.ui.ErrorCode;
import plp.ui.Page;

import java.security.PrivateKey;
import java.util.Properties;

public class CertificateHandler
{
  private static final String NOT_IN_FILE_NAMES = "[^A-Za-z0-9._@-]";

  public void registerRoutes(JavalinConfig config)
  {
    config.routes.get(Paths.CERTIFICATE, ctx ->
    {
      ctx.contentType(Page.CONTENT_TYPE);
      String     search = UserHandler.searchParam(ctx, Paths.PARAM_SEARCH);
      Properties mqtt   = MqttService.loadConfig();
      boolean    tls    = mqtt.getProperty(ConfigKeys.BROKER_URL, "").trim().startsWith(MqttService.TLS_SCHEME);
      ctx.result(CertificatePage.render(LoginHandler.visitor(ctx), CertificateFile.authorities(), tls ? CertificateFile.own(mqtt) : null,
        DeviceCertStore.getInstance().search(search), search, ErrorCode.of(ctx.queryParam(Paths.PARAM_ERROR))));
    });

    // Nothing is stored: a lost .p12 is replaced by a new one
    config.routes.post(Paths.CERTIFICATE_P12, ctx ->
    {
      CertificateFile api      = CertificateFile.find(ctx.formParam("ca"));
      String          name     = param(ctx, "name").trim();
      String          password = param(ctx, "password");
      PrivateKey      key      = api == null || api.purpose() != CertificateFile.Purpose.API ? null : api.key();
      if (key == null || name.isEmpty() || password.isEmpty())
      {
        back(ctx, ErrorCode.P12_FAILED);
        return;
      }
      try
      {
        String file = name.replaceAll(NOT_IN_FILE_NAMES, "_") + ".p12";
        byte[] p12  = ClientCert.issueApiPkcs12(new CaKeyStore(api.certificates().get(0), key), api.certificates(), name, password);
        Log.i("[CertificateHandler] API client certificate created: " + file);
        ctx.contentType("application/x-pkcs12");
        ctx.header("Content-Disposition", "attachment; filename=\"" + file + "\"");
        ctx.header("Cache-Control", "no-store");
        ctx.result(p12);
      }
      catch (Exception e)
      {
        Log.e("[CertificateHandler] p12: " + e.getMessage());
        back(ctx, ErrorCode.P12_FAILED);
      }
    });
  }

  private static String param(Context ctx, String name)
  {
    String value = ctx.formParam(name);
    return value == null ? "" : value;
  }

  private static void back(Context ctx, ErrorCode error)
  {
    ctx.redirect(Paths.CERTIFICATE + (error == null ? "" : "?" + Paths.PARAM_ERROR + "=" + error.code), HttpStatus.SEE_OTHER);
  }
}
