# Kaunokki (Natiivi Jetpack Compose + Material 3)

Natiivi Android-sovellus DaisyFamily-päivähoitovuorojen, ilmoitusten, viestien ja lapsen tietojen hallintaan suoralla REST API -tuella (`GET`/`POST`).

Käyttöön tarvitset DaisyFamilyn köyttäjätunnuksesi sekä salasanasi, suomi.fi tunnistautuminen ymmärrettävästi ei ole mahdollinen.

## Ominaisuudet
- **Täysin natiivi Material 3 -käyttöliittymä (Jetpack Compose):** vaalea ja tumma teema (järjestelmä / vaalea / tumma).
- **Hoitoaikakalenteri:** visuaalinen 00–24-aikajanapalkki joka päivälle, pyhäpäivä- ja hyvityspäivämerkinnät, puuttuvien vuorojen muistutuskortti, monilapsituki, pikavaraus napauttamalla (vuoropohjat, **Oma aika** vapaalla syötöllä tai kellovalitsimella, **Vapaapäivä**), monipäivävaraus pitkällä painalluksella, **Merkitse vapaiksi** sekä **Kopioi edellinen viikko** -toiminto esikatselulla.
- **Ilmoitukset:** suoraan `/api/bulletinboards?type=parent` -rajapinnasta selkeinä kortteina.
- **Viestit:** natiivi saapuneet-lista haulla, ketjun lukija kuplamuodossa ja **Merkitse kaikki luetuiksi** -toiminto (`POST /api/messages/setthreadread/all`). Vastaaminen, uuden viestin lähetys ja liitteet avautuvat suoraan synkronoidulla istunnolla Legacy WebView -tilassa.
- **Lisää-keskus (natiivit näkymät):** Päiväkotitiedot (suorat soitto- ja karttalinkit), Keskusteluajat, Pedagoginen dokumentaatio (kansiot + kuvagalleria) ja Varhaiskasvatussuunnitelma (VASU).
