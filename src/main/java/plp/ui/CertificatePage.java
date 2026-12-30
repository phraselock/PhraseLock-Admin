package plp.ui;

import j2html.tags.DomContent;
import plp.config.Paths;
import plp.crypto.CertificateFile;
import plp.lib.DeviceCertStore;
import plp.lib.DeviceStore;

import java.security.cert.X509Certificate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.List;

import static j2html.TagCreator.*;
import static plp.ui.Text.*;

/** New client certificates for the API. The certificate of plp-admin: AuthorityPage, those of the devices: DevicePage. */
public class CertificatePage
{
  /** From this many days before the end on, a certificate is marked. */
  private static final int EXPIRES_SOON_DAYS = 90;

  /** Digits of a serial number shown in the list. */
  private static final int SERIAL_SHOWN = 16;

  private static final DateTimeFormatter DATE     = DateTimeFormatter.ofPattern("yyyy-MM-dd");
  private static final DateTimeFormatter DATABASE = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
  private static final DateTimeFormatter ISSUED   = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

  /** installed: there is a .p12 from the installation to download. */
  public static String render(Visitor visitor, List<CertificateFile> authorities, boolean installed, ErrorCode error)
  {
    return Page.render(visitor, CLIENT_CERTIFICATES.of(), Paths.CERTIFICATE,
      text(CLIENT_CERTIFICATES_EXPLAIN.of()), null,
      Page.errorNote(error),
      installed ? each(Page.groupTitle(CERTIFICATE_INSTALLED.of()), div().withClass("group").with(installedRow())) : text(""),

      each(authorities.stream().filter(f -> f.purpose() == CertificateFile.Purpose.API && f.error() == null).map(CertificatePage::newClient)));
  }

  /** The .p12 from the installation, also on the page Setup. */
  static DomContent installedRow(DomContent... more)
  {
    return div().withClass("row certificate").with(Page.rowStart("certificate", CERTIFICATE_API.of(), span(CERTIFICATE_API_EXPLAIN.of()), each(more)))
      .with(span().withClass("actions").with(a(CERTIFICATE_DOWNLOAD.of()).withHref(Paths.SETUP_P12).withClass("button small")));
  }

  // ── New client certificate for the API ────────────────────────────────────

  private static DomContent newClient(CertificateFile api)
  {
    return each(
      Page.groupTitle(CERTIFICATE_NEW.of()),
      div().withClass("group").with(api.key() != null ? p12Form(api)
        : p(Page.textWith(CERTIFICATE_NO_KEY, a(AUTHORITIES.of()).withHref(Paths.AUTHORITY).withClass("link")))
            .withClass("empty")));
  }

  private static DomContent p12Form(CertificateFile api)
  {
    return form().withMethod("post").withAction(Paths.CERTIFICATE_P12).withClass("pad").with(
      Page.hidden("ca", api.id()),
      div().withClass("fields").with(
        Page.field("name", NAME.of(), api.name(), "", false),
        div(
          label(CERTIFICATE_P12_PASSWORD.of()).attr("for", "f-password"),
          input().withType("password").withName("password").withId("f-password").attr("autocomplete", "new-password").isRequired())
      ),
      div().withClass("actions").with(
        button(CERTIFICATE_P12_CREATE.of()).withType("submit").withClass("button main"),
        span(CERTIFICATE_P12_NOT_KEPT.of()).withClass("muted"))
    );
  }

  /** For the page of a device. Not to be deleted: the newest one, and those of a blocked device, see DB.deleteDeviceCert(). */
  static DomContent deviceRow(DeviceCertStore.Cert c, DeviceStore.Device device, boolean newest)
  {
    String title  = ISSUED_AT.of(LocalDateTime.parse(c.issuedAt(), DATABASE).format(ISSUED));
    String serial = SERIAL.of(c.serialHex().substring(0, Math.min(SERIAL_SHOWN, c.serialHex().length())));
    if (device.isBlocked()) return div().withClass("row off").with(Page.rowStart("prohibit", title, span(serial))).with(Page.state(false, DEVICE_BLOCKED.of()));
    LocalDateTime end = LocalDateTime.parse(c.notAfter(), DATABASE);
    if (newest) return row("certificate", title, serial, end);
    return div().withClass("row certificate").with(Page.rowStart("certificate", title, span(serial))).with(validity(end))
      .with(span().withClass("actions").with(form().withMethod("post").withAction(Paths.DEVICE_CERT_DELETE).with(
        Page.hidden("id", String.valueOf(device.id())),
        Page.hidden("serial", c.serialHex()),
        button(DELETE.of()).withType("submit").withClass("button small danger").attr("data-confirm", DEVICE_CERT_DELETE_QUESTION.of(title, serial)))));
  }

  static DomContent errorRow(CertificateFile file)
  {
    return div().withClass("row off").with(Page.rowStart("certificate", file.purpose().label.of(), span(file.error())));
  }

  static DomContent row(String icon, String title, String detail, LocalDateTime end, DomContent... more)
  {
    return div().withClass("row").with(Page.rowStart(icon, title, span(detail), each(more))).with(validity(end));
  }

  private static boolean expiresSoon(LocalDateTime end)
  {
    return ChronoUnit.DAYS.between(LocalDateTime.now(), end) < EXPIRES_SOON_DAYS;
  }

  private static DomContent validity(LocalDateTime end)
  {
    LocalDateTime now = LocalDateTime.now();
    if (end.isBefore(now)) return Page.state(false, CERTIFICATE_EXPIRED.of(end.format(DATE)));
    long days = ChronoUnit.DAYS.between(now, end);
    if (!expiresSoon(end)) return span(CERTIFICATE_UNTIL.of(end.format(DATE))).withClass("state ok");
    return Page.state(true, days == 0 ? CERTIFICATE_EXPIRES_TODAY.of() : days == 1 ? CERTIFICATE_EXPIRES_DAY.of() : CERTIFICATE_EXPIRES_DAYS.of(days));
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
    return CERTIFICATE_ISSUER.of(CertificateFile.nameOf(c.getIssuerX500Principal()));
  }
}
