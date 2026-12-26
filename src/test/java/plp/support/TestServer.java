package plp.support;

import plp.admin.Application;
import plp.config.AppConfig;
import plp.lib.DBFactory;

import java.io.IOException;

/** Starts plp-admin like plp.admin.Main, but without MQTT, KeePass and Psono. Runs in a process of its own, see PlpAdmin. */
public final class TestServer
{
  static final int EXIT_NOT_STARTED = 1;

  private TestServer() {}

  public static void main(String[] args) throws IOException
  {
    try
    {
      DBFactory.init(AppConfig.dbType(), AppConfig.dbFile(), AppConfig.webAuthnImport());
    }
    catch (IllegalStateException e)
    {
      System.out.println("[Start] " + e.getMessage());
      System.exit(EXIT_NOT_STARTED);
    }
    Application.start();

    // the input is closed when the tests end, however they end: no server is left running
    while (System.in.read() != -1) {}
    System.exit(0);
  }
}
