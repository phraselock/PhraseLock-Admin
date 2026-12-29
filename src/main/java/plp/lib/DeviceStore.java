package plp.lib;

import com.ipoxo.plcore.lib.Log;

import java.sql.SQLException;

/** The phones and PCs that have a certificate for the MQTT broker. They are created by DeviceCertStore with their first certificate. */
public class DeviceStore
{
  /**
   * devId: sent by the device, unique. name: given by the administrator, can be empty. os: see DeviceOs.
   * blockedAt: null if it is not blocked. licenceNumber: from plp-core, empty for phones and if it is not known yet.
   * certs: number of its certificates.
   */
  public record Device(int id, String devId, String name, String os, String createdAt, String updatedAt, String blockedAt,
                       String licenceNumber, int certs)
  {
    public boolean isBlocked()
    {
      return blockedAt != null;
    }
  }

  private static DeviceStore instance;

  public static synchronized DeviceStore getInstance()
  {
    if (instance == null) instance = new DeviceStore();
    return instance;
  }

  private DeviceStore() {}

  /** The first devices whose name, device ID, licence number or one of the serial numbers matches; those with a name first. */
  public Found<Device> search(String search)
  {
    try { return db().searchDevices(search, Found.LIST_LIMIT); }
    catch (SQLException e) { Log.e("[DeviceStore] search: " + e.getMessage()); return Found.none(); }
  }

  /** Null if there is no such device. */
  public Device findById(int id)
  {
    try { return db().findDevice(id); }
    catch (SQLException e) { Log.e("[DeviceStore] findById: " + e.getMessage()); return null; }
  }

  /** An empty name removes the name. Returns true if the device exists. */
  public boolean rename(int id, String name)
  {
    try { return db().renameDevice(id, name); }
    catch (SQLException e) { Log.e("[DeviceStore] rename: " + e.getMessage()); return false; }
  }

  /** The licence of a PC, after a certificate was delivered. */
  public void setLicenceNumber(String devId, String licenceNumber)
  {
    try { db().setDeviceLicenceNumber(devId, licenceNumber); }
    catch (SQLException e) { Log.e("[DeviceStore] setLicenceNumber: " + e.getMessage()); }
  }

  /** Returns false if there is no such device or it already is in this state. */
  public boolean setBlocked(int id, boolean blocked)
  {
    try { return db().setDeviceBlocked(id, blocked); }
    catch (SQLException e) { Log.e("[DeviceStore] setBlocked: " + e.getMessage()); return false; }
  }

  /** A blocked device gets no certificate. True as well if that cannot be found out. */
  public boolean isBlocked(String devId)
  {
    try { return db().isDeviceBlocked(devId); }
    catch (SQLException e) { Log.e("[DeviceStore] isBlocked: " + e.getMessage()); return true; }
  }

  private static DB db()
  {
    return DBFactory.getInstance();
  }
}
