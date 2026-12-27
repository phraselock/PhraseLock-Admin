package plp.lib;

import com.ipoxo.plcore.lib.Log;

import java.sql.SQLException;
import java.util.Set;

/** Public keys of the phones for the KeePass sync, one per peer (device GUID). */
public class PeerConfigStore
{
  private static PeerConfigStore instance;

  public static synchronized PeerConfigStore getInstance()
  {
    if (instance == null) instance = new PeerConfigStore();
    return instance;
  }

  /** peer: device GUID. config: JSON with its public key. name: of the device in DeviceStore, empty if there is none. */
  public record Peer(String peer, String config, String name) {}

  private PeerConfigStore() {}

  public void writePeerConfig(String peer, String config)
  {
    try { db().writePeerConfig(peer, config); }
    catch (SQLException e) { Log.e("[PeerConfigStore] writePeerConfig: " + e.getMessage()); }
  }

  public Set<String> readPeerConfig(String peer)
  {
    try
    {
      String config = db().readPeerConfig(peer);
      return config != null ? Set.of(config) : null;
    }
    catch (SQLException e) { Log.e("[PeerConfigStore] readPeerConfig: " + e.getMessage()); return null; }
  }

  /** The first peers that match, sorted by peer. */
  public Found<Peer> search(String search)
  {
    try { return db().searchPeerConfigs(search, Found.LIST_LIMIT); }
    catch (SQLException e) { Log.e("[PeerConfigStore] search: " + e.getMessage()); return Found.none(); }
  }

  /** Removes the peer; the service requests its key again on the next sync. */
  public void deletePeerConfig(String peer)
  {
    try { db().deletePeerConfig(peer); }
    catch (SQLException e) { Log.e("[PeerConfigStore] deletePeerConfig: " + e.getMessage()); }
  }

  private static DB db()
  {
    return DBFactory.getInstance();
  }
}
