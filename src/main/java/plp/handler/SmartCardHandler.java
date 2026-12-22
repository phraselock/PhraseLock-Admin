package plp.handler;

import com.ipoxo.plcore.lib.Log;
import io.javalin.config.JavalinConfig;
import plp.crypto.SmartCardCert;
import plp.lib.ConfigPathResolver;
import plp.lib.SmartCardCertStore;
import plp.lib.SmartCardConfig;
import plp.lib.SmartCardTokenStore;
import plp.lib.SmartCardUserStore;
import plp.lib.UserStore;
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
  private static final String PAGE = "/admin/smartcard-user";

  public void registerRoutes(JavalinConfig config)
  {
    // ── Page ─────────────────────────────────────────────────────────────────

    config.routes.get(PAGE, ctx ->
    {
      SmartCardUserStore.User selected = SmartCardUserStore.getInstance().findById(UserHandler.intParam(ctx.queryParam("select")));
      List<SmartCardCertStore.Cert> certs = selected != null
        ? SmartCardCertStore.getInstance().findByUsername(selected.username()) : List.of();

      ctx.contentType("text/html; charset=UTF-8");
      ctx.result(SmartCardPage.render(SmartCardUserStore.getInstance().findAll(), selected, loadDefaultDomain(), certs,
        SmartCardConfig.tokenTtlMinutes(), UserStore.getInstance().findAll(), ctx.queryParam("error")));
    });

    // ── Save ──────────────────────────────────────────────────────────────────

    config.routes.post(PAGE + "/save", ctx ->
    {
      int    id       = UserHandler.intParam(ctx.formParam("id"));
      String name     = ctx.formParam("name");
      String username = ctx.formParam("username");
      String email    = ctx.formParam("email");
      String domain   = ctx.formParam("domain");
      if (name == null || name.isBlank())         { UserHandler.redirect(ctx, PAGE, id, "name-missing"); return; }
      if (username == null || username.isBlank()) { UserHandler.redirect(ctx, PAGE, id, "username-missing"); return; }
      username = username.trim();

      SmartCardUserStore.User entry = SmartCardUserStore.getInstance().findById(id);
      SmartCardUserStore.User other = SmartCardUserStore.getInstance().findByUsername(username);
      if (other != null && other.id() != id) { UserHandler.redirect(ctx, PAGE, id, "username-taken"); return; }
      // the certificates are stored by username
      if (entry != null && !entry.username().equals(username)
        && !SmartCardCertStore.getInstance().findByUsername(entry.username()).isEmpty())
      {
        UserHandler.redirect(ctx, PAGE, id, "username-fixed");
        return;
      }

      int saved = SmartCardUserStore.getInstance().upsert(entry != null ? id : 0, name.trim(), username,
        email  != null ? email.trim()  : "",
        domain != null ? domain.trim() : "");
      Log.i("[SmartCardHandler] User " + (saved > 0 ? "saved: " : "NOT saved: ") + username);
      UserHandler.redirect(ctx, PAGE, saved > 0 ? saved : id, saved > 0 ? null : "save");
    });

    // ── QR code + JSON for an issued certificate (creates a new token, replacing the user's earlier one) ───────────────

    config.routes.get("/admin/smartcard-user/qr.json", ctx ->
    {
      try
      {
        SmartCardCertStore.Cert cert = SmartCardCertStore.getInstance().findBySerial(ctx.queryParam("serial"));
        if (cert == null || !cert.deliverable() || !SmartCardCertStore.ACTIVE.equals(cert.status()))
        {
          ctx.status(404).result("certificate not found, revoked or no stored key");
          return;
        }
        int ttl = SmartCardConfig.tokenTtlMinutes();
        String ttlParam = ctx.queryParam("ttl");
        if (ttlParam != null && !ttlParam.isBlank()) ttl = Math.max(1, Integer.parseInt(ttlParam.trim()));

        String token = SmartCardTokenStore.getInstance().create(cert.username(), cert.serialHex(), ttl);
        if (token == null) { ctx.status(500).result("token creation failed"); return; }

        JSONObject sc = new JSONObject();
        sc.put("token", token);
        sc.put("upn",   cert.upn());
        if (cert.guid() != null) sc.put("guid", cert.guid());
        JSONObject root = new JSONObject();
        root.put("smartcard", sc);

        Map<EncodeHintType, Object> hints = new HashMap<>();
        hints.put(EncodeHintType.CHARACTER_SET, "UTF-8");
        var matrix = new QRCodeWriter().encode(root.toString(), BarcodeFormat.QR_CODE, 300, 300, hints);
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        MatrixToImageWriter.writeToStream(matrix, "PNG", baos);

        Log.i("[SmartCardHandler] QR token created for cert " + cert.serialHex() + " (" + cert.upn() + "), valid " + ttl + " min");
        JSONObject out = new JSONObject();
        out.put("payload", root);
        out.put("png", java.util.Base64.getEncoder().encodeToString(baos.toByteArray()));
        ctx.contentType("application/json");
        ctx.header("Cache-Control", "no-store");
        ctx.result(out.toString());
      }
      catch (Exception e)
      {
        Log.e("[SmartCardHandler] qr.json: " + e.getMessage());
        ctx.status(500).result(String.valueOf(e.getMessage()));
      }
    });

    // ── Issue a new certificate (explicit action; delivered later via QR code) ──

    config.routes.post("/admin/smartcard-user/cert/issue", ctx ->
    {
      String userId = ctx.formParam("user");
      try
      {
        SmartCardUserStore.User user = SmartCardUserStore.getInstance().findById(Integer.parseInt(userId));
        if (user != null && !user.domain().isBlank())
        {
          SmartCardCert.load().issue(user.username(), user.domain(), user.name());
        }
      }
      catch (Exception e) { Log.e("[SmartCardHandler] issue: " + e.getMessage()); }
      UserHandler.redirect(ctx, PAGE, UserHandler.intParam(userId), null);
    });

    // ── PKCS#12 download (password chosen by the admin, nothing is stored) ────

    config.routes.post("/admin/smartcard-user/cert/p12", ctx ->
    {
      try
      {
        String password = ctx.formParam("password");
        SmartCardCertStore.Cert cert = SmartCardCertStore.getInstance().findBySerial(ctx.formParam("serial"));
        SmartCardCertStore.KeyCert kc = cert != null ? SmartCardCertStore.getInstance().getKeyCert(cert.serialHex()) : null;
        if (password == null || password.isEmpty() || kc == null || !SmartCardCertStore.ACTIVE.equals(cert.status()))
        {
          ctx.status(404).result("certificate not found, revoked or no stored key");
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
        ctx.status(500).result(String.valueOf(e.getMessage()));
      }
    });

    // ── Revoke / reinstate a certificate ──────────────────────────────────────

    config.routes.post("/admin/smartcard-user/cert/revoke",    ctx -> setRevoked(ctx, true));
    config.routes.post("/admin/smartcard-user/cert/reinstate", ctx -> setRevoked(ctx, false));
    config.routes.post("/admin/smartcard-user/cert/delete",    ctx -> deleteRevokedCert(ctx));

    // CRL on startup, so the file exists before the first change
    try { SmartCardCert.load().writeCrl(); }
    catch (Exception e) { Log.e("[SmartCardHandler] writeCrl: " + e.getMessage()); }

    // ── Delete ────────────────────────────────────────────────────────────────

    config.routes.post("/admin/smartcard-user/delete", ctx ->
    {
      String idParam = ctx.formParam("id");
      if (idParam != null)
      {
        try
        {
          SmartCardUserStore.getInstance().deleteById(Integer.parseInt(idParam));
          Log.i("[SmartCardHandler] User deleted: id=" + idParam);
        }
        catch (NumberFormatException ignored) {}
      }
      UserHandler.redirect(ctx, PAGE, 0, null);
    });
  }

  // ── Helpers ───────────────────────────────────────────────────────────────

  private static void setRevoked(io.javalin.http.Context ctx, boolean revoked)
  {
    String serial = ctx.formParam("serial");
    String userId = ctx.formParam("user");
    if (serial != null && !serial.isBlank())
    {
      SmartCardCertStore.getInstance().setRevoked(serial, revoked);
      Log.i("[SmartCardHandler] Cert " + serial + (revoked ? " revoked" : " reinstated"));
      try { SmartCardCert.load().writeCrl(); }
      catch (Exception e) { Log.e("[SmartCardHandler] writeCrl: " + e.getMessage()); }
    }
    UserHandler.redirect(ctx, PAGE, UserHandler.intParam(userId), null);
  }

  /** Deletes a revoked certificate. Active certificates are refused (revoke first). The CRL is rewritten without its entry. */
  private static void deleteRevokedCert(io.javalin.http.Context ctx)
  {
    String serial = ctx.formParam("serial");
    String userId = ctx.formParam("user");
    if (serial != null && !serial.isBlank())
    {
      if (SmartCardCertStore.getInstance().deleteRevoked(serial))
      {
        Log.i("[SmartCardHandler] Revoked cert " + serial + " deleted");
        try { SmartCardCert.load().writeCrl(); }
        catch (Exception e) { Log.e("[SmartCardHandler] writeCrl: " + e.getMessage()); }
      }
      else
      {
        Log.e("[SmartCardHandler] Cert " + serial + " not deleted (not found or not revoked)");
      }
    }
    UserHandler.redirect(ctx, PAGE, UserHandler.intParam(userId), null);
  }

  private static String loadDefaultDomain()
  {
    Properties p = new Properties();
    try (InputStream in = SmartCardHandler.class.getResourceAsStream("/smartcard.properties"))
    {
      if (in != null) p.load(in);
    }
    catch (Exception ignored) {}
    try
    {
      Path ext = ConfigPathResolver.resolve("smartcard.properties", SmartCardHandler.class);
      if (Files.exists(ext))
      {
        try (InputStream in = Files.newInputStream(ext)) { p.load(in); }
      }
    }
    catch (Exception ignored) {}
    return p.getProperty("card.domain", "").trim();
  }
}
