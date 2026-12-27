package plp.ui;

import plp.config.Paths;

import static j2html.TagCreator.*;
import static plp.ui.Text.*;

/** Login to the admin UI, see LoginHandler. */
public class LoginPage
{
  private static final String SCRIPT = "login.js";

  /** fido: there is an administrator with a key. token: admin.token is accepted. */
  public static String render(boolean fido, boolean token, boolean wrongToken)
  {
    return document(html().withLang(Text.language()).with(
      head(
        meta().withCharset("utf-8"),
        meta().withName("viewport").withContent("width=device-width, initial-scale=1"),
        title(SIGN_IN.of() + " — plp-admin"),
        link().withRel("stylesheet").withHref(Paths.CSS + "/plp-admin.css")
      ),
      body(
        main().withClass("login").with(
          div().withClass("brand").with(
            img().withSrc(Paths.IMG + "/logo.png").withAlt("iPoxo IT GmbH"),
            div(b("Phrase-Lock"), small(ADMIN_CONSOLE.of()))
          ),
          wrongToken ? div(Icon.of("warning"), div(LOGIN_WRONG_TOKEN.of())).withClass("note warn") : text(""),
          div(Icon.of("warning"), div().withId("login-error")).withId("login-note").withClass("note warn").attr("hidden"),
          !fido ? text("") : div().withClass("group pad").with(
            p(LOGIN_FIDO.of()),
            button(Icon.of("key"), text(LOGIN_PASSKEY.of())).withType("button").withId("login-fido")
              .withClass("button main")
              .attr("data-options", Paths.LOGIN_OPTIONS).attr("data-verify", Paths.LOGIN_VERIFY).attr("data-next", Paths.CONFIG)
              .attr("data-failed", LOGIN_FAILED.of()).attr("data-cancelled", LOGIN_CANCELLED.of()).attr("data-https", LOGIN_NEEDS_HTTPS.of())
          ),
          !token ? text("") : form().withMethod("post").withAction(Paths.LOGIN).withClass("group pad").with(
            label((fido ? LOGIN_OR_TOKEN : ADMIN_TOKEN).of()).attr("for", "f-token"),
            input().withType("password").withName("token").withId("f-token").attr("autocomplete", "current-password").withCondRequired(true),
            div().withClass("actions").with(button(SIGN_IN.of()).withType("submit").withClass(fido ? "button" : "button main"))
          ),
          fido || token ? text("") : div(LOGIN_IMPOSSIBLE.of()).withClass("group pad"),
          Nav.footer()
        ),
        script().withSrc(Paths.JS + "/" + SCRIPT)
      )
    ));
  }
}
