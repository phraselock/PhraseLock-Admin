package plp.handler;

import com.ipoxo.plcore.lib.Log;
import io.javalin.config.JavalinConfig;
import io.javalin.http.Context;
import io.javalin.http.HttpStatus;
import plp.config.ConfigKeys;
import plp.config.Paths;
import plp.crypto.CaKeyStore;
import plp.crypto.CertificateFile;
import plp.crypto.HandedKeys;
import plp.crypto.SmartCardCert;
import plp.ui.AuthorityPage;
import plp.ui.ErrorCode;
import plp.ui.Page;

import java.security.PrivateKey;
import java.security.cert.X509Certificate;
import java.util.Properties;

public class AuthorityHandler
{
  public void registerRoutes(JavalinConfig config)
  {
    config.routes.get(Paths.AUTHORITY, ctx ->
    {
      ctx.contentType(Page.CONTENT_TYPE);
      Properties mqtt = MqttService.loadConfig();
      boolean    tls  = mqtt.getProperty(ConfigKeys.BROKER_URL, "").trim().startsWith(MqttService.TLS_SCHEME);
      ctx.result(AuthorityPage.render(LoginHandler.visitor(ctx), CertificateFile.authorities(), tls ? CertificateFile.own(mqtt) : null,
        ErrorCode.of(ctx.queryParam(Paths.PARAM_ERROR))));
    });

    config.routes.post(Paths.AUTHORITY_KEY, ctx ->
    {
      CertificateFile ca = CertificateFile.find(ctx.formParam("ca"));
      back(ctx, ca == null ? ErrorCode.FAILED : takeKey(ca, param(ctx, "key"), param(ctx, "password")));
    });

    config.routes.post(Paths.AUTHORITY_KEY_FORGET, ctx ->
    {
      CertificateFile ca = CertificateFile.find(ctx.formParam("ca"));
      if (ca != null)
      {
        HandedKeys.forget(ca.certificates().get(0));
        Log.i("[AuthorityHandler] Key forgotten: " + ca.purpose());
      }
      back(ctx, null);
    });
  }

  /** Returns null if the key was taken. */
  private static ErrorCode takeKey(CertificateFile ca, String pem, String password)
  {
    X509Certificate certificate = ca.certificates().get(0);
    PrivateKey      key;
    try { key = CaKeyStore.parsePrivateKey(pem, password); }
    catch (Exception e) { return ErrorCode.KEY_UNREADABLE; }
    if (!new CaKeyStore(certificate, key).isPair()) return ErrorCode.KEY_WRONG;
    HandedKeys.keep(certificate, key);
    Log.i("[AuthorityHandler] Key entered: " + ca.purpose());

    // cards may have been revoked, devices blocked while the key was missing
    if (ca.purpose() == CertificateFile.Purpose.SMARTCARD && !SmartCardHandler.updateCrl()) return ErrorCode.CRL_FAILED;
    if (ca.purpose() == CertificateFile.Purpose.MQTT && !DeviceHandler.updateCrl()) return ErrorCode.DEVICE_CRL_FAILED;
    return null;
  }

  private static String param(Context ctx, String name)
  {
    String value = ctx.formParam(name);
    return value == null ? "" : value;
  }

  private static void back(Context ctx, ErrorCode error)
  {
    ctx.redirect(Paths.AUTHORITY + (error == null ? "" : "?" + Paths.PARAM_ERROR + "=" + error.code), HttpStatus.SEE_OTHER);
  }
}
