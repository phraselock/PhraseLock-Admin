package plp.ui;

import org.json.JSONObject;
import plp.config.Paths;
import plp.lib.Found;
import plp.lib.PeerConfigStore;

import static j2html.TagCreator.*;
import static plp.ui.Text.*;

/** Devices (phones) known to the sync services, with their stored public key. */
public class KeePassDevicePage
{
  private static final String LIST = "device-list";

  /** Digits of a public key shown in the list. */
  private static final int KEY_SHOWN = 16;

  public static String render(Visitor visitor, Found<PeerConfigStore.Peer> peers, String search)
  {
    return Page.render(visitor, KEEPASS_DEVICES.of(), Paths.KEEPASS_DEVICE,
      text(DEVICES_EXPLAIN.of()),
      null,
      div().withStyle("margin-top:16px;").with(
        Page.searchField(Paths.KEEPASS_DEVICE, Paths.PARAM_SEARCH, search, DEVICES_SEARCH.of(), LIST)
      ),
      div().withClass("group").with(
        Page.results(LIST, peers, search, text(DEVICES_NONE.of()), peer -> div().withClass("row")
          .with(Page.rowStart("device-mobile", peer.peer(), span(DEVICE_KEY.of(keyOf(peer.config()))).withClass("mono")))
          .with(
            form().withMethod("post").withAction(Paths.KEEPASS_DEVICE_DELETE).with(
              input().withType("hidden").withName("peer").withValue(peer.peer()),
              button(DELETE.of()).withType("submit").withClass("button small danger")
                .attr("data-confirm", DEVICE_DELETE_QUESTION.of(peer.peer()))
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
      return DEVICE_KEY_UNREADABLE.of();
    }
  }
}
