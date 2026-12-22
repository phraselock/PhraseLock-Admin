package plp.ui;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static j2html.TagCreator.*;

/** Devices (phones) known to the sync services, with their stored public key. */
public class KeePassDevicePage
{
  public static String render(Map<String, Set<String>> peers)
  {
    return Page.render("KeePass Devices", "/admin/keepass-device",
      text("Public keys of the phones that synchronized with this service. " +
        "A phone signs every sync request with its device key; if the key stored here is outdated " +
        "(e.g. after reinstalling the app), the request is ignored. Delete the entry, " +
        "the service then requests the current key on the next sync. " +
        "The device ID is shown in the app under Setup."),
      "function filterDevices(){\n" +
      "  var q=document.getElementById('device-search').value.toLowerCase();\n" +
      "  document.querySelectorAll('#device-list .row').forEach(function(tr){\n" +
      "    tr.style.display=tr.dataset.peer.toLowerCase().includes(q)?'':'none';\n" +
      "  });\n" +
      "}\n",

      div().withStyle("margin-top:16px;").with(
        Page.searchField("device-search", "Search device ID…", "filterDevices()")
      ),
      div().withId("device-list").withClass("group").with(
        peers.isEmpty()
          ? p("No devices yet.").withClass("empty")
          : each(peers.entrySet(), entry -> div().withClass("row")
              .attr("data-peer", entry.getKey())
              .with(Page.rowStart("device-mobile", entry.getKey(),
                each(keysOf(entry.getValue()), key -> span("Public key (x) " + key).withClass("mono"))))
              .with(
                form().withMethod("post").withAction("/admin/keepass-device/delete").with(
                  input().withType("hidden").withName("peer").withValue(entry.getKey()),
                  button("Delete").withType("submit").withClass("button small danger")
                    .attr("onclick", "return confirm('Delete the key of device " + Page.esc(entry.getKey()) + "?')")
                )
              ))
      )
    );
  }

  /** Start of publ_x of each stored config (Redis may hold more than one). */
  private static List<String> keysOf(Set<String> configs)
  {
    List<String> keys = new ArrayList<>();
    if (configs == null)
    {
      return keys;
    }
    for (String config : configs)
    {
      try
      {
        String x = new JSONObject(config).optString("publ_x", "");
        keys.add(x.length() > 16 ? x.substring(0, 16) + "…" : x);
      }
      catch (Exception e)
      {
        keys.add("(unreadable)");
      }
    }
    return keys;
  }

  private static String esc(String s)
  {
    return s.replace("\\", "\\\\").replace("\"", "\\\"").replace("'", "\\'");
  }
}
