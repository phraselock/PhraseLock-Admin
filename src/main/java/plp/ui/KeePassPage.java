package plp.ui;

import j2html.tags.DomContent;
import plp.config.ConfigKeys;
import plp.config.Paths;
import plp.lib.KeePassUserStore;
import plp.lib.UserStore;

import java.util.List;
import java.util.Properties;

import static j2html.TagCreator.*;

public class KeePassPage
{
  private static final int KEY_HEX_LENGTH = 64;

  public static String render(Properties mqtt, Properties keepass, List<KeePassUserStore.User> all, KeePassUserStore.User selected,
                             List<UserStore.User> persons, String error, String token)
  {
    List<KeePassUserStore.User> users = all.stream()
      .filter(u -> !Page.isArchived(persons, u.userId()) || selected != null && selected.id() == u.id()).toList();
    boolean keysOk = value(mqtt, ConfigKeys.BES_ID_XPUBL).length() == KEY_HEX_LENGTH && value(mqtt, ConfigKeys.BES_ID_YPUBL).length() == KEY_HEX_LENGTH;
    String  uuid   = value(keepass, ConfigKeys.SERVICE_UUID);
    boolean uuidOk = uuid.length() > 10 && !uuid.contains("x");
    String  fId    = selected != null ? String.valueOf(selected.id()) : "";

    return Page.render("KeePass Users", Paths.KEEPASS,
      text("Each KeePass user gets the entries of the KeePass database that carry one of the tags. The QR code sets up the phone."),
      buildJs(mqtt, keepass, token != null ? token : ""),

      // ── Status ──────────────────────────────────────────────────────────
      div().withClass("states").with(
        Page.state(keysOk, "Signature keys: " + (keysOk ? "OK" : "not configured")),
        Page.state(uuidOk, "Service UUID: "   + (uuidOk ? "OK" : "not configured"))
      ),
      Page.errorNote(ErrorCode.of(error)),

      div().withClass("split").with(

        // ── Search + list ─────────────────────────────────────────────────
        div(
          Page.searchField("user-search", "Search name, email or tags…", "filterUsers()"),
          div().withClass("group").with(
            users.isEmpty()
              ? p("No KeePass users yet.").withClass("empty")
              : div().withId("user-list").withClass("scroll").with(each(users, u ->
                  Page.linkRow(Paths.select(Paths.KEEPASS, u.id()), "vault", u.name(), u.qrLabel().isBlank() ? u.email() : u.qrLabel())
                    .withClass(selected != null && selected.id() == u.id() ? "row selected" : "row")
                    .attr("data-name",     u.name())
                    .attr("data-email",    u.email())
                    .attr("data-qrlabel",  u.qrLabel())
                    .attr("data-tags",     u.tags()))),
            a().withHref(Paths.KEEPASS).withClass("row")
              .with(Page.rowStart("plus", "New KeePass User", span("Create an entry")))
          )
        ),

        div(
          // ── Form ────────────────────────────────────────────────────────
          Page.groupTitle(selected != null ? "Edit KeePass User" : "New KeePass User"),
          form().withMethod("post").withAction(Paths.KEEPASS_SAVE).withClass("group pad").with(
            input().withType("hidden").withName("id").withValue(fId),
            div().withClass("fields").with(
              Page.field("name",  "Name",  selected != null ? selected.name()  : "", "e.g. Max Mustermann", false),
              Page.field("email", "Email", selected != null ? selected.email() : "", "e.g. max@company.com", false),
              div().withClass("wide").with(
                label("Label (name field on your smartphone)").attr("for", "f-qrlabel"),
                input().withType("text").withName("qr_label").withId("f-qrlabel")
                  .withValue(selected != null ? selected.qrLabel() : "").withPlaceholder("e.g. KeePass-HMX")
                  .attr("oninput", "updatePreview()")
              ),
              div().withClass("wide").with(
                label("KeePass filter tags (one per line)").attr("for", "f-tags"),
                textarea().withName("tags").withId("f-tags").attr("rows", "4")
                  .attr("oninput", "updatePreview()")
                  .withText(selected != null ? tagsToLines(selected.tags()) : "")
              )
            ),
            div().withClass("actions").with(
              button("Save").withType("submit").withClass("button main"),
              button(Icon.of("qr-code"), text("Generate QR Code")).withType("button").withClass("button")
                .attr("onclick", "generateQR()"),
              selected == null ? text("") : button(Icon.of("copy"), text("Clone")).withType("button").withClass("button")
                .attr("onclick", "return cloneRow(document.querySelector('#user-list .selected'))"),
              selected == null ? text("") : Page.createUserButton(persons, selected.userId()),
              selected == null ? text("") : span(text("Updated " + selected.updatedAt()), Page.userLink(persons, selected.userId()))
                .withClass("muted"),
              selected == null ? text("") : button(Icon.of("trash"), text("Delete")).withType("submit")
                .withClass("button danger push")
                .attr("form", "user-delete")
                .attr("onclick", "return confirm('Delete KeePass user " + Page.esc(selected.name()) + "?')")
            )
          ),
          selected == null ? text("") : Page.createUserForm(UserStore.KEEPASS, selected.id()),
          selected == null ? text("") : form().withId("user-delete").withMethod("post")
            .withAction(Paths.KEEPASS_DELETE)
            .with(input().withType("hidden").withName("id").withValue(fId)),

          // ── JSON preview + QR ───────────────────────────────────────────
          Page.qrDialog("qrImage", pre().withId("jsonPreview").withClass("mono"))
        )
      )
    );
  }

  // ── Helpers ──────────────────────────────────────────────────────────────

  private static String value(Properties p, String key)
  {
    return p.getProperty(key, "").trim();
  }

  /** Comma-separated DB value → one tag per line for textarea display. */
  public static String tagsToLines(String tags)
  {
    if (tags == null || tags.isBlank()) return "";
    return tags.replace(",", "\n");
  }

  /** Textarea lines → comma-separated for DB storage. */
  public static String linesToTags(String lines)
  {
    if (lines == null || lines.isBlank()) return "";
    return java.util.Arrays.stream(lines.split("\n"))
      .map(String::trim).filter(s -> !s.isBlank())
      .collect(java.util.stream.Collectors.joining(","));
  }

  private static String buildJs(Properties mqtt, Properties keepass, String token)
  {
    String xpubl = value(mqtt, ConfigKeys.BES_ID_XPUBL);
    String ypubl = value(mqtt, ConfigKeys.BES_ID_YPUBL);
    String uuid  = value(keepass, ConfigKeys.SERVICE_UUID);
    String tokenParam = token.isBlank() ? "" : "&" + Paths.PARAM_TOKEN + "=" + Page.esc(token);
    return Page.QR_DIALOG_JS +
      "var CFG={uuid:\"" + Page.esc(uuid) + "\",x:\"" + Page.esc(xpubl) + "\",y:\"" + Page.esc(ypubl) + "\"};\n" +
      "function updatePreview(){\n" +
      "  var label=document.getElementById('f-qrlabel').value;\n" +
      "  var tagsRaw=document.getElementById('f-tags').value;\n" +
      "  var tags=tagsRaw.split('\\n').map(function(t){return t.trim();}).filter(function(t){return t.length>0;});\n" +
      "  var obj={bes:{protokol:'KDBX_V4',name:label,serveruuid:CFG.uuid,tags:tags,\n" +
      "    service_sign:{publ_x:CFG.x,publ_y:CFG.y}}};\n" +
      "  document.getElementById('jsonPreview').textContent=JSON.stringify(obj,null,2);\n" +
      "}\n" +
      "function generateQR(){\n" +
      "  var label=encodeURIComponent(document.getElementById('f-qrlabel').value);\n" +
      "  var tagsRaw=document.getElementById('f-tags').value;\n" +
      "  var tags=tagsRaw.split('\\n').map(function(t){return t.trim();}).filter(function(t){return t.length>0;});\n" +
      "  var img=document.getElementById('qrImage');\n" +
      "  img.src='" + Paths.KEEPASS_QR + "?name='+label+'&tags='+encodeURIComponent(tags.join(','))+'" + tokenParam + "';\n" +
      "  img.style.display='block';\n" +
      "  updatePreview();\n" +
      "  openQR();\n" +
      "}\n" +
      "function cloneRow(tr){\n" +
      "  document.getElementById('f-name').value=tr.dataset.name;\n" +
      "  document.getElementById('f-email').value='';\n" +
      "  document.getElementById('f-qrlabel').value=tr.dataset.qrlabel;\n" +
      "  document.getElementById('f-tags').value=tr.dataset.tags.split(',').join('\\n');\n" +
      "  document.querySelector('input[name=\"id\"]').value='';\n" +
      "  updatePreview();\n" +
      "  document.getElementById('f-email').focus();\n" +
      "  return false;\n" +
      "}\n" +
      "updatePreview();\n" +
      "function filterUsers(){\n" +
      "  var q=document.getElementById('user-search').value.toLowerCase();\n" +
      "  document.querySelectorAll('#user-list a.row').forEach(function(tr){\n" +
      "    var text=(tr.dataset.name+' '+tr.dataset.email+' '+tr.dataset.qrlabel+' '+tr.dataset.tags).toLowerCase();\n" +
      "    tr.style.display=text.includes(q)?'':'none';\n" +
      "  });\n" +
      "}\n";
  }
}
