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
import java.util.ArrayList;
import java.util.List;

import static j2html.TagCreator.*;

/** Who signs certificates, until when, and which devices have one. Only shows, changes nothing. */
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
  public static String render(Visitor visitor, List<CertificateFile> authorities, CertificateFile own, Found<DeviceCertStore.Cert> certs, String search)
  {
    return Page.render(visitor, "Certificates", Paths.CERTIFICATE,
      text("Who signs, and which devices have a certificate for the MQTT broker."), null,

      Page.groupTitle("Certification authorities"),
      div().withId("ca-list").withClass("group").with(authorities.stream().flatMap(f -> authorityRows(f).stream()).toList()),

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

  /** The CA that signs, then the certificates above it. */
  private static List<DomContent> authorityRows(CertificateFile file)
  {
    if (file.error() != null) return List.of(errorRow(file));
    List<DomContent> rows = new ArrayList<>();
    for (X509Certificate c : file.certificates())
    {
      boolean signs = rows.isEmpty();
      boolean root  = CertificateFile.isRoot(c);
      String  above = root ? (signs ? "No intermediate" : "Root") : issuer(c);
      rows.add(row("certificate", file.purpose().label + ": " + nameOf(c), (signs ? file.purpose().task : "Signs the intermediate") + " · " + above, endOf(c)));
    }
    return rows;
  }

  private static DomContent deviceRow(DeviceCertStore.Cert c)
  {
    DeviceOs os = DeviceOs.of(c.os());
    return row(os == null || os.phone ? "device-mobile" : "laptop", c.devId(),
      (os == null ? c.os() : os.label) + " · Issued " + LocalDateTime.parse(c.issuedAt(), DATABASE).format(ISSUED)
        + " · Serial " + c.serialHex().substring(0, Math.min(SERIAL_SHOWN, c.serialHex().length())) + "…",
      LocalDateTime.parse(c.notAfter(), DATABASE));
  }

  private static DomContent errorRow(CertificateFile file)
  {
    return div().withClass("row off").with(Page.rowStart("certificate", file.purpose().label, span(file.error())));
  }

  private static DomContent row(String icon, String title, String detail, LocalDateTime end)
  {
    return div().withClass("row").with(Page.rowStart(icon, title, span(detail))).with(validity(end));
  }

  private static DomContent validity(LocalDateTime end)
  {
    LocalDateTime now = LocalDateTime.now();
    if (end.isBefore(now)) return Page.state(false, "Expired " + end.format(DATE));
    long days = ChronoUnit.DAYS.between(now, end);
    if (days >= EXPIRES_SOON_DAYS) return span("Until " + end.format(DATE)).withClass("state ok");
    return Page.state(true, days == 0 ? "Expires within a day" : "Expires in " + days + (days == 1 ? " day" : " days"));
  }

  private static LocalDateTime endOf(X509Certificate c)
  {
    return LocalDateTime.ofInstant(c.getNotAfter().toInstant(), ZoneId.systemDefault());
  }

  private static String nameOf(X509Certificate c)
  {
    return CertificateFile.nameOf(c.getSubjectX500Principal());
  }

  private static String issuer(X509Certificate c)
  {
    return "Issued by " + CertificateFile.nameOf(c.getIssuerX500Principal());
  }
}
