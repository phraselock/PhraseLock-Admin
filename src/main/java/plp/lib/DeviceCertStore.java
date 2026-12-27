package plp.lib;

import com.ipoxo.plcore.lib.Log;

import java.sql.SQLException;
import java.util.Date;

/** Register of the certificates issued to phones and PCs for the MQTT broker. It holds no private keys. */
public class DeviceCertStore
{
  /** port: port of the broker, its CA has signed the certificate. notAfter: see add(). */
  public record Cert(String serialHex, String devId, String os, String port, String issuedAt, String notAfter) {}

  private static DeviceCertStore instance;

  public static synchronized DeviceCertStore getInstance()
  {
    if (instance == null) instance = new DeviceCertStore();
    return instance;
  }

  private DeviceCertStore() {}

  /** notAfter: when the broker stops accepting the certificate, at the latest the end of the CA. */
  public void add(String serialHex, String devId, String os, String port, Date notAfter)
  {
    try { db().addDeviceCert(serialHex, devId, os, port, notAfter); }
    catch (SQLException e) { Log.e("[DeviceCertStore] add: " + e.getMessage()); }
  }

  /** The first certificates whose device ID or serial number matches, the newest first. */
  public Found<Cert> search(String search)
  {
    try { return db().searchDeviceCerts(search, Found.LIST_LIMIT); }
    catch (SQLException e) { Log.e("[DeviceCertStore] search: " + e.getMessage()); return Found.none(); }
  }

  private static DB db()
  {
    return DBFactory.getInstance();
  }
}
