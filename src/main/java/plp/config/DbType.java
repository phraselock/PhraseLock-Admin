package plp.config;

/** Kind of database (db.type). Another database: add it here and to DBFactory. */
public enum DbType
{
  SQLITE("sqlite");

  public final String value;

  DbType(String value)
  {
    this.value = value;
  }

  /** null if the value is unknown. */
  public static DbType of(String value)
  {
    for (DbType t : values()) if (t.value.equalsIgnoreCase(value.trim())) return t;
    return null;
  }
}
