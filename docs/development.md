# Languages, development and release

## Texts and languages

The texts of the admin UI and of the public FIDO pages are in one file per language in `src/main/resources/text`: `text_en.properties` and
`text_de.properties`. `ui.language` in `application.properties` selects the language, `en` is the default.

```properties
USER_ARCHIVE=Archive user
USER_DELETE_QUESTION=Delete {0}?
```

- The names are those in `plp/ui/Text.java`, `{0}` is replaced by the program and must stay in the text. The files are UTF-8.
- **Another language:** copy one of the files, for example to `text_fr.properties`, and translate it.
- A file can also be next to the JAR, then no new build is necessary. It has priority, line by line: to change single texts of `en` or `de`,
  these lines are enough.
- A new text needs its name in `Text.java` and a line in each file in `src/main/resources/text`, a test checks this.
- A text that is missing in another language is shown in English. Lines that cannot be used are in the log at the start.
- In the public pages in `src/main/resources/public/webauthn` `{{NAME}}` stands for a text. The scripts of the admin UI get their texts from
  `data-…` attributes of the page.
- Always English: the installer, names of settings and tables, and the technical answers of the API.

## Development and release

The admin UI follows the style of the Phrase-Lock apps: `src/main/resources/public/css/plp-admin.css` holds all
colors and sizes, `src/main/resources/icons/` the symbols (Phosphor Light, MIT license), `plp.ui.Page` the page
frame and shared building blocks.

The JavaScript is in `src/main/resources/public/js`: `plp-admin.js` for all pages, the other files for one page each.
The header `Content-Security-Policy` allows only these files; a script or an `onclick` written into a page does not run.
Pages pass values to the scripts in `data-…` attributes, for example `data-confirm` for a question before a form is sent.

```sh
./gradlew shadowJar          # build/libs/plp-admin-<version>.jar (version in build.gradle)
java -jar build/libs/plp-admin-<version>.jar
```

Run it from the project folder: `application.properties`, `mqtt.properties`, `keepass.properties` and
`smartcard.properties` next to the JAR or in the working directory override the defaults bundled in the JAR
(these files, the databases and `certs/CA/` are in `.gitignore`).

### Tests

```sh
./gradlew test                                  # all, a little more than a minute
./gradlew test --tests plp.ui.ListTest          # one class
```

The tests (`src/test/java`, JUnit) start plp-admin in a process of its own and use it like a browser; the FIDO key is
one in software (`plp.support.FidoKey`), plp-core a stand-in (`plp.support.PlpCore`). Port, configuration, CA and database are in a temporary directory that is
deleted afterwards, the files in the project folder are not touched. The report is
`build/reports/tests/test/index.html`. Not covered: MQTT, KeePass sync, the JavaScript of the pages, real phones
and real FIDO keys.

With a new database version: put the previous `phraselock.sql` into `src/test/resources/db` and extend `StartTest`, which
compares a migrated database with a new one.

### Release

Run the tests, raise `version` and `archiveVersion` in `build.gradle`, commit and push, build the JAR and publish it
(`gh release create vX.Y.Z build/libs/plp-admin-X.Y.Z.jar`). Both installers use the latest release: `install.sh`
takes the JAR from it, and the PhraseLock-Bridge installer (PLPServer) fetches `install.sh` from the release tag, so
a change to the installer only reaches those installations with a new release.
