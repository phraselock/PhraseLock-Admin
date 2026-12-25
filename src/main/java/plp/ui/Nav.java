package plp.ui;

import j2html.tags.DomContent;
import plp.config.Paths;

import static j2html.TagCreator.*;

public class Nav
{
  public static DomContent bar(String currentPath)
  {
    return aside().withClass("side").with(
      div().withClass("brand").with(
        img().withSrc(Paths.IMG + "/logo.png").withAlt("iPoxo IT GmbH"),
        div(b("Phrase-Lock"), small("plp-admin"))
      ),
      nav().withClass("nav").with(
        item(Paths.CONFIG,         "house",               "Overview",      currentPath),
        item(Paths.USER,           "users",               "Users",         currentPath),
        item(Paths.SMARTCARD, "identification-card", "SmartCards",    currentPath),
        item(Paths.KEEPASS,   "vault",               "KeePass Users", currentPath),
        item(Paths.FIDO,           "key",                 "FIDO Keys",     currentPath)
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
        button(Icon.of("key"), text("UUID Generator")).withType("button").withClass("row")
          .attr("onclick", "openUuidModal()")
      ),

      // ── UUID modal ──────────────────────────────────────────────────────
      div().withId("uuid-modal").withClass("dialog").with(
        div().withClass("group pad").with(
          div().withClass("head").with(
            h2("UUID Generator"),
            button(Icon.of("x")).withType("button").withClass("close")
              .attr("aria-label", "Close").attr("onclick", "closeUuidModal()")
          ),
          div().withId("uuid-display").withClass("value mono"),
          div().withClass("actions").with(
            button("Generate").withType("button").withClass("button main")
              .attr("onclick", "newUuid()"),
            button("Copy").withId("uuid-copy-btn").withType("button").withClass("button")
              .attr("onclick", "copyUuid()")
          )
        )
      ),

      // ── Modal JS ────────────────────────────────────────────────────────
      script(rawHtml(
        "function openUuidModal(){" +
        "  newUuid();" +
        "  document.getElementById('uuid-modal').style.display='flex';" +
        "}" +
        "function closeUuidModal(){" +
        "  document.getElementById('uuid-modal').style.display='none';" +
        "}" +
        "function newUuid(){" +
        "  document.getElementById('uuid-display').textContent=crypto.randomUUID();" +
        "  document.getElementById('uuid-copy-btn').textContent='Copy';" +
        "}" +
        "function copyUuid(){" +
        "  var uuid=document.getElementById('uuid-display').textContent;" +
        "  navigator.clipboard.writeText(uuid).then(function(){" +
        "    var btn=document.getElementById('uuid-copy-btn');" +
        "    btn.textContent='Copied!';" +
        "    setTimeout(function(){btn.textContent='Copy';},2000);" +
        "  });" +
        "}" +
        "document.addEventListener('keydown',function(e){" +
        "  if(e.key==='Escape')closeUuidModal();" +
        "});" +
        "document.getElementById('uuid-modal').addEventListener('click',function(e){" +
        "  if(e.target===this)closeUuidModal();" +
        "});" +
        "document.addEventListener('DOMContentLoaded',function(){" +
        "  var t=(new URLSearchParams(window.location.search)).get('token');" +
        "  if(!t)return;" +
        "  document.querySelectorAll('a[href]').forEach(function(a){" +
        "    var h=a.getAttribute('href');" +
        "    if(h&&h.startsWith('" + Paths.ADMIN + "/')){" +
        "      var u=new URL(a.href,location.origin);" +
        "      u.searchParams.set('token',t);" +
        "      a.href=u.toString();" +
        "    }" +
        "  });" +
        "  document.querySelectorAll('form').forEach(function(f){" +
        "    var action=f.getAttribute('action')||'';" +
        "    if(action.startsWith('" + Paths.ADMIN + "/')){" +
        "      var u=new URL(f.action,location.origin);" +
        "      u.searchParams.set('token',t);" +
        "      f.action=u.toString();" +
        "    }" +
        "  });" +
        "});"
      ))
    );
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
