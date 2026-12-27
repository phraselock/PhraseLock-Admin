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

    return Page.render(visitor, "SmartCards", Paths.SMARTCARD,
      text("Each SmartCard has a Windows account and certificates for the virtual smart card on the phone. The QR code delivers them."),
      SCRIPT,
      Page.errorNote(ErrorCode.of(error)),
      div().withClass("group key-encryption").with(KeyEncryptionPage.link(keyState, keys)),

      div().withClass("split").with(

        // ── Search + list ─────────────────────────────────────────────────
        div(
          Page.searchField(Paths.SMARTCARD, Paths.PARAM_SEARCH, search, "Search name, username or email…", LIST,
            Page.hiddenSelect(selected != null ? selected.id() : 0)),
          div().withClass("group").with(
            Page.results(LIST, users, search, text("No SmartCards yet."), u ->
              Page.linkRow(Paths.select(Paths.SMARTCARD, u.id(), search), "identification-card", u.name(), u.username() + "@" + u.domain())
                .withClass(selected != null && selected.id() == u.id() ? "row selected" : "row")),
            a().withHref(Paths.SMARTCARD).withClass("row")
              .with(Page.rowStart("plus", "New SmartCard", span("Create an entry")))
          )
        ),

        div(
          // ── Form ────────────────────────────────────────────────────────
          Page.groupTitle(selected != null ? "Edit SmartCard" : "New SmartCard"),
          form().withMethod("post").withAction(Paths.SMARTCARD_SAVE).withClass("group pad").with(
            input().withType("hidden").withName("id").withValue(fId),
            div().withClass("fields").with(
              Page.field("name",     "Name",                              selected != null ? selected.name()     : "", "e.g. Jane Doe", false),
              Page.field("username", "Username (SAM account name)",       selected != null ? selected.username() : "", "e.g. jane.doe", !certs.isEmpty()),
              Page.field("email",    "Email",                             selected != null ? selected.email()    : "", "e.g. jane.doe@company.com", false),
              Page.field("domain",   "Domain (for UPN: username@domain)", selected != null ? selected.domain()   : defaultDomain, "e.g. example.com", false)
            ),
            div().withClass("actions").with(
              button("Save").withType("submit").withClass("button main"),
              selected == null ? text("") : Page.createUserButton(owner),
              selected == null ? text("") : span(text("Updated " + selected.updatedAt()), Page.userLink(owner),
                text(certs.isEmpty() ? "" : " · The username is fixed while there are certificates for it.")).withClass("muted"),
              selected == null ? text("") : button(Icon.of("trash"), text("Delete SmartCard")).withType("submit")
                .withClass("button danger push")
                .attr("form", "user-delete")
                .attr("data-confirm", "Delete SmartCard " + selected.username() + "?")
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
      Page.groupTitle("Certificates of " + upn),
      div().withClass("group").with(
        certs.isEmpty()
          ? p("None issued yet.").withClass("empty")
          : div().withClass("scroll").with(each(certs, c -> certRow(user, c, locked))),
        div().withClass("row").with(
          div().withClass("actions").withStyle("flex:1;").with(
            locked ? text("") : form().withMethod("post").withAction(Paths.SMARTCARD_CERT_ISSUE).with(
              input().withType("hidden").withName("user").withValue(String.valueOf(user.id())),
              button(Icon.of("plus"), text("Issue new certificate…")).withType("submit").withClass("button")
                .attr("data-confirm", "Issue a new certificate for " + upn + " now?")
            ),
            span().withClass("ttl push").with(
              label("QR code valid for (minutes)").attr("for", "qr-ttl"),
              input().withType("number").withId("qr-ttl").withValue(String.valueOf(defaultTtl)).attr("min", "1")
            )
          )
        )
      ),

      Page.qrDialog("enroll-qr",
        div("Setup → SmartCard → Plus"),
        p("").withId("enroll-exp").withClass("muted"),
        pre().withId("enroll-json").withClass("mono"))
    );
  }

  private static DomContent certRow(SmartCardUserStore.User user, SmartCardCertStore.Cert c, boolean locked)
  {
    boolean revoked = SmartCardCertStore.REVOKED.equals(c.status());
    return div().withClass(revoked ? "row certificate off" : "row certificate").with(
      Page.rowStart(revoked ? "prohibit" : "certificate", "Valid until " + c.notAfter(),
        span("Issued " + c.issuedAt() + " · " + c.keyInfo()),
        span("Serial " + c.serialHex().substring(0, Math.min(SERIAL_SHOWN, c.serialHex().length())) + "…")
          .withTitle(c.serialHex()).withClass("mono"),
        span("GUID " + (c.guid() != null ? c.guid() : "–")).withClass("mono"),
        Page.state(!revoked, revoked ? "Revoked " + c.revokedAt() : "Active"))
    ).with(
      span().withClass("actions").with(
        c.deliverable() && !revoked && !locked
          ? button(Icon.of("qr-code"), text("QR code")).withType("button").withClass("button small main cert-qr")
              .attr("data-url", Paths.SMARTCARD_QR).attr("data-serial", c.serialHex())
          : text(""),
        c.deliverable() && !revoked && !locked
          ? button("P12").withType("button").withClass("button small cert-p12")
              .attr("data-url", Paths.SMARTCARD_CERT_P12).attr("data-serial", c.serialHex()).attr("data-upn", c.upn())
          : text(""),
        form().withMethod("post")
          .withAction(revoked ? Paths.SMARTCARD_CERT_REINSTATE : Paths.SMARTCARD_CERT_REVOKE).with(
            input().withType("hidden").withName("serial").withValue(c.serialHex()),
            input().withType("hidden").withName("user").withValue(String.valueOf(user.id())),
            button(revoked ? "Reinstate" : "Revoke").withType("submit")
              .withClass(revoked ? "button small" : "button small danger")),
        revoked
          ? form().withMethod("post").withAction(Paths.SMARTCARD_CERT_DELETE).with(
              input().withType("hidden").withName("serial").withValue(c.serialHex()),
              input().withType("hidden").withName("user").withValue(String.valueOf(user.id())),
              button("Delete").withType("submit").withClass("button small danger")
                .attr("data-confirm", "Delete this revoked certificate? Its entry also disappears from the CRL."))
          : text("")
      )
    );
  }
}
