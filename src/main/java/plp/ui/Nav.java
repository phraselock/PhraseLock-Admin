package plp.ui;

import j2html.tags.DomContent;
import plp.config.Paths;
import plp.handler.LoginHandler;
import plp.lib.UserStore;

import static j2html.TagCreator.*;

public class Nav
{
  public static DomContent bar(Visitor visitor, String currentPath)
  {
    return aside().withClass("side").with(
      div().withClass("brand").with(
        img().withSrc(Paths.IMG + "/logo.png").withAlt("iPoxo IT GmbH"),
        div(b("Phrase-Lock"), small("Admin-Console"))
      ),
      nav().withClass("nav").with(
        item(Paths.CONFIG,         "house",               "Overview",      currentPath),
        item(Paths.USER,           "users",               "Users",         currentPath),
        item(Paths.SMARTCARD, "identification-card", "SmartCards",    currentPath),
        item(Paths.KEEPASS,   "vault",               "KeePass Users", currentPath),
        item(Paths.FIDO,           "key",                 "FIDO Keys",     currentPath),
        item(Paths.AUTHORITY,      "seal-check",          "Certificate Authorities", currentPath),
        item(Paths.CERTIFICATE,    "certificate",         "Certificates",  currentPath)
      ),
      Page.groupTitle("Configuration"),
      nav().withClass("nav").with(
        item(Paths.APPLICATION_CONFIG,       "sliders-horizontal", "Application", currentPath),
        item(Paths.MQTT_CONFIG,      "cloud",              "MQTT",        currentPath),
        item(Paths.SMARTCARD_CONFIG, "certificate",        "SmartCard",   currentPath),
        item(Paths.KEEPASS_CONFIG,         "vault",              "KeePass",     currentPath)
      ),
      Page.groupTitle("Tools"),
      nav().withClass("nav").with(
        item(Paths.KEEPASS_DEVICE, "device-mobile", "KeePass Devices", currentPath),
        item(Paths.DATABASE,       "database",      "Database",        currentPath),
        button(Icon.of("key"), text("UUID Generator")).withType("button").withClass("row").withId("uuid-open")
      ),
      LoginHandler.isLoginRequired()
        ? div().withClass("nav sign-out").with(
            signedIn(visitor),
            form().withMethod("post").withAction(Paths.LOGOUT)
              .with(button(Icon.of("x"), text("Sign out")).withType("submit").withClass("row")))
        : text(""),

      // ── UUID modal ──────────────────────────────────────────────────────
      div().withId("uuid-modal").withClass("dialog").with(
        div().withClass("group pad").with(
          div().withClass("head").with(
            h2("UUID Generator"),
            button(Icon.of("x")).withType("button").withClass("close").attr("aria-label", "Close")
          ),
          div().withId("uuid-display").withClass("value mono"),
          div().withClass("actions").with(
            button("Generate").withType("button").withId("uuid-new").withClass("button main"),
            button("Copy").withId("uuid-copy-btn").withType("button").withClass("button")
          )
        )
      )
    );
  }

  /** Who is signed in; the administrator opens on the page Users. */
  private static DomContent signedIn(Visitor visitor)
  {
    if (visitor.token()) return div(Icon.of("user"), span(b("Admin token"), small("Signed in"))).withClass("row who");
    UserStore.User user = visitor.user();
    return user == null ? text("")
      : a(Icon.of("user"), span(b(user.name()), small(user.email()))).withHref(Paths.select(Paths.USER, user.id())).withClass("row who");
  }

  public static DomContent footer()
  {
    int year = java.time.LocalDate.now().getYear();
    return j2html.TagCreator.footer("© " + year + " iPoxo IT GmbH — All rights reserved");
  }

  private static DomContent item(String href, String icon, String label, String currentPath)
  {
    return a(Icon.of(icon), text(label)).withHref(href)
      .withClass(href.equals(currentPath) ? "row current" : "row");
  }
}
