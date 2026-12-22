package plp.api;

import org.json.JSONObject;

import java.util.Set;

/** Masks secret fields of API requests and responses before they are written to the log. */
class PLPLogMask
{
  /** crt = PKCS#12 with the private key, pwd = its password, token = enrollment token (QR code). */
  private static final Set<String> SECRET_FIELDS = Set.of("crt", "pwd", "token");

  /** Returns a copy in which the values of the secret fields are masked. */
  static JSONObject maskFields(JSONObject json)
  {
    JSONObject out = new JSONObject();
    for (String key : json.keySet())
    {
      Object value = json.get(key);
      out.put(key, SECRET_FIELDS.contains(key) ? mask(String.valueOf(value)) : value);
    }
    return out;
  }

  /** Keeps only the length, so the log still shows whether a value was there. */
  static String mask(String value)
  {
    return value.isEmpty() ? "" : "*** (" + value.length() + " chars)";
  }
}
