package plp.support;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.fail;

/** Checks of the source of a page. */
public final class Html
{
  /** The row below a list that creates an entry. */
  private static final Pattern NEW_ENTRY = Pattern.compile("New (User|SmartCard|KeePass User)");

  private Html() {}

  public static void assertContains(String html, String... texts)
  {
    for (String t : texts) if (!html.contains(t)) fail("Missing: " + t + "\nin: " + html);
  }

  public static void assertContainsNot(String html, String... texts)
  {
    for (String t : texts) if (html.contains(t)) fail("Not expected: " + t + "\nin: " + html);
  }

  /** The list with this id, without what follows it on the page. */
  public static String list(String html, String id)
  {
    int start = html.indexOf("id=\"" + id + "\"");
    if (start < 0) fail("No list " + id + " in: " + html);
    Matcher newEntry = NEW_ENTRY.matcher(html);
    return html.substring(start, newEntry.find(start) ? html.lastIndexOf("class=\"tile\"", newEntry.start()) : html.length());
  }

  public static int rows(String html, String listId)
  {
    return list(html, listId).split("class=\"tile\"", -1).length - 1;
  }
}
