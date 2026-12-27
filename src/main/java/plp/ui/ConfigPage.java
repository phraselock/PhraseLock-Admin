package plp.ui;

import plp.config.Paths;

import java.util.List;

import static j2html.TagCreator.*;

public class ConfigPage
{
  // ── Hub ──────────────────────────────────────────────────────────────────

  public static String renderHub(Visitor visitor)
  {
    return Page.render(visitor, "Overview", Paths.CONFIG,
      text("Users, devices and settings of this Phrase-Lock server."), null,
      div().withClass("columns").with(
        section(
          Page.groupTitle("Users and devices"),
          div().withClass("group").with(
            Page.linkRow(Paths.USER, "users", "Users",
              "The persons, with SmartCard, KeePass and FIDO keys"),
            Page.linkRow(Paths.SMARTCARD, "identification-card", "SmartCards",
              "Issue, deliver and revoke card certificates"),
            Page.linkRow(Paths.KEEPASS, "vault", "KeePass Users",
              "Label, tags and QR code for the phone"),
            Page.linkRow(Paths.FIDO, "key", "FIDO Keys",
              "Registration codes and registered keys"),
            Page.linkRow(Paths.AUTHORITY, "seal-check", "Certificate Authorities",
              "Who signs, until when, and the private keys for it"),
            Page.linkRow(Paths.CERTIFICATE, "certificate", "Certificates",
              "Which devices have one, new .p12 for PC, Mac and browser"),
            Page.linkRow(Paths.KEEPASS_DEVICE, "device-mobile", "KeePass Devices",
              "Stored keys of the synchronized phones")
          )
        ),
        section(
          Page.groupTitle("Configuration"),
          div().withClass("group").with(
            Page.linkRow(Paths.APPLICATION_CONFIG, "sliders-horizontal", "Application",
              "Port, IP allowlist, CA directory, plp-core connection"),
            Page.linkRow(Paths.MQTT_CONFIG, "cloud", "MQTT",
              "Broker URL, TLS certificates, ECC signature keys"),
            Page.linkRow(Paths.SMARTCARD_CONFIG, "certificate", "SmartCard",
              "CA, certificate type, QR token and CRL"),
            Page.linkRow(Paths.KEEPASS_CONFIG, "vault", "KeePass",
              "Service UUID, database path, master password")
          )
        )
      )
    );
  }

  // ── Editor ───────────────────────────────────────────────────────────────

  /** exists: false if the content is not from the file but from the defaults bundled in the JAR. */
  public static String renderEditor(
    Visitor visitor,
    String pageTitle,
    String filename,
    String postUrl,
    String currentPath,
    String content,
    List<String> warnings,
    boolean exists,
    boolean saved)
  {
    return Page.render(visitor, pageTitle, currentPath,
      span(text("Configuration file: "), span(filename).withClass("mono"),
        text(exists ? "" : " (does not exist yet, these are the defaults; Save creates it)")), null,

      saved && warnings.isEmpty()
        ? div(Icon.of("check"), span("Saved successfully.")).withClass("note ok")
        : text(""),

      !warnings.isEmpty()
        ? div().withClass("note warn").with(
            Icon.of("warning"),
            div(
              b(saved ? "Saved — with warnings:" : "Warnings:"),
              ul(each(warnings, w -> li(w)))
            ))
        : text(""),

      form().withMethod("post").withAction(postUrl).withClass("group pad").with(
        textarea().withName("content").withClass("editor")
          .attr("rows", "24")
          .attr("spellcheck", "false")
          .attr("aria-label", filename)
          .withText(content),
        div().withClass("actions").withStyle("margin-top:14px;").with(
          button("Save").withType("submit").withClass("button main")
        )
      )
    );
  }
}
