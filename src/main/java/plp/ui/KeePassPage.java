package plp.ui;

import j2html.tags.DomContent;
import plp.config.ConfigKeys;
import plp.config.Paths;
import plp.lib.Found;
import plp.lib.KeePassUserStore;
import plp.lib.UserStore;

import java.util.Properties;

import static j2html.TagCreator.*;
import static plp.ui.Text.*;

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

    return Page.render(visitor, KEEPASS_USERS.of(), Paths.KEEPASS,
      text(KEEPASS_USERS_EXPLAIN.of()),
      SCRIPT,

      // ── Status ──────────────────────────────────────────────────────────
      div().withClass("states").with(
        Page.state(keysOk, (keysOk ? KEEPASS_KEYS_OK : KEEPASS_KEYS_MISSING).of()),
        Page.state(uuidOk, (uuidOk ? KEEPASS_UUID_OK : KEEPASS_UUID_MISSING).of())
      ),
      Page.errorNote(ErrorCode.of(error)),

      div().withClass("split").with(

        // ── Search + list ─────────────────────────────────────────────────
        div(
          Page.searchField(Paths.KEEPASS, Paths.PARAM_SEARCH, search, KEEPASS_USERS_SEARCH.of(), LIST,
            Page.hiddenSelect(selected != null ? selected.id() : 0)),
          div().withClass("group").with(
            Page.results(LIST, users, search, text(KEEPASS_USERS_NONE.of()), u ->
              Page.linkRow(Paths.select(Paths.KEEPASS, u.id(), search), "vault", u.name(), u.qrLabel().isBlank() ? u.email() : u.qrLabel())
                .withClass(selected != null && selected.id() == u.id() ? "row selected" : "row")),
            a().withHref(Paths.KEEPASS).withClass("row")
              .with(Page.rowStart("plus", KEEPASS_USER_NEW.of(), span(CREATE_ENTRY.of())))
          )
        ),

        div(
          // ── Form ────────────────────────────────────────────────────────
          Page.groupTitle((selected != null ? KEEPASS_USER_EDIT : KEEPASS_USER_NEW).of()),
          form().withMethod("post").withAction(Paths.KEEPASS_SAVE).withClass("group pad").with(
            input().withType("hidden").withName("id").withId("f-id").withValue(fId),
            div().withClass("fields").with(
              Page.field("name",  NAME.of(),  selected != null ? selected.name()  : "", NAME_EXAMPLE.of(), false),
              Page.field("email", EMAIL.of(), selected != null ? selected.email() : "", EMAIL_EXAMPLE.of(), false),
              div().withClass("wide").with(
                label(KEEPASS_LABEL.of()).attr("for", "f-qrlabel"),
                input().withType("text").withName("qr_label").withId("f-qrlabel")
                  .withValue(selected != null ? selected.qrLabel() : "").withPlaceholder(KEEPASS_LABEL_EXAMPLE.of())
              ),
              div().withClass("wide").with(
                label(KEEPASS_TAGS.of()).attr("for", "f-tags"),
                textarea().withName("tags").withId("f-tags").attr("rows", "4")
                  .withText(selected != null ? tagsToLines(selected.tags()) : "")
              )
            ),
            div().withClass("actions").with(
              button(SAVE.of()).withType("submit").withClass("button main"),
              button(Icon.of("qr-code"), text(KEEPASS_QR.of())).withType("button").withClass("button")
                .withId("keepass-qr").attr("data-url", Paths.KEEPASS_QR),
              selected == null ? text("") : button(Icon.of("copy"), text(KEEPASS_CLONE.of())).withType("button").withClass("button")
                .withId("keepass-clone"),
              selected == null ? text("") : Page.createUserButton(owner),
              selected == null ? text("") : span(text(UPDATED_AT.of(selected.updatedAt())), Page.userLink(owner))
                .withClass("muted"),
              selected == null ? text("") : button(Icon.of("trash"), text(DELETE.of())).withType("submit")
                .withClass("button danger push")
                .attr("form", "user-delete")
                .attr("data-confirm", KEEPASS_DELETE_QUESTION.of(selected.name()))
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
