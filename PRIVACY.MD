# Kaunokki – Tietosuojaseloste

Päivitetty: 26.12.2026

## 1. Yleistä

Kaunokki on epävirallinen, natiivi Android-asiakassovellus DaisyFamily-varhaiskasvatuspalvelun käyttöön. Sovelluksella ei ole omaa taustapalvelinta, eikä sovelluksen kehittäjä kerää, vastaanota, tallenna tai näe käyttäjän tietoja.

Kaikki sovelluksen käsittelemä varhaiskasvatus- ja perhedata haetaan suoraan käyttäjän valitseman kunnan tai varhaiskasvatustoimijan DaisyFamily-palvelimelta ja lähetetään ainoastaan takaisin kyseiselle palvelimelle. Varsinaisten varhaiskasvatustietojen rekisterinpitäjä on käyttäjän oma kunta tai palveluntarjoaja.

## 2. Mitä tietoja sovellus käsittelee

Sovellus käsittelee käyttöistunnon aikana tietoja, joihin käyttäjän omalla DaisyFamily-huoltajatilillä on pääsy:

* **Kirjautumis- ja istuntotiedot:** käyttäjätunnus, salasana, kunnan palveluosoite, `Authorization`-istuntotunnus, HTTP-evästeet sekä käyttäjän tunniste (`PersonID`).
* **Lapsen hoitosuhde- ja läsnäolotiedot:** lapsen nimi, päiväkoti ja ryhmä, hoitoaikavaraukset, toteutuneet sisään- ja ulosleimausajat, poissaolo- ja sairausmerkinnät, palveluntarve sekä maksuluokka.
* **Terveys- ja varhaiskasvatustiedot:** allergia- ja erityisruokavaliotiedot, varhaiskasvatussuunnitelma (VASU), pedagogisen dokumentaation kansiot ja kuvat, luvat ja suostumukset sekä keskusteluajat.
* **Yhteystiedot ja viestintä:** huoltajien ja varahakijoiden nimet, osoitteet, puhelinnumerot ja sähköpostiosoitteet, päiväkodin yhteystiedot, ilmoitustaulun tiedotteet sekä viestiketjut liitteineen.

**Demotila:** Demotila toimii kokonaan paikallisella keksityllä esimerkkidatalla ilman verkkoyhteyttä.

## 3. Tietojen tallennus ja suojaus laitteella

* **Salatut kirjautumistiedot:** Käyttäjätunnus, salasana ja istuntotunnus tallennetaan sovelluksen yksityisiin asetuksiin (`kaunokki2_prefs`) **Android Keystore AES-256-GCM** -salauksella.
* **Salattu offline-välimuisti:** Kalenteritiedot, viestilistan otsikot ja esikatselut, ilmoitustaulun tiedotteet, päiväkotitiedot, ilmoitustilastot, ruokalistavälimuisti, julkinen kuntalista sekä mahdollisesti epäonnistuneen varauksen uudelleenyritysjono tallennetaan sovelluksen yksityishakemistoon (`filesDir/kaunokki2_cache/*.enc`) **Android Keystore AES-256-GCM** -salauksella. Jos salaus epäonnistuu, tietoja ei kirjoiteta levylle salaamattomina.
* **Vain keskusmuistissa (RAM):** Allergiatiedot, huoltajien ja varahakijoiden yhteystiedot, täydet viestiketjut, VASU-tekstit, lupakysymykset, keskusteluajat, kasvunkansion kuvat (`LruCache`) sekä HTTP-istuntoevästeet (`KaunokkiCookieJar`) pidetään vain laitteen keskusmuistissa, eikä niitä tallenneta pysyvästi levylle.
* **Kasvunkansion kuvat:** Kun käyttäjä itse valitsee *Tallenna galleriaan*, kuva tallennetaan laitteen kansioon *Kuvat/Kaunokki* (`MediaStore`, Android 10+). *Jaa kuva* jakaa kuvan kertaluonteisesti `FileProvider`-väliaikaishakemistosta (`cacheDir/shared_files/`).
* **Tekstin kopiointi, jako ja ulkoiset linkit:** Kun käyttäjä painaa *Kopioi* tai *Jaa* (ilmoitukset, viestit, VASU) taikka napauttaa puhelinnumeroa, sähköpostia tai osoitetta, valittu tieto välitetään käyttäjän pyynnöstä leikepöydälle tai laitteen toiseen sovellukseen (esim. jakovalikko, puhelin-, sähköposti- tai karttasovellus).

* **Liitetiedostot:** Viestien liitteitä **ei tallenneta automaattisesti** laitteen julkiseen *Lataukset*-kansioon. Kun käyttäjä avaa liitteen, tiedosto puretaan tilapäisesti sovelluksen yksityiseen välimuistiin (`cacheDir/shared_files/`) ja jaetaan käyttäjän valitsemalle katselusovellukselle kertaluonteisella `FileProvider`-lukuoikeudella. Tilapäiset liitetiedostot siivotaan automaattisesti (yli 1 tunnin ikäiset tiedostot poistetaan uuden liitteen avauksessa sekä kaikki tilapäiset tiedostot poistetaan uloskirjautumisen ja tietojen tyhjennyksen yhteydessä). Jos käyttäjä haluaa tallentaa liitteen pysyvästi, hän tekee sen itse katselusovelluksen tai jakovalikon kautta.
* **Varmuuskopiointi ja laitesiirto estetty:** Sovelluksessa on asetettu `android:allowBackup="false"` sekä Android 12+ `android:dataExtractionRules` (`data_extraction_rules.xml`), joten automaattinen pilvivarmuuskopiointi tai laitteesta toiseen siirto ei kopioi sovelluksen tiedostoja tai asetuksia pois laitteelta. Lisäksi `android:usesCleartextTraffic="false"` estää salaamattoman HTTP-liikenteen.
* **Salaamattomat perusasetukset:** Sovelluksen käyttöasetukset (teema, kieli, valitun kunnan nimi ja osoite, vuoropohjat, ilmoitusasetukset, lukituskellonaika, ilmoituslaskurit, taustahaun virhe- ja tauotustila sekä valinnaisen ruokalistaominaisuuden asetukset ja päivitysajankohta) sekä käyttäjän tunniste (`person_id`) ja valitun lapsen tunniste (`selected_child_id`) tallennetaan sovelluksen yksityiseen `SharedPreferences`-tiedostoon. `person_id`, `selected_child_id`, tilikohtaiset ruokalista-asetukset (oma linkki, ryhmä- ja keittiövalinta) sekä taustahaun virhetila poistetaan uloskirjautuessa.


## 4. Verkkoliikenne ja kolmannet osapuolet

* Sovellus lähettää verkkopyyntöjä HTTPS-yhteydellä ainoastaan käyttäjän valitseman kunnan tai toimijan DaisyFamily-palvelimelle (sekä mahdollisiin DaisyFamilyn palauttamiin kuvien latausosoitteisiin).
* Jos käyttäjä ottaa asetuksista käyttöön vapaaehtoisen ruokalistaominaisuuden, sovellus tekee anonyymin julkisen HTTPS-hakupyynnön kunnan ruokalistapalveluun (esim. CGI Aromi, Jamix tai Mealdoo) tai käyttäjän itse antamaan osoitteeseen ilman käyttäjä- tai lapsitietoja. Lisäksi sovellus voi tarkistaa sovelluksen julkisen kuntalistatiedoston (`meal-menu-presets.json`, esim. GitHub) vain tarvittaessa (jos kunnan ruokalistaa ei vielä löydy tai haku epäonnistuu) tai käyttäjän pyynnöstä; pyyntö on täysin anonyymi eikä sisällä käyttäjän, lapsen tai kunnan tunnistetta.
* Sovellus **ei sisällä** analytiikka-, mainos-, seuranta- tai kaatumisraportointikirjastoja eikä jaa tietoja kolmansille osapuolille.
* Kun käyttäjä avaa toiminnon puhelimen ulkoisessa selaimessa (esimerkiksi salasanan vaihto, lupien muokkaus tai keskusteluajan varaus), tiedonkäsittely tapahtuu käyttäjän selaimessa kyseisen kunnan DaisyFamily-palvelun tietosuojakäytäntöjen mukaisesti.

## 5. Sovelluksen Android-käyttöoikeudet

Sovellus pyytää vain toimintansa kannalta välttämättömät luvat:

* `INTERNET`: yhteys käyttäjän DaisyFamily-palvelimeen sekä (valinnaisen ruokalistaominaisuuden ollessa päällä) julkiseen ruokalistapalveluun ja kuntalistatiedostoon.
* `POST_NOTIFICATIONS`: vapaaehtoiset taustailmoitukset (puuttuvat hoitovuorot, uudet viestit, ilmoitukset, luvat ja keskusteluajat). Käyttäjä voi hallita ilmoituksia luokkakohtaisesti ja hiljaisten tuntien ikkunalla sovelluksen asetuksista.
* `RECEIVE_BOOT_COMPLETED`: taustamuistutusten ajastuksen palauttaminen laitteen uudelleenkäynnistyksen jälkeen.

Sovelluksella **ei ole** pääsyä laitteen sijaintiin, kameraan, mikrofoniin, yhteystietoihin, puhelulokeihin, tekstiviesteihin, järjestelmäkalenteriin tai laitteen yleiseen tiedostojärjestelmään.

## 6. Tietojen poistaminen ja käyttäjän oikeudet

* **Uloskirjautuminen:** *⋮-valikko → Asetukset → Kirjaudu ulos* poistaa salasanan, istuntotunnuksen, evästeet, kuvavälimuistin, tilikohtaiset ruokalista-asetukset, salatun offline-välimuistin ja tilapäiset liitteet sekä peruuttaa taustamuistutukset (julkinen, käyttäjätön kuntalistavälimuisti poistetaan kaikkien tietojen tyhjennyksessä).
* **Kaikkien tietojen tyhjennys:** *⋮-valikko → Asetukset → Tyhjennä kaikki sovelluksen tiedot* poistaa pysyvästi kaikki sovelluksen tallentamat tunnukset, asetukset, vuoropohjat, salatun välimuistin, tilapäiset liitteet, evästeet ja taustatyöt laitteelta.
* **Sovelluksen poisto:** Sovelluksen poistaminen Android-laitteesta poistaa kaikki sovelluksen yksityishakemiston tiedot ja siihen liittyvän Android Keystore -salausavaimen.
* **Rekisteröidyn oikeudet:** Virallisten varhaiskasvatustietojen tarkastus-, oikaisu- ja poistopyynnöt osoitetaan käyttäjän oman kunnan tai päivähoitopalvelun tarjoajan tietosuojavastaavalle.
