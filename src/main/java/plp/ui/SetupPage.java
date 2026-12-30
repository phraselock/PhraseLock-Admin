package plp.ui;

import j2html.tags.DomContent;
import plp.config.AppConfig;
import plp.config.ConfigKeys;
import plp.config.Paths;
import plp.service.Setup;

import static j2html.TagCreator.*;
import static plp.ui.Text.*;

/** State of the installation: open steps, client certificate, restart and what install.sh has written. */
public class SetupPage
{
  /** Shown where plp-admin cannot restart itself, see Setup.canRestart. */
  private static final String RESTART_COMMAND = "sudo systemctl restart plp-admin";

  /** certificate: the browser has shown a client certificate. restarted: plp-admin has just been restarted here. */
  public static String render(Visitor visitor, Setup setup, boolean certificate, boolean restarted)
  {
    String summary = Setup.summary();
    return Page.render(visitor, SETUP.of(), Paths.SETUP, text(SETUP_EXPLAIN.of()), null,
      restarted ? div(Icon.of("check"), span(SETUP_RESTARTED.of())).withClass("note ok") : text(""),

      Page.groupTitle(SETUP_STEPS.of()),
      div().withId("steps").withClass("group").with(
        step(Paths.LICENCE, "seal-check", OVERVIEW_LICENCE.of(), SETUP_LICENCE_WHY.of(), setup.licence()),
        step(Paths.USER, "key", SETUP_ADMIN.of(), SETUP_ADMIN_WHY.of(ConfigKeys.ADMIN_LOGIN_TOKEN), setup.adminKey()),
        step(Paths.MQTT_CONFIG, "cloud", SETUP_BROKER.of(), SETUP_BROKER_WHY.of(), setup.broker()),
        step(Paths.MQTT_CONFIG, "prohibit", SETUP_CRL.of(), SETUP_CRL_WHY.of(), setup.revocationList())
      ),

      Page.groupTitle(CLIENT_CERTIFICATES.of()),
      div().withId("client-certificate").withClass("group").with(
        Setup.p12() != null ? CertificatePage.installedRow()
          : div().withClass("row off").with(Page.rowStart("certificate", CERTIFICATE_API.of(), span(SETUP_NO_P12.of(ConfigKeys.API_P12_FILE)))),
        div().withClass("row").with(Page.rowStart("laptop", (certificate ? SETUP_BROWSER_WITH : SETUP_BROWSER_WITHOUT).of(),
          span((AppConfig.isClientCertificateRequired() ? SETUP_CERTIFICATE_REQUIRED : SETUP_CERTIFICATE_OPTIONAL).of(ConfigKeys.ADMIN_CLIENT_CERTIFICATE))))
      ),

      Page.groupTitle(PLP_ADMIN.of()),
      div().withId("restart").withClass("group").with(restartRow()),

      summary == null ? text("") : each(
        Page.groupTitle(SETUP_SUMMARY.of()),
        div().withId("summary").withClass("group pad").with(
          p(SETUP_SUMMARY_EXPLAIN.of()).withClass("muted"),
          pre(summary).withClass("mono")))
    );
  }

  /** setup.js waits until plp-admin answers again and then opens the page Setup. */
  public static String renderRestarting(Visitor visitor)
  {
    return Page.render(visitor, SETUP.of(), Paths.SETUP, text(SETUP_EXPLAIN.of()), "setup.js",
      div(Icon.of("check"), span(SETUP_RESTARTING.of()).withId("restarting")
        .attr("data-page", Paths.SETUP).attr("data-next", Paths.SETUP + "?" + Paths.PARAM_DONE + "=1")
        .attr("data-failed", SETUP_RESTART_FAILED.of())).withClass("note ok"));
  }

  /** The page of the step opens with a click. */
  private static DomContent step(String page, String icon, String title, String why, boolean done)
  {
    return a().withHref(page).withClass("row").with(Page.rowStart(icon, title, span(why)))
      .with(span((done ? SETUP_DONE : SETUP_TODO).of()).withClass(done ? "state ok" : "state"))
      .with(Icon.of("caret-right"));
  }

  private static DomContent restartRow()
  {
    return div().withClass("row certificate").with(Page.rowStart("sliders-horizontal", SETUP_RESTART.of(), span(SETUP_RESTART_WHY.of()),
        Setup.canRestart() ? text("") : span(RESTART_COMMAND).withClass("mono")))
      .with(!Setup.canRestart() ? text("") : span().withClass("actions").with(form().withMethod("post").withAction(Paths.SETUP_RESTART).with(
        button(SETUP_RESTART.of()).withType("submit").withClass("button small").attr("data-confirm", SETUP_RESTART_QUESTION.of()))));
  }
}
