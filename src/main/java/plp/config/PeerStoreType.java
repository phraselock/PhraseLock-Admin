package plp.config;

/** Where the public keys of the phones are stored (peer.config.store). */
public enum PeerStoreType
{
  SQLITE("sqlite"),
  REDIS("redis");

  public final String value;

  PeerStoreType(String value)
  {
    this.value = value;
  }

  /** null if the value is unknown. */
  public static PeerStoreType of(String value)
  {
    for (PeerStoreType t : values()) if (t.value.equalsIgnoreCase(value.trim())) return t;
    return null;
  }
}
