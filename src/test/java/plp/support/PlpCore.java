package plp.support;

import com.sun.net.httpserver.HttpServer;
import io.jsonwebtoken.Jwts;
import org.json.JSONObject;
import plp.config.ConfigKeys;
import plp.config.Paths;
import plp.service.RestX;

import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.security.KeyPair;
import java.security.interfaces.ECPublicKey;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.Map;

/** Stands in for plp-core: every pairing is valid, except the one with the code INVALID_QRC. */
public final class PlpCore implements AutoCloseable
{
  public static final String INVALID_QRC = "invalid";

  /** The licence number in the answer is this text and the code of the request; there is none for the code OLD_CORE_QRC. */
  public static final String LICENCE      = "4711-";
  public static final String OLD_CORE_QRC = "old-core";

  private final HttpServer server;
  private final KeyPair    keys = TestCa.ecKeys();

  /** For the tokens that are requested: another one than in settings(). */
  private final KeyPair    newKeys = TestCa.ecKeys();

  public PlpCore() throws Exception
  {
    server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
    server.createContext(Paths.CORE_LICENSE, exchange ->
    {
      String request = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
      String qrc     = new JSONObject(request).getString("qrc");
      JSONObject json = new JSONObject().put("valid", qrc.equals(INVALID_QRC) ? "0" : "1");
      if (!qrc.equals(OLD_CORE_QRC)) json.put("orf", LICENCE + qrc);
      byte[] answer  = json.toString().getBytes(StandardCharsets.UTF_8);
      exchange.sendResponseHeaders(200, answer.length);
      exchange.getResponseBody().write(answer);
      exchange.close();
    });
    server.createContext(Paths.CORE_REGISTER, exchange ->
    {
      byte[] answer = register(new JSONObject(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8)))
        .toString().getBytes(StandardCharsets.UTF_8);
      exchange.sendResponseHeaders(200, answer.length);
      exchange.getResponseBody().write(answer);
      exchange.close();
    });
    server.start();
  }

  /** The domain is taken for the address of plp-admin, a word without a colon for the reason of a refusal. */
  private JSONObject register(JSONObject request)
  {
    String domain = request.getString("domain");
    if (!domain.contains(":")) return new JSONObject().put("valid", "0").put("reason", domain);
    try
    {
      RestX.Response proof = new RestX("http://" + domain + Paths.CORE_CHALLENGE).get(Map.of());
      if (!request.getString("challenge").equals(new JSONObject(proof.body()).getString("challenge")))
        return new JSONObject().put("valid", "0").put("reason", "PROOF");
    }
    catch (Exception e) { return new JSONObject().put("valid", "0").put("reason", "PROOF"); }
    String jwt = Jwts.builder().header().add("org", request.getString("org")).add("kid", "k1").and().claim("licType", "CE").claim("maxCount", "3")
      .expiration(Date.from(Instant.parse("2046-01-02T12:00:00Z"))).signWith(newKeys.getPrivate()).compact();
    ECPublicKey key = (ECPublicKey) newKeys.getPublic();
    return new JSONObject().put("valid", "1").put("jwttoken", jwt)
      .put("pubx", String.format("%064x", key.getW().getAffineX())).put("puby", String.format("%064x", key.getW().getAffineY()));
  }

  /** Token that ends after this number of days. */
  public String jwt(int days)
  {
    return Jwts.builder().header().add("org", "Demo").add("kid", "k1").and().claim("licType", "CE").claim("maxCount", "3")
      .expiration(Date.from(Instant.now().plus(days, ChronoUnit.DAYS))).signWith(keys.getPrivate()).compact();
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
