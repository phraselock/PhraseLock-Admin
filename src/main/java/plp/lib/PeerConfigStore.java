package plp.lib;

import com.ipoxo.plcore.lib.Log;

import java.sql.SQLException;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/** Public keys of the phones for the KeePass sync, one per peer (device GUID). */
public class PeerConfigStore
{
  private static PeerConfigStore instance;

  public static synchronized PeerConfigStore getInstance()
  {
    if (instance == null) instance = new PeerConfigStore();
    return instance;
  }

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

  /** All stored peers with their configs, sorted by peer. */
  public Map<String, Set<String>> listPeerConfigs()
  {
    Map<String, Set<String>> result = new TreeMap<>();
    try { db().listPeerConfigs().forEach((peer, config) -> result.put(peer, Set.of(config))); }
    catch (SQLException e) { Log.e("[PeerConfigStore] listPeerConfigs: " + e.getMessage()); }
    return result;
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
