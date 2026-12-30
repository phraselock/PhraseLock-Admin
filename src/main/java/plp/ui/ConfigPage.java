package plp.ui;

import j2html.tags.DomContent;
import plp.config.Paths;
import plp.service.CoreLicence;

import java.util.List;

import static j2html.TagCreator.*;
import static plp.ui.Text.*;

public class ConfigPage
{
  // ── Hub ──────────────────────────────────────────────────────────────────

  /** openSteps: see Setup.open(). */
  public static String renderHub(Visitor visitor, CoreLicence.Info licence, int openSteps)
  {
    return Page.render(visitor, OVERVIEW.of(), Paths.CONFIG,
      text(OVERVIEW_EXPLAIN.of()), null,
      LicencePage.warning(licence),
      div().withClass("columns").with(
        section(
          Page.groupTitle(OVERVIEW_USERS_DEVICES.of()),
          div().withClass("group").with(
            Page.linkRow(Paths.USER, "users", USERS.of(),
              OVERVIEW_USERS.of()),
            Page.linkRow(Paths.SMARTCARD, "identification-card", SMARTCARDS.of(),
              OVERVIEW_SMARTCARDS.of()),
            Page.linkRow(Paths.KEEPASS, "vault", KEEPASS_USERS.of(),
              OVERVIEW_KEEPASS_USERS.of()),
            Page.linkRow(Paths.FIDO, "key", FIDO_KEYS.of(),
              OVERVIEW_FIDO_KEYS.of()),
            Page.linkRow(Paths.DEVICE, "device-mobile", DEVICES.of(),
              OVERVIEW_DEVICES.of()),
            Page.linkRow(Paths.AUTHORITY, "seal-check", AUTHORITIES.of(),
              OVERVIEW_AUTHORITIES.of()),
            Page.linkRow(Paths.CERTIFICATE, "certificate", CLIENT_CERTIFICATES.of(),
              OVERVIEW_CERTIFICATES.of()),
            Page.linkRow(Paths.KEEPASS_DEVICE, "device-mobile", KEEPASS_DEVICES.of(),
              OVERVIEW_KEEPASS_DEVICES.of())
          )
        ),
        section(
          Page.groupTitle(CONFIGURATION.of()),
          div().withClass("group").with(
            Page.linkRow(Paths.SETUP, "check", SETUP.of(),
              OVERVIEW_SETUP.of(), openSteps == 0 ? "" : SETUP_OPEN.of(openSteps)),
            Page.linkRow(Paths.LICENCE, "seal-check", LICENCE.of(),
              OVERVIEW_LICENCE.of()),
            Page.linkRow(Paths.APPLICATION_CONFIG, "sliders-horizontal", APPLICATION.of(),
              OVERVIEW_APPLICATION.of()),
            Page.linkRow(Paths.MQTT_CONFIG, "cloud", MQTT.of(),
              OVERVIEW_MQTT.of()),
            Page.linkRow(Paths.SMARTCARD_CONFIG, "certificate", SMARTCARD.of(),
              OVERVIEW_SMARTCARD.of()),
            Page.linkRow(Paths.KEEPASS_CONFIG, "vault", KEEPASS.of(),
              OVERVIEW_KEEPASS.of())
          )
        )
      )
    );
  }

  /** Most settings need it. */
  static DomContent restartLink()
  {
    return Page.textWith(CONFIG_RESTART, a(SETUP.of()).withHref(Paths.SETUP + "#restart").withClass("link"));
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
      span(Page.textWith(CONFIG_FILE, span(filename).withClass("mono")),
        text(exists ? "" : " " + CONFIG_FILE_NEW.of())), "editor.js",

      saved && warnings.isEmpty()
        ? div(Icon.of("check"), span(text(CONFIG_SAVED.of() + " "), restartLink())).withClass("note ok")
        : text(""),

      !warnings.isEmpty()
        ? div().withClass("note warn").with(
            Icon.of("warning"),
            div(
              b((saved ? CONFIG_SAVED_WARNINGS : CONFIG_WARNINGS).of()),
              ul(each(warnings, w -> li(w))),
              saved ? restartLink() : text("")
            ))
        : text(""),

      form().withMethod("post").withAction(postUrl).withClass("group pad").with(
        textarea().withName("content").withClass("editor")
          .attr("rows", "24")
          .attr("spellcheck", "false")
          .attr("aria-label", filename)
          .withText(content),
        div().withClass("actions").withStyle("margin-top:14px;").with(
          button(SAVE.of()).withType("submit").withClass("button main")
        )
      )
    );
  }
}
