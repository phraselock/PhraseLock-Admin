package plp.lib;

import plp.config.ConfigKeys;
import plp.config.DbType;

/** Selects the implementation of DB (db.type in application.properties). */
public final class DBFactory
{
  private static volatile DB instance;

  /**
   * Opens the database when the program starts. Throws if it cannot be used: the program must not start with another,
   * empty database then.
   *
   * @param type    db.type
   * @param dbFile  db.file, empty: phraselock.db next to the JAR
   */
  public static void init(String type, String dbFile)
  {
    DbType dbType = DbType.of(type);
    if (dbType == null)
      throw new IllegalStateException(ConfigKeys.DB_TYPE + ": unknown value \"" + type + "\", expected: " + DbType.SQLITE.value);
    instance = switch (dbType)
    {
      case SQLITE -> new DBSqlite(dbFile);
    };
  }

  public static DB getInstance()
  {
    return instance;
  }
}
