package plp.ui;

import j2html.tags.DomContent;
import plp.config.AppConfig;
import plp.config.Paths;
import plp.lib.CredentialDao;
import plp.lib.Found;
import plp.lib.PendingUserDao;

import java.util.List;

import static j2html.TagCreator.*;

/** FIDO keys and registration codes of the persons. The persons themselves: UserPage. */
public class FidoPage
{
  /** Page after a click on New code or Delete code. */
  public static final String BACK_USER = "user";
  public static final String BACK_LIST = "list";

  private static final String SCRIPT = "fido.js";
  private static final String LIST   = "fido-list";

  // ── Pages ─────────────────────────────────────────────────────────────────

  public static String renderUsers(Visitor visitor, Found<PendingUserDao.PendingUser> users, String search, String error)
  {
    return Page.render(visitor, "FIDO Keys", Paths.FIDO,
      each(text("Who may register a key, and the registration codes."),
        AppConfig.isWebAuthnEnabled() ? each(text(" Registration page: "), registerLink(visitor)) : text("")), null,
      Page.errorNote(ErrorCode.of(error)), usersCard(users, search));
  }

  public static String renderUser(Visitor visitor, PendingUserDao.PendingUser u, List<CredentialDao.CredentialSummary> credentials)
  {
    return Page.render(visitor, "FIDO Keys", Paths.FIDO,
      span(a("← All users").withHref(Paths.FIDO).withClass("link"), text(" · User: "),
        a(u.name()).withHref(Paths.select(Paths.USER, u.id())).withClass("link"), text(u.archived() ? " (archived)" : "")), SCRIPT,
      credentialsCard(u, credentials));
  }

  // ── User list ─────────────────────────────────────────────────────────────

  private static DomContent usersCard(Found<PendingUserDao.PendingUser> users, String search)
  {
    return div(
      Page.searchField(Paths.FIDO, Paths.PARAM_SEARCH, search, "Search name or email…", LIST),
      div().withClass("group").with(
        Page.results(LIST, users, search,
          each(text("No users yet. Create them on the page "), a("Users").withHref(Paths.USER).withClass("link"), text(".")), FidoPage::userRow)
      )
    );
  }

  private static DomContent userRow(PendingUserDao.PendingUser u)
  {
    String keys  = u.keyCount() == 1 ? "1 key" : u.keyCount() + " keys";
    String email = u.email().isEmpty() ? "No email" : u.email();
    return div().withClass("row certificate").with(
      span(Icon.of("user")).withClass("tile"),
      span().withClass("text").with(
        a(b(u.name())).withHref(userUrl(u)),
        span(email.equalsIgnoreCase(u.name()) ? keys : email + " · " + keys)
      ),
      codeCell(u, BACK_LIST),
      span().withClass("actions").with(
        a("Keys").withHref(userUrl(u)).withClass("button small"),
        u.email().isEmpty() ? text("") : newCodeForm(u, BACK_LIST)
      )
    );
  }

  // ── Keys of a user ────────────────────────────────────────────────────────

  private static DomContent credentialsCard(PendingUserDao.PendingUser u,
                                            List<CredentialDao.CredentialSummary> credentials)
  {
    return div(
      Page.groupTitle("Registered Keys"),
      div().withClass("group").with(
        credentials.isEmpty()
          ? p("No keys registered yet.").withClass("empty")
          : table().withClass("keys").with(
              thead(tr(th("Display name"), th("Authenticator"), th("Domain"), th("Registered"), th(""))),
              tbody(each(credentials, c -> credentialRow(u, c)))
            )
      )
    );
  }

  private static DomContent credentialRow(PendingUserDao.PendingUser u, CredentialDao.CredentialSummary c)
  {
    String name = c.displayName() != null ? c.displayName() : "";
    return tr(
      td(
        b(name).withClass("dn-text"),
        input().withType("text").withClass("dn-input").withValue(name)
          .attr("aria-label", "Display name").attr("hidden", "")
      ),
      td(c.authenticator() != null ? c.authenticator() : "—"),
      td(c.domain() != null ? c.domain() : "—").withClass("domain"),
      td(formatDate(c.createdAt())).withClass("date"),
      td(span().withClass("actions").with(
        button("Edit").withType("button")
          .withClass("button small btn-edit"),
        span().withClass("edit-actions").attr("hidden", "").with(
          form()
            .withAction(Paths.FIDO_KEY_RENAME)
            .withMethod("post")
            .withClass("form-rename")
            .with(
              input().withType("hidden").withName("id").withValue(String.valueOf(c.id())),
              input().withType("hidden").withName("user").withValue(String.valueOf(u.id())),
              input().withType("hidden").withName("displayName").withClass("dn-value"),
              button("Save").withType("submit").withClass("button small main")
            ),
          button("Cancel").withType("button")
            .withClass("button small btn-cancel")
        ),
        form()
          .withAction(Paths.FIDO_KEY_DELETE)
          .withMethod("post")
          .attr("data-confirm", "Delete this key?")
          .with(
            input().withType("hidden").withName("id").withValue(String.valueOf(c.id())),
            input().withType("hidden").withName("user").withValue(String.valueOf(u.id())),
            button("Delete").withType("submit").withClass("button small danger")
          )
      ))
    );
  }

  // ── Registration code (also on UserPage). back: page after the click, "list" or "user" ──

  // Pending: code is shown until a key has been registered with it or the code is deleted.
  static DomContent codeCell(PendingUserDao.PendingUser u, String back)
  {
    return span().withClass("code").with(
      u.used()
        ? (u.regToken().isEmpty()
            ? span("No code").withClass("state none")
            : span("Used").withClass("state ok"))
        : each(span(u.regToken()).withClass("token"), span("Pending").withClass("state"), deleteCodeForm(u, back))
    );
  }

  private static DomContent deleteCodeForm(PendingUserDao.PendingUser u, String back)
  {
    return form()
      .withAction(Paths.FIDO_DELETE_CODE)
      .withMethod("post")
      .with(
        input().withType("hidden").withName("id").withValue(String.valueOf(u.id())),
        input().withType("hidden").withName("back").withValue(back),
        button("Delete code").withType("submit").withClass("button small")
      );
  }

  static DomContent newCodeForm(PendingUserDao.PendingUser u, String back)
  {
    return form()
      .withAction(Paths.FIDO_NEW_CODE)
      .withMethod("post")
      .with(
        input().withType("hidden").withName("id").withValue(String.valueOf(u.id())),
        input().withType("hidden").withName("back").withValue(back),
        button("New code").withType("submit").withClass("button small")
      );
  }

  static DomContent registerLink(Visitor visitor)
  {
    return a(visitor.registerUrl()).withHref(Paths.WEBAUTHN_REGISTER_PAGE).withTarget("_blank").withClass("link");
  }

  static String userUrl(PendingUserDao.PendingUser u)
  {
    return Paths.select(Paths.FIDO, u.id());
  }

  static String formatDate(long epochSeconds)
  {
    if (epochSeconds <= 0) return "—";
    return java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
      .withZone(java.time.ZoneId.systemDefault())
      .format(java.time.Instant.ofEpochSecond(epochSeconds));
  }
}
