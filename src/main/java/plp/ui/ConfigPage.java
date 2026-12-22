package plp.ui;

import java.util.List;

import static j2html.TagCreator.*;

public class ConfigPage
{
  // ── Hub ──────────────────────────────────────────────────────────────────

  public static String renderHub()
  {
    return Page.render("Overview", "/admin/config",
      text("Users, devices and settings of this Phrase-Lock server."), "",
      div().withClass("columns").with(
        section(
          Page.groupTitle("Users and devices"),
          div().withClass("group").with(
            Page.linkRow("/admin/user", "users", "Users",
              "The persons, with SmartCard and KeePass assigned"),
            Page.linkRow("/admin/smartcard-user", "identification-card", "SmartCards",
              "Issue, deliver and revoke card certificates"),
            Page.linkRow("/admin/keepass-user", "vault", "KeePass Users",
              "Label, tags and QR code for the phone"),
            Page.linkRow("/admin/keepass-device", "device-mobile", "KeePass Devices",
              "Stored keys of the synchronized phones")
          )
        ),
        section(
          Page.groupTitle("Configuration"),
          div().withClass("group").with(
            Page.linkRow("/admin/appconfig", "sliders-horizontal", "Application",
              "Port, IP allowlist, CA directory, plp-core connection"),
            Page.linkRow("/admin/mqttconfig", "cloud", "MQTT",
              "Broker URL, TLS certificates, ECC signature keys"),
            Page.linkRow("/admin/smartcardconfig", "certificate", "SmartCard",
              "CA, certificate type, QR token and CRL"),
            Page.linkRow("/admin/keepass", "vault", "KeePass",
              "Service UUID, database path, master password")
          )
        )
      )
    );
  }

  // ── Editor ───────────────────────────────────────────────────────────────

  public static String renderEditor(
    String pageTitle,
    String filename,
    String postUrl,
    String currentPath,
    String content,
    List<String> warnings,
    boolean saved)
  {
    return Page.render(pageTitle, currentPath,
      span(text("Configuration file: "), span(filename).withClass("mono")), "",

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
