package plp.lib;

import com.ipoxo.plcore.lib.Log;

import java.sql.SQLException;
import java.util.Date;
import java.util.List;

/** Register of the certificates issued to phones and PCs for the MQTT broker. It holds no private keys. */
public class DeviceCertStore
{
  /** port: port of the broker, its CA has signed the certificate. notAfter: see add(). stored: it can be delivered again. */
  public record Cert(String serialHex, String port, String issuedAt, String notAfter, boolean stored) {}

  /** Certificate that can be delivered again. */
  public record Stored(String serialHex, String certPem) {}

  /** Certificate of a blocked device. since: when it was blocked. */
  public record Revoked(String serialHex, String since) {}

  private static DeviceCertStore instance;

  public static synchronized DeviceCertStore getInstance()
  {
    if (instance == null) instance = new DeviceCertStore();
    return instance;
  }

  private DeviceCertStore() {}

  /**
   * A new device is added to DeviceStore. notAfter: when the broker stops accepting the certificate, at the latest the end of the CA.
   * certPem: null if the certificate cannot be delivered again, because plp-admin created its private key and does not keep it.
   */
  public void add(String serialHex, String devId, String os, String port, Date notAfter, String certPem)
  {
    try { db().addDeviceCert(serialHex, devId, os, port, notAfter, certPem); }
    catch (SQLException e) { Log.e("[DeviceCertStore] add: " + e.getMessage()); }
  }

  /** The certificates of a device that can be delivered again, the newest first. */
  public List<Stored> stored(String devId, String port)
  {
    try { return db().storedDeviceCerts(devId, port); }
    catch (SQLException e) { Log.e("[DeviceCertStore] stored: " + e.getMessage()); return List.of(); }
  }

  /** After a certificate was delivered again. */
  public void update(String serialHex, String os, Date notAfter)
  {
    try { db().updateDeviceCert(serialHex, os, notAfter); }
    catch (SQLException e) { Log.e("[DeviceCertStore] update: " + e.getMessage()); }
  }

  /** The device gets a new certificate with its next request. Returns false if that is the case already. */
  public boolean renew(int deviceId)
  {
    try { return db().renewDeviceCerts(deviceId); }
    catch (SQLException e) { Log.e("[DeviceCertStore] renew: " + e.getMessage()); return false; }
  }

  /** Only from the list, the broker still accepts the certificate. Returns false if it does not exist, is the newest one or the device is blocked. */
  public boolean delete(int deviceId, String serialHex)
  {
    try { return db().deleteDeviceCert(deviceId, serialHex); }
    catch (SQLException e) { Log.e("[DeviceCertStore] delete: " + e.getMessage()); return false; }
  }

  /** All certificates of a device, the newest first. */
  public List<Cert> ofDevice(int deviceId)
  {
    try { return db().deviceCerts(deviceId); }
    catch (SQLException e) { Log.e("[DeviceCertStore] ofDevice: " + e.getMessage()); return List.of(); }
  }

  /** Those of the blocked devices, for RevocationList. An error is passed on: an empty list would let the devices in again. */
  public List<Revoked> revoked(String port) throws SQLException
  {
    return db().revokedDeviceCerts(port);
  }

  private static DB db()
  {
    return DBFactory.getInstance();
  }
}
