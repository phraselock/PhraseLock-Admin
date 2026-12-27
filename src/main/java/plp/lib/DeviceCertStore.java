package plp.lib;

import com.ipoxo.plcore.lib.Log;

import java.sql.SQLException;
import java.util.Date;
import java.util.List;

/** Register of the certificates issued to phones and PCs for the MQTT broker. It holds no private keys. */
public class DeviceCertStore
{
  /** port: port of the broker, its CA has signed the certificate. notAfter: see add(). */
  public record Cert(String serialHex, String port, String issuedAt, String notAfter) {}

  /** Certificate of a blocked device. since: when it was blocked. */
  public record Revoked(String serialHex, String since) {}

  private static DeviceCertStore instance;

  public static synchronized DeviceCertStore getInstance()
  {
    if (instance == null) instance = new DeviceCertStore();
    return instance;
  }

  private DeviceCertStore() {}

  /** A new device is added to DeviceStore. notAfter: when the broker stops accepting the certificate, at the latest the end of the CA. */
  public void add(String serialHex, String devId, String os, String port, Date notAfter)
  {
    try { db().addDeviceCert(serialHex, devId, os, port, notAfter); }
    catch (SQLException e) { Log.e("[DeviceCertStore] add: " + e.getMessage()); }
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
