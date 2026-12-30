package plp.ui;

import j2html.tags.DomContent;
import plp.config.AppVersion;
import plp.config.Paths;
import plp.handler.LoginHandler;
import plp.lib.UserStore;

import static j2html.TagCreator.*;
import static plp.ui.Text.*;

public class Nav
{
  public static DomContent bar(Visitor visitor, String currentPath)
  {
    return aside().withClass("side").with(
      div().withClass("brand").with(
        img().withSrc(Paths.IMG + "/logo.png").withAlt("iPoxo IT GmbH"),
        div(b("Phrase-Lock"), small(ADMIN_CONSOLE.of()))
      ),
      nav().withClass("nav").with(
        item(Paths.CONFIG,         "house",               OVERVIEW.of(),      currentPath),
        item(Paths.USER,           "users",               USERS.of(),         currentPath),
        item(Paths.SMARTCARD, "identification-card", SMARTCARDS.of(),    currentPath),
        item(Paths.KEEPASS,   "vault",               KEEPASS_USERS.of(), currentPath),
        item(Paths.FIDO,           "key",                 FIDO_KEYS.of(),     currentPath),
        item(Paths.DEVICE,         "device-mobile",       DEVICES.of(),       currentPath),
        item(Paths.AUTHORITY,      "seal-check",          AUTHORITIES.of(), currentPath),
        item(Paths.CERTIFICATE,    "certificate",         CLIENT_CERTIFICATES.of(),  currentPath)
      ),
      Page.groupTitle(CONFIGURATION.of()),
      nav().withClass("nav").with(
        item(Paths.SETUP,            "check",              SETUP.of(),       currentPath),
        item(Paths.LICENCE,          "seal-check",         LICENCE.of(),     currentPath),
        item(Paths.APPLICATION_CONFIG,       "sliders-horizontal", APPLICATION.of(), currentPath),
        item(Paths.MQTT_CONFIG,      "cloud",              MQTT.of(),        currentPath),
        item(Paths.SMARTCARD_CONFIG, "certificate",        SMARTCARD.of(),   currentPath),
        item(Paths.KEEPASS_CONFIG,         "vault",              KEEPASS.of(),     currentPath)
      ),
      Page.groupTitle(TOOLS.of()),
      nav().withClass("nav").with(
        item(Paths.KEEPASS_DEVICE, "device-mobile", KEEPASS_DEVICES.of(), currentPath),
        item(Paths.DATABASE,       "database",      DATABASE.of(),        currentPath),
        button(Icon.of("key"), text(UUID_GENERATOR.of())).withType("button").withClass("row").withId("uuid-open")
      ),
      LoginHandler.isLoginRequired()
        ? div().withClass("nav sign-out").with(
            signedIn(visitor),
            form().withMethod("post").withAction(Paths.LOGOUT)
              .with(button(Icon.of("x"), text(SIGN_OUT.of())).withType("submit").withClass("row")))
        : text(""),

      // ── UUID modal ──────────────────────────────────────────────────────
      div().withId("uuid-modal").withClass("dialog").with(
        div().withClass("group pad").with(
          div().withClass("head").with(
            h2(UUID_GENERATOR.of()),
            button(Icon.of("x")).withType("button").withClass("close").attr("aria-label", CLOSE.of())
          ),
          div().withId("uuid-display").withClass("value mono"),
          div().withClass("actions").with(
            button(UUID_NEW.of()).withType("button").withId("uuid-new").withClass("button main"),
            button(UUID_COPY.of()).withId("uuid-copy-btn").withType("button").withClass("button")
              .attr("data-copy", UUID_COPY.of()).attr("data-copied", UUID_COPIED.of())
          )
        )
      )
    );
  }

  /** Who is signed in; the administrator opens on the page Users. */
  private static DomContent signedIn(Visitor visitor)
  {
    if (visitor.token()) return div(Icon.of("user"), span(b(ADMIN_TOKEN.of()), small(SIGNED_IN.of()))).withClass("row who");
    UserStore.User user = visitor.user();
    return user == null ? text("")
      : a(Icon.of("user"), span(b(user.name()), small(user.email()))).withHref(Paths.select(Paths.USER, user.id())).withClass("row who");
  }

  public static DomContent footer()
  {
    return j2html.TagCreator.footer(copyright());
  }

  /** Only for pages after the login: nobody else gets to know the version. */
  static DomContent footerWithVersion()
  {
    return j2html.TagCreator.footer(text(copyright()), br(), text(AppVersion.NAME_AND_VERSION));
  }

  static String copyright()
  {
    return COPYRIGHT.of(String.valueOf(java.time.LocalDate.now().getYear()));
  }

  private static DomContent item(String href, String icon, String label, String currentPath)
  {
    return a(Icon.of(icon), text(label)).withHref(href)
      .withClass(href.equals(currentPath) ? "row current" : "row");
  }
}
