package plp.ui;

import j2html.tags.DomContent;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import static j2html.TagCreator.rawHtml;

/** Phosphor Light symbols (resources/icons, MIT license), the same set as in the apps. */
public class Icon
{
  private static final Map<String, String> CACHE = new ConcurrentHashMap<>();

  /** Inline SVG in the text color of its surroundings; empty if the symbol does not exist. */
  public static DomContent of(String name)
  {
    return rawHtml(CACHE.computeIfAbsent(name, Icon::load));
  }

  private static String load(String name)
  {
    try (InputStream in = Icon.class.getResourceAsStream("/icons/" + name + ".svg"))
    {
      if (in == null)
      {
        return "";
      }
      String svg = new String(in.readAllBytes(), StandardCharsets.UTF_8);
      return svg.substring(svg.indexOf("<svg")).replaceFirst("<svg", "<svg aria-hidden=\"true\"");
    }
    catch (Exception e)
    {
      return "";
    }
  }
}
