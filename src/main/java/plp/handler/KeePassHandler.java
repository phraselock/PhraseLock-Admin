package plp.handler;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.client.j2se.MatrixToImageWriter;
import com.google.zxing.qrcode.QRCodeWriter;
import com.ipoxo.plcore.lib.Log;
import io.javalin.config.JavalinConfig;
import org.json.JSONArray;
import org.json.JSONObject;
import plp.lib.ConfigPathResolver;
import plp.lib.KeePassUserStore;
import plp.lib.UserStore;
import plp.lib.PeerConfigStoreFactory;
import plp.ui.KeePassDevicePage;
import plp.ui.KeePassPage;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.stream.Collectors;

public class KeePassHandler
{
  private static final String PAGE = "/admin/keepass-user";

  public void registerRoutes(JavalinConfig config)
  {
    // ── Page ────────────────────────────────────────────────────────────────

    config.routes.get(PAGE, ctx ->
    {
      ctx.contentType("text/html; charset=UTF-8");
      ctx.result(KeePassPage.render(MqttService.loadConfig(), loadKeepassConfig(), KeePassUserStore.getInstance().findAll(),
        KeePassUserStore.getInstance().findById(UserHandler.intParam(ctx.queryParam("select"))),
        UserStore.getInstance().findAll(), ctx.queryParam("error"), ctx.queryParam("token")));
    });

    // ── Save ─────────────────────────────────────────────────────────────────

    config.routes.post(PAGE + "/save", ctx ->
    {
      int    id       = UserHandler.intParam(ctx.formParam("id"));
      String name     = ctx.formParam("name");
      String email    = ctx.formParam("email");
      String qrLabel  = ctx.formParam("qr_label");
      String tagsRaw  = ctx.formParam("tags");
      if (name == null || name.isBlank())   { UserHandler.redirect(ctx, PAGE, id, "name-missing"); return; }
      if (email == null || email.isBlank()) { UserHandler.redirect(ctx, PAGE, id, "email-missing"); return; }

      String address = email.trim();
      if (KeePassUserStore.getInstance().findAll().stream().anyMatch(k -> k.id() != id && k.email().equals(address)))
      {
        UserHandler.redirect(ctx, PAGE, id, "email-taken");
        return;
      }
      int saved = KeePassUserStore.getInstance().upsert(id, name.trim(), address,
        qrLabel != null ? qrLabel.trim() : "", KeePassPage.linesToTags(tagsRaw != null ? tagsRaw : ""));
      Log.i("[KeePassHandler] User " + (saved > 0 ? "saved: " : "NOT saved: ") + address);
      UserHandler.redirect(ctx, PAGE, saved > 0 ? saved : id, saved > 0 ? null : "save");
    });

    // ── Delete ───────────────────────────────────────────────────────────────

    config.routes.post("/admin/keepass-user/delete", ctx ->
    {
      String idParam = ctx.formParam("id");
      if (idParam != null)
      {
        try
        {
          KeePassUserStore.getInstance().deleteById(Integer.parseInt(idParam));
          Log.i("[KeePassHandler] User deleted: id=" + idParam);
        }
        catch (NumberFormatException ignored) {}
      }
      UserHandler.redirect(ctx, PAGE, 0, null);
    });

    // ── Devices (peer keys) ──────────────────────────────────────────────────

    config.routes.get("/admin/keepass-device", ctx ->
    {
      ctx.contentType("text/html; charset=UTF-8");
      ctx.result(KeePassDevicePage.render(PeerConfigStoreFactory.getInstance().listPeerConfigs()));
    });

    config.routes.post("/admin/keepass-device/delete", ctx ->
    {
      String peer = ctx.formParam("peer");
      if (peer != null && !peer.isBlank())
      {
        PeerConfigStoreFactory.getInstance().deletePeerConfig(peer.trim());
        Log.i("[KeePassHandler] Device key deleted: " + peer.trim());
      }
      String tok = ctx.queryParam("token");
      ctx.redirect("/admin/keepass-device" + (tok == null || tok.isBlank() ? "" : "?token=" + tok));
    });

    // ── QR code ──────────────────────────────────────────────────────────────

    config.routes.get("/admin/keepass-user/qr.png", ctx ->
    {
      try
      {
        Properties mqttCfg    = MqttService.loadConfig();
        Properties keepassCfg = loadKeepassConfig();

        String name      = ctx.queryParam("name")  != null ? ctx.queryParam("name")  : "";
        String tagsParam = ctx.queryParam("tags")  != null ? ctx.queryParam("tags")  : "";

        List<String> tags = tagsParam.isBlank()
          ? List.of()
          : Arrays.stream(tagsParam.split(","))
              .map(String::trim).filter(t -> !t.isBlank())
              .collect(Collectors.toList());

        JSONObject sign = new JSONObject();
        sign.put("publ_x", mqttCfg.getProperty("bes.id.xpubl", ""));
        sign.put("publ_y", mqttCfg.getProperty("bes.id.ypubl", ""));

        JSONObject bes = new JSONObject();
        bes.put("protokol",     "KDBX_V4");
        bes.put("name",         name);
        bes.put("serveruuid",   keepassCfg.getProperty("service.uuid", ""));
        bes.put("tags",         new JSONArray(tags));
        bes.put("service_sign", sign);

        JSONObject root = new JSONObject();
        root.put("bes", bes);

        Map<EncodeHintType, Object> hints = new HashMap<>();
        hints.put(EncodeHintType.CHARACTER_SET, "UTF-8");

        var matrix = new QRCodeWriter().encode(root.toString(), BarcodeFormat.QR_CODE, 300, 300, hints);
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        MatrixToImageWriter.writeToStream(matrix, "PNG", baos);

        ctx.contentType("image/png");
        ctx.result(baos.toByteArray());
      }
      catch (Exception e)
      {
        Log.e("[KeePassHandler] qr.png: " + e.getMessage());
        ctx.status(500).result(e.getMessage());
      }
    });
  }

  // ── Helpers ───────────────────────────────────────────────────────────────

  // ── Config ────────────────────────────────────────────────────────────────

  private static Properties loadKeepassConfig()
  {
    Properties props = new Properties();
    try (InputStream in = KeePassHandler.class.getResourceAsStream("/keepass.properties"))
    {
      if (in != null) props.load(in);
    }
    catch (Exception ignored) {}

    Path external = ConfigPathResolver.resolve("keepass.properties", KeePassHandler.class);
    try
    {
      if (Files.exists(external))
        try (InputStream in = Files.newInputStream(external)) { props.load(in); }
    }
    catch (Exception ignored) {}

    return props;
  }
}
