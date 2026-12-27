package plp.ui;

import j2html.tags.DomContent;
import plp.config.Paths;
import plp.lib.KeyProtection;

import static j2html.TagCreator.*;

/** Encryption of the private keys of the SmartCards in the database and the password for it. Opened from the page SmartCards. */
public class KeyEncryptionPage
{
  private static final String TITLE = "SmartCard Key Encryption";

  /** Row for the page SmartCards that shows the state and opens this page. */
  static DomContent link(KeyProtection.State state, int keys)
  {
    return a().withHref(Paths.KEY_ENCRYPTION).withClass("row")
      .with(Page.rowStart("lock-key", TITLE, span(state == KeyProtection.State.LOCKED
        ? "Enter the password to issue SmartCards or to use QR code and P12" : count(keys))))
      .with(state(state), Icon.of("caret-right"));
  }

  /** changedAt: when the password was set, null without one. */
  public static String render(Visitor visitor, KeyProtection.State state, int keys, String changedAt, ErrorCode error)
  {
    return Page.render(visitor, TITLE, Paths.SMARTCARD,
      text("A password protects the private keys of the SmartCards in the database, for example in a copy or a backup of it."), null,
      Page.errorNote(error),
      Page.groupTitle("Private keys of the SmartCards"),
      div().withClass("group").with(
        div().withClass("row").with(Page.rowStart("lock-key", count(keys),
          span(explain(state)), changedAt == null ? text("") : span("Password set " + changedAt))).with(state(state), state == KeyProtection.State.OPEN ? forget() : text("")),
        switch (state)
        {
          case OFF    -> newPassword(Paths.KEY_ENCRYPTION_SET, false, "Encrypt keys");
          case LOCKED -> unlock();
          case OPEN   -> text("");
        }
      ),
      switch (state)
      {
        case OFF    -> text("");
        case LOCKED -> lost(keys);
        case OPEN   -> each(
          Page.groupTitle("Change password"),
          div().withClass("group").with(newPassword(Paths.KEY_ENCRYPTION_CHANGE, true, "Change password")));
      }
    );
  }

  private static String explain(KeyProtection.State state)
  {
    return switch (state)
    {
      case OFF    -> "Anyone with a copy of the database can use them. With a password they are encrypted; plp-admin then asks for it after each start.";
      case LOCKED -> "Until the password is entered, no SmartCard can be issued or delivered. Everything else works.";
      case OPEN   -> "Readable for plp-admin until \"Forget password\" is pressed or it restarts, then the password is needed again.";
    };
  }

  private static DomContent state(KeyProtection.State state)
  {
    return switch (state)
    {
      case OFF    -> span("Not encrypted").withClass("state bad");
      case LOCKED -> span("Locked").withClass("state bad");
      case OPEN   -> span("Encrypted").withClass("state ok");
    };
  }

  private static String count(int keys)
  {
    return keys == 1 ? "1 private key" : keys + " private keys";
  }

  private static DomContent forget()
  {
    return form().withMethod("post").withAction(Paths.KEY_ENCRYPTION_FORGET).with(
      button("Forget password").withType("submit").withClass("button small"));
  }

  private static DomContent unlock()
  {
    return form().withMethod("post").withAction(Paths.KEY_ENCRYPTION_UNLOCK).withClass("pad").with(
      div().withClass("fields").with(password("current", "Password", "current-password")),
      div().withClass("actions").with(button("Unlock").withType("submit").withClass("button main")));
  }

  private static DomContent newPassword(String action, boolean withCurrent, String label)
  {
    return form().withMethod("post").withAction(action).withClass("pad").with(
      div().withClass("fields").with(
        withCurrent ? password("current", "Current password", "current-password").withClass("wide") : text(""),
        password("next", "New password, at least " + KeyProtection.MIN_PASSWORD_LENGTH + " characters", "new-password"),
        password("repeat", "Repeat the new password", "new-password")),
      div().withClass("actions").with(
        button(label).withType("submit").withClass("button main"),
        span("Keep the password in a safe place, it cannot be recovered.").withClass("muted")));
  }

  private static DomContent lost(int keys)
  {
    return each(
      Page.groupTitle("Lost password"),
      form().withMethod("post").withAction(Paths.KEY_ENCRYPTION_RESET).withClass("group pad").with(
        p("Without the password the private keys are lost. Delete them to issue SmartCards again. SmartCards that are already on a phone " +
          "keep working; another phone needs a new certificate."),
        div().withClass("actions").with(
          button(Icon.of("trash"), text("Delete private keys")).withType("submit").withClass("button danger")
            .attr("data-confirm", "Delete " + (keys == 1 ? "the private key" : "all " + keys + " private keys") + " and the password? This cannot be undone."))));
  }

  private static j2html.tags.specialized.DivTag password(String name, String label, String autocomplete)
  {
    String id = "f-" + name;
    return div(
      label(label).attr("for", id),
      input().withType("password").withName(name).withId(id).attr("autocomplete", autocomplete).isRequired());
  }
}
