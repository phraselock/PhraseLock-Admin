package plp.ui;

/** What the tables are for, in the order of the page Database. A table without an entry here appears under "Other". */
enum DatabaseTable
{
  USERS          (Group.USERS,      Text.TABLE_USERS),
  SMARTCARD_USERS(Group.SMARTCARDS, Text.TABLE_SMARTCARD_USERS),
  SMARTCARD_CERTS(Group.SMARTCARDS, Text.TABLE_SMARTCARD_CERTS),
  KEY_ENCRYPTION (Group.SMARTCARDS, Text.TABLE_KEY_ENCRYPTION),
  KEEPASS_USERS  (Group.KEEPASS,    Text.TABLE_KEEPASS_USERS),
  PEER_CONFIG    (Group.KEEPASS,    Text.TABLE_PEER_CONFIG),
  CREDENTIALS    (Group.FIDO,       Text.TABLE_CREDENTIALS),
  DEVICES        (Group.DEVICES,    Text.TABLE_DEVICES),
  DEVICE_CERTS   (Group.DEVICES,    Text.TABLE_DEVICE_CERTS),
  ADMIN_SESSIONS (Group.SYSTEM,     Text.TABLE_ADMIN_SESSIONS);

  enum Group
  {
    USERS(Text.USERS, "users"), SMARTCARDS(Text.SMARTCARDS, "identification-card"), KEEPASS(Text.KEEPASS, "vault"), FIDO(Text.FIDO, "key"),
    DEVICES(Text.DEVICES, "device-mobile"), SYSTEM(Text.DATABASE_SYSTEM, "sliders-horizontal"), OTHER(Text.DATABASE_OTHER, "table");

    final Text   title;
    final String icon;

    Group(Text title, String icon)
    {
      this.title = title;
      this.icon  = icon;
    }
  }

  final Group  group;
  final Text   purpose;

  DatabaseTable(Group group, Text purpose)
  {
    this.group   = group;
    this.purpose = purpose;
  }

  /** Null if there is no entry for the table. */
  private static DatabaseTable of(String table)
  {
    for (DatabaseTable t : values()) if (t.name().equalsIgnoreCase(table)) return t;
    return null;
  }

  static Group groupOf(String table)
  {
    DatabaseTable t = of(table);
    return t == null ? Group.OTHER : t.group;
  }

  static String purposeOf(String table)
  {
    DatabaseTable t = of(table);
    return t == null ? "" : t.purpose.of();
  }

  /** Position on the page. */
  static int orderOf(String table)
  {
    DatabaseTable t = of(table);
    return t == null ? values().length : t.ordinal();
  }
}
