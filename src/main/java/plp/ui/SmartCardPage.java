package plp.ui;

import j2html.tags.DomContent;
import plp.config.Paths;
import plp.lib.Found;
import plp.lib.KeyProtection;
import plp.lib.SmartCardCertStore;
import plp.lib.SmartCardUserStore;
import plp.lib.UserStore;

import java.util.List;

import static j2html.TagCreator.*;
import static plp.ui.Text.*;

public class SmartCardPage
{
  private static final String SCRIPT = "smartcard.js";
  private static final String LIST   = "user-list";

  /** Digits of the serial number shown in the list. */
  private static final int SERIAL_SHOWN = 12;

  public static String render(Visitor visitor, Found<SmartCardUserStore.User> users, String search, SmartCardUserStore.User selected,
                              UserStore.User owner, String defaultDomain, List<SmartCardCertStore.Cert> certs, KeyProtection.State keyState, int keys,
                              int defaultTtl, String error)
  {
    boolean locked = keyState == KeyProtection.State.LOCKED;
    String fId    = selected != null ? String.valueOf(selected.id()) : "";

    return Page.render(visitor, SMARTCARDS.of(), Paths.SMARTCARD,
      text(SMARTCARDS_EXPLAIN.of()),
      SCRIPT,
      Page.errorNote(ErrorCode.of(error)),
      div().withClass("group key-encryption").with(KeyEncryptionPage.link(keyState, keys)),

      div().withClass("split").with(

        // ── Search + list ─────────────────────────────────────────────────
        div(
          Page.searchField(Paths.SMARTCARD, Paths.PARAM_SEARCH, search, SMARTCARDS_SEARCH.of(), LIST,
            Page.hiddenSelect(selected != null ? selected.id() : 0)),
          div().withClass("group").with(
            Page.results(LIST, users, search, text(SMARTCARDS_NONE.of()), u ->
              Page.linkRow(Paths.select(Paths.SMARTCARD, u.id(), search), "identification-card", u.name(), u.username() + "@" + u.domain())
                .withClass(selected != null && selected.id() == u.id() ? "row selected" : "row")),
            a().withHref(Paths.SMARTCARD).withClass("row")
              .with(Page.rowStart("plus", SMARTCARD_NEW.of(), span(CREATE_ENTRY.of())))
          )
        ),

        div(
          // ── Form ────────────────────────────────────────────────────────
          Page.groupTitle((selected != null ? SMARTCARD_EDIT : SMARTCARD_NEW).of()),
          form().withMethod("post").withAction(Paths.SMARTCARD_SAVE).withClass("group pad").with(
            input().withType("hidden").withName("id").withValue(fId),
            div().withClass("fields").with(
              Page.field("name",     NAME.of(),                              selected != null ? selected.name()     : "", NAME_EXAMPLE.of(), false),
              Page.field("username", SMARTCARD_USERNAME.of(),       selected != null ? selected.username() : "", SMARTCARD_USERNAME_EXAMPLE.of(), !certs.isEmpty()),
              Page.field("email",    EMAIL.of(),                             selected != null ? selected.email()    : "", EMAIL_EXAMPLE.of(), false),
              Page.field("domain",   SMARTCARD_DOMAIN.of(), selected != null ? selected.domain()   : defaultDomain, SMARTCARD_DOMAIN_EXAMPLE.of(), false)
            ),
            div().withClass("actions").with(
              button(SAVE.of()).withType("submit").withClass("button main"),
              selected == null ? text("") : Page.createUserButton(owner),
              selected == null ? text("") : span(text(UPDATED_AT.of(selected.updatedAt())), Page.userLink(owner),
                text(certs.isEmpty() ? "" : " · " + SMARTCARD_USERNAME_FIXED.of())).withClass("muted"),
              selected == null ? text("") : button(Icon.of("trash"), text(SMARTCARD_DELETE.of())).withType("submit")
                .withClass("button danger push")
                .attr("form", "user-delete")
                .attr("data-confirm", SMARTCARD_DELETE_QUESTION.of(selected.username()))
            )
          ),
          selected == null ? text("") : Page.createUserForm(UserStore.SMARTCARD, selected.id()),
          selected == null ? text("") : form().withId("user-delete").withMethod("post")
            .withAction(Paths.SMARTCARD_DELETE)
            .with(input().withType("hidden").withName("id").withValue(fId)),

          // ── Issued certificates of the selected SmartCard ───────────────
          selected == null ? text("") : certSection(selected, certs, locked, defaultTtl)
        )
      )
    );
  }

  private static DomContent certSection(SmartCardUserStore.User user, List<SmartCardCertStore.Cert> certs, boolean locked, int defaultTtl)
  {
    String upn = user.username() + "@" + user.domain();
    return div(
      Page.groupTitle(CARD_CERTS.of(upn)),
      div().withClass("group").with(
        certs.isEmpty()
          ? p(CARD_CERTS_NONE.of()).withClass("empty")
          : div().withClass("scroll").with(each(certs, c -> certRow(user, c, locked))),
        div().withClass("row").with(
          div().withClass("actions").withStyle("flex:1;").with(
            locked ? text("") : form().withMethod("post").withAction(Paths.SMARTCARD_CERT_ISSUE).with(
              input().withType("hidden").withName("user").withValue(String.valueOf(user.id())),
              button(Icon.of("plus"), text(CARD_CERT_ISSUE.of())).withType("submit").withClass("button")
                .attr("data-confirm", CARD_CERT_ISSUE_QUESTION.of(upn))
            ),
            span().withClass("ttl push").with(
              label(CARD_QR_MINUTES.of()).attr("for", "qr-ttl"),
              input().withType("number").withId("qr-ttl").withValue(String.valueOf(defaultTtl)).attr("min", "1")
            )
          )
        )
      ),

      Page.qrDialog("enroll-qr",
        div(CARD_QR_WHERE.of()),
        p("").withId("enroll-exp").withClass("muted").attr("data-text", VALID_UNTIL.of()),
        pre().withId("enroll-json").withClass("mono"))
    );
  }

  private static DomContent certRow(SmartCardUserStore.User user, SmartCardCertStore.Cert c, boolean locked)
  {
    boolean revoked = SmartCardCertStore.REVOKED.equals(c.status());
    return div().withClass(revoked ? "row certificate off" : "row certificate").with(
      Page.rowStart(revoked ? "prohibit" : "certificate", VALID_UNTIL.of(c.notAfter()),
        span(ISSUED_AT.of(c.issuedAt()) + " · " + c.keyInfo()),
        span(SERIAL.of(c.serialHex().substring(0, Math.min(SERIAL_SHOWN, c.serialHex().length()))))
          .withTitle(c.serialHex()).withClass("mono"),
        span(CARD_CERT_GUID.of(c.guid() != null ? c.guid() : "–")).withClass("mono"),
        Page.state(!revoked, revoked ? CARD_CERT_REVOKED_AT.of(c.revokedAt()) : CARD_CERT_ACTIVE.of()))
    ).with(
      span().withClass("actions").with(
        c.deliverable() && !revoked && !locked
          ? button(Icon.of("qr-code"), text(QR_CODE.of())).withType("button").withClass("button small main cert-qr")
              .attr("data-url", Paths.SMARTCARD_QR).attr("data-error", ERROR.of()).attr("data-serial", c.serialHex())
          : text(""),
        c.deliverable() && !revoked && !locked
          ? button(CARD_P12.of()).withType("button").withClass("button small cert-p12")
              .attr("data-url", Paths.SMARTCARD_CERT_P12).attr("data-serial", c.serialHex()).attr("data-upn", c.upn())
              .attr("data-question", CARD_P12_PASSWORD.of(c.upn())).attr("data-error", ERROR.of())
          : text(""),
        form().withMethod("post")
          .withAction(revoked ? Paths.SMARTCARD_CERT_REINSTATE : Paths.SMARTCARD_CERT_REVOKE).with(
            input().withType("hidden").withName("serial").withValue(c.serialHex()),
            input().withType("hidden").withName("user").withValue(String.valueOf(user.id())),
            button((revoked ? CARD_CERT_REINSTATE : CARD_CERT_REVOKE).of()).withType("submit")
              .withClass(revoked ? "button small" : "button small danger")),
        revoked
          ? form().withMethod("post").withAction(Paths.SMARTCARD_CERT_DELETE).with(
              input().withType("hidden").withName("serial").withValue(c.serialHex()),
              input().withType("hidden").withName("user").withValue(String.valueOf(user.id())),
              button(DELETE.of()).withType("submit").withClass("button small danger")
                .attr("data-confirm", CARD_CERT_DELETE_QUESTION.of()))
          : text("")
      )
    );
  }
}
