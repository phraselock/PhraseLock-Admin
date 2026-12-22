package plp.handler;

import com.ipoxo.plcore.lib.Log;
import io.javalin.config.JavalinConfig;
import io.javalin.http.Context;
import plp.lib.KeePassUserStore;
import plp.lib.SmartCardUserStore;
import plp.lib.UserStore;
import plp.ui.UserPage;

/** The persons and the assignment of SmartCard and KeePass entries to them. */
public class UserHandler
{
  private static final String PAGE = "/admin/user";

  public void registerRoutes(JavalinConfig config)
  {
    // ── Page ────────────────────────────────────────────────────────────────

    config.routes.get(PAGE, ctx ->
    {
      ctx.contentType("text/html; charset=UTF-8");
      ctx.result(UserPage.render(UserStore.getInstance().findAll(),
        UserStore.getInstance().findById(intParam(ctx.queryParam("select"))),
        SmartCardUserStore.getInstance().findAll(), KeePassUserStore.getInstance().findAll(), ctx.queryParam("error")));
    });

    // ── Save: name and email of a person ────────────────────────────────────

    config.routes.post(PAGE + "/save", ctx ->
    {
      int    id    = intParam(ctx.formParam("id"));
      String name  = ctx.formParam("name");
      String email = ctx.formParam("email") != null ? ctx.formParam("email").trim() : "";
      if (name == null || name.isBlank()) { redirect(ctx, PAGE, id, "name-missing"); return; }

      UserStore.User other = UserStore.getInstance().findByEmail(email);
      if (other != null && other.id() != id) { redirect(ctx, PAGE, id, "email-taken"); return; }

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
      redirect(ctx, PAGE, id, ok ? null : "save");
    });

    // ── Delete: the assigned entries are kept and belong to nobody afterwards ──

    config.routes.post(PAGE + "/delete", ctx ->
    {
      int id = intParam(ctx.formParam("id"));
      SmartCardUserStore.getInstance().findAll().stream().filter(e -> e.userId() != null && e.userId() == id)
        .forEach(e -> SmartCardUserStore.getInstance().assign(e.id(), null));
      KeePassUserStore.getInstance().findAll().stream().filter(e -> e.userId() != null && e.userId() == id)
        .forEach(e -> KeePassUserStore.getInstance().assign(e.id(), null));
      UserStore.getInstance().deleteById(id);
      Log.i("[UserHandler] User deleted: id=" + id);
      redirect(ctx, PAGE, 0, null);
    });

    // ── Create a person from an entry that belongs to nobody, and assign the entry ──

    config.routes.post(PAGE + "/create", ctx ->
    {
      String  type      = ctx.formParam("type");
      int     id        = intParam(ctx.formParam("id"));
      boolean smartcard = "smartcard".equals(type);
      String  back      = smartcard ? "/admin/smartcard-user" : "/admin/keepass-user";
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
      if (name == null) { redirect(ctx, back, 0, "save"); return; }

      Integer owner = owner(type, id);
      if (owner != null && UserStore.getInstance().findById(owner) != null) { redirect(ctx, back, id, "assigned"); return; }
      if (UserStore.getInstance().findByEmail(email) != null)               { redirect(ctx, back, id, "user-exists"); return; }

      int user = UserStore.getInstance().create(name, email);
      if (user <= 0) { redirect(ctx, back, id, "save"); return; }
      Log.i("[UserHandler] User created from " + type + " entry " + id + ": " + name);
      redirect(ctx, PAGE, user, setOwner(type, id, user) ? null : "save");
    });

    // ── Assign / unassign an entry (type smartcard or keepass) ──────────────

    config.routes.post(PAGE + "/assign", ctx ->
    {
      int     id    = intParam(ctx.formParam("id"));
      int     user  = intParam(ctx.formParam("user"));
      Integer owner = owner(ctx.formParam("type"), id);
      if (id == 0) { redirect(ctx, PAGE, user, null); return; }
      if (owner != null && owner != user && UserStore.getInstance().findById(owner) != null)
      {
        redirect(ctx, PAGE, user, "assigned");
        return;
      }
      boolean ok = UserStore.getInstance().findById(user) != null && setOwner(ctx.formParam("type"), id, user);
      redirect(ctx, PAGE, user, ok ? null : "save");
    });

    config.routes.post(PAGE + "/unassign", ctx ->
    {
      int     id    = intParam(ctx.formParam("id"));
      int     user  = intParam(ctx.formParam("user"));
      Integer owner = owner(ctx.formParam("type"), id);
      boolean ok = owner != null && owner == user && setOwner(ctx.formParam("type"), id, null);
      redirect(ctx, PAGE, user, ok ? null : "save");
    });
  }

  // ── Helpers ───────────────────────────────────────────────────────────────

  private static Integer owner(String type, int id)
  {
    if ("smartcard".equals(type))
    {
      SmartCardUserStore.User e = SmartCardUserStore.getInstance().findById(id);
      return e != null ? e.userId() : null;
    }
    KeePassUserStore.User e = KeePassUserStore.getInstance().findById(id);
    return e != null ? e.userId() : null;
  }

  private static boolean setOwner(String type, int id, Integer user)
  {
    boolean ok = "smartcard".equals(type)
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

  /** Back to a page; select 0: nothing selected, error null: no message. The admin token is passed on. */
  static void redirect(Context ctx, String page, int select, String error)
  {
    StringBuilder url = new StringBuilder(page);
    String tok = ctx.queryParam("token");
    char sep = '?';
    if (select > 0)                    { url.append(sep).append("select=").append(select); sep = '&'; }
    if (error != null)                 { url.append(sep).append("error=").append(error);   sep = '&'; }
    if (tok != null && !tok.isBlank()) { url.append(sep).append("token=").append(tok); }
    ctx.redirect(url.toString());
  }
}
