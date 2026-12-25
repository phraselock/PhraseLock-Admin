package plp.lib;

import com.ipoxo.plcore.lib.Log;

import java.sql.SQLException;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/** Peer configs in the database of plp-admin (peer.config.store=sqlite), without a Redis server. */
public class SqlitePeerConfigStore implements PeerConfigStore
{
  @Override
  public void writePeerConfig(String peer, String config)
  {
    try { db().writePeerConfig(peer, config); }
    catch (SQLException e) { Log.e("[PeerConfigStore] writePeerConfig: " + e.getMessage()); }
  }

  @Override
  public Set<String> readPeerConfig(String peer)
  {
    try
    {
      String config = db().readPeerConfig(peer);
      return config != null ? Set.of(config) : null;
    }
    catch (SQLException e) { Log.e("[PeerConfigStore] readPeerConfig: " + e.getMessage()); return null; }
  }

  @Override
  public Map<String, Set<String>> listPeerConfigs()
  {
    Map<String, Set<String>> result = new TreeMap<>();
    try { db().listPeerConfigs().forEach((peer, config) -> result.put(peer, Set.of(config))); }
    catch (SQLException e) { Log.e("[PeerConfigStore] listPeerConfigs: " + e.getMessage()); }
    return result;
  }

  @Override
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
