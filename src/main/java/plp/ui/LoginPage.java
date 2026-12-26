package plp.ui;

import plp.config.Paths;

import static j2html.TagCreator.*;

/** Login to the admin UI, see LoginHandler. */
public class LoginPage
{
  private static final String SCRIPT = "login.js";

  /** fido: there is an administrator with a key. token: admin.token is accepted. */
  public static String render(boolean fido, boolean token, boolean wrongToken)
  {
    return document(html().withLang("en").with(
      head(
        meta().withCharset("utf-8"),
        meta().withName("viewport").withContent("width=device-width, initial-scale=1"),
        title("Sign in — plp-admin"),
        link().withRel("stylesheet").withHref(Paths.CSS + "/plp-admin.css")
      ),
      body(
        main().withClass("login").with(
          div().withClass("brand").with(
            img().withSrc(Paths.IMG + "/logo.png").withAlt("iPoxo IT GmbH"),
            div(b("Phrase-Lock"), small("Admin-Console"))
          ),
          wrongToken ? div(Icon.of("warning"), div("Wrong token.")).withClass("note warn") : text(""),
          div(Icon.of("warning"), div().withId("login-error")).withId("login-note").withClass("note warn").attr("hidden"),
          !fido ? text("") : div().withClass("group pad").with(
            p("Sign in with the FIDO key of an administrator."),
            button(Icon.of("key"), text("Sign in with passkey")).withType("button").withId("login-fido")
              .withClass("button main")
              .attr("data-options", Paths.LOGIN_OPTIONS).attr("data-verify", Paths.LOGIN_VERIFY).attr("data-next", Paths.CONFIG)
          ),
          !token ? text("") : form().withMethod("post").withAction(Paths.LOGIN).withClass("group pad").with(
            label(fido ? "Or with the admin token" : "Admin token").attr("for", "f-token"),
            input().withType("password").withName("token").withId("f-token").attr("autocomplete", "current-password").withCondRequired(true),
            div().withClass("actions").with(button("Sign in").withType("submit").withClass(fido ? "button" : "button main"))
          ),
          fido || token ? text("") : div("Set admin.token in application.properties and restart plp-admin.").withClass("group pad"),
          Nav.footer()
        ),
        script().withSrc(Paths.JS + "/" + SCRIPT)
      )
    ));
  }
}
