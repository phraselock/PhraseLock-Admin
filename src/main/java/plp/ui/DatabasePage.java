package plp.ui;

import j2html.tags.DomContent;
import plp.config.Paths;
import plp.lib.DatabaseStore;
import plp.lib.DatabaseStore.Column;
import plp.lib.DatabaseStore.Reference;
import plp.lib.DatabaseStore.Table;
import plp.lib.Found;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.stream.IntStream;

import static j2html.TagCreator.*;

/** The database as it is: all tables, structure and rows of one table, one row with everything it refers to. Only for reading. */
public class DatabasePage
{
  /** Rows on one page. */
  public static final int ROWS = 50;

  /** Longer values are cut in the list, the page of the row shows them completely. */
  private static final int VALUE_SHOWN = 40;

  private static final String TITLE = "Database";

  /** A row of another table that refers to the shown one: how many there are. */
  public record Referrer(Reference reference, String value, int rows) {}

  // ── All tables ────────────────────────────────────────────────────────────

  /** info: null if the database cannot be read. */
  public static String overview(Visitor visitor, DatabaseStore.Info info, List<Table> tables)
  {
    List<Table> sorted = tables.stream().sorted(Comparator.comparingInt(t -> DatabaseTable.orderOf(t.name()))).toList();
    return Page.render(visitor, TITLE, Paths.DATABASE,
      text("Everything that plp-admin stores, exactly as it is in the database. Nothing can be changed here."), null,
      info == null ? p("The database cannot be read, see the log.").withClass("group empty")
        : div().withClass("group").with(div().withClass("row").with(Page.rowStart("database", info.location(),
            span("Version " + info.version() + " · " + count(tables.size(), "table") + " · " + size(info.size()))))),
      each(List.of(DatabaseTable.Group.values()), group -> group(group,
        sorted.stream().filter(t -> DatabaseTable.groupOf(t.name()) == group).toList())));
  }

  private static DomContent group(DatabaseTable.Group group, List<Table> tables)
  {
    if (tables.isEmpty()) return text("");
    return each(
      Page.groupTitle(group.title),
      div().withClass("group").with(each(tables, t ->
        a().withHref(address(t.name())).withClass("row")
          .with(Page.rowStart(group.icon, t.name(), span(DatabaseTable.purposeOf(t.name()))))
          .with(span(count(t.rows(), "row")).withClass("muted count"), Icon.of("caret-right")))));
  }

  // ── One table ─────────────────────────────────────────────────────────────

  /**
   * @param referredBy  references of other tables to this one
   * @param filter      only the rows with this value in the column, null: all
   * @param page        page of the rows, the first one is 1
   */
  public static String table(Visitor visitor, Table table, List<Reference> referredBy, Column filter, String value, Found<List<String>> rows, int page)
  {
    return Page.render(visitor, table.name(), Paths.DATABASE, text(DatabaseTable.purposeOf(table.name())), null,
      path(null),

      Page.groupTitle("Structure"),
      div().withClass("group sheet").with(sheet(
        thead(tr(th("Column"), th("Type"), th("Rules"), th("Refers to"))),
        tbody(each(table.columns(), c -> tr(
          td(b(c.name())),
          td(c.type()),
          td(rules(c)),
          td(target(table.reference(c.name())))))))),
      referredBy.isEmpty() ? text("") : p(text("Referred to by "), list(referredBy)).withClass("explain below"),

      Page.groupTitle("Rows"),
      filter == null ? text("") : p(text("Only rows with " + filter.name() + " = " + value + ". "),
        a("Show all").withHref(address(table.name())).withClass("link")).withClass("explain"),
      div().withClass("group sheet").with(rows.entries().isEmpty() ? p("No rows.").withClass("empty") : rows(table, rows.entries())),
      pages(table, filter, value, rows, page));
  }

  private static String rules(Column c)
  {
    if (c.key()) return "Primary key";
    return c.required() ? c.unique() ? "Required, unique" : "Required" : c.unique() ? "Unique" : "";
  }

  private static DomContent target(Reference r)
  {
    if (r == null) return text("");
    return span(a(r.targetTable() + "." + r.targetColumn()).withHref(address(r.targetTable())).withClass("link"), text(onDelete(r)));
  }

  /** What deleting the target means for the row that refers to it. */
  private static String onDelete(Reference r)
  {
    return switch (r.onDelete())
    {
      case "RESTRICT", "NO ACTION" -> ", which cannot be deleted then";
      case "CASCADE"               -> ", deleted together with it";
      default                      -> ", on delete " + r.onDelete();
    };
  }

  private static DomContent list(List<Reference> references)
  {
    return each(references, r -> span(
      a(r.table() + "." + r.column()).withHref(address(r.table())).withClass("link"),
      text(r == references.get(references.size() - 1) ? "" : ", ")));
  }

  private static DomContent rows(Table table, List<List<String>> rows)
  {
    int key = table.columns().indexOf(table.key());
    return sheet(
      thead(tr(each(table.columns(), c -> th(c.name())))),
      tbody(each(rows, row -> tr(each(range(table), i ->
        td().with(i == key ? a(shorten(row.get(i))).withHref(address(table.name(), table.key().name(), row.get(i))).withClass("link")
          : value(table, i, row.get(i), true)))))));
  }

  private static List<Integer> range(Table table)
  {
    return IntStream.range(0, table.columns().size()).boxed().toList();
  }

  /** A value; if it refers to another table, a link to the row there. */
  private static DomContent value(Table table, int column, String value, boolean shorten)
  {
    if (value == null) return span("NULL").withClass("muted");
    String    shown = shorten ? shorten(value) : value;
    Reference r     = table.reference(table.columns().get(column).name());
    return r == null ? text(shown) : a(shown).withHref(address(r.targetTable(), r.targetColumn(), value)).withClass("link");
  }

  private static String shorten(String value)
  {
    String line = value.replaceAll("\\s+", " ");
    return line.codePointCount(0, line.length()) <= VALUE_SHOWN ? line : line.substring(0, line.offsetByCodePoints(0, VALUE_SHOWN)) + "…";
  }

  private static DomContent pages(Table table, Column filter, String value, Found<List<String>> rows, int page)
  {
    int last = Math.max(1, (rows.total() + ROWS - 1) / ROWS);
    if (last == 1) return text("");
    String address = filter == null ? address(table.name()) : address(table.name(), filter.name(), value);
    return div().withClass("actions pages").with(
      page > 1    ? a("Previous").withHref(address + "&" + Paths.PARAM_PAGE + "=" + (page - 1)).withClass("button small") : text(""),
      page < last ? a("Next").withHref(address + "&" + Paths.PARAM_PAGE + "=" + (page + 1)).withClass("button small") : text(""),
      span(String.format(Locale.US, "Page %,d of %,d, %,d rows", page, last, rows.total())).withClass("muted"));
  }

  // ── One row ───────────────────────────────────────────────────────────────

  public static String row(Visitor visitor, Table table, List<String> row, List<Referrer> referrers)
  {
    return Page.render(visitor, table.name(), Paths.DATABASE, text(DatabaseTable.purposeOf(table.name())), null,
      path(table),

      Page.groupTitle("Row"),
      div().withClass("group sheet record").with(sheet(tbody(each(range(table), i ->
        tr(th(table.columns().get(i).name()), td().with(value(table, i, row.get(i), false))))))),

      referrers.isEmpty() ? text("") : each(
        Page.groupTitle("Referred to by"),
        div().withClass("group").with(each(referrers, r ->
          r.rows() == 0
            ? div().withClass("row off").with(Page.rowStart(DatabaseTable.groupOf(r.reference().table()).icon, r.reference().table(), span("No rows")))
            : Page.linkRow(address(r.reference().table(), r.reference().column(), r.value()), DatabaseTable.groupOf(r.reference().table()).icon,
                r.reference().table(), count(r.rows(), "row") + " with this " + r.reference().column())))));
  }

  // ── Helpers ───────────────────────────────────────────────────────────────

  /** TagCreator.table() cannot be called here, table() of this class hides it. */
  private static DomContent sheet(DomContent... content)
  {
    return j2html.TagCreator.table().with(content);
  }

  /** Way back: all tables and, on the page of a row, its table. */
  private static DomContent path(Table table)
  {
    return p(a("All tables").withHref(Paths.DATABASE).withClass("link"),
      table == null ? text("") : each(text(" › "), a(table.name()).withHref(address(table.name())).withClass("link"))).withClass("explain");
  }

  private static String address(String table)
  {
    return Paths.DATABASE + "?" + Paths.PARAM_TABLE + "=" + encode(table);
  }

  private static String address(String table, String column, String value)
  {
    return address(table) + "&" + Paths.PARAM_COLUMN + "=" + encode(column) + "&" + Paths.PARAM_VALUE + "=" + encode(value);
  }

  private static String encode(String s)
  {
    return URLEncoder.encode(s, StandardCharsets.UTF_8);
  }

  private static String count(int n, String what)
  {
    return String.format(Locale.US, "%,d %s%s", n, what, n == 1 ? "" : "s");
  }

  private static String size(long bytes)
  {
    long kb = Math.ceilDiv(bytes, 1024L);
    return kb < 1024 ? kb + " KB" : String.format(Locale.US, "%.1f MB", kb / 1024.0);
  }
}
