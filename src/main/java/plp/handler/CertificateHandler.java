package plp.handler;

import io.javalin.config.JavalinConfig;
import plp.config.ConfigKeys;
import plp.config.Paths;
import plp.crypto.CertificateFile;
import plp.lib.DeviceCertStore;
import plp.ui.CertificatePage;
import plp.ui.Page;

import java.util.Properties;

public class CertificateHandler
{
  public void registerRoutes(JavalinConfig config)
  {
    config.routes.get(Paths.CERTIFICATE, ctx ->
    {
      ctx.contentType(Page.CONTENT_TYPE);
      String     search = UserHandler.searchParam(ctx, Paths.PARAM_SEARCH);
      Properties mqtt   = MqttService.loadConfig();
      boolean    tls    = mqtt.getProperty(ConfigKeys.BROKER_URL, "").trim().startsWith(MqttService.TLS_SCHEME);
      ctx.result(CertificatePage.render(LoginHandler.visitor(ctx), CertificateFile.authorities(), tls ? CertificateFile.own(mqtt) : null,
        DeviceCertStore.getInstance().search(search), search));
    });
  }
}
