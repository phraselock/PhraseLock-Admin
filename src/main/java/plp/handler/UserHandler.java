package plp.handler;

import com.ipoxo.plcore.lib.Log;
import io.javalin.config.JavalinConfig;
import io.javalin.http.Context;
import plp.config.Paths;
import plp.lib.CredentialDao;
import plp.lib.KeePassUserStore;
import plp.lib.PendingUserDao;
import plp.lib.SmartCardCertStore;
import plp.lib.SmartCardUserStore;
import plp.lib.UserStore;
import plp.ui.ErrorCode;
import plp.ui.Page;
import plp.ui.UserPage;

import java.util.List;

/** The persons (create, change, archive, delete) and the assignment of SmartCard and KeePass entries to them. */
public class UserHandler
{
  private static final String PAGE = Paths.USER;

  public void registerRoutes(JavalinConfig config)
  {
    // ── Page ────────────────────────────────────────────────────────────────

    config.routes.get(PAGE, ctx ->
    {
      ctx.contentType(Page.CONTENT_TYPE);
      UserStore.User selected = UserStore.getInstance().findById(intParam(ctx.queryParam(Paths.PARAM_SELECT)));
      PendingUserDao.PendingUser fido = selected != null ? PendingUserDao.findById(selected.id()) : null;
      boolean archived = "1".equals(ctx.queryParam(Paths.PARAM_ARCHIVED)) || selected != null && selected.archived();
      String  search   = searchParam(ctx, Paths.PARAM_SEARCH);

      UserPage.Assignable<SmartCardUserStore.User> smartcards = null;
      UserPage.Assignable<KeePassUserStore.User>   keepass    = null;
      if (selected != null)
      {
        String s = searchParam(ctx, UserStore.SMARTCARD);
        String k = searchParam(ctx, UserStore.KEEPASS);
        smartcards = new UserPage.Assignable<>(SmartCardUserStore.getInstance().findByUser(selected.id()),
          SmartCardUserStore.getInstance().searchUnassigned(s), s);
        keepass    = new UserPage.Assignable<>(KeePassUserStore.getInstance().findByUser(selected.id()),
          KeePassUserStore.getInstance().searchUnassigned(k), k);
      }
      ctx.result(UserPage.render(LoginHandler.visitor(ctx), UserStore.getInstance().search(search, archived), search, selected,
        UserStore.getInstance().countArchived(), archived, smartcards, keepass,
        fido, fido != null ? CredentialDao.findByUserId(fido.userId()) : List.of(),
        smartcards != null ? activeCertificates(smartcards.own()) : 0, ctx.queryParam(Paths.PARAM_ERROR)));
    });

    // ── Save: name and email of a person ────────────────────────────────────

    config.routes.post(Paths.USER_SAVE, ctx ->
    {
      int    id    = intParam(ctx.formParam("id"));
      String name  = ctx.formParam("name");
      String email = ctx.formParam("email") != null ? ctx.formParam("email").trim() : "";
      if (name == null || name.isBlank()) { redirect(ctx, PAGE, id, ErrorCode.NAME_MISSING); return; }

      UserStore.User other = UserStore.getInstance().findByEmail(email);
      if (other != null && other.id() != id) { redirect(ctx, PAGE, id, other.archived() ? ErrorCode.EMAIL_ARCHIVED : ErrorCode.EMAIL_TAKEN); return; }

      boolean ok;
      if (id > 0)
      {
        ok = UserStore.getInstance().update(id, name.trim(), email);
      }
      else
      {
        id = UserStore.getInstance().create(name.trim(), email);
        ok = id > 0;
      }
      Log.i("[UserHandler] User " + (ok ? "saved: " : "NOT saved: ") + name.trim());
      redirect(ctx, PAGE, id, ok ? null : ErrorCode.FAILED);
    });

    // ── Administrator: may sign in to the admin UI with a FIDO key ──────────

    config.routes.post(Paths.USER_ADMIN, ctx ->
    {
      int     id    = intParam(ctx.formParam("id"));
      boolean admin = "1".equals(ctx.formParam("admin"));
      boolean ok    = UserStore.getInstance().setAdmin(id, admin);
      Log.i("[UserHandler] Administrator " + (admin ? "on" : "off") + (ok ? "" : " FAILED") + ": id=" + id);
      redirect(ctx, PAGE, id, ok ? null : ErrorCode.FAILED);
    });

    // ── Archive: hide the person with everything that belongs to it / restore ──

    config.routes.post(Paths.USER_ARCHIVE, ctx ->
    {
      int id = intParam(ctx.formParam("id"));
      boolean ok = UserStore.getInstance().archive(id);
      Log.i("[UserHandler] User " + (ok ? "archived" : "NOT archived") + ": id=" + id);
      redirect(ctx, PAGE, ok ? 0 : id, ok ? null : ErrorCode.FAILED);
    });

    config.routes.post(Paths.USER_RESTORE, ctx ->
    {
      int id = intParam(ctx.formParam("id"));
      boolean ok = UserStore.getInstance().restore(id);
      Log.i("[UserHandler] User " + (ok ? "restored" : "NOT restored") + ": id=" + id);
      redirect(ctx, PAGE, id, ok ? null : ErrorCode.FAILED);
    });

    // ── Delete: only a person that nothing belongs to ───────────────────────

    config.routes.post(Paths.USER_DELETE, ctx ->
    {
      int id = intParam(ctx.formParam("id"));
      boolean ok = UserStore.getInstance().deleteById(id);
      Log.i("[UserHandler] User " + (ok ? "deleted" : "NOT deleted") + ": id=" + id);
      redirect(ctx, PAGE, ok ? 0 : id, ok ? null : UserStore.getInstance().references(id).isEmpty() ? ErrorCode.FAILED : ErrorCode.IN_USE);
    });

    // ── Create a person from an entry that belongs to nobody, and assign the entry ──

    config.routes.post(Paths.USER_CREATE, ctx ->
    {
      String  type      = ctx.formParam("type");
      int     id        = intParam(ctx.formParam("id"));
      boolean smartcard = UserStore.SMARTCARD.equals(type);
      String  back      = smartcard ? Paths.SMARTCARD : Paths.KEEPASS;
      String  name      = null;
      String  email     = null;
      if (smartcard)
      {
        SmartCardUserStore.User e = SmartCardUserStore.getInstance().findById(id);
        if (e != null) { name = e.name(); email = e.email(); }
      }
      else
      {
        KeePassUserStore.User e = KeePassUserStore.getInstance().findById(id);
        if (e != null) { name = e.name(); email = e.email(); }
      }
      if (name == null) { redirect(ctx, back, 0, ErrorCode.FAILED); return; }

      Integer owner = owner(type, id);
      if (owner != null && UserStore.getInstance().findById(owner) != null) { redirect(ctx, back, id, ErrorCode.ASSIGNED); return; }
      UserStore.User other = UserStore.getInstance().findByEmail(email);
      if (other != null) { redirect(ctx, back, id, other.archived() ? ErrorCode.EMAIL_ARCHIVED : ErrorCode.USER_EXISTS); return; }

      int user = UserStore.getInstance().create(name, email);
      if (user <= 0) { redirect(ctx, back, id, ErrorCode.FAILED); return; }
      Log.i("[UserHandler] User created from " + type + " entry " + id + ": " + name);
      redirect(ctx, PAGE, user, setOwner(type, id, user) ? null : ErrorCode.FAILED);
    });

    // ── Assign / unassign an entry (type smartcard or keepass) ──────────────

    config.routes.post(Paths.USER_ASSIGN, ctx ->
    {
      int     id    = intParam(ctx.formParam("id"));
      int     user  = intParam(ctx.formParam("user"));
      Integer owner = owner(ctx.formParam("type"), id);
      if (id == 0) { redirect(ctx, PAGE, user, null); return; }
      if (owner != null && owner != user && UserStore.getInstance().findById(owner) != null)
      {
        redirect(ctx, PAGE, user, ErrorCode.ASSIGNED);
        return;
      }
      boolean ok = UserStore.getInstance().findById(user) != null && setOwner(ctx.formParam("type"), id, user);
      redirect(ctx, PAGE, user, ok ? null : ErrorCode.FAILED);
    });

    config.routes.post(Paths.USER_UNASSIGN, ctx ->
    {
      int     id    = intParam(ctx.formParam("id"));
      int     user  = intParam(ctx.formParam("user"));
      Integer owner = owner(ctx.formParam("type"), id);
      boolean ok = owner != null && owner == user && setOwner(ctx.formParam("type"), id, null);
      redirect(ctx, PAGE, user, ok ? null : ErrorCode.FAILED);
    });
  }

  // ── Helpers ───────────────────────────────────────────────────────────────

  private static int activeCertificates(List<SmartCardUserStore.User> smartcards)
  {
    return (int) smartcards.stream()
      .flatMap(e -> SmartCardCertStore.getInstance().findByUsername(e.username()).stream())
      .filter(c -> SmartCardCertStore.ACTIVE.equals(c.status())).count();
  }

  /** Person an entry belongs to, null if it is not assigned. */
  static UserStore.User person(Integer userId)
  {
    return userId != null ? UserStore.getInstance().findById(userId) : null;
  }

  /** Text of a search field, empty if there is none. */
  static String searchParam(Context ctx, String param)
  {
    String search = ctx.queryParam(param);
    return search != null ? search.trim() : "";
  }

  private static Integer owner(String type, int id)
  {
    if (UserStore.SMARTCARD.equals(type))
    {
      SmartCardUserStore.User e = SmartCardUserStore.getInstance().findById(id);
      return e != null ? e.userId() : null;
    }
    KeePassUserStore.User e = KeePassUserStore.getInstance().findById(id);
    return e != null ? e.userId() : null;
  }

  private static boolean setOwner(String type, int id, Integer user)
  {
    boolean ok = UserStore.SMARTCARD.equals(type)
      ? SmartCardUserStore.getInstance().assign(id, user)
      : KeePassUserStore.getInstance().assign(id, user);
    Log.i("[UserHandler] " + type + " entry " + id + (user != null ? " assigned to user " + user : " unassigned") + (ok ? "" : ": FAILED"));
    return ok;
  }

  /** Value of a numeric parameter, 0 if it is missing or no number. */
  static int intParam(String value)
  {
    try { return value == null ? 0 : Integer.parseInt(value.trim()); }
    catch (NumberFormatException e) { return 0; }
  }

  /** Back to a page; select 0: nothing selected, error null: no message. */
  static void redirect(Context ctx, String page, int select, ErrorCode error)
  {
    StringBuilder url = new StringBuilder(page);
    char sep = '?';
    if (select > 0)                    { url.append(sep).append(Paths.PARAM_SELECT).append("=").append(select); sep = '&'; }
    if (error != null)                 { url.append(sep).append(Paths.PARAM_ERROR).append("=").append(error.code);   sep = '&'; }
    ctx.redirect(url.toString());
  }
}
