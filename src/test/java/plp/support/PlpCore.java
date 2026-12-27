package plp.support;

import com.sun.net.httpserver.HttpServer;
import io.jsonwebtoken.Jwts;
import plp.config.ConfigKeys;
import plp.config.Paths;

import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.interfaces.ECPublicKey;

/** Stands in for plp-core: every pairing is valid, except the one with the code INVALID_QRC. */
public final class PlpCore implements AutoCloseable
{
  public static final String INVALID_QRC = "invalid";

  private final HttpServer server;
  private final KeyPair    keys = TestCa.ecKeys();

  public PlpCore() throws Exception
  {
    server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
    server.createContext(Paths.CORE_LICENSE, exchange ->
    {
      String request = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
      byte[] answer  = (request.contains(INVALID_QRC) ? "{\"valid\":\"0\"}" : "{\"valid\":\"1\"}").getBytes(StandardCharsets.UTF_8);
      exchange.sendResponseHeaders(200, answer.length);
      exchange.getResponseBody().write(answer);
      exchange.close();
    });
    server.start();
  }

  /** Lines for application.properties, so that plp-admin asks this server. */
  public String[] settings()
  {
    ECPublicKey key = (ECPublicKey) keys.getPublic();
    return new String[]
    {
      PlpAdmin.setting(ConfigKeys.PL_CORE_URL, "http://127.0.0.1:" + server.getAddress().getPort()),
      PlpAdmin.setting(ConfigKeys.PL_CORE_JWT, Jwts.builder().subject("test").signWith(keys.getPrivate()).compact()),
      PlpAdmin.setting(ConfigKeys.PL_CORE_JWT_EC_PUB_X, String.format("%064x", key.getW().getAffineX())),
      PlpAdmin.setting(ConfigKeys.PL_CORE_JWT_EC_PUB_Y, String.format("%064x", key.getW().getAffineY()))
    };
  }

  @Override
  public void close()
  {
    server.stop(0);
  }
}
