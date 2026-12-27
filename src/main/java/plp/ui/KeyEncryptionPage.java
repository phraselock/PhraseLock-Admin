package plp.ui;

import j2html.tags.DomContent;
import plp.config.Paths;
import plp.lib.KeyProtection;

import static j2html.TagCreator.*;
import static plp.ui.Text.*;

/** Encryption of the private keys of the SmartCards in the database and the password for it. Opened from the page SmartCards. */
public class KeyEncryptionPage
{
  /** Row for the page SmartCards that shows the state and opens this page. */
  static DomContent link(KeyProtection.State state, int keys)
  {
    return a().withHref(Paths.KEY_ENCRYPTION).withClass("row")
      .with(Page.rowStart("lock-key", ENCRYPTION.of(), span(state == KeyProtection.State.LOCKED
        ? ENCRYPTION_LOCKED_HINT.of() : count(keys))))
      .with(state(state), Icon.of("caret-right"));
  }

  /** changedAt: when the password was set, null without one. */
  public static String render(Visitor visitor, KeyProtection.State state, int keys, String changedAt, ErrorCode error)
  {
    return Page.render(visitor, ENCRYPTION.of(), Paths.SMARTCARD,
      text(ENCRYPTION_EXPLAIN.of()), null,
      Page.errorNote(error),
      Page.groupTitle(ENCRYPTION_KEYS.of()),
      div().withClass("group").with(
        div().withClass("row").with(Page.rowStart("lock-key", count(keys),
          span(explain(state)), changedAt == null ? text("") : span(ENCRYPTION_SET_AT.of(changedAt)))).with(state(state), state == KeyProtection.State.OPEN ? forget() : text("")),
        switch (state)
        {
          case OFF    -> newPassword(Paths.KEY_ENCRYPTION_SET, false, ENCRYPTION_ENCRYPT.of());
          case LOCKED -> unlock();
          case OPEN   -> text("");
        }
      ),
      switch (state)
      {
        case OFF    -> text("");
        case LOCKED -> lost(keys);
        case OPEN   -> each(
          Page.groupTitle(ENCRYPTION_CHANGE.of()),
          div().withClass("group").with(newPassword(Paths.KEY_ENCRYPTION_CHANGE, true, ENCRYPTION_CHANGE.of())));
      }
    );
  }

  private static String explain(KeyProtection.State state)
  {
    return switch (state)
    {
      case OFF    -> ENCRYPTION_OFF_EXPLAIN.of();
      case LOCKED -> ENCRYPTION_LOCKED_EXPLAIN.of();
      case OPEN   -> ENCRYPTION_OPEN_EXPLAIN.of(ENCRYPTION_FORGET.of());
    };
  }

  private static DomContent state(KeyProtection.State state)
  {
    return switch (state)
    {
      case OFF    -> span(ENCRYPTION_OFF.of()).withClass("state bad");
      case LOCKED -> span(ENCRYPTION_LOCKED.of()).withClass("state bad");
      case OPEN   -> span(ENCRYPTION_OPEN.of()).withClass("state ok");
    };
  }

  private static String count(int keys)
  {
    return keys == 1 ? ENCRYPTION_KEY.of() : ENCRYPTION_KEY_COUNT.of(keys);
  }

  private static DomContent forget()
  {
    return form().withMethod("post").withAction(Paths.KEY_ENCRYPTION_FORGET).with(
      button(ENCRYPTION_FORGET.of()).withType("submit").withClass("button small"));
  }

  private static DomContent unlock()
  {
    return form().withMethod("post").withAction(Paths.KEY_ENCRYPTION_UNLOCK).withClass("pad").with(
      div().withClass("fields").with(password("current", PASSWORD.of(), "current-password")),
      div().withClass("actions").with(button(ENCRYPTION_UNLOCK.of()).withType("submit").withClass("button main")));
  }

  private static DomContent newPassword(String action, boolean withCurrent, String label)
  {
    return form().withMethod("post").withAction(action).withClass("pad").with(
      div().withClass("fields").with(
        withCurrent ? password("current", ENCRYPTION_CURRENT.of(), "current-password").withClass("wide") : text(""),
        password("next", ENCRYPTION_NEW.of(KeyProtection.MIN_PASSWORD_LENGTH), "new-password"),
        password("repeat", ENCRYPTION_REPEAT.of(), "new-password")),
      div().withClass("actions").with(
        button(label).withType("submit").withClass("button main"),
        span(ENCRYPTION_KEEP.of()).withClass("muted")));
  }

  private static DomContent lost(int keys)
  {
    return each(
      Page.groupTitle(ENCRYPTION_LOST.of()),
      form().withMethod("post").withAction(Paths.KEY_ENCRYPTION_RESET).withClass("group pad").with(
        p(ENCRYPTION_LOST_EXPLAIN.of()),
        div().withClass("actions").with(
          button(Icon.of("trash"), text(ENCRYPTION_DELETE.of())).withType("submit").withClass("button danger")
            .attr("data-confirm", keys == 1 ? ENCRYPTION_DELETE_KEY.of() : ENCRYPTION_DELETE_KEYS.of(keys)))));
  }

  private static j2html.tags.specialized.DivTag password(String name, String label, String autocomplete)
  {
    String id = "f-" + name;
    return div(
      label(label).attr("for", id),
      input().withType("password").withName(name).withId(id).attr("autocomplete", autocomplete).isRequired());
  }
}
