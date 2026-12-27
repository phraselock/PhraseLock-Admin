package plp.lib;

import com.ipoxo.plcore.lib.Log;

import java.sql.SQLException;
import java.util.List;

/** Tables and contents of the database as they are, for the page Database. Only reads. */
public class DatabaseStore
{
  /** location: path of the file. size in bytes. */
  public record Info(String location, long size, int version) {}

  /** references: columns of this table that refer to another one. */
  public record Table(String name, int rows, List<Column> columns, List<Reference> references)
  {
    /** The primary key, null if it is not exactly one column. */
    public Column key()
    {
      List<Column> keys = columns.stream().filter(Column::key).toList();
      return keys.size() == 1 ? keys.get(0) : null;
    }

    /** Null if there is no such column. */
    public Column column(String name)
    {
      return columns.stream().filter(c -> c.name().equals(name)).findFirst().orElse(null);
    }

    /** Where the column refers to, null if it does not. */
    public Reference reference(String column)
    {
      return references.stream().filter(r -> r.column().equals(column)).findFirst().orElse(null);
    }
  }

  public record Column(String name, String type, boolean key, boolean required, boolean unique) {}

  /** table.column refers to targetTable.targetColumn. onDelete: what happens if the target is deleted, for example RESTRICT. */
  public record Reference(String table, String column, String targetTable, String targetColumn, String onDelete) {}

  private static DatabaseStore instance;

  public static synchronized DatabaseStore getInstance()
  {
    if (instance == null) instance = new DatabaseStore();
    return instance;
  }

  private DatabaseStore() {}

  /** Null on error. */
  public Info info()
  {
    try { return db().info(); }
    catch (SQLException e) { Log.e("[DatabaseStore] info: " + e.getMessage()); return null; }
  }

  public List<Table> tables()
  {
    try { return db().tables(); }
    catch (SQLException e) { Log.e("[DatabaseStore] tables: " + e.getMessage()); return List.of(); }
  }

  /**
   * Rows of a table with the values in the order of its columns, NULL is null.
   *
   * @param filter  only rows with this value in the column, null: all rows
   */
  public Found<List<String>> rows(Table table, Column filter, String value, int offset, int limit)
  {
    try { return db().rows(table, filter, value, offset, limit); }
    catch (SQLException e) { Log.e("[DatabaseStore] rows: " + e.getMessage()); return Found.none(); }
  }

  private static DB db()
  {
    return DBFactory.getInstance();
  }
}
