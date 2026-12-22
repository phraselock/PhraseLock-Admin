package plp.ui;

import j2html.tags.ContainerTag;
import j2html.tags.DomContent;
import plp.lib.UserStore;

import java.util.List;

import static j2html.TagCreator.*;

/** Frame of all admin pages and the building blocks they share. The style is in resources/public/css/plp-admin.css. */
public class Page
{
  /** js: script at the end of the page, may be empty. */
  public static String render(String title, String currentPath, DomContent explain, String js, DomContent... content)
  {
    return document(html().withLang("en").with(
      head(
        meta().withCharset("utf-8"),
        meta().withName("viewport").withContent("width=device-width, initial-scale=1"),
        title(title + " — plp-admin"),
        link().withRel("stylesheet").withHref("/admin/css/plp-admin.css")
      ),
      body(
        div().withClass("frame").with(
          Nav.bar(currentPath),
          main(
            h1(title),
            p(explain).withClass("explain"),
            each(content),
            Nav.footer()
          )
        ),
        script(rawHtml(js))
      )
    ));
  }

  public static DomContent groupTitle(String title)
  {
    return h2(title).withClass("group-title");
  }

  /** Symbol tile, title and second line: the start of every row. */
  public static DomContent[] rowStart(String icon, String title, DomContent... lines)
  {
    return new DomContent[]
    {
      span(Icon.of(icon)).withClass("tile"),
      span(b(title), each(lines)).withClass("text")
    };
  }

  /** Row that opens a page. */
  public static ContainerTag<?> linkRow(String href, String icon, String title, String detail)
  {
    return a().withHref(href).withClass("row")
      .with(rowStart(icon, title, span(detail)))
      .with(Icon.of("caret-right"));
  }

  public static DomContent state(boolean ok, String text)
  {
    return span(text).withClass(ok ? "state" : "state bad");
  }

  public static DomContent searchField(String id, String placeholder, String onInput)
  {
    return div().withClass("search").with(
      Icon.of("magnifying-glass"),
      input().withType("text").withId(id).withPlaceholder(placeholder)
        .attr("aria-label", placeholder)
        .attr("oninput", onInput)
    );
  }

  static DomContent field(String name, String label, String value, String placeholder, boolean fixed)
  {
    return div(
      label(label).attr("for", "f-" + name),
      input().withType("text").withName(name).withId("f-" + name).withValue(value).withPlaceholder(placeholder)
        .withCondReadonly(fixed)
    );
  }

  /** Name of the person an entry belongs to, null if it is not assigned. */
  static String userName(List<UserStore.User> users, Integer userId)
  {
    if (userId == null) return null;
    return users.stream().filter(u -> u.id() == userId).map(UserStore.User::name).findFirst().orElse(null);
  }

  /** Line "User: name" with a link to the person, for the form of a SmartCard or KeePass entry. */
  static DomContent userLink(List<UserStore.User> users, Integer userId)
  {
    String name = userName(users, userId);
    return name == null
      ? text("\u00a0· Not assigned to a user")
      : span(text("\u00a0· User:\u00a0"), a(name).withHref("/admin/user?select=" + userId).withClass("link"));
  }

  /** Button "Create user" for an entry that is not assigned; its form is createUserForm, outside of the entry's form. */
  static DomContent createUserButton(List<UserStore.User> users, Integer userId)
  {
    return userName(users, userId) != null ? text("")
      : button(Icon.of("user"), text("Create user")).withType("submit").withClass("button").attr("form", "user-create");
  }

  static DomContent createUserForm(String type, int id)
  {
    return form().withId("user-create").withMethod("post").withAction("/admin/user/create").with(
      input().withType("hidden").withName("type").withValue(type),
      input().withType("hidden").withName("id").withValue(String.valueOf(id)));
  }

  /** Popup with the QR code for the phone, opened with openQR(), closed with the X, a click beside it or Escape. */
  static DomContent qrDialog(String imgId, DomContent... details)
  {
    return div().withId("qr-modal").withClass("dialog").attr("onclick", "if(event.target===this)closeQR()").with(
      div().withClass("group pad").with(
        div().withClass("head").with(
          h2("QR code for the phone"),
          button(Icon.of("x")).withType("button").withClass("close").withId("qr-close").attr("aria-label", "Close")
            .attr("onclick", "closeQR()")
        ),
        div().withClass("qr").with(
          img().withId(imgId).withAlt("QR code"),
          div(b("Scan with the Phrase-Lock app")).with(details)
        )
      )
    );
  }

  static final String QR_DIALOG_JS =
    "function openQR(){document.getElementById('qr-modal').style.display='flex';document.getElementById('qr-close').focus();}\n" +
    "function closeQR(){document.getElementById('qr-modal').style.display='none';}\n" +
    "document.addEventListener('keydown',function(e){if(e.key==='Escape')closeQR();});\n";

  /** Message for the parameter error of a redirect. */
  static DomContent errorNote(String error)
  {
    if (error == null) return text("");
    String message = switch (error)
    {
      case "name-missing"     -> "Not saved: a name is required.";
      case "email-missing"    -> "Not saved: an email is required.";
      case "email-taken"      -> "Not saved: this email is already used by another entry.";
      case "username-missing" -> "Not saved: a username is required.";
      case "username-taken"   -> "Not saved: this username is already used by another SmartCard.";
      case "username-fixed"   -> "Not saved: there are certificates for the current username.";
      case "user-exists"      -> "No user created: there is already a user with this email. Assign the entry on the page Users.";
      case "assigned"         -> "Not assigned: the entry already belongs to another user.";
      default                 -> "Not saved. See the log of plp-admin.";
    };
    return div(Icon.of("warning"), div(message)).withClass("note warn");
  }

  /** Escapes a value for a string literal in JavaScript. */
  static String esc(String s)
  {
    return s.replace("\\", "\\\\").replace("\"", "\\\"").replace("'", "\\'");
  }

  private static DomContent each(DomContent... content)
  {
    return j2html.TagCreator.each(content);
  }
}
