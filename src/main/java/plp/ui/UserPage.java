package plp.ui;

import j2html.tags.DomContent;
import plp.lib.KeePassUserStore;
import plp.lib.SmartCardUserStore;
import plp.lib.UserStore;

import java.util.List;
import java.util.Objects;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static j2html.TagCreator.*;

/**
 * The persons and what is assigned to them. SmartCards and KeePass entries are created and edited on their own pages
 * (SmartCardPage, KeePassPage), here they are only assigned.
 */
public class UserPage
{
  /** SmartCard or KeePass entry as a line on this page. */
  private record Entry(int id, Integer userId, String title, String detail) {}

  public static String render(List<UserStore.User> users, UserStore.User selected, List<SmartCardUserStore.User> smartcard,
                              List<KeePassUserStore.User> keepass, String error)
  {
    List<Entry> cards = smartcard.stream()
      .map(e -> new Entry(e.id(), e.userId(), e.name(), e.username() + "@" + e.domain())).toList();
    List<Entry> accesses = keepass.stream()
      .map(e -> new Entry(e.id(), e.userId(), e.name(), e.qrLabel().isBlank() ? e.email() : e.qrLabel())).toList();

    return Page.render("Users", "/admin/user",
      text("The persons, and which SmartCard and KeePass entry belongs to them."),
      FILTER_JS,
      Page.errorNote(error),
      div().withClass("split").with(
        div(
          Page.searchField("user-search", "Search name or email…", "filterUsers()"),
          div().withClass("group").with(
            users.isEmpty()
              ? p("No users yet.").withClass("empty")
              : div().withId("user-list").withClass("scroll").with(each(users, u ->
                  Page.linkRow("/admin/user?select=" + u.id(), "user", u.name(), assigned(u, cards, accesses))
                    .withClass(selected != null && selected.id() == u.id() ? "row selected" : "row")
                    .attr("data-search", u.name() + " " + u.email()))),
            a().withHref("/admin/user").withClass("row")
              .with(Page.rowStart("plus", "New User", span("Create an entry")))
          )
        ),
        div(
          Page.groupTitle(selected != null ? "Edit User" : "New User"),
          form(selected),
          selected == null ? text("") : assignSection(users, selected, "smartcard", "SmartCard", "identification-card",
            "/admin/smartcard-user", cards),
          selected == null ? text("") : assignSection(users, selected, "keepass", "KeePass", "vault",
            "/admin/keepass-user", accesses)
        )
      )
    );
  }

  private static String assigned(UserStore.User u, List<Entry> cards, List<Entry> accesses)
  {
    Predicate<Entry> own = e -> Objects.equals(e.userId(), u.id());
    String s = Stream.of(cards.stream().anyMatch(own) ? "SmartCard" : null, accesses.stream().anyMatch(own) ? "KeePass" : null)
      .filter(Objects::nonNull).collect(Collectors.joining(", "));
    return s.isEmpty() ? "Nothing assigned" : s;
  }

  private static DomContent form(UserStore.User user)
  {
    return div(
      j2html.TagCreator.form().withMethod("post").withAction("/admin/user/save").withClass("group pad").with(
        input().withType("hidden").withName("id").withValue(user != null ? String.valueOf(user.id()) : ""),
        div().withClass("fields").with(
          Page.field("name",  "Name",  user != null ? user.name()  : "", "e.g. Max Mustermann", false),
          Page.field("email", "Email", user != null ? user.email() : "", "e.g. max.mustermann@company.com", false)
        ),
        div().withClass("actions").with(
          button("Save").withType("submit").withClass("button main"),
          user == null ? text("") : span("Updated " + user.updatedAt()).withClass("muted"),
          user == null ? text("") : button(Icon.of("trash"), text("Delete user")).withType("submit")
            .withClass("button danger push")
            .attr("form", "user-delete")
            .attr("onclick", "return confirm('Delete " + Page.esc(user.name()) + "? Assigned SmartCards and KeePass entries are kept.')")
        )
      ),
      user == null ? text("") : j2html.TagCreator.form().withId("user-delete").withMethod("post").withAction("/admin/user/delete")
        .with(input().withType("hidden").withName("id").withValue(String.valueOf(user.id())))
    );
  }

  /** What is assigned to the person, and a selection of the entries that belong to nobody. */
  private static DomContent assignSection(List<UserStore.User> users, UserStore.User user, String type, String title, String icon,
                                          String page, List<Entry> entries)
  {
    List<Entry> own  = entries.stream().filter(e -> Objects.equals(e.userId(), user.id())).toList();
    List<Entry> free = entries.stream().filter(e -> Page.userName(users, e.userId()) == null).toList();
    return div(
      Page.groupTitle(title),
      div().withClass("group").with(
        each(own, e -> div().withClass("row certificate").with(Page.rowStart(icon, e.title(), span(e.detail()))).with(
          span().withClass("actions").with(
            a("Open").withHref(page + "?select=" + e.id()).withClass("button small"),
            j2html.TagCreator.form().withMethod("post").withAction("/admin/user/unassign").with(
              input().withType("hidden").withName("type").withValue(type),
              input().withType("hidden").withName("id").withValue(String.valueOf(e.id())),
              input().withType("hidden").withName("user").withValue(String.valueOf(user.id())),
              button("Unassign").withType("submit").withClass("button small"))
          )
        )),
        free.isEmpty()
          ? (own.isEmpty() ? p(text("Nothing to assign. Create an entry first: "), a(title).withHref(page).withClass("link")).withClass("empty") : text(""))
          : j2html.TagCreator.form().withMethod("post").withAction("/admin/user/assign").withClass("row assign").with(
              input().withType("hidden").withName("type").withValue(type),
              input().withType("hidden").withName("user").withValue(String.valueOf(user.id())),
              select().withName("id").attr("aria-label", "Assign " + title).with(
                option("Select " + title + "…").withValue(""),
                each(free, e -> option(e.title() + " – " + e.detail()).withValue(String.valueOf(e.id())))),
              button("Assign").withType("submit").withClass("button"))
      )
    );
  }

  private static final String FILTER_JS =
    "function filterUsers(){\n" +
    "  var q=document.getElementById('user-search').value.toLowerCase();\n" +
    "  document.querySelectorAll('#user-list a.row').forEach(function(tr){\n" +
    "    tr.style.display=tr.dataset.search.toLowerCase().includes(q)?'':'none';\n" +
    "  });\n" +
    "}\n";
}
