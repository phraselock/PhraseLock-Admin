package plp.support;

import org.json.JSONObject;
import plp.config.Paths;

import java.io.IOException;
import java.net.CookieManager;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpHeaders;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

/** Sends requests like a browser with cookies of its own. Redirects are not followed, so that the tests can check them. */
public final class Browser
{
  private static final Duration TIMEOUT = Duration.ofSeconds(30);

  static
  {
    System.setProperty("jdk.httpclient.allowRestrictedHeaders", "host");   // see host()
  }

  /** location: target of a redirect, otherwise empty. */
  public record Response(int status, byte[] bytes, String location, HttpHeaders headers)
  {
    public String body()
    {
      return new String(bytes, StandardCharsets.UTF_8);
    }

    public String header(String name)
    {
      return headers.firstValue(name).orElse("");
    }
  }

  private final int        port;
  private final HttpClient client;
  private       String     host = "127.0.0.1";

  Browser(int port)
  {
    this.port = port;
    client = HttpClient.newBuilder().version(HttpClient.Version.HTTP_1_1).connectTimeout(TIMEOUT)
      .followRedirects(HttpClient.Redirect.NEVER).cookieHandler(new CookieManager()).build();
  }

  /** The name in the address of the pages. It does not have to exist, the requests always go to this computer. */
  public Browser host(String name)
  {
    host = name;
    return this;
  }

  /** For example http://127.0.0.1:7070 */
  public String origin()
  {
    return "http://" + host + ":" + port;
  }

  /** headers: name, value, name, value ... */
  public Response get(String path, String... headers)
  {
    HttpRequest.Builder request = request(path).GET();
    if (headers.length > 0) request.headers(headers);
    return send(request);
  }

  /** Sends a form. fields: name, value, name, value ... */
  public Response post(String path, Object... fields)
  {
    return send(request(path).header("Content-Type", "application/x-www-form-urlencoded")
      .POST(HttpRequest.BodyPublishers.ofString(encode(fields))));
  }

  /** The same through the web server, without a client certificate. */
  public Response postFromInternet(String path, Object... fields)
  {
    return send(request(path).header("Content-Type", "application/x-www-form-urlencoded").header("X-Forwarded-For", "192.0.2.1")
      .POST(HttpRequest.BodyPublishers.ofString(encode(fields))));
  }

  public Response postJson(String path, JSONObject json)
  {
    return send(request(path).header("Content-Type", "application/json").POST(HttpRequest.BodyPublishers.ofString(json.toString())));
  }

  /** Signs in with the token. */
  public Response signIn(String token)
  {
    return post(Paths.LOGIN, Paths.PARAM_TOKEN, token);
  }

  /** The pages of the admin UI are open to this browser. */
  public boolean isSignedIn()
  {
    Response r = get(Paths.USER);
    return r.status() == 200 && r.body().contains("id=\"user-list\"");
  }

  /** Address of a page with parameters: name, value, name, value ... */
  public static String address(String path, Object... params)
  {
    return path + "?" + encode(params);
  }

  private static String encode(Object... pairs)
  {
    List<String> result = new ArrayList<>();
    for (int i = 0; i < pairs.length; i += 2)
      result.add(pairs[i] + "=" + URLEncoder.encode(String.valueOf(pairs[i + 1]), StandardCharsets.UTF_8));
    return String.join("&", result);
  }

  private HttpRequest.Builder request(String path)
  {
    return HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path)).timeout(TIMEOUT).header("Host", host + ":" + port);
  }

  private Response send(HttpRequest.Builder request)
  {
    try
    {
      HttpResponse<byte[]> r = client.send(request.build(), HttpResponse.BodyHandlers.ofByteArray());
      return new Response(r.statusCode(), r.body(), r.headers().firstValue("Location").orElse(""), r.headers());
    }
    catch (IOException e) { throw new IllegalStateException(e); }
    catch (InterruptedException e)
    {
      Thread.currentThread().interrupt();
      throw new IllegalStateException(e);
    }
  }
}
