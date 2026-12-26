package plp.ui;

import j2html.tags.DomContent;
import plp.config.AppConfig;
import plp.config.Paths;
import plp.lib.CredentialDao;
import plp.lib.KeePassUserStore;
import plp.lib.PendingUserDao;
import plp.lib.SmartCardUserStore;
import plp.lib.UserStore;

import java.util.List;
import java.util.Objects;

import static j2html.TagCreator.*;

/**
 * The persons and what is assigned to them. SmartCards and KeePass entries are created and edited on their own pages
 * (SmartCardPage, KeePassPage), here they are only assigned. FIDO keys always belong to a person (FidoPage).
 */
public class UserPage
{
  /** SmartCard or KeePass entry as a line on this page. */
  private record Entry(int id, Integer userId, String title, String detail) {}

  public static String render(Visitor visitor, List<UserStore.User> users, UserStore.User selected, List<SmartCardUserStore.User> smartcard,
                              List<KeePassUserStore.User> keepass, PendingUserDao.PendingUser fido,
                              List<CredentialDao.CredentialSummary> keys, int activeCertificates, boolean showArchived, String error)
  {
    boolean archived = showArchived || selected != null && selected.archived();
    List<UserStore.User> shown = users.stream().filter(u -> archived || !u.archived()).toList();
    long hidden = users.stream().filter(UserStore.User::archived).count();

    List<Entry> cards = smartcard.stream()
      .map(e -> new Entry(e.id(), e.userId(), e.name(), e.username() + "@" + e.domain())).toList();
    List<Entry> accesses = keepass.stream()
      .map(e -> new Entry(e.id(), e.userId(), e.name(), e.qrLabel().isBlank() ? e.email() : e.qrLabel())).toList();

    return Page.render(visitor, "Users", Paths.USER,
      text("The persons, and which SmartCard, KeePass entry and FIDO keys belong to them."),
      FILTER_JS,
      ErrorCode.of(error) == ErrorCode.IN_USE && selected != null ? inUseNote(selected) : Page.errorNote(ErrorCode.of(error)),
      div().withClass("split").with(
        div(
          Page.searchField("user-search", "Search name or email…", "filterUsers()"),
          div().withClass("group").with(
            shown.isEmpty()
              ? p("No users yet.").withClass("empty")
              : div().withId("user-list").withClass("scroll").with(each(shown, u ->
                  Page.linkRow(Paths.select(Paths.USER, u.id()) + (archived ? "&" + Paths.PARAM_ARCHIVED + "=1" : ""), "user", u.name(),
                      u.archived() ? "Archived " + u.archivedAt() : assigned(u))
                    .withClass((selected != null && selected.id() == u.id() ? "row selected" : "row") + (u.archived() ? " off" : ""))
                    .attr("data-search", u.name() + " " + u.email()))),
            a().withHref(Paths.USER).withClass("row")
              .with(Page.rowStart("plus", "New User", span("Create an entry")))
          ),
          hidden == 0 ? text("") : a(archived ? "Hide archived" : "Show archived (" + hidden + ")").withClass("link archived-link")
            .withHref(archived ? Paths.USER : Paths.USER + "?" + Paths.PARAM_ARCHIVED + "=1")
        ),
        div(
          Page.groupTitle(selected == null ? "New User" : selected.archived() ? "Archived User" : "Edit User"),
          form(selected, archiveQuestion(selected, activeCertificates, accesses)),
          selected == null ? text("") : assignSection(users, selected, UserStore.SMARTCARD, "SmartCard", "identification-card",
            Paths.SMARTCARD, cards),
          selected == null ? text("") : assignSection(users, selected, UserStore.KEEPASS, "KeePass", "vault",
            Paths.KEEPASS, accesses),
          fido == null || !AppConfig.isWebAuthnEnabled() && keys.isEmpty() ? text("") : fidoSection(visitor, fido, keys),
          selected == null || selected.archived() ? text("") : adminSection(selected, keys.isEmpty())
        )
      )
    );
  }

  private static String assigned(UserStore.User u)
  {
    String s = UserStore.getInstance().references(u.id()).text();
    return (u.admin() ? "Administrator · " : "") + (s.isEmpty() ? "Nothing assigned" : s);
  }

  private static DomContent inUseNote(UserStore.User user)
  {
    return div(Icon.of("warning"), div("Not deleted, still assigned to this user: " + UserStore.getInstance().references(user.id()).text() + ". " +
      "Unassign SmartCard and KeePass entries and delete FIDO keys first, or archive the user.")).withClass("note warn");
  }

  /** What archiving blocks and what it does not block. */
  private static String archiveQuestion(UserStore.User user, int activeCertificates, List<Entry> accesses)
  {
    if (user == null) return "";
    String q = "Archive " + user.name() + "? The user and everything assigned disappear from the lists, nothing is deleted. " +
      "FIDO keys can no longer sign in.";
    if (activeCertificates > 0)
    {
      q += " " + (activeCertificates == 1 ? "1 active SmartCard certificate stays" : activeCertificates + " active SmartCard certificates stay") +
        " valid: revoke first if the card must no longer work.";
    }
    if (accesses.stream().anyMatch(e -> Objects.equals(e.userId(), user.id())))
    {
      q += " Phones that are already set up for KeePass keep syncing.";
    }
    return q;
  }

  private static DomContent form(UserStore.User user, String archiveQuestion)
  {
    boolean archived = user != null && user.archived();
    return div(
      j2html.TagCreator.form().withMethod("post").withAction(Paths.USER_SAVE).withClass("group pad").with(
        input().withType("hidden").withName("id").withValue(user != null ? String.valueOf(user.id()) : ""),
        div().withClass("fields").with(
          Page.field("name",  "Name",  user != null ? user.name()  : "", "e.g. Jane Doe", archived),
          Page.field("email", "Email", user != null ? user.email() : "", "e.g. jane.doe@company.com", archived)
        ),
        div().withClass("actions").with(
          archived ? button("Restore").withType("submit").withClass("button main").attr("form", "user-restore")
                   : button("Save").withType("submit").withClass("button main"),
          user == null ? text("") : span(archived ? "Archived " + user.archivedAt() : "Updated " + user.updatedAt()).withClass("muted"),
          user == null || archived ? text("") : button("Archive user").withType("submit").withClass("button push")
            .attr("form", "user-archive")
            .attr("onclick", "return confirm('" + Page.esc(archiveQuestion) + "')"),
          user == null ? text("") : button(Icon.of("trash"), text("Delete user")).withType("submit")
            .withClass(archived ? "button danger push" : "button danger")
            .attr("form", "user-delete")
            .attr("onclick", "return confirm('Delete " + Page.esc(user.name()) + "?')")
        )
      ),
      user == null ? text("") : each(
        actionForm("user-archive", Paths.USER_ARCHIVE, user),
        actionForm("user-restore", Paths.USER_RESTORE, user),
        actionForm("user-delete",  Paths.USER_DELETE,  user))
    );
  }

  /** Form of a button that is outside of it. */
  private static DomContent actionForm(String id, String path, UserStore.User user)
  {
    return j2html.TagCreator.form().withId(id).withMethod("post").withAction(path)
      .with(input().withType("hidden").withName("id").withValue(String.valueOf(user.id())));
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
            a("Open").withHref(Paths.select(page, e.id())).withClass("button small"),
            user.archived() ? text("") : j2html.TagCreator.form().withMethod("post").withAction(Paths.USER_UNASSIGN).with(
              input().withType("hidden").withName("type").withValue(type),
              input().withType("hidden").withName("id").withValue(String.valueOf(e.id())),
              input().withType("hidden").withName("user").withValue(String.valueOf(user.id())),
              button("Unassign").withType("submit").withClass("button small"))
          )
        )),
        free.isEmpty() || user.archived()
          ? (own.isEmpty() && user.archived() ? p("Nothing assigned.").withClass("empty") : own.isEmpty() ? p(text("Nothing to assign. Create an entry first: "), a(title).withHref(page).withClass("link")).withClass("empty") : text(""))
          : j2html.TagCreator.form().withMethod("post").withAction(Paths.USER_ASSIGN).withClass("row assign").with(
              input().withType("hidden").withName("type").withValue(type),
              input().withType("hidden").withName("user").withValue(String.valueOf(user.id())),
              select().withName("id").attr("aria-label", "Assign " + title).with(
                option("Select " + title + "…").withValue(""),
                each(free, e -> option(e.title() + " – " + e.detail()).withValue(String.valueOf(e.id())))),
              button("Assign").withType("submit").withClass("button"))
      )
    );
  }

  /** The registered keys and the code to register another one. */
  private static DomContent fidoSection(Visitor visitor, PendingUserDao.PendingUser user, List<CredentialDao.CredentialSummary> keys)
  {
    return div(
      Page.groupTitle("FIDO Keys"),
      div().withClass("group").with(
        each(keys, k -> div().withClass("row certificate")
          .with(Page.rowStart("key", k.displayName() != null && !k.displayName().isBlank() ? k.displayName() : "Key",
            span((k.authenticator() != null ? k.authenticator() + " · " : "") + "Registered " + FidoPage.formatDate(k.createdAt()))))
          .with(span().withClass("actions").with(a("Open").withHref(FidoPage.userUrl(user)).withClass("button small")))),
        user.archived()
          ? (keys.isEmpty() ? p("No keys.").withClass("empty") : text(""))
          : user.email().isEmpty()
            ? p("An email is required to register a key.").withClass("empty")
            : div().withClass("row certificate").with(Page.rowStart("plus", "Registration code", span("To register a key"))).with(
                FidoPage.codeCell(user, FidoPage.BACK_USER),
                span().withClass("actions").with(FidoPage.newCodeForm(user, FidoPage.BACK_USER))),
        user.archived() || user.email().isEmpty() || !AppConfig.isWebAuthnEnabled() ? text("")
          : div().withClass("row").with(Page.rowStart("device-mobile", "Registration page", span(FidoPage.registerLink(visitor))))
      )
    );
  }

  /** May the person sign in to this admin UI? */
  private static DomContent adminSection(UserStore.User user, boolean noKey)
  {
    String detail = !user.admin() ? "Cannot sign in to this admin UI"
      : noKey ? "Can sign in to this admin UI as soon as a FIDO key is registered"
      : "Can sign in to this admin UI with every FIDO key above";
    String question = user.admin() ? "Remove " + user.name() + " as administrator?"
      : "Make " + user.name() + " an administrator? Administrators can see and change everything here.";
    return div(
      Page.groupTitle("Administrator"),
      div().withClass("group").with(
        div().withClass("row certificate").with(Page.rowStart("sliders-horizontal", user.admin() ? "Administrator" : "No administrator", span(detail))).with(
          span().withClass("actions").with(
            j2html.TagCreator.form().withMethod("post").withAction(Paths.USER_ADMIN).with(
              input().withType("hidden").withName("id").withValue(String.valueOf(user.id())),
              input().withType("hidden").withName("admin").withValue(user.admin() ? "0" : "1"),
              button(user.admin() ? "Remove" : "Make administrator").withType("submit").withClass("button small")
                .attr("onclick", "return confirm('" + Page.esc(question) + "')"))))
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
