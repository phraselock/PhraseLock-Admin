package plp.ui;

import j2html.tags.DomContent;
import plp.config.AppConfig;
import plp.config.Paths;
import plp.lib.CredentialDao;
import plp.lib.Found;
import plp.lib.KeePassUserStore;
import plp.lib.PendingUserDao;
import plp.lib.SmartCardUserStore;
import plp.lib.UserStore;

import java.util.List;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static j2html.TagCreator.*;
import static plp.ui.Text.*;

/**
 * The persons and what is assigned to them. SmartCards and KeePass entries are created and edited on their own pages
 * (SmartCardPage, KeePassPage), here they are only assigned. FIDO keys always belong to a person (FidoPage).
 */
public class UserPage
{
  private static final String LIST = "user-list";

  /** SmartCard or KeePass entry as a line on this page. */
  private record Entry(int id, String title, String detail) {}

  /** The entries of one kind: those of the person, and those that can be assigned. search: in the latter ones. */
  public record Assignable<T>(List<T> own, Found<T> free, String search) {}

  /** smartcards, keepass and fido are null if no person is selected. hidden: number of archived persons. */
  public static String render(Visitor visitor, Found<UserStore.Listed> users, String search, UserStore.User selected, int hidden, boolean archived,
                              Assignable<SmartCardUserStore.User> smartcards, Assignable<KeePassUserStore.User> keepass,
                              PendingUserDao.PendingUser fido, List<CredentialDao.CredentialSummary> keys, int activeCertificates, String error)
  {
    return Page.render(visitor, USERS.of(), Paths.USER,
      text(USERS_EXPLAIN.of()),
      null,
      ErrorCode.of(error) == ErrorCode.IN_USE && selected != null ? inUseNote(selected) : Page.errorNote(ErrorCode.of(error)),
      div().withClass("split").with(
        div(
          Page.searchField(Paths.USER, Paths.PARAM_SEARCH, search, USERS_SEARCH.of(), LIST,
            Page.hiddenSelect(selected != null ? selected.id() : 0),
            archived ? Page.hidden(Paths.PARAM_ARCHIVED, "1") : text("")),
          div().withClass("group").with(
            Page.results(LIST, users, search, text(USERS_NONE.of()), l -> userRow(l, selected, search, archived)),
            a().withHref(Paths.USER).withClass("row")
              .with(Page.rowStart("plus", USER_NEW.of(), span(CREATE_ENTRY.of())))
          ),
          hidden == 0 ? text("") : a(archived ? USERS_HIDE_ARCHIVED.of() : USERS_SHOW_ARCHIVED.of(hidden)).withClass("link archived-link")
            .withHref(archived ? Paths.USER : Paths.USER + "?" + Paths.PARAM_ARCHIVED + "=1")
        ),
        div(
          Page.groupTitle((selected == null ? USER_NEW : selected.archived() ? USER_ARCHIVED : USER_EDIT).of()),
          form(selected, archiveQuestion(selected, activeCertificates, keepass != null && !keepass.own().isEmpty())),
          selected == null ? text("") : assignSection(selected, UserStore.SMARTCARD, SMARTCARD.of(), "identification-card", Paths.SMARTCARD,
            smartcards, e -> new Entry(e.id(), e.name(), e.username() + "@" + e.domain())),
          selected == null ? text("") : assignSection(selected, UserStore.KEEPASS, KEEPASS.of(), "vault", Paths.KEEPASS,
            keepass, e -> new Entry(e.id(), e.name(), e.qrLabel().isBlank() ? e.email() : e.qrLabel())),
          fido == null || !AppConfig.isWebAuthnEnabled() && keys.isEmpty() ? text("") : fidoSection(visitor, fido, keys),
          selected == null || selected.archived() ? text("") : adminSection(selected, keys.isEmpty())
        )
      )
    );
  }

  private static DomContent userRow(UserStore.Listed l, UserStore.User selected, String search, boolean archived)
  {
    UserStore.User u = l.user();
    return Page.linkRow(Paths.select(Paths.USER, u.id(), search) + (archived ? "&" + Paths.PARAM_ARCHIVED + "=1" : ""), "user", u.name(),
        u.archived() ? ARCHIVED_AT.of(u.archivedAt()) : assigned(l))
      .withClass((selected != null && selected.id() == u.id() ? "row selected" : "row") + (u.archived() ? " off" : ""));
  }

  private static String assigned(UserStore.Listed l)
  {
    String s = references(l.references());
    return (l.user().admin() ? ADMINISTRATOR.of() + " · " : "") + (s.isEmpty() ? USER_HAS_NOTHING.of() : s);
  }

  /** For example "1 SmartCard, 2 KeePass users, 5 FIDO keys"; empty if there are none. */
  private static String references(UserStore.References r)
  {
    return Stream.of(count(r.smartcards(), USER_HAS_SMARTCARD, USER_HAS_SMARTCARDS), count(r.keepass(), USER_HAS_KEEPASS_USER, USER_HAS_KEEPASS_USERS),
        count(r.fidoKeys(), USER_HAS_FIDO_KEY, USER_HAS_FIDO_KEYS))
      .filter(s -> !s.isEmpty()).collect(Collectors.joining(", "));
  }

  private static String count(int n, Text one, Text many)
  {
    return n == 0 ? "" : n == 1 ? one.of() : many.of(n);
  }

  private static DomContent inUseNote(UserStore.User user)
  {
    return div(Icon.of("warning"), div(USER_DELETE_IN_USE.of(references(UserStore.getInstance().references(user.id()))))).withClass("note warn");
  }

  /** What archiving blocks and what it does not block. */
  private static String archiveQuestion(UserStore.User user, int activeCertificates, boolean keepass)
  {
    if (user == null) return "";
    String q = USER_ARCHIVE_QUESTION.of(user.name());
    if (activeCertificates > 0)
    {
      q += " " + count(activeCertificates, USER_ARCHIVE_CERT, USER_ARCHIVE_CERTS);
    }
    if (keepass)
    {
      q += " " + USER_ARCHIVE_KEEPASS.of();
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
          Page.field("name",  NAME.of(),  user != null ? user.name()  : "", NAME_EXAMPLE.of(), archived),
          Page.field("email", EMAIL.of(), user != null ? user.email() : "", EMAIL_EXAMPLE.of(), archived)
        ),
        div().withClass("actions").with(
          archived ? button(USER_RESTORE.of()).withType("submit").withClass("button main").attr("form", "user-restore")
                   : button(SAVE.of()).withType("submit").withClass("button main"),
          user == null ? text("") : span(archived ? ARCHIVED_AT.of(user.archivedAt()) : UPDATED_AT.of(user.updatedAt())).withClass("muted"),
          user == null || archived ? text("") : button(USER_ARCHIVE.of()).withType("submit").withClass("button push")
            .attr("form", "user-archive")
            .attr("data-confirm", archiveQuestion),
          user == null ? text("") : button(Icon.of("trash"), text(USER_DELETE.of())).withType("submit")
            .withClass(archived ? "button danger push" : "button danger")
            .attr("form", "user-delete")
            .attr("data-confirm", USER_DELETE_QUESTION.of(user.name()))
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

  /** What is assigned to the person, and a selection of the entries that belong to nobody; with a search if they are not all offered. */
  private static <T> DomContent assignSection(UserStore.User user, String type, String title, String icon, String page,
                                              Assignable<T> entries, Function<T, Entry> line)
  {
    List<Entry> own   = entries.own().stream().map(line).toList();
    Found<T>    free  = entries.free();
    String      id    = "assign-" + type;
    boolean     none  = free.total() == 0 && entries.search().isEmpty();
    boolean     large = !entries.search().isEmpty() || free.total() > free.entries().size();
    return div(
      Page.groupTitle(title),
      div().withClass("group").with(
        each(own, e -> div().withClass("row certificate").with(Page.rowStart(icon, e.title(), span(e.detail()))).with(
          span().withClass("actions").with(
            a(OPEN.of()).withHref(Paths.select(page, e.id())).withClass("button small"),
            user.archived() ? text("") : j2html.TagCreator.form().withMethod("post").withAction(Paths.USER_UNASSIGN).with(
              Page.hidden("type", type),
              Page.hidden("id", String.valueOf(e.id())),
              Page.hidden("user", String.valueOf(user.id())),
              button(USER_UNASSIGN.of()).withType("submit").withClass("button small"))
          )
        )),
        user.archived()
          ? (own.isEmpty() ? p(USER_ASSIGNED_NONE.of()).withClass("empty") : text(""))
          : none
            ? (own.isEmpty() ? p(Page.textWith(USER_ASSIGN_NO_ENTRIES, a(title).withHref(page).withClass("link"))).withClass("empty") : text(""))
            : div().withClass("assign").with(
                !large ? text("") : Page.searchField(Paths.USER, type, entries.search(), USER_ASSIGN_SEARCH.of(title), id, Page.hiddenSelect(user.id())),
                j2html.TagCreator.form().withMethod("post").withAction(Paths.USER_ASSIGN).withClass("row").with(
                  Page.hidden("type", type),
                  Page.hidden("user", String.valueOf(user.id())),
                  select().withId(id).withName("id").attr("aria-label", USER_ASSIGN_LABEL.of(title)).with(
                    option(assignHint(title, free)).withValue(""),
                    each(free.entries().stream().map(line).toList(), e -> option(e.title() + " – " + e.detail()).withValue(String.valueOf(e.id())))),
                  button(ASSIGN.of()).withType("submit").withClass("button")))
      )
    );
  }

  /** First line of the selection box. */
  private static String assignHint(String title, Found<?> free)
  {
    return free.total() == 0 ? USER_ASSIGN_NOT_FOUND.of()
      : free.total() > free.entries().size() ? USER_ASSIGN_SELECT_MORE.of(title, Page.more(free))
      : USER_ASSIGN_SELECT.of(title);
  }

  /** The registered keys and the code to register another one. */
  private static DomContent fidoSection(Visitor visitor, PendingUserDao.PendingUser user, List<CredentialDao.CredentialSummary> keys)
  {
    return div(
      Page.groupTitle(FIDO_KEYS.of()),
      div().withClass("group").with(
        each(keys, k -> div().withClass("row certificate")
          .with(Page.rowStart("key", k.displayName() != null && !k.displayName().isBlank() ? k.displayName() : USER_KEY.of(),
            span((k.authenticator() != null ? k.authenticator() + " · " : "") + USER_KEY_REGISTERED.of(FidoPage.formatDate(k.createdAt())))))
          .with(span().withClass("actions").with(a(OPEN.of()).withHref(FidoPage.userUrl(user)).withClass("button small")))),
        user.archived()
          ? (keys.isEmpty() ? p(USER_KEYS_NONE.of()).withClass("empty") : text(""))
          : user.email().isEmpty()
            ? p(USER_KEY_NEEDS_EMAIL.of()).withClass("empty")
            : div().withClass("row certificate").with(Page.rowStart("plus", USER_REGISTRATION_CODE.of(), span(USER_REGISTRATION_WHY.of()))).with(
                FidoPage.codeCell(user, FidoPage.BACK_USER),
                span().withClass("actions").with(FidoPage.newCodeForm(user, FidoPage.BACK_USER))),
        user.archived() || user.email().isEmpty() || !AppConfig.isWebAuthnEnabled() ? text("")
          : div().withClass("row").with(Page.rowStart("device-mobile", USER_REGISTRATION_PAGE.of(), span(FidoPage.registerLink(visitor))))
      )
    );
  }

  /** May the person sign in to this admin UI? */
  private static DomContent adminSection(UserStore.User user, boolean noKey)
  {
    String detail = (!user.admin() ? USER_ADMIN_NOT_ALLOWED : noKey ? USER_ADMIN_NO_KEY : USER_ADMIN_ALLOWED).of();
    String question = (user.admin() ? USER_ADMIN_REMOVE_QUESTION : USER_ADMIN_MAKE_QUESTION).of(user.name());
    return div(
      Page.groupTitle(ADMINISTRATOR.of()),
      div().withClass("group").with(
        div().withClass("row certificate").with(Page.rowStart("sliders-horizontal", (user.admin() ? ADMINISTRATOR : USER_NO_ADMIN).of(), span(detail))).with(
          span().withClass("actions").with(
            j2html.TagCreator.form().withMethod("post").withAction(Paths.USER_ADMIN).with(
              input().withType("hidden").withName("id").withValue(String.valueOf(user.id())),
              input().withType("hidden").withName("admin").withValue(user.admin() ? "0" : "1"),
              button((user.admin() ? USER_ADMIN_REMOVE : USER_ADMIN_MAKE).of()).withType("submit").withClass("button small")
                .attr("data-confirm", question))))
      )
    );
  }
}
