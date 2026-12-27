package plp.handler;

import io.javalin.config.JavalinConfig;
import io.javalin.http.Context;
import plp.config.Paths;
import plp.lib.DatabaseStore;
import plp.lib.DatabaseStore.Column;
import plp.lib.DatabaseStore.Reference;
import plp.lib.DatabaseStore.Table;
import plp.lib.Found;
import plp.ui.DatabasePage;
import plp.ui.Page;
import plp.ui.Visitor;

import java.util.List;

/** The page Database. It only reads. */
public class DatabaseHandler
{
  public void registerRoutes(JavalinConfig config)
  {
    config.routes.get(Paths.DATABASE, ctx ->
    {
      ctx.contentType(Page.CONTENT_TYPE);
      ctx.header("Cache-Control", "no-store");
      ctx.result(page(ctx));
    });
  }

  private static String page(Context ctx)
  {
    DatabaseStore store   = DatabaseStore.getInstance();
    Visitor       visitor = LoginHandler.visitor(ctx);
    List<Table>   tables  = store.tables();
    String        name    = ctx.queryParam(Paths.PARAM_TABLE);
    Table         table   = tables.stream().filter(t -> t.name().equals(name)).findFirst().orElse(null);
    if (table == null) return DatabasePage.overview(visitor, store.info(), tables);

    List<Reference> referredBy = tables.stream().flatMap(t -> t.references().stream()).filter(r -> r.targetTable().equals(table.name())).toList();
    String          value      = ctx.queryParam(Paths.PARAM_VALUE);
    Column          filter     = value == null ? null : table.column(ctx.queryParam(Paths.PARAM_COLUMN));
    int             page       = Math.clamp(UserHandler.intParam(ctx.queryParam(Paths.PARAM_PAGE)), 1, table.rows() / DatabasePage.ROWS + 1);

    Found<List<String>> rows = store.rows(table, filter, value, (page - 1) * DatabasePage.ROWS, DatabasePage.ROWS);
    if (filter == null || !(filter.key() || filter.unique()) || rows.entries().size() != 1)
      return DatabasePage.table(visitor, table, referredBy, filter, value, rows, page);

    List<String> row = rows.entries().get(0);
    return DatabasePage.row(visitor, table, row, referredBy.stream().map(r -> referrer(tables, table, row, r)).toList());
  }

  /** How many rows of the other table refer to this row. */
  private static DatabasePage.Referrer referrer(List<Table> tables, Table table, List<String> row, Reference r)
  {
    Table  from  = tables.stream().filter(t -> t.name().equals(r.table())).findFirst().orElseThrow();
    String value = row.get(table.columns().indexOf(table.column(r.targetColumn())));
    return new DatabasePage.Referrer(r, value, DatabaseStore.getInstance().rows(from, from.column(r.column()), value, 0, 0).total());
  }
}
