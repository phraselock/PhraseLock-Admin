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
   * @param type         db.type
   * @param dbFile       db.file, empty: phraselock.db next to the JAR
   * @param fido2DbFile  webauthn.import: database of an earlier plp-fido2 that is taken over once, may be empty
   */
  public static void init(String type, String dbFile, String fido2DbFile)
  {
    DbType dbType = DbType.of(type);
    if (dbType == null)
      throw new IllegalStateException(ConfigKeys.DB_TYPE + ": unknown value \"" + type + "\", expected: " + DbType.SQLITE.value);
    instance = switch (dbType)
    {
      case SQLITE -> new DBSqlite(dbFile, fido2DbFile);
    };
  }

  public static DB getInstance()
  {
    return instance;
  }
}
