package plp.config;

/** Names of the configuration files, their keys and the default values used if a key is missing. */
public final class ConfigKeys
{
  // ── Files next to the JAR; the defaults are in src/main/resources ─────────────

  public static final String APPLICATION_PROPERTIES = "application.properties";
  public static final String SMARTCARD_PROPERTIES   = "smartcard.properties";
  public static final String KEEPASS_PROPERTIES     = "keepass.properties";
  public static final String MQTT_PROPERTIES        = "mqtt.properties";
  public static final String PSONO_PROPERTIES       = "psono.properties";

  // ── application.properties ────────────────────────────────────────────────────

  public static final String SERVER_PORT              = "server.port";
  public static final String SERVER_ALLOWED_IPS       = "server.allowedIps";
  public static final String ADMIN_TOKEN              = "admin.token";
  public static final String ADMIN_LOGIN_TOKEN        = "admin.login.token";
  public static final String JETTY_MIN_THREADS        = "jetty.minThreads";
  public static final String JETTY_MAX_THREADS        = "jetty.maxThreads";
  public static final String CA_DIRECTORY             = "ca.directory";
  public static final String PL_CORE_URL              = "pl.core.url";
  public static final String PL_CORE_JWT              = "pl.core.jwt";
  public static final String PL_CORE_JWT_EC_PUB_X     = "pl.core.jwt.ec.pub.x";
  public static final String PL_CORE_JWT_EC_PUB_Y     = "pl.core.jwt.ec.pub.y";
  public static final String DB_TYPE                  = "db.type";
  public static final String DB_FILE                  = "db.file";
  public static final String WEBAUTHN_ENABLED         = "webauthn.enabled";
  public static final String WEBAUTHN_RPID            = "webauthn.rpid";
  public static final String WEBAUTHN_IMPORT          = "webauthn.import";
  public static final String WEBAUTHN_SIGNCOUNT_CHECK = "webauthn.signcount.check";
  public static final String BES_KEEPASS_ENABLED      = "bes.keepass.enabled";
  public static final String BES_PSONO_ENABLED        = "bes.psono.enabled";

  // ── smartcard.properties ──────────────────────────────────────────────────────

  public static final String CA_CERT                          = "ca.cert";
  public static final String CA_KEY                           = "ca.key";
  public static final String CA_CHAIN                         = "ca.chain";
  public static final String CARD_DOMAIN                      = "card.domain";
  public static final String CARD_CERT_TYPE                   = "card.cert.type";
  public static final String CARD_CERT_BITS                   = "card.cert.bits";
  public static final String CARD_CRL_URL                     = "card.crl.url";
  public static final String CARD_CRL_FILE                    = "card.crl.file";
  public static final String CARD_TOKEN_TTL_MINUTES           = "card.token.ttl.minutes";
  public static final String CARD_TOKEN_SINGLEUSE             = "card.token.singleuse";
  public static final String CARD_KEY_DELETE_AFTER_ENROLLMENT = "card.key.delete.after.enrollment";

  // ── keepass.properties (service.uuid also in psono.properties) ────────────────

  public static final String SERVICE_UUID     = "service.uuid";
  public static final String KEEPASS_FILE     = "keepass.file";
  public static final String KEEPASS_PASSWORD = "keepass.password";

  // ── mqtt.properties ───────────────────────────────────────────────────────────

  public static final String BROKER_URL            = "broker.url";
  public static final String CLIENT_ID             = "client.id";
  public static final String KEEPALIVE_SECONDS     = "keepalive.seconds";
  public static final String CONNECT_RETRY_SECONDS = "connect.retry.seconds";
  public static final String AUTH_USERNAME         = "auth.username";
  public static final String AUTH_PASSWORD         = "auth.password";
  public static final String TLS_CLIENT_CERT       = "tls.client.cert";
  public static final String TLS_CLIENT_KEY        = "tls.client.key";
  public static final String BES_ID_XPUBL          = "bes.id.xpubl";
  public static final String BES_ID_YPUBL          = "bes.id.ypubl";
  public static final String BES_ID_DPRIV          = "bes.id.dpriv";

  // ── psono.properties ──────────────────────────────────────────────────────────

  public static final String PSONO_SERVER_URL  = "psono.server.url";
  public static final String PSONO_SERVER_PUBL = "psono.server.publ";
  public static final String PSONO_SERVER_SIGN = "psono.server.sign";
  public static final String PSONO_API_KEY     = "psono.api.key";
  public static final String PSONO_API_PRIV    = "psono.api.priv";
  public static final String PSONO_API_SECR    = "psono.api.secr";

  // ── Default values ────────────────────────────────────────────────────────────

  public static final String DEFAULT_SERVER_PORT                      = "7070";
  public static final String DEFAULT_SERVER_ALLOWED_IPS               = "127.0.0.1,::1,[0:0:0:0:0:0:0:1]";
  public static final String DEFAULT_ADMIN_LOGIN_TOKEN                = "true";
  public static final String DEFAULT_JETTY_MIN_THREADS                = "2";
  public static final String DEFAULT_JETTY_MAX_THREADS                = "10";
  public static final String DEFAULT_CA_DIRECTORY                     = "./certs/CA/service";
  public static final String DEFAULT_PL_CORE_URL                      = "https://phraselock.net";
  public static final String DEFAULT_WEBAUTHN_ENABLED                 = "true";
  public static final String DEFAULT_WEBAUTHN_SIGNCOUNT_CHECK         = "true";
  public static final String DEFAULT_BES_KEEPASS_ENABLED              = "true";
  public static final String DEFAULT_BES_PSONO_ENABLED                = "false";
  public static final String DEFAULT_CARD_CERT_TYPE                   = "rsa";
  public static final String DEFAULT_CARD_CERT_BITS                   = "2048";
  public static final String DEFAULT_CARD_TOKEN_TTL_MINUTES           = "15";
  public static final String DEFAULT_CARD_TOKEN_SINGLEUSE             = "false";
  public static final String DEFAULT_CARD_KEY_DELETE_AFTER_ENROLLMENT = "false";
  public static final String DEFAULT_KEEPALIVE_SECONDS                = "45";
  public static final String DEFAULT_CONNECT_RETRY_SECONDS            = "5";

  private ConfigKeys() {}
}
