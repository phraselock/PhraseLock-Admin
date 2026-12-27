package plp.handler;

import com.ipoxo.plcore.lib.Log;
import io.javalin.config.JavalinConfig;
import io.javalin.http.ContentType;
import io.javalin.http.HttpStatus;
import plp.config.ConfigKeys;
import plp.config.Paths;
import plp.crypto.SmartCardCert;
import plp.lib.ConfigPathResolver;
import plp.lib.DBFactory;
import plp.lib.KeyProtection;
import plp.lib.SmartCardCertStore;
import plp.lib.SmartCardConfig;
import plp.lib.SmartCardTokenStore;
import plp.lib.SmartCardUserStore;
import plp.lib.UserStore;
import plp.ui.ErrorCode;
import plp.ui.Page;
import plp.ui.SmartCardPage;


import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.client.j2se.MatrixToImageWriter;
import com.google.zxing.qrcode.QRCodeWriter;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;

public class SmartCardHandler
{
  private static final String CERT_NOT_AVAILABLE = "certificate not found, revoked or no stored key";

  private static final String PAGE = Paths.SMARTCARD;

  public void registerRoutes(JavalinConfig config)
  {
    // ── Page ─────────────────────────────────────────────────────────────────

    config.routes.get(PAGE, ctx ->
    {
      SmartCardUserStore.User selected = SmartCardUserStore.getInstance().findById(UserHandler.intParam(ctx.queryParam(Paths.PARAM_SELECT)));
      List<SmartCardCertStore.Cert> certs = selected != null
        ? SmartCardCertStore.getInstance().findByUsername(selected.username()) : List.of();

      String search = UserHandler.searchParam(ctx, Paths.PARAM_SEARCH);

      ctx.contentType(Page.CONTENT_TYPE);
      ctx.result(SmartCardPage.render(LoginHandler.visitor(ctx), SmartCardUserStore.getInstance().search(search), search, selected,
        selected != null ? UserHandler.person(selected.userId()) : null, loadDefaultDomain(), certs, KeyProtection.getInstance().state(),
        DBFactory.getInstance().countCertKeys(), SmartCardConfig.tokenTtlMinutes(), ctx.queryParam(Paths.PARAM_ERROR)));
    });

    // ── Save ──────────────────────────────────────────────────────────────────

    config.routes.post(Paths.SMARTCARD_SAVE, ctx ->
    {
      int    id       = UserHandler.intParam(ctx.formParam("id"));
      String name     = ctx.formParam("name");
      String username = ctx.formParam("username");
      String email    = ctx.formParam("email");
      String domain   = ctx.formParam("domain");
      if (name == null || name.isBlank())         { UserHandler.redirect(ctx, PAGE, id, ErrorCode.NAME_MISSING); return; }
      if (username == null || username.isBlank()) { UserHandler.redirect(ctx, PAGE, id, ErrorCode.USERNAME_MISSING); return; }
      username = username.trim();

      SmartCardUserStore.User entry = SmartCardUserStore.getInstance().findById(id);
      SmartCardUserStore.User other = SmartCardUserStore.getInstance().findByUsername(username);
      if (other != null && other.id() != id) { UserHandler.redirect(ctx, PAGE, id, ErrorCode.USERNAME_TAKEN); return; }
      // the certificates are stored by username
      if (entry != null && !entry.username().equals(username)
        && !SmartCardCertStore.getInstance().findByUsername(entry.username()).isEmpty())
      {
        UserHandler.redirect(ctx, PAGE, id, ErrorCode.USERNAME_FIXED);
        return;
      }

      int saved = SmartCardUserStore.getInstance().upsert(entry != null ? id : 0, name.trim(), username,
        email  != null ? email.trim()  : "",
        domain != null ? domain.trim() : "");
      Log.i("[SmartCardHandler] User " + (saved > 0 ? "saved: " : "NOT saved: ") + username);
      UserHandler.redirect(ctx, PAGE, saved > 0 ? saved : id, saved > 0 ? null : ErrorCode.FAILED);
    });

    // ── QR code + JSON for an issued certificate (creates a new token, replacing the user's earlier one) ───────────────

    config.routes.get(Paths.SMARTCARD_QR, ctx ->
    {
      if (refusedWhileLocked(ctx)) return;
      try
      {
        SmartCardCertStore.Cert cert = SmartCardCertStore.getInstance().findBySerial(ctx.queryParam("serial"));
        if (cert == null || !cert.deliverable() || !SmartCardCertStore.ACTIVE.equals(cert.status()))
        {
          ctx.status(HttpStatus.NOT_FOUND).result(CERT_NOT_AVAILABLE);
          return;
        }
        int ttl = SmartCardConfig.tokenTtlMinutes();
        String ttlParam = ctx.queryParam("ttl");
        if (ttlParam != null && !ttlParam.isBlank()) ttl = Math.max(1, Integer.parseInt(ttlParam.trim()));

        String token = SmartCardTokenStore.getInstance().create(cert.username(), cert.serialHex(), ttl);
        if (token == null) { ctx.status(HttpStatus.INTERNAL_SERVER_ERROR).result("token creation failed"); return; }

        JSONObject sc = new JSONObject();
        sc.put("token", token);
        sc.put("upn",   cert.upn());
        if (cert.guid() != null) sc.put("guid", cert.guid());
        JSONObject root = new JSONObject();
        root.put("smartcard", sc);

        Map<EncodeHintType, Object> hints = new HashMap<>();
        hints.put(EncodeHintType.CHARACTER_SET, "UTF-8");
        var matrix = new QRCodeWriter().encode(root.toString(), BarcodeFormat.QR_CODE, Page.QR_SIZE, Page.QR_SIZE, hints);
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        MatrixToImageWriter.writeToStream(matrix, "PNG", baos);

        Log.i("[SmartCardHandler] QR token created for cert " + cert.serialHex() + " (" + cert.upn() + "), valid " + ttl + " min");
        JSONObject out = new JSONObject();
        out.put("payload", root);
        out.put("png", java.util.Base64.getEncoder().encodeToString(baos.toByteArray()));
        ctx.contentType(ContentType.JSON);
        ctx.header("Cache-Control", "no-store");
        ctx.result(out.toString());
      }
      catch (Exception e)
      {
        Log.e("[SmartCardHandler] qr.json: " + e.getMessage());
        ctx.status(HttpStatus.INTERNAL_SERVER_ERROR).result(String.valueOf(e.getMessage()));
      }
    });

    // ── Issue a new certificate (explicit action; delivered later via QR code) ──

    config.routes.post(Paths.SMARTCARD_CERT_ISSUE, ctx ->
    {
      String    userId = ctx.formParam("user");
      ErrorCode error  = null;
      if (KeyProtection.getInstance().isLocked())
      {
        UserHandler.redirect(ctx, PAGE, UserHandler.intParam(userId), ErrorCode.KEYS_LOCKED);
        return;
      }
      try
      {
        SmartCardUserStore.User user = SmartCardUserStore.getInstance().findById(Integer.parseInt(userId));
        if (user != null && !user.domain().isBlank())
        {
          SmartCardCert.load().issue(user.username(), user.domain(), user.name());
        }
      }
      catch (Exception e)
      {
        Log.e("[SmartCardHandler] issue: " + e.getMessage());
        error = ErrorCode.CERT_FAILED;
      }
      UserHandler.redirect(ctx, PAGE, UserHandler.intParam(userId), error);
    });

    // ── PKCS#12 download (password chosen by the admin, nothing is stored) ────

    config.routes.post(Paths.SMARTCARD_CERT_P12, ctx ->
    {
      if (refusedWhileLocked(ctx)) return;
      try
      {
        String password = ctx.formParam("password");
        SmartCardCertStore.Cert cert = SmartCardCertStore.getInstance().findBySerial(ctx.formParam("serial"));
        SmartCardCertStore.KeyCert kc = cert != null ? SmartCardCertStore.getInstance().getKeyCert(cert.serialHex()) : null;
        if (password == null || password.isEmpty() || kc == null || !SmartCardCertStore.ACTIVE.equals(cert.status()))
        {
          ctx.status(HttpStatus.NOT_FOUND).result(CERT_NOT_AVAILABLE);
          return;
        }
        byte[] p12 = SmartCardCert.load().buildPkcs12(kc.keyPem(), kc.certPem(), password);
        Log.i("[SmartCardHandler] P12 downloaded for " + cert.upn());
        ctx.contentType("application/x-pkcs12");
        ctx.header("Content-Disposition", "attachment; filename=\"" + cert.upn() + ".p12\"");
        ctx.header("Cache-Control", "no-store");
        ctx.result(p12);
      }
      catch (Exception e)
      {
        Log.e("[SmartCardHandler] p12: " + e.getMessage());
        ctx.status(HttpStatus.INTERNAL_SERVER_ERROR).result(String.valueOf(e.getMessage()));
      }
    });

    // ── Revoke / reinstate a certificate ──────────────────────────────────────

    config.routes.post(Paths.SMARTCARD_CERT_REVOKE,    ctx -> setRevoked(ctx, true));
    config.routes.post(Paths.SMARTCARD_CERT_REINSTATE, ctx -> setRevoked(ctx, false));
    config.routes.post(Paths.SMARTCARD_CERT_DELETE,    ctx -> deleteRevokedCert(ctx));

    // CRL on startup, so the file exists before the first change
    updateCrl();

    // ── Delete ────────────────────────────────────────────────────────────────

    config.routes.post(Paths.SMARTCARD_DELETE, ctx ->
    {
      int id = UserHandler.intParam(ctx.formParam("id"));
      SmartCardUserStore.User entry = SmartCardUserStore.getInstance().findById(id);
      boolean ok = SmartCardUserStore.getInstance().deleteById(id);
      Log.i("[SmartCardHandler] User " + (ok ? "deleted" : "NOT deleted") + ": id=" + id);
      boolean certs = !ok && entry != null && !SmartCardCertStore.getInstance().findByUsername(entry.username()).isEmpty();
      UserHandler.redirect(ctx, PAGE, ok ? 0 : id, ok ? null : certs ? ErrorCode.HAS_CERTS : ErrorCode.FAILED);
    });
  }

  // ── Helpers ───────────────────────────────────────────────────────────────

  /** For the requests of the scripts: they show the text. */
  private static boolean refusedWhileLocked(io.javalin.http.Context ctx)
  {
    if (!KeyProtection.getInstance().isLocked()) return false;
    ctx.status(HttpStatus.CONFLICT).result(ErrorCode.KEYS_LOCKED.message);
    return true;
  }

  /** Writes the revocation list. Returns false if that is not possible, for example without the key of the CA. */
  static boolean updateCrl()
  {
    try
    {
      SmartCardCert.load().writeCrl();
      return true;
    }
    catch (Exception e)
    {
      Log.e("[SmartCardHandler] writeCrl: " + e.getMessage());
      return false;
    }
  }

  private static void setRevoked(io.javalin.http.Context ctx, boolean revoked)
  {
    String serial = ctx.formParam("serial");
    String userId = ctx.formParam("user");
    ErrorCode error = null;
    if (serial != null && !serial.isBlank())
    {
      SmartCardCertStore.getInstance().setRevoked(serial, revoked);
      Log.i("[SmartCardHandler] Cert " + serial + (revoked ? " revoked" : " reinstated"));
      if (!updateCrl()) error = ErrorCode.CRL_FAILED;
    }
    UserHandler.redirect(ctx, PAGE, UserHandler.intParam(userId), error);
  }

  /** Deletes a revoked certificate. Active certificates are refused (revoke first). The CRL is rewritten without its entry. */
  private static void deleteRevokedCert(io.javalin.http.Context ctx)
  {
    String serial = ctx.formParam("serial");
    String userId = ctx.formParam("user");
    ErrorCode error = null;
    if (serial != null && !serial.isBlank())
    {
      if (SmartCardCertStore.getInstance().deleteRevoked(serial))
      {
        Log.i("[SmartCardHandler] Revoked cert " + serial + " deleted");
        if (!updateCrl()) error = ErrorCode.CRL_FAILED;
      }
      else
      {
        Log.e("[SmartCardHandler] Cert " + serial + " not deleted (not found or not revoked)");
      }
    }
    UserHandler.redirect(ctx, PAGE, UserHandler.intParam(userId), error);
  }

  private static String loadDefaultDomain()
  {
    Properties p = new Properties();
    try (InputStream in = SmartCardHandler.class.getResourceAsStream("/" + ConfigKeys.SMARTCARD_PROPERTIES))
    {
      if (in != null) p.load(in);
    }
    catch (Exception ignored) {}
    try
    {
      Path ext = ConfigPathResolver.resolve(ConfigKeys.SMARTCARD_PROPERTIES, SmartCardHandler.class);
      if (Files.exists(ext))
      {
        try (InputStream in = Files.newInputStream(ext)) { p.load(in); }
      }
    }
    catch (Exception ignored) {}
    return p.getProperty(ConfigKeys.CARD_DOMAIN, "").trim();
  }
}
