package plp.ui;

import j2html.tags.DomContent;
import plp.config.Paths;
import plp.crypto.CertificateFile;
import plp.lib.DeviceCertStore;
import plp.lib.DeviceOs;
import plp.lib.Found;

import java.security.cert.X509Certificate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.List;

import static j2html.TagCreator.*;

/** Which devices have a certificate, the one of plp-admin, and new client certificates for the API. */
public class CertificatePage
{
  private static final String LIST = "certificate-list";

  /** From this many days before the end on, a certificate is marked. */
  private static final int EXPIRES_SOON_DAYS = 90;

  /** Digits of a serial number shown in the list. */
  private static final int SERIAL_SHOWN = 16;

  private static final DateTimeFormatter DATE     = DateTimeFormatter.ofPattern("yyyy-MM-dd");
  private static final DateTimeFormatter DATABASE = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
  private static final DateTimeFormatter ISSUED   = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

  /** own: null if the broker is used without TLS. */
  public static String render(Visitor visitor, List<CertificateFile> authorities, CertificateFile own, Found<DeviceCertStore.Cert> certs, String search, ErrorCode error)
  {
    return Page.render(visitor, "Certificates", Paths.CERTIFICATE,
      text("Which devices have a certificate for the MQTT broker, and new ones for the API."), null,
      Page.errorNote(error),

      each(authorities.stream().filter(f -> f.purpose() == CertificateFile.Purpose.API && f.error() == null).map(CertificatePage::newClient)),

      Page.groupTitle("Certificate of plp-admin"),
      div().withId("own-certificate").withClass("group").with(
        own == null ? p("The broker is used without TLS, no certificate is needed.").withClass("empty")
          : own.error() != null ? errorRow(own)
          : row("certificate", nameOf(own.certificates().get(0)), own.purpose().task + " · " + issuer(own.certificates().get(0)),
              endOf(own.certificates().get(0)))),

      Page.groupTitle("Issued to devices"),
      p("Certificates that were issued before this list existed are not shown.").withClass("explain"),
      Page.searchField(Paths.CERTIFICATE, Paths.PARAM_SEARCH, search, "Search device ID or serial number…", LIST),
      div().withClass("group").with(
        Page.results(LIST, certs, search, text("No certificates yet."), CertificatePage::deviceRow))
    );
  }

  // ── New client certificate for the API ────────────────────────────────────

  private static DomContent newClient(CertificateFile api)
  {
    return each(
      Page.groupTitle("New client certificate for PC, Mac or browser"),
      div().withClass("group").with(api.key() != null ? p12Form(api)
        : p(text("The private key of the API CA is missing. Enter it on the page "), a("Certificate Authorities").withHref(Paths.AUTHORITY).withClass("link"), text("."))
            .withClass("empty")));
  }

  private static DomContent p12Form(CertificateFile api)
  {
    return form().withMethod("post").withAction(Paths.CERTIFICATE_P12).withClass("pad").with(
      Page.hidden("ca", api.id()),
      div().withClass("fields").with(
        Page.field("name", "Name", api.name(), "", false),
        div(
          label("Password for the .p12").attr("for", "f-password"),
          input().withType("password").withName("password").withId("f-password").attr("autocomplete", "new-password").isRequired())
      ),
      div().withClass("actions").with(
        button("Create .p12").withType("submit").withClass("button main"),
        span("The file is downloaded and not kept on the server.").withClass("muted"))
    );
  }

  private static DomContent deviceRow(DeviceCertStore.Cert c)
  {
    DeviceOs os = DeviceOs.of(c.os());
    return row(os == null || os.phone ? "device-mobile" : "laptop", c.devId(),
      (os == null ? c.os() : os.label) + " · Issued " + LocalDateTime.parse(c.issuedAt(), DATABASE).format(ISSUED)
        + " · Serial " + c.serialHex().substring(0, Math.min(SERIAL_SHOWN, c.serialHex().length())) + "…",
      LocalDateTime.parse(c.notAfter(), DATABASE));
  }

  static DomContent errorRow(CertificateFile file)
  {
    return div().withClass("row off").with(Page.rowStart("certificate", file.purpose().label, span(file.error())));
  }

  static DomContent row(String icon, String title, String detail, LocalDateTime end, DomContent... more)
  {
    return div().withClass("row").with(Page.rowStart(icon, title, span(detail), each(more))).with(validity(end));
  }

  static boolean expiresSoon(LocalDateTime end)
  {
    return ChronoUnit.DAYS.between(LocalDateTime.now(), end) < EXPIRES_SOON_DAYS;
  }

  private static DomContent validity(LocalDateTime end)
  {
    LocalDateTime now = LocalDateTime.now();
    if (end.isBefore(now)) return Page.state(false, "Expired " + end.format(DATE));
    long days = ChronoUnit.DAYS.between(now, end);
    if (!expiresSoon(end)) return span("Until " + end.format(DATE)).withClass("state ok");
    return Page.state(true, days == 0 ? "Expires within a day" : "Expires in " + days + (days == 1 ? " day" : " days"));
  }

  static LocalDateTime endOf(X509Certificate c)
  {
    return LocalDateTime.ofInstant(c.getNotAfter().toInstant(), ZoneId.systemDefault());
  }

  static String nameOf(X509Certificate c)
  {
    return CertificateFile.nameOf(c.getSubjectX500Principal());
  }

  static String issuer(X509Certificate c)
  {
    return "Issued by " + CertificateFile.nameOf(c.getIssuerX500Principal());
  }
}
