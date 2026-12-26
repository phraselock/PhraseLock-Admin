package plp.handler;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.client.j2se.MatrixToImageWriter;
import com.google.zxing.qrcode.QRCodeWriter;
import com.ipoxo.plcore.lib.Log;
import io.javalin.config.JavalinConfig;
import io.javalin.http.HttpStatus;
import org.json.JSONArray;
import org.json.JSONObject;
import plp.config.ConfigKeys;
import plp.config.Paths;
import plp.lib.ConfigPathResolver;
import plp.lib.KeePassUserStore;
import plp.lib.UserStore;
import plp.lib.PeerConfigStore;
import plp.ui.ErrorCode;
import plp.ui.KeePassDevicePage;
import plp.ui.KeePassPage;
import plp.ui.Page;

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
  private static final String PAGE = Paths.KEEPASS;

  public void registerRoutes(JavalinConfig config)
  {
    // ── Page ────────────────────────────────────────────────────────────────

    config.routes.get(PAGE, ctx ->
    {
      ctx.contentType(Page.CONTENT_TYPE);
      KeePassUserStore.User selected = KeePassUserStore.getInstance().findById(UserHandler.intParam(ctx.queryParam(Paths.PARAM_SELECT)));
      String search = UserHandler.searchParam(ctx, Paths.PARAM_SEARCH);
      ctx.result(KeePassPage.render(LoginHandler.visitor(ctx), MqttService.loadConfig(), loadKeepassConfig(),
        KeePassUserStore.getInstance().search(search), search, selected,
        selected != null ? UserHandler.person(selected.userId()) : null, ctx.queryParam(Paths.PARAM_ERROR)));
    });

    // ── Save ─────────────────────────────────────────────────────────────────

    config.routes.post(Paths.KEEPASS_SAVE, ctx ->
    {
      int    id       = UserHandler.intParam(ctx.formParam("id"));
      String name     = ctx.formParam("name");
      String email    = ctx.formParam("email");
      String qrLabel  = ctx.formParam("qr_label");
      String tagsRaw  = ctx.formParam("tags");
      if (name == null || name.isBlank())   { UserHandler.redirect(ctx, PAGE, id, ErrorCode.NAME_MISSING); return; }
      if (email == null || email.isBlank()) { UserHandler.redirect(ctx, PAGE, id, ErrorCode.EMAIL_MISSING); return; }

      String address = email.trim();
      KeePassUserStore.User other = KeePassUserStore.getInstance().findByEmail(address);
      if (other != null && other.id() != id)
      {
        UserHandler.redirect(ctx, PAGE, id, ErrorCode.EMAIL_TAKEN);
        return;
      }
      int saved = KeePassUserStore.getInstance().upsert(id, name.trim(), address,
        qrLabel != null ? qrLabel.trim() : "", KeePassPage.linesToTags(tagsRaw != null ? tagsRaw : ""));
      Log.i("[KeePassHandler] User " + (saved > 0 ? "saved: " : "NOT saved: ") + address);
      UserHandler.redirect(ctx, PAGE, saved > 0 ? saved : id, saved > 0 ? null : ErrorCode.FAILED);
    });

    // ── Delete ───────────────────────────────────────────────────────────────

    config.routes.post(Paths.KEEPASS_DELETE, ctx ->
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

    config.routes.get(Paths.KEEPASS_DEVICE, ctx ->
    {
      ctx.contentType(Page.CONTENT_TYPE);
      String search = UserHandler.searchParam(ctx, Paths.PARAM_SEARCH);
      ctx.result(KeePassDevicePage.render(LoginHandler.visitor(ctx), PeerConfigStore.getInstance().search(search), search));
    });

    config.routes.post(Paths.KEEPASS_DEVICE_DELETE, ctx ->
    {
      String peer = ctx.formParam("peer");
      if (peer != null && !peer.isBlank())
      {
        PeerConfigStore.getInstance().deletePeerConfig(peer.trim());
        Log.i("[KeePassHandler] Device key deleted: " + peer.trim());
      }
      ctx.redirect(Paths.KEEPASS_DEVICE);
    });

    // ── QR code ──────────────────────────────────────────────────────────────

    config.routes.get(Paths.KEEPASS_QR, ctx ->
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
        sign.put("publ_x", mqttCfg.getProperty(ConfigKeys.BES_ID_XPUBL, ""));
        sign.put("publ_y", mqttCfg.getProperty(ConfigKeys.BES_ID_YPUBL, ""));

        JSONObject bes = new JSONObject();
        bes.put("protokol",     "KDBX_V4");
        bes.put("name",         name);
        bes.put("serveruuid",   keepassCfg.getProperty(ConfigKeys.SERVICE_UUID, ""));
        bes.put("tags",         new JSONArray(tags));
        bes.put("service_sign", sign);

        JSONObject root = new JSONObject();
        root.put("bes", bes);

        Map<EncodeHintType, Object> hints = new HashMap<>();
        hints.put(EncodeHintType.CHARACTER_SET, "UTF-8");

        var matrix = new QRCodeWriter().encode(root.toString(), BarcodeFormat.QR_CODE, Page.QR_SIZE, Page.QR_SIZE, hints);
        ByteArrayOutputStream baos = new ByteArrayOutputStream();
        MatrixToImageWriter.writeToStream(matrix, "PNG", baos);

        ctx.contentType("image/png");
        ctx.result(baos.toByteArray());
      }
      catch (Exception e)
      {
        Log.e("[KeePassHandler] qr.png: " + e.getMessage());
        ctx.status(HttpStatus.INTERNAL_SERVER_ERROR).result(e.getMessage());
      }
    });
  }

  // ── Helpers ───────────────────────────────────────────────────────────────

  // ── Config ────────────────────────────────────────────────────────────────

  private static Properties loadKeepassConfig()
  {
    Properties props = new Properties();
    try (InputStream in = KeePassHandler.class.getResourceAsStream("/" + ConfigKeys.KEEPASS_PROPERTIES))
    {
      if (in != null) props.load(in);
    }
    catch (Exception ignored) {}

    Path external = ConfigPathResolver.resolve(ConfigKeys.KEEPASS_PROPERTIES, KeePassHandler.class);
    try
    {
      if (Files.exists(external))
        try (InputStream in = Files.newInputStream(external)) { props.load(in); }
    }
    catch (Exception ignored) {}

    return props;
  }
}
