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
import java.util.stream.IntStream;

import static j2html.TagCreator.*;
import static plp.ui.Text.*;

/** The database as it is: all tables, structure and rows of one table, one row with everything it refers to. Only for reading. */
public class DatabasePage
{
  /** Rows on one page. */
  public static final int ROWS = 50;

  /** Longer values are cut in the list, the page of the row shows them completely. */
  private static final int VALUE_SHOWN = 40;

  /** A row of another table that refers to the shown one: how many there are. */
  public record Referrer(Reference reference, String value, int rows) {}

  // ── All tables ────────────────────────────────────────────────────────────

  /** info: null if the database cannot be read. */
  public static String overview(Visitor visitor, DatabaseStore.Info info, List<Table> tables)
  {
    List<Table> sorted = tables.stream().sorted(Comparator.comparingInt(t -> DatabaseTable.orderOf(t.name()))).toList();
    return Page.render(visitor, DATABASE.of(), Paths.DATABASE,
      text(DATABASE_EXPLAIN.of()), null,
      info == null ? p(DATABASE_UNREADABLE.of()).withClass("group empty")
        : div().withClass("group").with(div().withClass("row").with(Page.rowStart("database", info.location(),
            span(DATABASE_INFO.of(info.version(), tables.size(), size(info.size())))))),
      each(List.of(DatabaseTable.Group.values()), group -> group(group,
        sorted.stream().filter(t -> DatabaseTable.groupOf(t.name()) == group).toList())));
  }

  private static DomContent group(DatabaseTable.Group group, List<Table> tables)
  {
    if (tables.isEmpty()) return text("");
    return each(
      Page.groupTitle(group.title.of()),
      div().withClass("group").with(each(tables, t ->
        a().withHref(address(t.name())).withClass("row")
          .with(Page.rowStart(group.icon, t.name(), span(DatabaseTable.purposeOf(t.name()))))
          .with(span(count(t.rows())).withClass("muted count"), Icon.of("caret-right")))));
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

      Page.groupTitle(DATABASE_STRUCTURE.of()),
      div().withClass("group sheet").with(sheet(
        thead(tr(th(DATABASE_COLUMN.of()), th(DATABASE_TYPE.of()), th(DATABASE_RULES.of()), th(DATABASE_REFERS_TO.of()))),
        tbody(each(table.columns(), c -> tr(
          td(b(c.name())),
          td(c.type()),
          td(rules(c)),
          td(target(table.reference(c.name())))))))),
      referredBy.isEmpty() ? text("") : p(Page.textWith(DATABASE_REFERRED_BY_TABLES, list(referredBy))).withClass("explain below"),

      Page.groupTitle(DATABASE_CONTENT.of()),
      filter == null ? text("") : p(text(DATABASE_FILTER.of(filter.name(), value) + " "),
        a(DATABASE_FILTER_OFF.of()).withHref(address(table.name())).withClass("link")).withClass("explain"),
      div().withClass("group sheet").with(rows.entries().isEmpty() ? p(DATABASE_CONTENT_NONE.of()).withClass("empty") : rows(table, rows.entries())),
      pages(table, filter, value, rows, page));
  }

  private static String rules(Column c)
  {
    if (c.key()) return DATABASE_KEY.of();
    return c.required() ? (c.unique() ? DATABASE_REQUIRED_UNIQUE : DATABASE_REQUIRED).of() : c.unique() ? DATABASE_UNIQUE.of() : "";
  }

  private static DomContent target(Reference r)
  {
    if (r == null) return text("");
    return span(a(r.targetTable() + "." + r.targetColumn()).withHref(address(r.targetTable())).withClass("link"), text(", " + onDelete(r)));
  }

  /** What deleting the target means for the row that refers to it. */
  private static String onDelete(Reference r)
  {
    return switch (r.onDelete())
    {
      case "RESTRICT", "NO ACTION" -> DATABASE_ON_DELETE_REFUSE.of();
      case "CASCADE"               -> DATABASE_ON_DELETE_CASCADE.of();
      default                      -> DATABASE_ON_DELETE.of(r.onDelete());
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
      page > 1    ? a(DATABASE_PREVIOUS.of()).withHref(address + "&" + Paths.PARAM_PAGE + "=" + (page - 1)).withClass("button small") : text(""),
      page < last ? a(DATABASE_NEXT.of()).withHref(address + "&" + Paths.PARAM_PAGE + "=" + (page + 1)).withClass("button small") : text(""),
      span(DATABASE_PAGE.of(page, last, rows.total())).withClass("muted"));
  }

  // ── One row ───────────────────────────────────────────────────────────────

  public static String row(Visitor visitor, Table table, List<String> row, List<Referrer> referrers)
  {
    return Page.render(visitor, table.name(), Paths.DATABASE, text(DatabaseTable.purposeOf(table.name())), null,
      path(table),

      Page.groupTitle(DATABASE_CONTENT_ROW.of()),
      div().withClass("group sheet record").with(sheet(tbody(each(range(table), i ->
        tr(th(table.columns().get(i).name()), td().with(value(table, i, row.get(i), false))))))),

      referrers.isEmpty() ? text("") : each(
        Page.groupTitle(DATABASE_REFERRED_BY.of()),
        div().withClass("group").with(each(referrers, r ->
          r.rows() == 0
            ? div().withClass("row off").with(Page.rowStart(DatabaseTable.groupOf(r.reference().table()).icon, r.reference().table(), span(DATABASE_REFERRER_NONE.of())))
            : Page.linkRow(address(r.reference().table(), r.reference().column(), r.value()), DatabaseTable.groupOf(r.reference().table()).icon,
                r.reference().table(), r.rows() == 1 ? DATABASE_ROW_WITH.of(r.reference().column()) : DATABASE_ROWS_WITH.of(r.rows(), r.reference().column()))))));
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
    return p(a(DATABASE_ALL_TABLES.of()).withHref(Paths.DATABASE).withClass("link"),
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

  private static String count(int rows)
  {
    return rows == 1 ? DATABASE_ROW.of() : DATABASE_ROWS.of(rows);
  }

  private static String size(long bytes)
  {
    long kb = Math.ceilDiv(bytes, 1024L);
    return kb < 1024 ? SIZE_KB.of(kb) : SIZE_MB.of(kb / 1024.0);
  }
}
