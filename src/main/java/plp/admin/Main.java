package plp.admin;

import com.ipoxo.plcore.lib.Log;
import plp.config.AppConfig;
import plp.handler.MqttService;
import plp.lib.DBFactory;
import plp.processor.BESKeePass;
import plp.processor.BESPsono;

/*
  ./gradlew shadowJar

  Tests, in the project folder:

  ./gradlew test                             all tests
  ./gradlew test --tests plp.ui.ListTest     one class
  ./gradlew cleanTest test                   again, even if nothing has changed

  Report: build/reports/tests/test/index.html
 */

public class Main
{
  public static void main(String[] args) throws Exception
  {
    try
    {
      DBFactory.init(AppConfig.dbType(), AppConfig.dbFile(), AppConfig.webAuthnImport());
    }
    catch (IllegalStateException e)
    {
      Log.e("[Start] " + e.getMessage());
      System.exit(1);
    }

    MqttService mqtt = MqttService.getInstance();

    Runtime.getRuntime().addShutdownHook(new Thread(() ->
    {
      Log.i("[Shutdown] Stopping...");
      Application.stop();
      mqtt.disconnect();
      Log.i("[Shutdown] Done.");
    }, "shutdown"));

    if (AppConfig.isKeePassEnabled())
    {
      Log.i("[Start] Launching KeePass Support");
      BESKeePass.getInstance().initialize(mqtt);
    }

    if (AppConfig.isPsonoEnabled())
    {
      Log.i("[Start] Launching Psono Support");
      BESPsono.getInstance().initialize(mqtt);
    }

    mqtt.connect();

    Application.start();
  }
}
