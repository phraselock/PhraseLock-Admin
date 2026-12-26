package plp.ui;

import org.json.JSONObject;
import plp.config.Paths;
import plp.lib.Found;
import plp.lib.PeerConfigStore;

import static j2html.TagCreator.*;

/** Devices (phones) known to the sync services, with their stored public key. */
public class KeePassDevicePage
{
  private static final String LIST = "device-list";

  /** Digits of a public key shown in the list. */
  private static final int KEY_SHOWN = 16;

  public static String render(Visitor visitor, Found<PeerConfigStore.Peer> peers, String search)
  {
    return Page.render(visitor, "KeePass Devices", Paths.KEEPASS_DEVICE,
      text("Public keys of the phones that synchronized with this service. " +
        "A phone signs every sync request with its device key; if the key stored here is outdated " +
        "(e.g. after reinstalling the app), the request is ignored. Delete the entry, " +
        "the service then requests the current key on the next sync. " +
        "The device ID is shown in the app under Setup."),
      null,
      div().withStyle("margin-top:16px;").with(
        Page.searchField(Paths.KEEPASS_DEVICE, Paths.PARAM_SEARCH, search, "Search device ID…", LIST)
      ),
      div().withClass("group").with(
        Page.results(LIST, peers, search, text("No devices yet."), peer -> div().withClass("row")
          .with(Page.rowStart("device-mobile", peer.peer(), span("Public key (x) " + keyOf(peer.config())).withClass("mono")))
          .with(
            form().withMethod("post").withAction(Paths.KEEPASS_DEVICE_DELETE).with(
              input().withType("hidden").withName("peer").withValue(peer.peer()),
              button("Delete").withType("submit").withClass("button small danger")
                .attr("data-confirm", "Delete the key of device " + peer.peer() + "?")
            )
          ))
      )
    );
  }

  /** Start of publ_x of the stored config. */
  private static String keyOf(String config)
  {
    try
    {
      String x = new JSONObject(config).optString("publ_x", "");
      return x.length() > KEY_SHOWN ? x.substring(0, KEY_SHOWN) + "…" : x;
    }
    catch (Exception e)
    {
      return "(unreadable)";
    }
  }
}
