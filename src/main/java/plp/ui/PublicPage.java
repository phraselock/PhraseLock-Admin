package plp.ui;

import j2html.utils.EscapeUtil;
import org.json.JSONObject;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The FIDO pages for the users in resources/public/webauthn. {{NAME}} in such a file stands for a text of Text, {{NAME|html}}
 * for a text whose placeholder {0} is this HTML. In a script {{NAME}} is a complete string with quotation marks.
 */
public final class PublicPage
{
  public static final List<String> FILES = List.of("register.html", "login.html", "dashboard.html");

  private static final String  DIRECTORY = "/public/webauthn/";
  private static final Pattern TEXT      = Pattern.compile("\\{\\{([A-Z0-9_]+)(?:\\|(.*?))?}}");

  private PublicPage() {}

  /** file: one of FILES. Throws if the file contains a name that does not exist in Text. */
  public static String render(String file) throws IOException
  {
    String source;
    try (InputStream in = PublicPage.class.getResourceAsStream(DIRECTORY + file)) { source = new String(in.readAllBytes(), StandardCharsets.UTF_8); }
    return TEXT.matcher(source).replaceAll(m ->
    {
      boolean script = source.lastIndexOf("<script", m.start()) > source.lastIndexOf("</script", m.start());
      String  text   = m.group(1).equals("LANGUAGE") ? Text.language()
        : m.group(1).equals(Text.COPYRIGHT.name()) ? Nav.copyright()
        : Text.valueOf(m.group(1)).of();
      String  result = script ? JSONObject.quote(text) : EscapeUtil.escape(text);
      return Matcher.quoteReplacement(m.group(2) == null ? result : result.replace("{0}", m.group(2)));
    });
  }
}
