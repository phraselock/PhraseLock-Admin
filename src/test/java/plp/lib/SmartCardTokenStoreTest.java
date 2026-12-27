package plp.lib;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class SmartCardTokenStoreTest
{
  private static final int MINUTES = 15;

  private final SmartCardTokenStore store = new SmartCardTokenStore();

  @Test
  void newestTokenOfAUserReplacesTheOthers()
  {
    String anna  = store.create("anna", "01", MINUTES);
    String bert  = store.create("bert", "02", MINUTES);
    String newer = store.create("anna", "03", MINUTES);
    assertNotEquals(anna, newer);
    assertNull(store.resolve(anna));
    assertEquals(new SmartCardTokenStore.Entry("anna", "03"), store.resolve(newer));
    assertEquals(new SmartCardTokenStore.Entry("bert", "02"), store.resolve(bert));
  }

  @Test
  void expiredUsedAndUnknownTokensAreRefused()
  {
    assertNull(store.resolve(store.create("anna", "01", 0)));
    assertNull(store.resolve("unknown"));
    assertNull(store.resolve(""));
    String token = store.create("anna", "01", MINUTES);
    store.resolve(token);
    assertEquals("01", store.resolve(token).serialHex(), "it can be used again until markUsed()");
    store.markUsed(token);
    assertNull(store.resolve(token));
  }
}
