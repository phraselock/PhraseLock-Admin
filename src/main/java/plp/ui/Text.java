package plp.ui;

import com.ipoxo.plcore.lib.Log;
import plp.config.ConfigKeys;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.NumberFormat;
import java.util.EnumMap;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.TreeSet;
import java.util.regex.MatchResult;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * The names of all texts of the admin UI and of the public FIDO pages. The texts are in one file per language, text_en.properties,
 * text_de.properties ..., with lines NAME=text. {0}, {1} ... in a text are replaced by the arguments of of().
 * <p>
 * ui.language selects the language. Its file is in src/main/resources/text or next to the JAR; the one next to the JAR has
 * priority, line by line. A text that is in neither file is shown in English.
 */
public enum Text
{
  // ── Shared ─────────────────────────────────────────────────────────────────

  ADMIN_CONSOLE,
  ADMINISTRATOR,
  ARCHIVED_AT,
  ASSIGN,
  CANCEL,
  CLOSE,
  COPYRIGHT,
  CREATE_ENTRY,
  DELETE,
  EDIT,
  EMAIL,
  EMAIL_EXAMPLE,
  ERROR,
  FIDO,
  ISSUED_AT,
  KEEPASS,
  LIST_MORE,
  LIST_NOTHING_FOUND,
  MQTT,
  NAME,
  NAME_EXAMPLE,
  OPEN,
  PASSWORD,
  PLP_ADMIN,
  PRIVATE_KEY,
  SAVE,
  SERIAL,
  SIGN_IN,
  SIGN_OUT,
  SIZE_KB,
  SIZE_MB,
  SMARTCARD,
  UPDATED_AT,
  VALID_UNTIL,
  OWNER,
  OWNER_NONE,
  OWNER_ARCHIVED,
  OWNER_CREATE,
  QR_TITLE,
  QR_CODE,
  QR_SCAN,

  // ── Navigation: these are also the titles of the pages ─────────────────────

  OVERVIEW,
  USERS,
  SMARTCARDS,
  KEEPASS_USERS,
  FIDO_KEYS,
  DEVICES,
  AUTHORITIES,
  CERTIFICATES,
  CLIENT_CERTIFICATES,
  CONFIGURATION,
  SETUP,
  APPLICATION,
  TOOLS,
  KEEPASS_DEVICES,
  DATABASE,
  UUID_GENERATOR,
  UUID_NEW,
  UUID_COPY,
  UUID_COPIED,
  ADMIN_TOKEN,
  SIGNED_IN,

  // ── Overview ───────────────────────────────────────────────────────────────

  OVERVIEW_EXPLAIN,
  OVERVIEW_USERS_DEVICES,
  OVERVIEW_USERS,
  OVERVIEW_SMARTCARDS,
  OVERVIEW_KEEPASS_USERS,
  OVERVIEW_FIDO_KEYS,
  OVERVIEW_DEVICES,
  OVERVIEW_AUTHORITIES,
  OVERVIEW_CERTIFICATES,
  OVERVIEW_KEEPASS_DEVICES,
  OVERVIEW_SETUP,
  OVERVIEW_LICENCE,
  OVERVIEW_APPLICATION,
  OVERVIEW_MQTT,
  OVERVIEW_SMARTCARD,
  OVERVIEW_KEEPASS,

  // ── Users ─────────────────────────────────────────────────────────────────

  USERS_EXPLAIN,
  USERS_NONE,
  USERS_SEARCH,
  USERS_SHOW_ARCHIVED,
  USERS_HIDE_ARCHIVED,
  USER_NEW,
  USER_EDIT,
  USER_ARCHIVED,

  USER_RESTORE,
  USER_DELETE,
  USER_DELETE_QUESTION,
  USER_DELETE_IN_USE,
  USER_ARCHIVE,
  USER_ARCHIVE_QUESTION,
  USER_ARCHIVE_CERT,
  USER_ARCHIVE_CERTS,
  USER_ARCHIVE_KEEPASS,

  // What is assigned to a user, in the list and in messages
  USER_HAS_NOTHING,
  USER_HAS_SMARTCARD,
  USER_HAS_SMARTCARDS,
  USER_HAS_KEEPASS_USER,
  USER_HAS_KEEPASS_USERS,
  USER_HAS_FIDO_KEY,
  USER_HAS_FIDO_KEYS,

  // {0}: SMARTCARD or KEEPASS
  USER_UNASSIGN,
  USER_ASSIGN_LABEL,
  USER_ASSIGN_SEARCH,
  USER_ASSIGN_SELECT,
  USER_ASSIGN_SELECT_MORE,
  USER_ASSIGN_NOT_FOUND,
  USER_ASSIGN_NO_ENTRIES,
  USER_ASSIGNED_NONE,

  USER_KEYS_NONE,
  USER_KEY,
  USER_KEY_REGISTERED,
  USER_KEY_NEEDS_EMAIL,
  USER_REGISTRATION_CODE,
  USER_REGISTRATION_WHY,
  USER_REGISTRATION_PAGE,

  USER_NO_ADMIN,
  USER_ADMIN_NOT_ALLOWED,
  USER_ADMIN_NO_KEY,
  USER_ADMIN_ALLOWED,
  USER_ADMIN_MAKE,
  USER_ADMIN_MAKE_QUESTION,
  USER_ADMIN_REMOVE,
  USER_ADMIN_REMOVE_QUESTION,

  // ── SmartCards ─────────────────────────────────────────────────────────────

  SMARTCARDS_EXPLAIN,
  SMARTCARDS_NONE,
  SMARTCARDS_SEARCH,
  SMARTCARD_NEW,
  SMARTCARD_EDIT,
  SMARTCARD_USERNAME,
  SMARTCARD_USERNAME_EXAMPLE,
  SMARTCARD_USERNAME_FIXED,
  SMARTCARD_DOMAIN,
  SMARTCARD_DOMAIN_EXAMPLE,
  SMARTCARD_DELETE,
  SMARTCARD_DELETE_QUESTION,
  CARD_CERTS,
  CARD_CERTS_NONE,
  CARD_CERT_ISSUE,
  CARD_CERT_ISSUE_QUESTION,
  CARD_CERT_GUID,
  CARD_CERT_ACTIVE,
  CARD_CERT_REVOKED_AT,
  CARD_CERT_REVOKE,
  CARD_CERT_REINSTATE,
  CARD_CERT_NOT_AVAILABLE,
  CARD_CERT_DELETE_QUESTION,
  CARD_QR_MINUTES,
  CARD_QR_WHERE,
  CARD_P12,
  CARD_P12_PASSWORD,

  // ── SmartCard Key Encryption ───────────────────────────────────────────────

  ENCRYPTION,
  ENCRYPTION_EXPLAIN,
  ENCRYPTION_KEYS,
  ENCRYPTION_KEY,
  ENCRYPTION_KEY_COUNT,
  ENCRYPTION_SET_AT,
  ENCRYPTION_OFF,
  ENCRYPTION_OFF_EXPLAIN,
  ENCRYPTION_LOCKED,
  ENCRYPTION_LOCKED_EXPLAIN,
  ENCRYPTION_LOCKED_HINT,
  ENCRYPTION_OPEN,
  ENCRYPTION_OPEN_EXPLAIN,
  ENCRYPTION_ENCRYPT,
  ENCRYPTION_UNLOCK,
  ENCRYPTION_FORGET,
  ENCRYPTION_CHANGE,
  ENCRYPTION_CURRENT,
  ENCRYPTION_NEW,
  ENCRYPTION_REPEAT,
  ENCRYPTION_KEEP,
  ENCRYPTION_LOST,
  ENCRYPTION_LOST_EXPLAIN,
  ENCRYPTION_DELETE,
  ENCRYPTION_DELETE_KEY,
  ENCRYPTION_DELETE_KEYS,

  // ── KeePass Users ──────────────────────────────────────────────────────────

  KEEPASS_USERS_EXPLAIN,
  KEEPASS_USERS_NONE,
  KEEPASS_USERS_SEARCH,
  KEEPASS_USER_NEW,
  KEEPASS_USER_EDIT,
  KEEPASS_KEYS_OK,
  KEEPASS_KEYS_MISSING,
  KEEPASS_UUID_OK,
  KEEPASS_UUID_MISSING,
  KEEPASS_LABEL,
  KEEPASS_LABEL_EXAMPLE,
  KEEPASS_TAGS,
  KEEPASS_QR,
  KEEPASS_CLONE,
  KEEPASS_DELETE_QUESTION,

  // ── KeePass Devices ────────────────────────────────────────────────────────

  KEEPASS_DEVICES_EXPLAIN,
  KEEPASS_DEVICES_NONE,
  KEEPASS_DEVICES_SEARCH,
  KEEPASS_DEVICE_KEY,
  KEEPASS_DEVICE_KEY_UNREADABLE,
  KEEPASS_DEVICE_DELETE_QUESTION,

  // ── FIDO Keys ──────────────────────────────────────────────────────────────

  FIDO_EXPLAIN,
  FIDO_REGISTRATION_PAGE,
  FIDO_USERS_NONE,
  FIDO_USER_NO_EMAIL,
  FIDO_USER_KEY,
  FIDO_USER_KEYS,
  FIDO_SHOW_KEYS,
  FIDO_ALL_USERS,
  FIDO_CODE_NONE,
  FIDO_CODE_PENDING,
  FIDO_CODE_NEW,
  FIDO_CODE_DELETE,
  FIDO_REGISTERED,
  FIDO_REGISTERED_NONE,
  FIDO_KEY_NAME,
  FIDO_KEY_AUTHENTICATOR,
  FIDO_KEY_DOMAIN,
  FIDO_KEY_REGISTERED,
  FIDO_KEY_DELETE_QUESTION,

  // ── Devices ────────────────────────────────────────────────────────────────

  DEVICES_EXPLAIN,
  DEVICES_NONE,
  DEVICES_SEARCH,
  DEVICE_SELECT,
  DEVICE_EDIT,
  DEVICE_NAME_EXAMPLE,
  DEVICE_ID,
  DEVICE_LICENCE,
  DEVICE_LICENCE_UNKNOWN,
  DEVICE_REGISTERED,
  DEVICE_CERT,
  DEVICE_CERTS,
  DEVICE_ACCESS,
  DEVICE_ALLOWED,
  DEVICE_BLOCKED,
  DEVICE_BLOCKED_AT,
  DEVICE_BLOCK,
  DEVICE_UNBLOCK,
  DEVICE_BLOCK_EXPLAIN,
  DEVICE_RESTART,
  DEVICE_NO_CRL,
  BROKER,
  BROKER_RESTART_EXPLAIN,
  BROKER_RESTART,
  BROKER_RESTART_QUESTION,
  BROKER_RESTARTED,
  DEVICE_BLOCK_QUESTION,
  DEVICE_NEXT_REQUEST,
  DEVICE_CERT_AGAIN,
  DEVICE_CERT_NEW,
  DEVICE_RENEW,
  DEVICE_CERT_DELETE_QUESTION,

  // ── Certificate Authorities ────────────────────────────────────────────────

  AUTHORITIES_EXPLAIN,
  AUTHORITY_MQTT_TASK,
  AUTHORITY_MQTT_KEY,
  AUTHORITY_API,
  AUTHORITY_API_TASK,
  AUTHORITY_API_KEY,
  AUTHORITY_CARD_TASK,
  AUTHORITY_CARD_KEY,
  AUTHORITY_ROOT_TASK,
  AUTHORITY_ROOT,
  AUTHORITY_NO_INTERMEDIATE,
  AUTHORITY_RENEW,
  AUTHORITY_KEY_OF,
  AUTHORITY_KEY_ENTERED,
  AUTHORITY_KEY_FILE,
  AUTHORITY_KEY_MISSING,
  AUTHORITY_KEY_UNTIL,
  AUTHORITY_KEY_NOT_SET,
  AUTHORITY_KEY_NO_FILE,
  AUTHORITY_KEY_NO_RIGHT,
  AUTHORITY_KEY_WRONG,
  AUTHORITY_KEY_FORGET,
  AUTHORITY_KEY_NOT_NEEDED,
  AUTHORITY_KEY_DROP,
  AUTHORITY_KEY_PASSWORD,
  AUTHORITY_KEY_USE,
  AUTHORITY_KEY_CHOOSE,
  AUTHORITY_ROOT_KEY_HERE,
  AUTHORITY_ROOT_KEY_AWAY,
  AUTHORITY_KEY_DELETE,

  // ── Certificates ───────────────────────────────────────────────────────────

  CLIENT_CERTIFICATES_EXPLAIN,
  CERTIFICATE_OWN,
  CERTIFICATE_OWN_TASK,
  CERTIFICATE_ISSUER,
  CERTIFICATE_EXPIRED,
  CERTIFICATE_UNTIL,
  CERTIFICATE_EXPIRES_TODAY,
  CERTIFICATE_EXPIRES_DAY,
  CERTIFICATE_EXPIRES_DAYS,
  CERTIFICATE_NEW,
  CERTIFICATE_NO_KEY,
  CERTIFICATE_P12_PASSWORD,
  CERTIFICATE_P12_CREATE,
  CERTIFICATE_P12_NOT_KEPT,
  CERTIFICATE_NO_FILE,
  CERTIFICATE_NOT_FOUND,
  CERTIFICATE_UNREADABLE,
  CERTIFICATE_NOT_SET,
  CERTIFICATE_INSTALLED,
  CERTIFICATE_API,
  CERTIFICATE_API_EXPLAIN,
  CERTIFICATE_DOWNLOAD,

  // ── Configuration pages. {0} in the warnings: name of the setting ──────────

  CONFIG_FILE,
  CONFIG_FILE_NEW,
  CONFIG_SAVED,
  CONFIG_RESTART,
  CONFIG_SAVED_WARNINGS,
  CONFIG_WARNINGS,
  CONFIG_MISSING,
  CONFIG_PORT,
  CONFIG_NO_IPS,
  CONFIG_THREADS,
  CONFIG_NO_TOKEN,
  CONFIG_NO_CERTIFICATE,
  CONFIG_LANGUAGE,
  CONFIG_DB_TYPE,
  CONFIG_DOMAIN,
  CONFIG_DB_PATH,
  CONFIG_DB_DIRECTORY,
  CONFIG_CORE_KEY,
  CONFIG_UUID,
  CONFIG_CA_CERT,
  CONFIG_CA_KEY,
  CONFIG_CARD_DOMAIN,
  CONFIG_CERT_TYPE,
  CONFIG_CERT_BITS,
  CONFIG_HEX_KEY,
  CONFIG_TLS,

  // ── Setup ──────────────────────────────────────────────────────────────────

  SETUP_EXPLAIN,
  SETUP_STEPS,
  SETUP_OPEN,
  SETUP_DONE,
  SETUP_TODO,
  SETUP_LICENCE_WHY,
  SETUP_ADMIN,
  SETUP_ADMIN_WHY,
  SETUP_BROKER,
  SETUP_BROKER_WHY,
  SETUP_CRL,
  SETUP_CRL_WHY,
  SETUP_CERTIFICATE_REQUIRED,
  SETUP_CERTIFICATE_OPTIONAL,
  SETUP_BROWSER_WITH,
  SETUP_BROWSER_WITHOUT,
  SETUP_NO_P12,
  SETUP_RESTART,
  SETUP_RESTART_WHY,
  SETUP_RESTART_QUESTION,
  SETUP_RESTARTING,
  SETUP_RESTARTED,
  SETUP_RESTART_FAILED,
  SETUP_SUMMARY,
  SETUP_SUMMARY_EXPLAIN,

  // ── Licence ────────────────────────────────────────────────────────────────

  LICENCE,
  LICENCE_EXPLAIN,
  LICENCE_CURRENT,
  LICENCE_NONE,
  LICENCE_NONE_EXPLAIN,
  LICENCE_MISSING,
  LICENCE_VALID,
  LICENCE_REQUEST,
  LICENCE_REQUEST_EXPLAIN,
  LICENCE_ORGANISATION,
  LICENCE_ORGANISATION_EXAMPLE,
  LICENCE_DOMAIN,
  LICENCE_DOMAIN_EXAMPLE,
  LICENCE_NEW,
  LICENCE_NEW_EXPLAIN,
  LICENCE_MAX,
  LICENCE_UNLIMITED,
  LICENCE_KEY,
  LICENCE_WARNING_NONE,
  LICENCE_WARNING_ENDING,

  // ── Database ───────────────────────────────────────────────────────────────

  DATABASE_EXPLAIN,
  DATABASE_UNREADABLE,
  DATABASE_INFO,
  DATABASE_ALL_TABLES,
  DATABASE_SYSTEM,
  DATABASE_OTHER,
  DATABASE_ROW,
  DATABASE_ROWS,
  DATABASE_ROW_WITH,
  DATABASE_ROWS_WITH,
  DATABASE_STRUCTURE,
  DATABASE_COLUMN,
  DATABASE_TYPE,
  DATABASE_RULES,
  DATABASE_REFERS_TO,
  DATABASE_REFERRED_BY,
  DATABASE_REFERRED_BY_TABLES,
  DATABASE_KEY,
  DATABASE_REQUIRED,
  DATABASE_UNIQUE,
  DATABASE_REQUIRED_UNIQUE,
  DATABASE_ON_DELETE_REFUSE,
  DATABASE_ON_DELETE_CASCADE,
  DATABASE_ON_DELETE,
  DATABASE_CONTENT,
  DATABASE_CONTENT_NONE,
  DATABASE_CONTENT_ROW,
  DATABASE_REFERRER_NONE,
  DATABASE_FILTER,
  DATABASE_FILTER_OFF,
  DATABASE_PREVIOUS,
  DATABASE_NEXT,
  DATABASE_PAGE,

  // ── Database: what the tables are for ──────────────────────────────────────

  TABLE_USERS,
  TABLE_SMARTCARD_USERS,
  TABLE_SMARTCARD_CERTS,
  TABLE_KEY_ENCRYPTION,
  TABLE_KEEPASS_USERS,
  TABLE_PEER_CONFIG,
  TABLE_CREDENTIALS,
  TABLE_DEVICES,
  TABLE_DEVICE_CERTS,
  TABLE_ADMIN_SESSIONS,

  // ── Login to the admin UI ──────────────────────────────────────────────────

  LOGIN_WRONG_TOKEN,
  LOGIN_FIDO,
  LOGIN_PASSKEY,
  LOGIN_OR_TOKEN,
  LOGIN_IMPOSSIBLE,
  LOGIN_NOT_ADMIN,
  LOGIN_EXPIRED,
  LOGIN_FAILED,
  LOGIN_CANCELLED,
  LOGIN_NEEDS_HTTPS,
  LOGIN_NEEDS_CERTIFICATE,

  // ── Messages after an action (ErrorCode) ───────────────────────────────────

  ERROR_NAME_MISSING,
  ERROR_EMAIL_MISSING,
  ERROR_EMAIL_ARCHIVED,
  ERROR_EMAIL_TAKEN,
  ERROR_USERNAME_MISSING,
  ERROR_USERNAME_TAKEN,
  ERROR_USERNAME_FIXED,
  ERROR_USER_EXISTS,
  ERROR_HAS_CERTS,
  ERROR_KEY_UNREADABLE,
  ERROR_KEY_WRONG,
  ERROR_PASSWORD_WRONG,
  ERROR_PASSWORD_SHORT,
  ERROR_PASSWORDS_DIFFER,
  ERROR_KEYS_LOCKED,
  ERROR_KEYS_REMAIN,
  ERROR_P12_FAILED,
  ERROR_CERT_FAILED,
  ERROR_CRL_FAILED,
  ERROR_DEVICE_CRL_FAILED,
  ERROR_BROKER_RESTART,
  ERROR_ASSIGNED,
  ERROR_LICENCE_ORG,
  ERROR_LICENCE_EMAIL,
  ERROR_LICENCE_DOMAIN,
  ERROR_LICENCE_DNS,
  ERROR_LICENCE_PROOF,
  ERROR_LICENCE_INACTIVE,
  ERROR_LICENCE_LIMIT,
  ERROR_LICENCE_NO_ANSWER,
  ERROR_FAILED,

  // ── Public pages /webauthn/register.html, login.html and dashboard.html ────

  PASSKEY_REGISTER_TITLE,
  PASSKEY_CREATE,
  PASSKEY_CREATE_EXPLAIN,
  PASSKEY_ICON,
  PASSKEY_NAME,
  PASSKEY_NAME_EXAMPLE,
  PASSKEY_USERNAME,
  PASSKEY_USERNAME_EXAMPLE,
  PASSKEY_TOKEN,
  PASSKEY_DOMAIN,
  PASSKEY_REGISTER,
  PASSKEY_REGISTERED,
  PASSKEY_TOKEN_INVALID,
  PASSKEY_HAVE_ONE,
  PASSKEY_LOGIN_TITLE,
  PASSKEY_LOGIN,
  PASSKEY_LOGIN_EXPLAIN,
  PASSKEY_HAVE_NONE,
  PASSKEY_GO_REGISTER,
  PASSKEY_LOGIN_OK,
  PASSKEY_LOGIN_FAILED,
  PASSKEY_CONTACTING,
  PASSKEY_WAITING,
  PASSKEY_SERVER_ERROR,
  PASSKEY_DASHBOARD_TITLE,
  PASSKEY_WELCOME,
  PASSKEY_WELCOME_NAME,
  PASSKEY_VERIFYING,
  PASSKEY_SIGNED_IN,
  PASSKEY_EMAIL,
  PASSKEY_USER,
  PASSKEY_SESSION_FAILED,
  PASSKEY_SIGNING_OUT;

  private static final String  FILE          = "text_%s.properties";
  private static final String  DIRECTORY     = "/text/";                    // in the JAR
  private static final String  LANGUAGE_CODE = "[A-Za-z]+(-[A-Za-z0-9]+)*";
  static final         Pattern PLACEHOLDER   = Pattern.compile("\\{(\\d+)}");

  /** The texts for everything that is missing in another language. */
  private static final Properties ENGLISH = english();

  private static volatile Map<Text, String> translations = Map.of();
  private static volatile Locale            locale       = Locale.forLanguageTag(ConfigKeys.DEFAULT_UI_LANGUAGE);

  /** The text in the language of the UI. Numbers are written as usual in this language. A placeholder without an argument stays. */
  public String of(Object... arguments)
  {
    String text = translations.getOrDefault(this, ENGLISH.getProperty(name(), name()));
    return PLACEHOLDER.matcher(text).replaceAll(m -> Matcher.quoteReplacement(argument(m, arguments)));
  }

  private static String argument(MatchResult placeholder, Object... arguments)
  {
    int number = Integer.parseInt(placeholder.group(1));
    return number < arguments.length ? format(arguments[number]) : placeholder.group();
  }

  private static String format(Object argument)
  {
    if (argument instanceof Double d) return String.format(locale, "%.1f", d);
    return argument instanceof Integer n ? NumberFormat.getIntegerInstance(locale).format(n) : String.valueOf(argument);
  }

  /** Name of the file with the texts of a language. */
  public static String file(String language)
  {
    return FILE.formatted(language);
  }

  /** Language of the UI for the attribute lang of a page. */
  public static String language()
  {
    return locale.toLanguageTag();
  }

  // ── Languages ─────────────────────────────────────────────────────────────

  /** Is there a file for this language? */
  public static boolean isAvailable(String language)
  {
    return language.matches(LANGUAGE_CODE) && (Files.exists(external(language)) || Text.class.getResource(bundled(language)) != null);
  }

  /** Reads the texts of a language. Lines that cannot be used are in the log, these texts stay English. */
  public static void load(String language)
  {
    if (!isAvailable(language))
    {
      Log.e("[Text] " + ConfigKeys.UI_LANGUAGE + "=" + language + ": there is no " + FILE.formatted(language) + ", the texts stay English");
      language = ConfigKeys.DEFAULT_UI_LANGUAGE;
    }
    Map<Text, String> result = new EnumMap<>(Text.class);
    try
    {
      try (InputStream in = Text.class.getResourceAsStream(bundled(language))) { if (in != null) read(in, bundled(language), result); }
      if (Files.exists(external(language)))
      {
        try (InputStream in = Files.newInputStream(external(language))) { read(in, external(language).toString(), result); }
      }
    }
    catch (IOException | IllegalArgumentException e)
    {
      Log.e("[Text] " + FILE.formatted(language) + " cannot be read: " + e.getMessage());
    }
    translations = result;
    locale       = Locale.forLanguageTag(language);
  }

  private static Properties english()
  {
    try { return lines(Text.class.getResourceAsStream(bundled(ConfigKeys.DEFAULT_UI_LANGUAGE))); }
    catch (IOException e) { throw new UncheckedIOException(e); }
  }

  private static Properties lines(InputStream in) throws IOException
  {
    Properties result = new Properties();
    try (Reader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) { result.load(reader); }
    return result;
  }

  private static void read(InputStream in, String file, Map<Text, String> result) throws IOException
  {
    Properties lines = lines(in);
    for (String name : new TreeSet<>(lines.stringPropertyNames()))
    {
      String translation = lines.getProperty(name);
      String problem     = problem(name, translation);
      if (problem != null) Log.e("[Text] " + file + ": " + name + " is not used, " + problem);
      else if (!translation.isBlank()) result.put(valueOf(name), translation);
    }
  }

  /** Why a line of a language file cannot be used, null if it is fine. An empty translation is fine: the text stays English. */
  static String problem(String name, String translation)
  {
    try { valueOf(name); }
    catch (IllegalArgumentException e) { return "there is no text with this name"; }
    TreeSet<String> expected = placeholders(ENGLISH.getProperty(name, ""));
    return translation.isBlank() || placeholders(translation).equals(expected) ? null : "it needs the placeholders " + expected;
  }

  private static TreeSet<String> placeholders(String text)
  {
    TreeSet<String> result = new TreeSet<>();
    PLACEHOLDER.matcher(text).results().forEach(m -> result.add(m.group()));
    return result;
  }

  private static String bundled(String language)
  {
    return DIRECTORY + FILE.formatted(language);
  }

  private static Path external(String language)
  {
    return Path.of(FILE.formatted(language));
  }
}
