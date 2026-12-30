package plp.ui;

import j2html.tags.DomContent;
import plp.config.ConfigKeys;
import plp.config.Paths;
import plp.service.CoreLicence;

import static j2html.TagCreator.*;
import static plp.ui.Text.*;

/** The licence token of this server and the form to request one from plp-core. */
public class LicencePage
{
  /** info: null without a valid token. token: the one just received, otherwise null. */
  public static String render(Visitor visitor, CoreLicence.Info info, String organisation, String email, String domain, CoreLicence.Token token, ErrorCode error)
  {
    return Page.render(visitor, LICENCE.of(), Paths.LICENCE, text(LICENCE_EXPLAIN.of()), "licence.js",
      error == null ? warning(info) : Page.errorNote(error),
      token == null ? text("") : received(token),
      Page.groupTitle(LICENCE_CURRENT.of()),
      div().withClass("group").with(current(info)),
      Page.groupTitle(LICENCE_REQUEST.of()),
      form().withMethod("post").withAction(Paths.LICENCE_REQUEST).withClass("group pad").with(
        p(LICENCE_REQUEST_EXPLAIN.of()),
        div().withClass("fields").with(
          Page.field("organisation", LICENCE_ORGANISATION.of(), organisation, LICENCE_ORGANISATION_EXAMPLE.of(), false),
          Page.field("email", EMAIL.of(), email, EMAIL_EXAMPLE.of(), false),
          Page.field("domain", LICENCE_DOMAIN.of(), domain, LICENCE_DOMAIN_EXAMPLE.of(), false)
        ),
        div().withClass("actions").with(button(LICENCE_REQUEST.of()).withType("submit").withClass("button main"))
      )
    );
  }

  /** For this page and the overview: no valid token, or not for long any more. */
  static DomContent warning(CoreLicence.Info info)
  {
    if (info != null && !info.isEnding()) return text("");
    return div(Icon.of("warning"), div(text((info == null ? LICENCE_WARNING_NONE.of() : LICENCE_WARNING_ENDING.of(info.until())) + " "),
      a(LICENCE_REQUEST.of()).withHref(Paths.LICENCE).withClass("link"))).withClass("note warn");
  }

  private static DomContent current(CoreLicence.Info info)
  {
    if (info == null)
      return div().withClass("row").with(Page.rowStart("certificate", LICENCE_NONE.of(), span(LICENCE_NONE_EXPLAIN.of())))
        .with(Page.state(false, LICENCE_MISSING.of()));
    return div().withClass("row").with(Page.rowStart("certificate", info.organisation(),
        span(details(info))))
      .with(Page.state(true, LICENCE_VALID.of()));
  }

  /** Type, number of devices, key and end of the licence. */
  private static String details(CoreLicence.Info info)
  {
    return info.type() + " · " + (info.maxCount() == 0 ? LICENCE_UNLIMITED.of() : LICENCE_MAX.of(info.maxCount())) + " · " + LICENCE_KEY.of(info.keyId())
      + (info.until() == null ? "" : " · " + VALID_UNTIL.of(info.until()));
  }

  /** The lines for application.properties, to be copied. */
  private static DomContent received(CoreLicence.Token token)
  {
    CoreLicence.Info info = CoreLicence.info(token);
    return each(
      Page.groupTitle(LICENCE_NEW.of()),
      div().withClass("group pad key-form").with(
        p(b(info.organisation()), text(" · " + details(info))),
        p(Page.textWith(LICENCE_NEW_EXPLAIN, a(CONFIGURATION.of() + " → " + APPLICATION.of()).withHref(Paths.APPLICATION_CONFIG).withClass("link"),
          a(SETUP.of()).withHref(Paths.SETUP + "#restart").withClass("link"))),
        textarea().withId("licence-lines").withClass("mono").attr("readonly").attr("rows", "8").attr("aria-label", LICENCE_NEW.of())
          .withText(ConfigKeys.PL_CORE_JWT + "=" + token.jwt() + "\n"
            + ConfigKeys.PL_CORE_JWT_EC_PUB_X + "=" + token.x() + "\n"
            + ConfigKeys.PL_CORE_JWT_EC_PUB_Y + "=" + token.y()),
        div().withClass("actions").withStyle("margin-top:14px;").with(
          button(UUID_COPY.of()).withId("licence-copy").withType("button").withClass("button main")
            .attr("data-copy", UUID_COPY.of()).attr("data-copied", UUID_COPIED.of()))));
  }
}
