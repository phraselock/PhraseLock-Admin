package plp.ui;

import j2html.tags.DomContent;
import plp.config.ConfigKeys;
import plp.config.Paths;
import plp.lib.DeviceCertStore;
import plp.lib.DeviceOs;
import plp.lib.DeviceStore;
import plp.lib.Found;

import java.util.List;

import static j2html.TagCreator.*;
import static plp.ui.Text.*;

/** The phones and PCs, their names and their certificates for the MQTT broker. */
public class DevicePage
{
  private static final String LIST = "device-list";

  /** Characters of a device ID shown in the list; the ID of a PC has 64. */
  private static final int ID_SHOWN = 16;

  /** Mosquitto also disconnects the devices that are connected only when it restarts. */
  private static final String RESTART_COMMAND = "sudo systemctl restart mosquitto";

  /** selected: null if no device is open. certs: its certificates. crl: there is a revocation list for the broker.
   * restart: plp-admin can restart the broker. restarted: it has just done so. */
  public static String render(Visitor visitor, Found<DeviceStore.Device> devices, String search, DeviceStore.Device selected,
                              List<DeviceCertStore.Cert> certs, boolean crl, boolean restart, boolean restarted, ErrorCode error)
  {
    return Page.render(visitor, DEVICES.of(), Paths.DEVICE,
      text(DEVICES_EXPLAIN.of()), null,
      Page.errorNote(error),
      restarted ? div(Icon.of("check"), span(BROKER_RESTARTED.of())).withClass("note ok") : text(""),

      div().withClass("split").with(
        div(
          Page.searchField(Paths.DEVICE, Paths.PARAM_SEARCH, search, DEVICES_SEARCH.of(), LIST, Page.hiddenSelect(selected != null ? selected.id() : 0)),
          div().withClass("group").with(
            Page.results(LIST, devices, search, text(DEVICES_NONE.of()), d ->
              Page.linkRow(Paths.select(Paths.DEVICE, d.id(), search), icon(d), title(d),
                  (d.isBlocked() ? DEVICE_BLOCKED.of() + " · " : "") + osOf(d) + " · " + (d.certs() == 1 ? DEVICE_CERT.of() : DEVICE_CERTS.of(d.certs())),
                  d.licenceNumber().isEmpty() ? "" : DEVICE_LICENCE.of() + " " + d.licenceNumber())
                .withClass(selected != null && selected.id() == d.id() ? "row selected" : "row")))
        ),

        selected == null ? div(p(DEVICE_SELECT.of()).withClass("explain")) : div(
          Page.groupTitle(DEVICE_EDIT.of()),
          form().withMethod("post").withAction(Paths.DEVICE_SAVE).withClass("group pad").with(
            Page.hidden("id", String.valueOf(selected.id())),
            div().withClass("fields").with(
              Page.field("name", NAME.of(), selected.name(), DEVICE_NAME_EXAMPLE.of(), false),
              div().withClass("wide").with(Page.field("dev-id", DEVICE_ID.of(), selected.devId(), "", true)),
              iff(!isPhone(selected), div().withClass("wide").with(
                Page.field("licence-number", DEVICE_LICENCE.of(), selected.licenceNumber(), DEVICE_LICENCE_UNKNOWN.of(), true)))
            ),
            div().withClass("actions").with(
              button(SAVE.of()).withType("submit").withClass("button main"),
              span(osOf(selected) + " · " + DEVICE_REGISTERED.of(selected.createdAt()) + " · " + UPDATED_AT.of(selected.updatedAt())).withClass("muted"))
          ),
          Page.groupTitle(DEVICE_ACCESS.of()),
          access(selected, crl, restart),
          Page.groupTitle(CERTIFICATES.of()),
          iff(!selected.isBlocked(), renewal(selected, certs)),
          div().withId("certificate-list").withClass("group").with(each(certs, c -> CertificatePage.deviceRow(c, selected, c == certs.get(0))))
        )
      )
    );
  }

  /** Whether the device is blocked, and the button to change that. */
  private static DomContent access(DeviceStore.Device d, boolean crl, boolean restart)
  {
    return div().withId("access").withClass("group").with(
      div().withClass("row certificate").with(Page.rowStart(d.isBlocked() ? "prohibit" : "check", (d.isBlocked() ? DEVICE_BLOCKED : DEVICE_ALLOWED).of(),
        span(d.isBlocked() ? DEVICE_BLOCKED_AT.of(d.blockedAt()) : DEVICE_BLOCK_EXPLAIN.of()),
        crl && restart ? text("")
          : crl ? each(span(DEVICE_RESTART.of()), span(RESTART_COMMAND).withClass("mono"))
          : span(DEVICE_NO_CRL.of(ConfigKeys.MQTT_CRL_FILE, ConfigKeys.MQTT_PROPERTIES))))
        .with(span().withClass("actions").with(form().withMethod("post").withAction(d.isBlocked() ? Paths.DEVICE_UNBLOCK : Paths.DEVICE_BLOCK).with(
          Page.hidden("id", String.valueOf(d.id())),
          d.isBlocked() ? button(DEVICE_UNBLOCK.of()).withType("submit").withClass("button small")
            : button(DEVICE_BLOCK.of()).withType("submit").withClass("button small danger")
                .attr("data-confirm", DEVICE_BLOCK_QUESTION.of(title(d)))))),
      crl && restart ? brokerRow(d) : text(""));
  }

  /** The button that restarts the broker. */
  private static DomContent brokerRow(DeviceStore.Device d)
  {
    return div().withId("broker").withClass("row certificate").with(Page.rowStart("cloud", BROKER.of(), span(BROKER_RESTART_EXPLAIN.of())))
      .with(span().withClass("actions").with(form().withMethod("post").withAction(Paths.BROKER_RESTART).with(
        Page.hidden("id", String.valueOf(d.id())),
        button(BROKER_RESTART.of()).withType("submit").withClass("button small").attr("data-confirm", BROKER_RESTART_QUESTION.of()))));
  }

  /** Which certificate the device gets at its next request, and the button for a new one. */
  private static DomContent renewal(DeviceStore.Device d, List<DeviceCertStore.Cert> certs)
  {
    boolean stored = certs.stream().anyMatch(DeviceCertStore.Cert::stored);
    return div().withId("renewal").withClass("group").with(
      div().withClass("row certificate").with(Page.rowStart("certificate", DEVICE_NEXT_REQUEST.of(), span((stored ? DEVICE_CERT_AGAIN : DEVICE_CERT_NEW).of())))
        .with(iff(stored, span().withClass("actions").with(form().withMethod("post").withAction(Paths.DEVICE_RENEW).with(
          Page.hidden("id", String.valueOf(d.id())),
          button(DEVICE_RENEW.of()).withType("submit").withClass("button small"))))));
  }

  /** The name, or the start of the device ID. */
  private static String title(DeviceStore.Device d)
  {
    if (!d.name().isEmpty()) return d.name();
    return d.devId().length() > ID_SHOWN ? d.devId().substring(0, ID_SHOWN) + "…" : d.devId();
  }

  private static String icon(DeviceStore.Device d)
  {
    if (d.isBlocked()) return "prohibit";
    return isPhone(d) ? "device-mobile" : "laptop";
  }

  private static boolean isPhone(DeviceStore.Device d)
  {
    DeviceOs os = DeviceOs.of(d.os());
    return os == null || os.phone;
  }

  private static String osOf(DeviceStore.Device d)
  {
    DeviceOs os = DeviceOs.of(d.os());
    return os == null ? d.os() : os.label;
  }
}
