package plp.ui;

import j2html.tags.ContainerTag;
import j2html.tags.DomContent;
import plp.config.Paths;
import plp.lib.Found;
import plp.lib.UserStore;

import java.util.Arrays;
import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.regex.MatchResult;

import static j2html.TagCreator.*;

/** Frame of all admin pages and the building blocks they share. The style is in resources/public/css/plp-admin.css. */
public class Page
{
  public static final String CONTENT_TYPE = "text/html; charset=UTF-8";
  /** Width and height of the QR code image in pixels. */
  public static final int    QR_SIZE      = 300;

  /** Script of all pages, in resources/public/js like the scripts of single pages. */
  private static final String SCRIPT = "plp-admin.js";

  /** script: file in resources/public/js that only this page needs, null if there is none. */
  public static String render(Visitor visitor, String title, String currentPath, DomContent explain, String script, DomContent... content)
  {
    return document(html().withLang(Text.language()).with(
      head(
        meta().withCharset("utf-8"),
        meta().withName("viewport").withContent("width=device-width, initial-scale=1"),
        title(title + " — plp-admin"),
        link().withRel("stylesheet").withHref(Paths.CSS + "/plp-admin.css")
      ),
      body(
        div().withClass("frame").with(
          Nav.bar(visitor, currentPath),
          main(
            h1(title),
            p(explain).withClass("explain"),
            each(content),
            Nav.footerWithVersion()
          )
        ),
        script().withSrc(Paths.JS + "/" + SCRIPT),
        script == null ? text("") : script().withSrc(Paths.JS + "/" + script)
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

  /** Row that opens a page. details: the lines below the title, empty ones are left out. */
  public static ContainerTag<?> linkRow(String href, String icon, String title, String... details)
  {
    return a().withHref(href).withClass("row")
      .with(rowStart(icon, title, Arrays.stream(details).filter(d -> !d.isEmpty()).map(d -> span(d)).toArray(DomContent[]::new)))
      .with(Icon.of("caret-right"));
  }

  public static DomContent state(boolean ok, String text)
  {
    return span(text).withClass(ok ? "state" : "state bad");
  }

  /**
   * Search field of a list; plp-admin.js replaces the list while typing. results: id of the list.
   * hidden: further parameters of the page that have to stay.
   */
  static DomContent searchField(String page, String param, String search, String placeholder, String results, DomContent... hidden)
  {
    return form().withMethod("get").withAction(page).withClass("search").attr("data-results", results).with(hidden).with(
      Icon.of("magnifying-glass"),
      input().withType("text").withName(param).withValue(search).withPlaceholder(placeholder)
        .attr("autocomplete", "off")
        .attr("aria-label", placeholder)
    );
  }

  static DomContent hidden(String name, String value)
  {
    return input().withType("hidden").withName(name).withValue(value);
  }

  /** The selected entry as a parameter of the search, so that it stays marked in the list. */
  static DomContent hiddenSelect(int id)
  {
    return id == 0 ? text("") : hidden(Paths.PARAM_SELECT, String.valueOf(id));
  }

  /** List of the found entries. empty: text if there are none at all. */
  static <T> DomContent results(String id, Found<T> found, String search, DomContent empty, Function<T, DomContent> row)
  {
    int shown = found.entries().size();
    return div().withId(id).withClass("results").with(
      shown == 0 ? p(search.isEmpty() ? empty : text(Text.LIST_NOTHING_FOUND.of())).withClass("empty")
        : div().withClass("scroll").with(j2html.TagCreator.each(found.entries(), row)),
      shown == found.total() ? text("") : p(more(found)).withClass("empty more"));
  }

  /** For example "100 of 1,240, use the search". */
  static String more(Found<?> found)
  {
    return Text.LIST_MORE.of(found.entries().size(), found.total());
  }

  static DomContent field(String name, String label, String value, String placeholder, boolean fixed)
  {
    return div(
      label(label).attr("for", "f-" + name),
      input().withType("text").withName(name).withId("f-" + name).withValue(value).withPlaceholder(placeholder)
        .withCondReadonly(fixed)
    );
  }

  /** Line "User: name" with a link to the person, for the form of a SmartCard or KeePass entry. owner: null if it is not assigned. */
  static DomContent userLink(UserStore.User owner)
  {
    return owner == null
      ? text("\u00a0· " + Text.OWNER_NONE.of())
      : span(text("\u00a0· " + Text.OWNER.of() + "\u00a0"), a(owner.name()).withHref(Paths.select(Paths.USER, owner.id())).withClass("link"),
          text(owner.archived() ? " " + Text.OWNER_ARCHIVED.of() : ""));
  }

  /** Button Text.OWNER_CREATE.of() for an entry that is not assigned; its form is createUserForm, outside of the entry's form. */
  static DomContent createUserButton(UserStore.User owner)
  {
    return owner != null ? text("")
      : button(Icon.of("user"), text(Text.OWNER_CREATE.of())).withType("submit").withClass("button").attr("form", "user-create");
  }

  static DomContent createUserForm(String type, int id)
  {
    return form().withId("user-create").withMethod("post").withAction(Paths.USER_CREATE).with(
      input().withType("hidden").withName("type").withValue(type),
      input().withType("hidden").withName("id").withValue(String.valueOf(id)));
  }

  /** Popup with the QR code for the phone, opened with openDialog(), closed with the X, a click beside it or Escape. */
  static DomContent qrDialog(String imgId, DomContent... details)
  {
    return div().withId("qr-modal").withClass("dialog").with(
      div().withClass("group pad").with(
        div().withClass("head").with(
          h2(Text.QR_TITLE.of()),
          button(Icon.of("x")).withType("button").withClass("close").attr("aria-label", Text.CLOSE.of())
        ),
        div().withClass("qr").with(
          img().withId(imgId).withAlt(Text.QR_CODE.of()),
          div(b(Text.QR_SCAN.of())).with(details)
        )
      )
    );
  }

  /** A text whose placeholders are links or other elements. */
  static DomContent textWith(Text text, DomContent... parts)
  {
    String           pattern = text.of();
    List<DomContent> result  = new ArrayList<>();
    int              end     = 0;
    for (MatchResult m : Text.PLACEHOLDER.matcher(pattern).results().toList())
    {
      result.add(text(pattern.substring(end, m.start())));
      result.add(parts[Integer.parseInt(m.group(1))]);
      end = m.end();
    }
    result.add(text(pattern.substring(end)));
    return each(result.toArray(new DomContent[0]));
  }

  /** Message for the parameter error of a redirect. */
  static DomContent errorNote(ErrorCode error)
  {
    if (error == null) return text("");
    return div(Icon.of("warning"), div(error.message())).withClass("note warn");
  }

  private static DomContent each(DomContent... content)
  {
    return j2html.TagCreator.each(content);
  }
}
