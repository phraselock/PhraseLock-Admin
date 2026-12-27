package plp.ui;

import org.junit.jupiter.api.Test;
import plp.config.ConfigKeys;
import plp.config.Paths;
import plp.support.PlpAdmin;

import java.io.Reader;
import java.net.URL;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Properties;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static plp.support.Html.assertContains;
import static plp.support.Html.assertContainsNot;
import static plp.support.PlpAdmin.setting;

class TextTest
{
  @Test
  void argumentsAreInserted()
  {
    assertEquals("Delete {1} $1 \\?", Text.USER_DELETE_QUESTION.of("{1} $1 \\"), "the argument stays as it is");
    assertEquals("Show archived (1,234)", Text.USERS_SHOW_ARCHIVED.of(1234));
    assertEquals("Select KeePass… (100 of 5,000, use the search)", Text.USER_ASSIGN_SELECT_MORE.of("KeePass", Text.LIST_MORE.of(100, 5000)));
  }

  @Test
  void linesOfALanguageFileAreChecked()
  {
    assertNull(Text.problem("USER_DELETE_QUESTION", "{0} löschen?"));
    assertNull(Text.problem("USER_DELETE_QUESTION", ""), "not translated yet");
    assertNotNull(Text.problem("USER_DELETE_QUESTION", "Löschen?"), "the placeholder is missing");
    assertNotNull(Text.problem("SAVE", "{0} speichern"), "a placeholder too many");
    assertNotNull(Text.problem("NO_SUCH_TEXT", "x"));
  }

  /** The languages that are part of plp-admin. */
  @Test
  void bundledLanguagesAreCompleteAndHaveNoErrors() throws Exception
  {
    URL directory = Text.class.getResource("/text");
    assertNotNull(directory);
    for (String language : List.of("en", "de")) assertNotNull(Text.class.getResource("/text/" + Text.file(language)), language);
    try (Stream<Path> files = Files.list(Path.of(directory.toURI())))
    {
      for (Path file : files.toList())
      {
        Properties lines = new Properties();
        try (Reader reader = Files.newBufferedReader(file)) { lines.load(reader); }
        for (String name : lines.stringPropertyNames()) assertNull(Text.problem(name, lines.getProperty(name)), file + ": " + name);
        for (Text text : Text.values()) assertFalse(lines.getProperty(text.name(), "").isBlank(), file + ": no line for " + text);
      }
    }
  }

  @Test
  void publicPagesGetTheirTexts() throws Exception
  {
    for (String file : PublicPage.FILES)
    {
      String page = PublicPage.render(file);
      assertContains(page, "<html lang=\"en\">", "iPoxo IT GmbH");
      assertContainsNot(page, "{{");
      assertContainsNot(page, "}}");
    }
    assertContains(PublicPage.render("register.html"), "This FIDO key will work for <b id=\"domain-name\"></b>",
      "setStatus(\"Contacting server\\u2026\", 'info')", "\"Server error: {0}\".replace(");
  }

  @Test
  void languageFileNextToTheJar() throws Exception
  {
    try (PlpAdmin plp = new PlpAdmin())
    {
      Files.write(plp.file("text_fr.properties"), List.of("USERS=Benutzer", "SAVE=Speichern", "USER_EDIT=Müller <b>",
        "USER_DELETE_QUESTION=Wirklich löschen?", "SAVEE=Tippfehler", "FIDO_USERS_NONE=Auf {0} anlegen.", "PASSKEY_CONTACTING=\"</script>'",
        "PASSKEY_CREATE=Passkey <i>", "ERROR_NAME_MISSING=Name fehlt."));
      plp.start(setting(ConfigKeys.UI_LANGUAGE, "fr"));
      assertContains(plp.page(Paths.FIDO), "Auf <a href=\"/admin/user\" class=\"link\">Benutzer</a> anlegen.");
      assertContains(plp.page(Paths.USER, Paths.PARAM_ERROR, ErrorCode.NAME_MISSING.code), "Name fehlt.");
      assertContains(plp.browser().get(Paths.WEBAUTHN_REGISTER_PAGE).body(), "<html lang=\"fr\">", "Passkey &lt;i&gt;", "setStatus(\"\\\"<\\/script>'\", 'info')");

      String page = plp.page(Paths.USER, Paths.PARAM_SELECT, plp.createUser("Anna", "anna@example.com"));
      assertContains(page, "<html lang=\"fr\">", "<h1>Benutzer</h1>", ">Speichern</button>", "Müller &lt;b&gt;");
      assertContains(page, "Archive user", "Delete Anna?");
      assertContains(plp.log(), "SAVEE is not used, there is no text", "USER_DELETE_QUESTION is not used, it needs the placeholders [{0}]");
    }
  }

  @Test
  void germanIsPartOfTheProgram() throws Exception
  {
    try (PlpAdmin plp = new PlpAdmin())
    {
      Files.write(plp.file("text_de.properties"), List.of("USERS=Personen"));
      plp.start(setting(ConfigKeys.UI_LANGUAGE, "de"));
      String page = plp.page(Paths.USER, Paths.PARAM_SELECT, plp.createUser("Anna", "anna@example.com"));
      assertContains(page, "<html lang=\"de\">", "<h1>Personen</h1>", ">Speichern</button>", "Anna löschen?");
      assertContains(plp.browser().get(Paths.WEBAUTHN_REGISTER_PAGE).body(), "<html lang=\"de\">", "Dieser FIDO-Key gilt für <b id=\"domain-name\"></b>");
    }
  }

  @Test
  void unknownLanguageStaysEnglish() throws Exception
  {
    try (PlpAdmin plp = new PlpAdmin())
    {
      plp.start(setting(ConfigKeys.UI_LANGUAGE, "../xx"));
      assertContains(plp.page(Paths.USER), "<html lang=\"en\">", "<h1>Users</h1>");
      assertContains(plp.log(), "the texts stay English");
      String warning = "ui.language: there is no text_";
      assertContains(plp.admin().post(Paths.APPLICATION_CONFIG, "content", setting(ConfigKeys.UI_LANGUAGE, "xx")).body(), warning);
      assertContainsNot(plp.admin().post(Paths.APPLICATION_CONFIG, "content", setting(ConfigKeys.UI_LANGUAGE, "en")).body(), warning);
    }
  }
}
