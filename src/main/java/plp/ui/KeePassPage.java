package plp.ui;

import j2html.tags.DomContent;
import plp.config.ConfigKeys;
import plp.config.Paths;
import plp.lib.Found;
import plp.lib.KeePassUserStore;
import plp.lib.UserStore;

import java.util.Properties;

import static j2html.TagCreator.*;

public class KeePassPage
{
  private static final String SCRIPT = "keepass.js";
  private static final String LIST   = "user-list";

  private static final int KEY_HEX_LENGTH = 64;

  public static String render(Visitor visitor, Properties mqtt, Properties keepass, Found<KeePassUserStore.User> users, String search,
                              KeePassUserStore.User selected, UserStore.User owner, String error)
  {
    boolean keysOk = value(mqtt, ConfigKeys.BES_ID_XPUBL).length() == KEY_HEX_LENGTH && value(mqtt, ConfigKeys.BES_ID_YPUBL).length() == KEY_HEX_LENGTH;
    String  uuid   = value(keepass, ConfigKeys.SERVICE_UUID);
    boolean uuidOk = uuid.length() > 10 && !uuid.contains("x");
    String  fId    = selected != null ? String.valueOf(selected.id()) : "";

    return Page.render(visitor, "KeePass Users", Paths.KEEPASS,
      text("Each KeePass user gets the entries of the KeePass database that carry one of the tags. The QR code sets up the phone."),
      SCRIPT,

      // ── Status ──────────────────────────────────────────────────────────
      div().withClass("states").with(
        Page.state(keysOk, "Signature keys: " + (keysOk ? "OK" : "not configured")),
        Page.state(uuidOk, "Service UUID: "   + (uuidOk ? "OK" : "not configured"))
      ),
      Page.errorNote(ErrorCode.of(error)),

      div().withClass("split").with(

        // ── Search + list ─────────────────────────────────────────────────
        div(
          Page.searchField(Paths.KEEPASS, Paths.PARAM_SEARCH, search, "Search name, email or tags…", LIST,
            Page.hiddenSelect(selected != null ? selected.id() : 0)),
          div().withClass("group").with(
            Page.results(LIST, users, search, text("No KeePass users yet."), u ->
              Page.linkRow(Paths.select(Paths.KEEPASS, u.id(), search), "vault", u.name(), u.qrLabel().isBlank() ? u.email() : u.qrLabel())
                .withClass(selected != null && selected.id() == u.id() ? "row selected" : "row")),
            a().withHref(Paths.KEEPASS).withClass("row")
              .with(Page.rowStart("plus", "New KeePass User", span("Create an entry")))
          )
        ),

        div(
          // ── Form ────────────────────────────────────────────────────────
          Page.groupTitle(selected != null ? "Edit KeePass User" : "New KeePass User"),
          form().withMethod("post").withAction(Paths.KEEPASS_SAVE).withClass("group pad").with(
            input().withType("hidden").withName("id").withId("f-id").withValue(fId),
            div().withClass("fields").with(
              Page.field("name",  "Name",  selected != null ? selected.name()  : "", "e.g. Jane Doe", false),
              Page.field("email", "Email", selected != null ? selected.email() : "", "e.g. jane.doe@company.com", false),
              div().withClass("wide").with(
                label("Label (name field on your smartphone)").attr("for", "f-qrlabel"),
                input().withType("text").withName("qr_label").withId("f-qrlabel")
                  .withValue(selected != null ? selected.qrLabel() : "").withPlaceholder("e.g. KeePass-Office")
              ),
              div().withClass("wide").with(
                label("KeePass filter tags (one per line)").attr("for", "f-tags"),
                textarea().withName("tags").withId("f-tags").attr("rows", "4")
                  .withText(selected != null ? tagsToLines(selected.tags()) : "")
              )
            ),
            div().withClass("actions").with(
              button("Save").withType("submit").withClass("button main"),
              button(Icon.of("qr-code"), text("Generate QR Code")).withType("button").withClass("button")
                .withId("keepass-qr").attr("data-url", Paths.KEEPASS_QR),
              selected == null ? text("") : button(Icon.of("copy"), text("Clone")).withType("button").withClass("button")
                .withId("keepass-clone"),
              selected == null ? text("") : Page.createUserButton(owner),
              selected == null ? text("") : span(text("Updated " + selected.updatedAt()), Page.userLink(owner))
                .withClass("muted"),
              selected == null ? text("") : button(Icon.of("trash"), text("Delete")).withType("submit")
                .withClass("button danger push")
                .attr("form", "user-delete")
                .attr("data-confirm", "Delete KeePass user " + selected.name() + "?")
            )
          ),
          selected == null ? text("") : Page.createUserForm(UserStore.KEEPASS, selected.id()),
          selected == null ? text("") : form().withId("user-delete").withMethod("post")
            .withAction(Paths.KEEPASS_DELETE)
            .with(input().withType("hidden").withName("id").withValue(fId)),

          // ── JSON preview + QR ───────────────────────────────────────────
          Page.qrDialog("qrImage", pre().withId("jsonPreview").withClass("mono")
            .attr("data-uuid", uuid)
            .attr("data-x", value(mqtt, ConfigKeys.BES_ID_XPUBL))
            .attr("data-y", value(mqtt, ConfigKeys.BES_ID_YPUBL)))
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
}
