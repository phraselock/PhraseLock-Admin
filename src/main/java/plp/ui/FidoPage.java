package plp.ui;

import j2html.tags.DomContent;
import plp.config.AppConfig;
import plp.config.Paths;
import plp.lib.CredentialDao;
import plp.lib.Found;
import plp.lib.PendingUserDao;

import java.util.List;

import static j2html.TagCreator.*;
import static plp.ui.Text.*;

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
    return Page.render(visitor, FIDO_KEYS.of(), Paths.FIDO,
      each(text(FIDO_EXPLAIN.of()),
        AppConfig.isWebAuthnEnabled() ? each(text(" "), Page.textWith(FIDO_REGISTRATION_PAGE, registerLink(visitor))) : text("")), null,
      Page.errorNote(ErrorCode.of(error)), usersCard(users, search));
  }

  public static String renderUser(Visitor visitor, PendingUserDao.PendingUser u, List<CredentialDao.CredentialSummary> credentials)
  {
    return Page.render(visitor, FIDO_KEYS.of(), Paths.FIDO,
      span(a(FIDO_ALL_USERS.of()).withHref(Paths.FIDO).withClass("link"), text(" · " + OWNER.of() + " "),
        a(u.name()).withHref(Paths.select(Paths.USER, u.id())).withClass("link"), text(u.archived() ? " " + OWNER_ARCHIVED.of() : "")), SCRIPT,
      credentialsCard(u, credentials));
  }

  // ── User list ─────────────────────────────────────────────────────────────

  private static DomContent usersCard(Found<PendingUserDao.PendingUser> users, String search)
  {
    return div(
      Page.searchField(Paths.FIDO, Paths.PARAM_SEARCH, search, USERS_SEARCH.of(), LIST),
      div().withClass("group").with(
        Page.results(LIST, users, search,
          Page.textWith(FIDO_USERS_NONE, a(USERS.of()).withHref(Paths.USER).withClass("link")), FidoPage::userRow)
      )
    );
  }

  private static DomContent userRow(PendingUserDao.PendingUser u)
  {
    String keys  = u.keyCount() == 1 ? FIDO_USER_KEY.of() : FIDO_USER_KEYS.of(u.keyCount());
    String email = u.email().isEmpty() ? FIDO_USER_NO_EMAIL.of() : u.email();
    return div().withClass("row certificate").with(
      span(Icon.of("user")).withClass("tile"),
      span().withClass("text").with(
        a(b(u.name())).withHref(userUrl(u)),
        span(email.equalsIgnoreCase(u.name()) ? keys : email + " · " + keys)
      ),
      codeCell(u, BACK_LIST),
      span().withClass("actions").with(
        a(FIDO_SHOW_KEYS.of()).withHref(userUrl(u)).withClass("button small"),
        u.email().isEmpty() ? text("") : newCodeForm(u, BACK_LIST)
      )
    );
  }

  // ── Keys of a user ────────────────────────────────────────────────────────

  private static DomContent credentialsCard(PendingUserDao.PendingUser u,
                                            List<CredentialDao.CredentialSummary> credentials)
  {
    return div(
      Page.groupTitle(FIDO_REGISTERED.of()),
      div().withClass("group").with(
        credentials.isEmpty()
          ? p(FIDO_REGISTERED_NONE.of()).withClass("empty")
          : table().withClass("keys").with(
              thead(tr(th(FIDO_KEY_NAME.of()), th(FIDO_KEY_AUTHENTICATOR.of()), th(FIDO_KEY_DOMAIN.of()), th(FIDO_KEY_REGISTERED.of()), th(""))),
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
          .attr("aria-label", FIDO_KEY_NAME.of()).attr("hidden", "")
      ),
      td(c.authenticator() != null ? c.authenticator() : "—"),
      td(c.domain() != null ? c.domain() : "—").withClass("domain"),
      td(formatDate(c.createdAt())).withClass("date"),
      td(span().withClass("actions").with(
        button(EDIT.of()).withType("button")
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
              button(SAVE.of()).withType("submit").withClass("button small main")
            ),
          button(CANCEL.of()).withType("button")
            .withClass("button small btn-cancel")
        ),
        form()
          .withAction(Paths.FIDO_KEY_DELETE)
          .withMethod("post")
          .attr("data-confirm", FIDO_KEY_DELETE_QUESTION.of())
          .with(
            input().withType("hidden").withName("id").withValue(String.valueOf(c.id())),
            input().withType("hidden").withName("user").withValue(String.valueOf(u.id())),
            button(DELETE.of()).withType("submit").withClass("button small danger")
          )
      ))
    );
  }

  // ── Registration code (also on UserPage). back: page after the click, "list" or "user" ──

  // Pending: code is shown until a key has been registered with it or the code is deleted.
  static DomContent codeCell(PendingUserDao.PendingUser u, String back)
  {
    return span().withClass("code").with(
      u.regToken().isEmpty()
        ? span(FIDO_CODE_NONE.of()).withClass("state none")
        : each(span(u.regToken()).withClass("token"), span(FIDO_CODE_PENDING.of()).withClass("state"), deleteCodeForm(u, back))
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
        button(FIDO_CODE_DELETE.of()).withType("submit").withClass("button small")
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
        button(FIDO_CODE_NEW.of()).withType("submit").withClass("button small")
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
