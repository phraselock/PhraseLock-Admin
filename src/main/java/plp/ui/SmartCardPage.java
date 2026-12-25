package plp.ui;

import j2html.tags.DomContent;
import plp.config.Paths;
import plp.lib.SmartCardCertStore;
import plp.lib.SmartCardUserStore;
import plp.lib.UserStore;

import java.util.List;

import static j2html.TagCreator.*;

public class SmartCardPage
{
  /** Digits of the serial number shown in the list. */
  private static final int SERIAL_SHOWN = 12;

  public static String render(List<SmartCardUserStore.User> all, SmartCardUserStore.User selected, String defaultDomain,
                              List<SmartCardCertStore.Cert> certs, int defaultTtl, List<UserStore.User> persons, String error)
  {
    List<SmartCardUserStore.User> users = all.stream()
      .filter(u -> !Page.isArchived(persons, u.userId()) || selected != null && selected.id() == u.id()).toList();
    String fId    = selected != null ? String.valueOf(selected.id()) : "";

    return Page.render("SmartCards", Paths.SMARTCARD,
      text("Each SmartCard has a Windows account and certificates for the virtual smart card on the phone. The QR code delivers them."),
      buildJs(),
      Page.errorNote(ErrorCode.of(error)),

      div().withClass("split").with(

        // ── Search + list ─────────────────────────────────────────────────
        div(
          Page.searchField("user-search", "Search name, username or email…", "filterUsers()"),
          div().withClass("group").with(
            users.isEmpty()
              ? p("No SmartCards yet.").withClass("empty")
              : div().withId("user-list").withClass("scroll").with(each(users, u ->
                  Page.linkRow(Paths.select(Paths.SMARTCARD, u.id()), "identification-card", u.name(), u.username() + "@" + u.domain())
                    .withClass(selected != null && selected.id() == u.id() ? "row selected" : "row")
                    .attr("data-name",     u.name())
                    .attr("data-username", u.username() + "@" + u.domain())
                    .attr("data-email",    u.email()))),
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
              Page.field("name",     "Name",                              selected != null ? selected.name()     : "", "e.g. Max Mustermann", false),
              Page.field("username", "Username (SAM account name)",       selected != null ? selected.username() : "", "e.g. mmustermann", !certs.isEmpty()),
              Page.field("email",    "Email",                             selected != null ? selected.email()    : "", "e.g. max.mustermann@company.com", false),
              Page.field("domain",   "Domain (for UPN: username@domain)", selected != null ? selected.domain()   : defaultDomain, "e.g. example.com", false)
            ),
            div().withClass("actions").with(
              button("Save").withType("submit").withClass("button main"),
              selected == null ? text("") : Page.createUserButton(persons, selected.userId()),
              selected == null ? text("") : span(text("Updated " + selected.updatedAt()), Page.userLink(persons, selected.userId()),
                text(certs.isEmpty() ? "" : " · The username is fixed while there are certificates for it.")).withClass("muted"),
              selected == null ? text("") : button(Icon.of("trash"), text("Delete SmartCard")).withType("submit")
                .withClass("button danger push")
                .attr("form", "user-delete")
                .attr("onclick", "return confirm('Delete SmartCard " + Page.esc(selected.username()) + "?')")
            )
          ),
          selected == null ? text("") : Page.createUserForm(UserStore.SMARTCARD, selected.id()),
          selected == null ? text("") : form().withId("user-delete").withMethod("post")
            .withAction(Paths.SMARTCARD_DELETE)
            .with(input().withType("hidden").withName("id").withValue(fId)),

          // ── Issued certificates of the selected SmartCard ───────────────
          selected == null ? text("") : certSection(selected, certs, defaultTtl)
        )
      )
    );
  }

  private static DomContent certSection(SmartCardUserStore.User user, List<SmartCardCertStore.Cert> certs, int defaultTtl)
  {
    String upn = user.username() + "@" + user.domain();
    return div(
      Page.groupTitle("Certificates of " + upn),
      div().withClass("group").with(
        certs.isEmpty()
          ? p("None issued yet.").withClass("empty")
          : div().withClass("scroll").with(each(certs, c -> certRow(user, c))),
        div().withClass("row").with(
          div().withClass("actions").withStyle("flex:1;").with(
            form().withMethod("post").withAction(Paths.SMARTCARD_CERT_ISSUE).with(
              input().withType("hidden").withName("user").withValue(String.valueOf(user.id())),
              button(Icon.of("plus"), text("Issue new certificate…")).withType("submit").withClass("button")
                .attr("onclick", "return confirm('Issue a new certificate for " + Page.esc(upn) + " now?')")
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

  private static DomContent certRow(SmartCardUserStore.User user, SmartCardCertStore.Cert c)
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
        c.deliverable() && !revoked
          ? button(Icon.of("qr-code"), text("QR code")).withType("button").withClass("button small main")
              .attr("onclick", "genEnrollQR('" + c.serialHex() + "')")
          : text(""),
        c.deliverable() && !revoked
          ? button("P12").withType("button").withClass("button small")
              .attr("onclick", "downloadP12('" + c.serialHex() + "','" + Page.esc(c.upn()) + "')")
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
                .attr("onclick", "return confirm('Delete this revoked certificate? Its entry also disappears from the CRL.')"))
          : text("")
      )
    );
  }

  private static String buildJs()
  {
    return Page.QR_DIALOG_JS +
      "function downloadP12(serial,upn){\n" +
      "  var pw=prompt('Password for the PKCS#12 of '+upn+':');\n" +
      "  if(!pw) return;\n" +
      "  var tok=new URLSearchParams(location.search).get('token');\n" +
      "  fetch('" + Paths.SMARTCARD_CERT_P12 + "'+(tok?'?token='+encodeURIComponent(tok):''),\n" +
      "    {method:'POST',headers:{'Content-Type':'application/x-www-form-urlencoded'},\n" +
      "     body:new URLSearchParams({serial:serial,password:pw})})\n" +
      "   .then(function(r){return r.ok?r.blob():r.text().then(function(t){throw new Error(t);});})\n" +
      "   .then(function(b){var a=document.createElement('a');a.href=URL.createObjectURL(b);\n" +
      "     a.download=upn+'.p12';a.click();URL.revokeObjectURL(a.href);})\n" +
      "   .catch(function(e){alert('Error: '+e.message);});\n" +
      "}\n" +
      "function genEnrollQR(serial){\n" +
      "  var ttl=parseInt(document.getElementById('qr-ttl').value,10)||1;\n" +
      "  var tok=new URLSearchParams(location.search).get('token');\n" +
      "  var url='" + Paths.SMARTCARD_QR + "?serial='+encodeURIComponent(serial)+'&ttl='+ttl+(tok?'&token='+encodeURIComponent(tok):'');\n" +
      "  fetch(url).then(function(r){return r.ok?r.json():r.text().then(function(t){throw new Error(t);});})\n" +
      "   .then(function(d){\n" +
      "     var img=document.getElementById('enroll-qr');\n" +
      "     img.src='data:image/png;base64,'+d.png;\n" +
      "     img.style.display='block';\n" +
      "     document.getElementById('enroll-json').textContent=JSON.stringify(d.payload,null,2);\n" +
      "     var e=new Date(Date.now()+ttl*60000);\n" +
      "     document.getElementById('enroll-exp').textContent='Valid until '+e.toLocaleString();\n" +
      "     openQR();\n" +
      "   }).catch(function(e){alert('Error: '+e.message);});\n" +
      "}\n" +
      "function filterUsers(){\n" +
      "  var q=document.getElementById('user-search').value.toLowerCase();\n" +
      "  document.querySelectorAll('#user-list a.row').forEach(function(tr){\n" +
      "    var text=(tr.dataset.name+' '+tr.dataset.username+' '+tr.dataset.email).toLowerCase();\n" +
      "    tr.style.display=text.includes(q)?'':'none';\n" +
      "  });\n" +
      "}\n";
  }
}
