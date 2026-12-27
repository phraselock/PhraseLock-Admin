package plp.ui;

import j2html.tags.DomContent;
import plp.config.ConfigKeys;
import plp.config.Paths;
import plp.crypto.CertificateFile;
import plp.crypto.KeyFile;

import java.security.cert.X509Certificate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static j2html.TagCreator.*;
import static plp.ui.Text.*;

/** The CAs, each with its certificates and its private key: read from the file, entered here, or missing. The MQTT CA also with the certificate of plp-admin. */
public class AuthorityPage
{
  /** What reads a renewed certificate only when it starts. plp-admin first: it writes the revocation list that Mosquitto reads. */
  private static final Map<CertificateFile.Purpose, String> RESTART = Map.of(
    CertificateFile.Purpose.MQTT, "plp-admin, Mosquitto",
    CertificateFile.Purpose.API,  "nginx",
    CertificateFile.Purpose.OWN,  "plp-admin");

  /** own: the certificate of plp-admin, null if the broker is used without TLS. */
  public static String render(Visitor visitor, List<CertificateFile> authorities, CertificateFile own, ErrorCode error)
  {
    CertificateFile issuer = own == null ? null : authorities.stream().filter(ca -> isIssuer(ca, own)).findFirst().orElse(null);
    return Page.render(visitor, AUTHORITIES.of(), Paths.AUTHORITY,
      text(AUTHORITIES_EXPLAIN.of()), "authority.js",
      Page.errorNote(error),
      each(authorities, ca -> authority(ca, ca == issuer ? own : null)),
      own == null || issuer != null ? text("")
        : each(Page.groupTitle(CERTIFICATE_OWN.of()), div().withClass("group").with(ownRow(own))));
  }

  /** The CA itself or its root. */
  private static boolean isIssuer(CertificateFile ca, CertificateFile own)
  {
    return ca.purpose() == CertificateFile.Purpose.MQTT && own.error() == null && ca.certificates().stream()
      .anyMatch(c -> c.getSubjectX500Principal().equals(own.certificates().get(0).getIssuerX500Principal()));
  }

  private static DomContent ownRow(CertificateFile own)
  {
    if (own.error() != null) return CertificatePage.errorRow(own);
    X509Certificate c = own.certificates().get(0);
    return CertificatePage.row("certificate", CertificatePage.nameOf(c), own.purpose().task.of() + " · " + CertificatePage.issuer(c), CertificatePage.endOf(c), renew(own));
  }

  /** own: the certificate of plp-admin if this CA has issued it, otherwise null. */
  private static DomContent authority(CertificateFile ca, CertificateFile own)
  {
    if (ca.error() != null) return each(Page.groupTitle(ca.purpose().label.of()), div().withClass("group").with(CertificatePage.errorRow(ca)));
    boolean available = ca.key() != null;
    return each(
      Page.groupTitle(ca.purpose().label.of()),
      div().withId(ca.id()).withClass("group")
        .with(certificates(ca))
        .with(keyRow(ca, available), available ? text("") : keyForm(ca), own == null ? text("") : ownRow(own)));
  }

  /** The CA that signs, then the certificates above it. */
  private static List<DomContent> certificates(CertificateFile ca)
  {
    List<DomContent> rows = new ArrayList<>();
    for (X509Certificate c : ca.certificates())
    {
      boolean signs = rows.isEmpty();
      boolean root  = CertificateFile.isRoot(c);
      String  above = root ? ((signs ? AUTHORITY_NO_INTERMEDIATE : AUTHORITY_ROOT).of()) : CertificatePage.issuer(c);
      rows.add(CertificatePage.row("certificate", CertificatePage.nameOf(c), (signs ? ca.purpose().task : AUTHORITY_ROOT_TASK).of() + " · " + above, CertificatePage.endOf(c),
        signs ? renew(ca) : text(""),
        !signs && root && ca.rootKey() != null ? rootKey(ca.rootKey()) : text("")));
    }
    return rows;
  }

  private static DomContent renew(CertificateFile file)
  {
    return file.renewCommand() == null ? text("")
      : each(span(AUTHORITY_RENEW.of(RESTART.get(file.purpose()))), span(file.renewCommand()).withClass("mono"));
  }

  // ── Private key ───────────────────────────────────────────────────────────

  private static DomContent keyRow(CertificateFile ca, boolean available)
  {
    KeyFile file = ca.signingKey();
    DomContent state = ca.isKeyEntered() ? state("", AUTHORITY_KEY_ENTERED.of())
      : available ? state("ok", AUTHORITY_KEY_FILE.of())
      : state("bad", AUTHORITY_KEY_MISSING.of());
    String detail = ca.isKeyEntered() ? AUTHORITY_KEY_UNTIL.of(AUTHORITY_KEY_FORGET.of())
      : available ? file.path().toString()
      : file == null ? AUTHORITY_KEY_NOT_SET.of(ConfigKeys.CA_KEY)
      : !file.isOnServer() ? AUTHORITY_KEY_NO_FILE.of(file.path())
      : !file.isReadable() ? AUTHORITY_KEY_NO_RIGHT.of(file.path())
      : AUTHORITY_KEY_WRONG.of(file.path());

    return div().withClass("row").with(Page.rowStart("key", AUTHORITY_KEY_OF.of(CertificatePage.nameOf(ca.certificates().get(0))), span(ca.purpose().keyUse.of()), span(detail),
        ca.purpose() == CertificateFile.Purpose.API && file.isOnServer() ? deleteHint(AUTHORITY_KEY_NOT_NEEDED.of(), file) : text("")))
      .with(state, ca.isKeyEntered()
        ? form().withMethod("post").withAction(Paths.AUTHORITY_KEY_FORGET).with(Page.hidden("ca", ca.id()),
            button(AUTHORITY_KEY_FORGET.of()).withType("submit").withClass("button small danger"))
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
          label(PRIVATE_KEY.of()).attr("for", key),
          textarea().withName("key").withId(key).withClass("mono").withPlaceholder(AUTHORITY_KEY_DROP.of())
            .attr("autocomplete", "off").attr("spellcheck", "false").isRequired()
        ).withClass("wide"),
        div(
          label(AUTHORITY_KEY_PASSWORD.of()).attr("for", password),
          input().withType("password").withName("password").withId(password).attr("autocomplete", "off"))
      ),
      input().withType("file").attr("hidden"),
      div().withClass("actions").with(
        button(AUTHORITY_KEY_USE.of()).withType("submit").withClass("button main"),
        button(AUTHORITY_KEY_CHOOSE.of()).withType("button").withClass("button key-choose"))
    );
  }

  private static DomContent rootKey(KeyFile key)
  {
    return key.isOnServer() ? deleteHint(AUTHORITY_ROOT_KEY_HERE.of(), key) : state("ok", AUTHORITY_ROOT_KEY_AWAY.of());
  }

  private static DomContent deleteHint(String why, KeyFile key)
  {
    return each(state("", why + " " + AUTHORITY_KEY_DELETE.of()),
      span(key.deleteCommand()).withClass("mono"));
  }

  private static DomContent state(String state, String text)
  {
    return span(text).withClass(("state " + state).trim());
  }
}
