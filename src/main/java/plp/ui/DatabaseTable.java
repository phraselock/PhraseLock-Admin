package plp.ui;

/** What the tables are for, in the order of the page Database. A table without an entry here appears under "Other". */
enum DatabaseTable
{
  USERS          (Group.USERS,      "The persons. SmartCards, KeePass users and FIDO keys refer to them. webauthn_id is the user ID on their FIDO keys, reg_token an open registration code."),
  SMARTCARD_USERS(Group.SMARTCARDS, "The SmartCards with their Windows account."),
  SMARTCARD_CERTS(Group.SMARTCARDS, "Certificates of the SmartCards with their private keys. The revocation list is made from the rows with status revoked."),
  KEY_ENCRYPTION (Group.SMARTCARDS, "Encryption of the private keys in smartcard_certs: one row if a password is set. wrapped_key is encrypted with this password."),
  KEEPASS_USERS  (Group.KEEPASS,    "The users of the KeePass sync."),
  PEER_CONFIG    (Group.KEEPASS,    "Public keys of the phones for the KeePass sync."),
  CREDENTIALS    (Group.FIDO,       "The registered FIDO keys, public keys only."),
  DEVICE_CERTS   (Group.DEVICES,    "Certificates issued to phones and PCs for the MQTT broker, without private keys."),
  ADMIN_SESSIONS (Group.SYSTEM,     "Who is signed in to this admin console, with a FIDO key or, without user_id, with the admin token. id is a hash, it cannot be used to sign in.");

  enum Group
  {
    USERS("Users", "users"), SMARTCARDS("SmartCards", "identification-card"), KEEPASS("KeePass", "vault"), FIDO("FIDO", "key"),
    DEVICES("Devices", "device-mobile"), SYSTEM("System", "sliders-horizontal"), OTHER("Other", "table");

    final String title;
    final String icon;

    Group(String title, String icon)
    {
      this.title = title;
      this.icon  = icon;
    }
  }

  final Group  group;
  final String purpose;

  DatabaseTable(Group group, String purpose)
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
    return t == null ? "" : t.purpose;
  }

  /** Position on the page. */
  static int orderOf(String table)
  {
    DatabaseTable t = of(table);
    return t == null ? values().length : t.ordinal();
  }
}
