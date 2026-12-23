# Kaunokki

`Kaunokki = kasvitieteellinen yleisnimi asterikasvien (Asteraceae, engl. daisy family) heimoon kuuluvan Centaurea-suvun kasveille.`


Epävirallinen, natiivi Android-asiakassovellus (Kotlin + Jetpack Compose + Material 3) DaisyFamily-varhaiskasvatuspalvelun käyttöön suoralla REST API -tuella (`GET`/`POST`).

Tämä julkinen repositorio on julkaistu sovelluksen toteutuksen, tietoturvan ja tietosuojan tarkastelua varten (source-available, ei avointa lähdekoodia — katso `LICENSE`).

Käyttöön tarvitset DaisyFamily-käyttäjätunnuksen ja salasanan. Suomi.fi-tunnistautuminen ei ole tuettu natiivisovelluksessa.

## Ominaisuudet (v0.8.47)
- **Teemat:** järjestelmä / vaalea / tumma / puhdasmusta AMOLED.
- **Hoitoaikakalenteri:** 00–24-aikajanapalkki, pyhäpäivä- ja hyvityspäivämerkinnät, puuttuvien vuorojen muistutus, monilapsituki, pikavaraus (vuoropohjat, oma aika, vapaapäivä), monipäivävaraus pitkällä painalluksella, **Merkitse vapaiksi**, **Moniviikkokopiointi** (lähde 1–4 vk sitten, toisto 1–4 vk) sekä toteuma vs. varaus -erotus päiväkortissa.
- **Päiväkodin ruokalista (valinnainen):** tuki CGI Aromi - ja Jamix-palveluille. Näyttää päiväkortissa hoitoajan pääruoat (lounas / päivällinen) ja napauttamalla koko päivän ateriat. Ajantasainen kuntalista voidaan hakea julkisesta `meal-menu-presets.json`-tiedostosta ensimmäisen haun jälkeen kerran kuukaudessa.
- **Ilmoitukset:** haku `/api/bulletinboards?type=parent` -rajapinnasta, kuittaus/pienennys, kopiointi ja jako.
- **Viestit:** saapuneet-lista haulla, ketjun lukija kuplamuodossa, uuden viestin lähetys, vastaaminen, ketjun/viestin kopiointi ja jako, liitetiedostojen tilapäinen avaus ja **Merkitse kaikki luetuiksi**.
- **Lisää-keskus:** päiväkotitiedot (soitto-, sähköposti- ja karttalinkit), keskusteluajat, pedagoginen dokumentaatio (kuvien katselu, jako ja tallennus galleriaan Android 10+) sekä VASU (osion tai koko suunnitelman kopiointi/jako).
- **Taustamuistutukset ja demotila:** `WorkManager`-pohjaiset valinnaiset ilmoitukset sekä verkkoyhteydetön demotila keksityllä esimerkkidatalla.

## Tietoturva ja tietosuoja lyhyesti
Katso tarkempi kuvaus tiedostosta [`PRIVACY.MD`](PRIVACY.MD).
- **Ei omaa taustapalvelinta eikä analytiikkaa:** data liikkuu HTTPS-yhteydellä suoraan käyttäjän valitseman kunnan DaisyFamily-palvelimelle (sekä valinnaisen ruokalistaominaisuuden ollessa päällä julkiseen ruokalistapalveluun ja GitHubin `meal-menu-presets.json`-tiedostoon).
- **Salaus laitteella:** kirjautumistiedot ja istuntotunnus (`KaunokkiStore.kt`) sekä offline-välimuistit (`KaunokkiCache.kt`, `*.enc`) salataan `AndroidKeyStore` AES-256-GCM -avaimella (`KaunokkiCrypto.kt`).
- **Istuntoevästeet ja `Authorization`:** pidetään vain keskusmuistissa (`KaunokkiCookieJar.kt`); `Authorization`-otsikko lähetetään vain aktiiviseen DaisyFamily-isäntään.
- **Vähäiset luvat ja estetty varmuuskopiointi:** vain `INTERNET`, `POST_NOTIFICATIONS` ja `RECEIVE_BOOT_COMPLETED`, sekä `android:allowBackup="false"`.
- **Tilapäiset liitteet ja jaettavat kuvat:** rajattu `FileProvider`-polku (`cacheDir/shared_files/`, `exported="false"`), 1 tunnin siivousraja ja poisto uloskirjautuessa.

## Kääntämisvaatimukset
Repositoriossa ei ole Gradle-wrapperia (`gradlew`).
- JDK 17
- Gradle 8.9
- Android Gradle Plugin `8.7.2`, Kotlin `2.0.21`
- `compileSdk 36`, `targetSdk 36`, `minSdk 26`

## Lisenssi
Julkaistu vain koodin ja tietoturvan tarkastelua varten — ei avoimen lähdekoodin lisenssiä. Katso [`LICENSE`](LICENSE).
