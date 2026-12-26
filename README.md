# Kaunokki

Epävirallinen, natiivi Android-asiakassovellus (Kotlin + Jetpack Compose + Material 3) DaisyFamily-varhaiskasvatuspalvelun käyttöön suoralla REST API -tuella (`GET`/`POST`).

Tämä julkinen repositorio on julkaistu sovelluksen toteutuksen, tietoturvan ja tietosuojan tarkastelua varten (source-available, ei avointa lähdekoodia — katso `LICENSE`).

Käyttöön tarvitset DaisyFamily-käyttäjätunnuksen ja salasanan. Suomi.fi-tunnistautuminen ei ole tuettu natiivisovelluksessa.

## Ominaisuudet (v0.8.75)
- **Teemat, kieli ja mukautuva vaakatasotuki:** järjestelmä / vaalea / tumma / puhdasmusta AMOLED sekä sovelluksen sisäinen kielivalinta (Järjestelmä / Suomi / English); pystyasennossa alapalkki (`NavigationBar`), vaakatasossa vasemman reunan sivupalkki (`NavigationRail`), kahden palstan kuukausiruudukko, list–detail-viestinäkymä sekä responsiiviset ruudukot.
- **Hoitoaikakalenteri:** 00–24-aikajanapalkki väritetyllä toteuma vs. varaus -erotuksella ja kompaktilla toteumabadgella, pyhäpäivä- ja hyvityspäivämerkinnät, puuttuvien vuorojen muistutus, monilapsituki, pikavaraus (vuoropohjat, oma aika, vapaapäivä), monipäivävaraus pitkällä painalluksella, **Merkitse vapaiksi** sekä **Moniviikkokopiointi** (lähde 1–4 vk sitten, toisto 1–4 vk).
- **Päiväkodin ruokalista (valinnainen):** tuki CGI Aromi-, Jamix- ja Mealdoo-palveluille (sis. Aromi v2:n päiväkoti-/keittiövalitsin ja automaattinen täsmäytys lapsen päiväkodin nimen mukaan). Näyttää päiväkortissa hoitoajan pääruoat (lounas / päivällinen) ja napauttamalla koko päivän ateriat. Automaattisesti tuetut kunnat löytyvät tiedostosta [`meal-menu-presets.json`](meal-menu-presets.json) (33 kuntaa), ja muiden Aromi-, Jamix- ja Mealdoo-kuntien linkin voi lisätä asetuksista.
- **Ilmoitukset:** haku `/api/bulletinboards?type=parent` -rajapinnasta, kuittaus/pienennys, kopiointi ja jako.
- **Viestit:** saapuneet-lista haulla, ketjun lukija kuplamuodossa, uuden viestin lähetys, vastaaminen, ketjun/viestin kopiointi ja jako, liitetiedostojen tilapäinen avaus ja **Merkitse kaikki luetuiksi**.
- **Päiväkoti-välilehti:** päiväkotitiedot (soitto-, sähköposti- ja karttalinkit), keskusteluajat, pedagoginen dokumentaatio (kuvien katselu, jako ja tallennus galleriaan Android 10+) sekä VASU (osion tai koko suunnitelman kopiointi/jako).
- **Asetukset & taustamuistutukset:** oikean yläkulman `⋮`-valikosta avautuvat asetukset (kokoontaitettavat lisäasetukset), `WorkManager`-pohjaiset valinnaiset ilmoitukset sekä verkkoyhteydetön demotila keksityllä esimerkkidatalla.

## Tietoturva ja tietosuoja lyhyesti
Katso tarkempi kuvaus tiedostosta [`PRIVACY.MD`](PRIVACY.MD).
- **Ei omaa taustapalvelinta eikä analytiikkaa:** kaikki tietoliikenne (mukaan lukien kuvien lataus) kulkee HTTPS-yhteydellä suoraan käyttäjän valitseman kunnan DaisyFamily-palvelimelle sekä valinnaisen ruokalistaominaisuuden ollessa päällä julkiseen ruokalistapalveluun ja tarvittaessa GitHubin `meal-menu-presets.json`-tiedostoon.
- **Salaus laitteella:** kirjautumistiedot ja istuntotunnus (`KaunokkiStore.kt`) sekä offline-välimuistit (`KaunokkiCache.kt`, `*.enc`) salataan `AndroidKeyStore` AES-256-GCM -avaimella (`KaunokkiCrypto.kt`).
- **Istuntoevästeet ja `Authorization`:** pidetään vain keskusmuistissa (`KaunokkiCookieJar.kt`); otsikot lähetetään vain kulloisenkin isännän mukaan ilman automaattisia uudelleenohjausvuotoja.
- **Kohtelias verkkokäyttäytyminen:** HTTP `429` (`Retry-After`) -rajoitusten kunnioitus, asteittainen odotusaika taustavirheille, taustahaun keskeytys kirjautumisvirheessä sekä 12 Mt kokoraja ruokalistahaussa.
- **Vähäiset luvat ja estetty varmuuskopiointi:** vain `INTERNET`, `POST_NOTIFICATIONS` ja `RECEIVE_BOOT_COMPLETED`, sekä `android:allowBackup="false"`, Android 12+ -laitesiirron esto (`data_extraction_rules.xml`) ja `android:usesCleartextTraffic="false"`.
- **Tilapäiset liitteet ja jaettavat kuvat:** rajattu `FileProvider`-polku (`cacheDir/shared_files/`, `exported="false"`), 1 tunnin siivousraja ja poisto uloskirjautuessa.

## Kääntämisvaatimukset
Repositoriossa ei ole Gradle-wrapperia (`gradlew`).
- JDK 17
- Gradle 8.9
- Android Gradle Plugin `8.7.2`, Kotlin `2.0.21`
- `compileSdk 36`, `targetSdk 36`, `minSdk 26`

## Lisenssi
Julkaistu vain koodin ja tietoturvan tarkastelua varten — ei avoimen lähdekoodin lisenssiä. Katso [`LICENSE`](LICENSE).
