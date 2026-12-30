package plp.config;

import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;

/** Addresses of all pages and endpoints. */
public final class Paths
{
  // ── Pages ─────────────────────────────────────────────────────────────────────

  public static final String ADMIN              = "/admin";
  public static final String CONFIG             = ADMIN + "/config";
  public static final String USER               = ADMIN + "/user";
  public static final String SMARTCARD          = ADMIN + "/smartcard-user";
  public static final String KEEPASS            = ADMIN + "/keepass-user";
  public static final String FIDO               = ADMIN + "/fido";
  public static final String AUTHORITY          = ADMIN + "/authority";
  public static final String CERTIFICATE        = ADMIN + "/certificate";
  public static final String KEY_ENCRYPTION     = SMARTCARD + "/encryption";
  public static final String DEVICE             = ADMIN + "/device";
  public static final String KEEPASS_DEVICE     = ADMIN + "/keepass-device";
  public static final String DATABASE           = ADMIN + "/database";
  public static final String APPLICATION_CONFIG = ADMIN + "/appconfig";
  public static final String MQTT_CONFIG        = ADMIN + "/mqttconfig";
  public static final String SMARTCARD_CONFIG   = ADMIN + "/smartcardconfig";
  public static final String KEEPASS_CONFIG     = ADMIN + "/keepass";
  public static final String LICENCE            = ADMIN + "/licence";
  public static final String SETUP              = ADMIN + "/setup";
  public static final String IMG                = ADMIN + "/img";
  public static final String CSS                = ADMIN + "/css";
  public static final String JS                 = ADMIN + "/js";

  // ── Actions of the pages ──────────────────────────────────────────────────────

  public static final String USER_SAVE                = USER + "/save";
  public static final String USER_ARCHIVE             = USER + "/archive";
  public static final String USER_RESTORE             = USER + "/restore";
  public static final String USER_DELETE              = USER + "/delete";
  public static final String USER_ADMIN               = USER + "/admin";
  public static final String USER_CREATE              = USER + "/create";
  public static final String USER_ASSIGN              = USER + "/assign";
  public static final String USER_UNASSIGN            = USER + "/unassign";
  public static final String SMARTCARD_SAVE           = SMARTCARD + "/save";
  public static final String SMARTCARD_DELETE         = SMARTCARD + "/delete";
  public static final String SMARTCARD_QR             = SMARTCARD + "/qr.json";
  public static final String SMARTCARD_CERT_ISSUE     = SMARTCARD + "/cert/issue";
  public static final String SMARTCARD_CERT_P12       = SMARTCARD + "/cert/p12";
  public static final String SMARTCARD_CERT_REVOKE    = SMARTCARD + "/cert/revoke";
  public static final String SMARTCARD_CERT_REINSTATE = SMARTCARD + "/cert/reinstate";
  public static final String SMARTCARD_CERT_DELETE    = SMARTCARD + "/cert/delete";
  public static final String KEEPASS_SAVE             = KEEPASS + "/save";
  public static final String KEEPASS_DELETE           = KEEPASS + "/delete";
  public static final String KEEPASS_QR               = KEEPASS + "/qr.png";
  public static final String DEVICE_SAVE              = DEVICE + "/save";
  public static final String DEVICE_BLOCK             = DEVICE + "/block";
  public static final String DEVICE_UNBLOCK           = DEVICE + "/unblock";
  public static final String DEVICE_RENEW             = DEVICE + "/renew";
  public static final String BROKER_RESTART           = DEVICE + "/restart-broker";
  public static final String DEVICE_CERT_DELETE       = DEVICE + "/certificate/delete";
  public static final String KEEPASS_DEVICE_DELETE    = KEEPASS_DEVICE + "/delete";
  public static final String AUTHORITY_KEY            = AUTHORITY + "/key";
  public static final String AUTHORITY_KEY_FORGET     = AUTHORITY + "/key/forget";
  public static final String KEY_ENCRYPTION_SET       = KEY_ENCRYPTION + "/set";
  public static final String KEY_ENCRYPTION_UNLOCK    = KEY_ENCRYPTION + "/unlock";
  public static final String KEY_ENCRYPTION_FORGET    = KEY_ENCRYPTION + "/forget";
  public static final String KEY_ENCRYPTION_CHANGE    = KEY_ENCRYPTION + "/change";
  public static final String KEY_ENCRYPTION_RESET     = KEY_ENCRYPTION + "/reset";
  public static final String LICENCE_REQUEST          = LICENCE + "/request";
  public static final String CERTIFICATE_P12          = CERTIFICATE + "/p12";
  public static final String SETUP_P12                = SETUP + "/p12";
  public static final String SETUP_RESTART            = SETUP + "/restart";
  public static final String FIDO_NEW_CODE            = FIDO + "/newcode";
  public static final String FIDO_DELETE_CODE         = FIDO + "/deletecode";
  public static final String FIDO_KEY_RENAME          = FIDO + "/key/rename";
  public static final String FIDO_KEY_DELETE          = FIDO + "/key/delete";

  // ── Login to the admin UI, reachable without a session ────────────────────────

  public static final String LOGIN         = ADMIN + "/login";
  public static final String LOGIN_OPTIONS = LOGIN + "/options";
  public static final String LOGIN_VERIFY  = LOGIN + "/verify";
  public static final String LOGOUT        = ADMIN + "/logout";

  // ── FIDO2 login, public ───────────────────────────────────────────────────────

  public static final String WEBAUTHN                 = "/webauthn";
  public static final String WEBAUTHN_REGISTER_PAGE   = WEBAUTHN + "/register.html";
  public static final String WEBAUTHN_DOMAIN          = WEBAUTHN + "/domain";
  public static final String WEBAUTHN_REGISTER_START  = WEBAUTHN + "/register/start";
  public static final String WEBAUTHN_REGISTER_FINISH = WEBAUTHN + "/register/finish";
  public static final String WEBAUTHN_LOGIN_OPTIONS   = WEBAUTHN + "/login/options";
  public static final String WEBAUTHN_LOGIN_VERIFY    = WEBAUTHN + "/login/verify";
  public static final String WEBAUTHN_SESSION         = WEBAUTHN + "/session";
  public static final String WEBAUTHN_LOGOUT          = WEBAUTHN + "/logout";

  // ── API for the phones and the PC client ──────────────────────────────────────

  public static final String API_VALIDATE = "/api/mqtt/v1/validate";
  public static final String CORE_LICENSE = "/api/plp/v1/validate/licverify/";

  /** plp-core issues the licence token there and asks CORE_CHALLENGE of this server before (DomainProof in plp-core). */
  public static final String CORE_REGISTER  = "/api/plp/v1/validate/register";
  public static final String CORE_CHALLENGE = API_VALIDATE + "/domain";

  // ── Parameters in the address of a page ───────────────────────────────────────

  public static final String PARAM_SELECT   = "select";
  public static final String PARAM_ERROR    = "error";
  public static final String PARAM_TOKEN    = "token";
  public static final String PARAM_ARCHIVED = "archived";
  public static final String PARAM_SEARCH   = "q";
  public static final String PARAM_TABLE    = "table";
  public static final String PARAM_COLUMN   = "column";
  public static final String PARAM_VALUE    = "value";
  public static final String PARAM_PAGE     = "page";
  public static final String PARAM_DONE     = "done";

  private Paths() {}

  /** Address of a page with a selected entry. */
  public static String select(String page, int id)
  {
    return page + "?" + PARAM_SELECT + "=" + id;
  }

  /** The same, the list keeps its search. */
  public static String select(String page, int id, String search)
  {
    return select(page, id) + (search.isEmpty() ? "" : "&" + PARAM_SEARCH + "=" + URLEncoder.encode(search, StandardCharsets.UTF_8));
  }
}
