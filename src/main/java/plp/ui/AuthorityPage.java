package plp.ui;

import j2html.tags.DomContent;
import plp.config.Paths;
import plp.crypto.CertificateFile;
import plp.crypto.KeyFile;

import java.security.cert.X509Certificate;
import java.util.ArrayList;
import java.util.List;

import static j2html.TagCreator.*;

/** The CAs, each with its certificates and its private key: read from the file, entered here, or missing. */
public class AuthorityPage
{
  public static String render(Visitor visitor, List<CertificateFile> authorities, ErrorCode error)
  {
    return Page.render(visitor, "Certificate Authorities", Paths.AUTHORITY,
      text("Who signs the certificates, and whether the private key for it is available."), "authority.js",
      Page.errorNote(error),
      each(authorities, AuthorityPage::authority));
  }

  private static DomContent authority(CertificateFile ca)
  {
    if (ca.error() != null) return each(Page.groupTitle(ca.purpose().label), div().withClass("group").with(CertificatePage.errorRow(ca)));
    boolean available = ca.key() != null;
    return each(
      Page.groupTitle(ca.purpose().label),
      div().withId(ca.id()).withClass("group")
        .with(certificates(ca))
        .with(keyRow(ca, available), available ? text("") : keyForm(ca)));
  }

  /** The CA that signs, then the certificates above it. */
  private static List<DomContent> certificates(CertificateFile ca)
  {
    List<DomContent> rows = new ArrayList<>();
    for (X509Certificate c : ca.certificates())
    {
      boolean signs = rows.isEmpty();
      boolean root  = CertificateFile.isRoot(c);
      String  above = root ? (signs ? "No intermediate" : "Root") : CertificatePage.issuer(c);
      rows.add(CertificatePage.row("certificate", CertificatePage.nameOf(c), (signs ? ca.purpose().task : "Signs the intermediate") + " · " + above, CertificatePage.endOf(c),
        signs && ca.renewCommand() != null && CertificatePage.expiresSoon(CertificatePage.endOf(c))
          ? each(span("Renew it on the server as root:"), span(ca.renewCommand()).withClass("mono")) : text(""),
        !signs && root && ca.rootKey() != null ? rootKey(ca.rootKey()) : text("")));
    }
    return rows;
  }

  // ── Private key ───────────────────────────────────────────────────────────

  private static DomContent keyRow(CertificateFile ca, boolean available)
  {
    KeyFile file = ca.signingKey();
    DomContent state = ca.isKeyEntered() ? state("", "Entered, in memory only")
      : available ? state("ok", "Read from file")
      : state("bad", "Missing");
    String detail = ca.isKeyEntered() ? "Until \"Forget key\" is pressed or plp-admin restarts"
      : available ? file.path().toString()
      : file == null ? "ca.key is not set"
      : !file.isOnServer() ? "No file " + file.path()
      : !file.isReadable() ? "plp-admin has no right to read " + file.path()
      : "Has a password or does not belong to this CA: " + file.path();

    return div().withClass("row").with(Page.rowStart("key", "Private key of " + CertificatePage.nameOf(ca.certificates().get(0)), span(ca.purpose().keyUse), span(detail),
        ca.purpose() == CertificateFile.Purpose.API && file.isOnServer() ? deleteHint("The file does not have to stay here.", file) : text("")))
      .with(state, ca.isKeyEntered()
        ? form().withMethod("post").withAction(Paths.AUTHORITY_KEY_FORGET).with(Page.hidden("ca", ca.id()),
            button("Forget key").withType("submit").withClass("button small danger"))
        : text(""));
  }

  private static DomContent keyForm(CertificateFile ca)
  {
    String key      = "f-key-" + ca.purpose();
    String password = "f-password-" + ca.purpose();
    return form().withMethod("post").withAction(Paths.AUTHORITY_KEY).withClass("key-form pad").with(
      Page.hidden("ca", ca.id()),
      div().withClass("fields").with(
        div(
          label("Private key").attr("for", key),
          textarea().withName("key").withId(key).withClass("mono").withPlaceholder("Drop the .key file here or paste its text")
            .attr("autocomplete", "off").attr("spellcheck", "false").isRequired()
        ).withClass("wide"),
        div(
          label("Password of the key, if it has one").attr("for", password),
          input().withType("password").withName("password").withId(password).attr("autocomplete", "off"))
      ),
      input().withType("file").attr("hidden"),
      div().withClass("actions").with(
        button("Use this key").withType("submit").withClass("button main"),
        button("Choose file…").withType("button").withClass("button key-choose"))
    );
  }

  private static DomContent rootKey(KeyFile key)
  {
    return key.isOnServer() ? deleteHint("Its private key is still on this server.", key) : state("ok", "Its private key is not on this server");
  }

  private static DomContent deleteHint(String why, KeyFile key)
  {
    return each(state("", why + " Copy it to a safe place, then delete it as root:"),
      span(key.deleteCommand()).withClass("mono"));
  }

  private static DomContent state(String state, String text)
  {
    return span(text).withClass(("state " + state).trim());
  }
}
