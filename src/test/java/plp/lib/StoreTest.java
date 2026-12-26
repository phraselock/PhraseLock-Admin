package plp.lib;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import plp.config.DbType;

import java.nio.file.Path;
import java.util.Date;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** Stores that the phones use and no page of the admin UI. Runs without a server. */
class StoreTest
{
  private static final String SERIAL  = "0a0b";
  private static final int    TTL_MIN = 5;

  @TempDir
  static Path directory;

  @BeforeAll
  static void open() throws Exception
  {
    DBFactory.init(DbType.SQLITE.value, directory.resolve("test.db").toString(), "");
    SmartCardUserStore.getInstance().upsert(0, "Anna", "anna", "anna@example.com", "example.com");
    SmartCardCertStore.getInstance().add(SERIAL, "anna", "anna@example.com", new Date(), "key", "cert", "guid");
  }

  @Test
  void token()
  {
    SmartCardTokenStore store = SmartCardTokenStore.getInstance();
    String first  = store.create("anna", SERIAL, TTL_MIN);
    String second = store.create("anna", SERIAL, TTL_MIN);
    assertNull(store.resolve(first), "the newer token replaces it");
    assertEquals(new SmartCardTokenStore.Entry("anna", SERIAL), store.resolve(second));
    store.markUsed(second);
    assertNull(store.resolve(second), "used");
    assertNull(store.resolve(store.create("anna", SERIAL, -1)), "expired");
  }

  @Test
  void peerConfig()
  {
    PeerConfigStore store = PeerConfigStore.getInstance();
    store.writePeerConfig("dev-1", "x1");
    store.writePeerConfig("dev-1", "x2");
    assertEquals(Set.of("x2"), store.readPeerConfig("dev-1"));
    assertNull(store.readPeerConfig("dev-2"));
    assertEquals(List.of("dev-1"), store.search("").entries().stream().map(PeerConfigStore.Peer::peer).toList());
    store.deletePeerConfig("dev-1");
    assertNull(store.readPeerConfig("dev-1"));
  }
}
