package plp.ui;

import plp.config.Paths;

import static j2html.TagCreator.*;

/** Login to the admin UI, see LoginHandler. */
public class LoginPage
{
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
              .withClass("button main").attr("onclick", "signIn()")
          ),
          !token ? text("") : form().withMethod("post").withAction(Paths.LOGIN).withClass("group pad").with(
            label(fido ? "Or with the admin token" : "Admin token").attr("for", "f-token"),
            input().withType("password").withName("token").withId("f-token").attr("autocomplete", "current-password").withCondRequired(true),
            div().withClass("actions").with(button("Sign in").withType("submit").withClass(fido ? "button" : "button main"))
          ),
          fido || token ? text("") : div("Set admin.token in application.properties and restart plp-admin.").withClass("group pad"),
          Nav.footer()
        ),
        script(rawHtml(JS))
      )
    ));
  }

  private static final String JS =
    "function bytes(s){\n" +
    "  s=atob(s.replace(/-/g,'+').replace(/_/g,'/'));\n" +
    "  return Uint8Array.from(s,function(c){return c.charCodeAt(0);});\n" +
    "}\n" +
    "function b64(b){\n" +
    "  return btoa(String.fromCharCode.apply(null,new Uint8Array(b))).replace(/\\+/g,'-').replace(/\\//g,'_').replace(/=+$/,'');\n" +
    "}\n" +
    "function post(url,data){\n" +
    "  return fetch(url,{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify(data)});\n" +
    "}\n" +
    "async function signIn(){\n" +
    "  var btn=document.getElementById('login-fido'),note=document.getElementById('login-note');\n" +
    "  btn.disabled=true;note.hidden=true;\n" +
    "  try{\n" +
    "    if(!window.PublicKeyCredential)throw new Error('FIDO keys need HTTPS and a domain name in the address.');\n" +
    "    var r=await post('" + Paths.LOGIN_OPTIONS + "',{});\n" +
    "    if(!r.ok)throw new Error(await r.text());\n" +
    "    var o=await r.json();\n" +
    "    var a=await navigator.credentials.get({publicKey:{challenge:bytes(o.challenge),rpId:o.rpId,timeout:o.timeout,\n" +
    "      userVerification:o.userVerification}});\n" +
    "    r=await post('" + Paths.LOGIN_VERIFY + "',{id:a.id,rawId:b64(a.rawId),type:a.type,response:{\n" +
    "      authenticatorData:b64(a.response.authenticatorData),clientDataJSON:b64(a.response.clientDataJSON),\n" +
    "      signature:b64(a.response.signature),userHandle:a.response.userHandle?b64(a.response.userHandle):null}});\n" +
    "    if(!r.ok){var t=await r.text();try{t=JSON.parse(t).reason;}catch(ignored){}throw new Error(t);}\n" +
    "    location.href='" + Paths.CONFIG + "';\n" +
    "  }catch(e){\n" +
    "    document.getElementById('login-error').textContent='Not signed in: '+\n" +
    "      (e.name==='NotAllowedError'?'cancelled, timed out or no matching key.':e.message);\n" +
    "    note.hidden=false;btn.disabled=false;\n" +
    "  }\n" +
    "}\n";
}
