package plp.service;

import com.ipoxo.plcore.lib.Log;
import io.javalin.http.HttpStatus;
import org.json.JSONObject;
import plp.config.AppConfig;
import plp.config.Paths;
import plp.ui.ErrorCode;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.Base64;
import java.util.HexFormat;
import java.util.Map;

/**
 * The licence token of this server (pl.core.jwt) and the request for it. plp-core issues it only to the server of the
 * domain: while the request is running, it asks this domain for the challenge that is in the request.
 */
public final class CoreLicence
{
  /** Content of a token. maxCount: 0 without a limit. keyId: the key of plp-core that has signed it. until: null if it does not expire. */
  public record Info(String organisation, String type, int maxCount, String keyId, LocalDate until)
  {
    /** Soon there will be no certificates for the devices any more. */
    public boolean isEnding() { return until != null && until.isBefore(LocalDate.now().plusDays(WARNING_DAYS)); }
  }

  /** The token as plp-core sends it, x and y: public key of plp-core that belongs to it. */
  public record Token(String jwt, String x, String y) {}

  /** Answer to a request: either the token or the error. */
  public record Result(Token token, ErrorCode error) {}

  /** Field in the request and in the answer to plp-core. */
  public static final String CHALLENGE = "challenge";

  private static final int WARNING_DAYS    = 60;
  private static final int CHALLENGE_BYTES = 32;

  /** Null if no request is running. */
  private static volatile String challenge;

  private CoreLicence() {}

  public static String challenge() { return challenge; }

  /** Null if there is no token, or none that plp-core has signed and that is still valid. */
  public static Info current()
  {
    return info(new Token(AppConfig.plCoreJwt(), AppConfig.plCorePublicKeyX(), AppConfig.plCorePublicKeyY()));
  }

  public static Info info(Token token)
  {
    if (!isValid(token)) return null;
    String[]   parts   = token.jwt().split("\\.");
    JSONObject header  = decode(parts[0]);
    JSONObject payload = decode(parts[1]);
    long       until   = payload.optLong("exp");
    return new Info(header.optString("org"), payload.optString("licType"), payload.optInt("maxCount"), header.optString("kid"),
      until == 0 ? null : LocalDate.ofInstant(Instant.ofEpochSecond(until), ZoneId.systemDefault()));
  }

  /** Gets a token from plp-core. It is only shown: the administrator enters it in application.properties. */
  public static synchronized Result request(String organisation, String email, String domain)
  {
    byte[] random = new byte[CHALLENGE_BYTES];
    new SecureRandom().nextBytes(random);
    challenge = HexFormat.of().formatHex(random);
    try
    {
      JSONObject request = new JSONObject().put("org", organisation).put("email", email).put("domain", domain).put(CHALLENGE, challenge);
      RestX.Response response = new RestX(AppConfig.plCoreUrl() + Paths.CORE_REGISTER).post(request.toString(), Map.of());
      if (response.status() != HttpStatus.OK.getCode())
      {
        Log.e("[CoreLicence] plp-core: status " + response.status());
        return new Result(null, ErrorCode.LICENCE_NO_ANSWER);
      }

      JSONObject answer = new JSONObject(response.body());
      String     jwt    = answer.optString("jwttoken");
      if (jwt.isEmpty())
      {
        Log.i("[CoreLicence] No token, reason: " + answer.optString("reason"));
        return new Result(null, ErrorCode.ofLicence(answer.optString("reason")));
      }
      // plp-core sends the key since it can have a different one per organisation
      Token token = new Token(jwt, answer.optString("pubx", AppConfig.plCorePublicKeyX()), answer.optString("puby", AppConfig.plCorePublicKeyY()));
      if (!isValid(token))
      {
        Log.e("[CoreLicence] The token does not match the public key");
        return new Result(null, ErrorCode.LICENCE_NO_ANSWER);
      }
      Log.i("[CoreLicence] Token received for " + domain);
      return new Result(token, null);
    }
    catch (Exception e)
    {
      Log.e("[CoreLicence] " + e);
      return new Result(null, ErrorCode.LICENCE_NO_ANSWER);
    }
    finally
    {
      challenge = null;
    }
  }

  // ── Helpers ───────────────────────────────────────────────────────────────

  private static boolean isValid(Token token)
  {
    try
    {
      JwtService service = new JwtService(token.jwt());
      service.setPublicKey(AppConfig.plCorePublicKey(token.x(), token.y()));
      return service.isValid();
    }
    catch (RuntimeException e) { return false; }   // no public key configured
  }

  private static JSONObject decode(String part)
  {
    return new JSONObject(new String(Base64.getUrlDecoder().decode(part), StandardCharsets.UTF_8));
  }
}
