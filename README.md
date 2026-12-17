# MeteoMap LT

Android programėlė lietuvių kalba, skirta peržiūrėti Lietuvos meteorologinių stočių tinklą interaktyviame žemėlapyje ir gauti naujausius oro temperatūros matavimus.

## Funkcionalumas

- **Autentifikacija**: prieiga prie žemėlapio ir oro duomenų suteikiama tik prisijungusiems naudotojams (prisijungimas ir registracija el. paštu bei slaptažodžiu).
- **Interaktyvus žemėlapis**: prisijungus užkraunamas Lietuvos žemėlapis su visomis `api.meteo.lt` meteorologinėmis stotimis.
- **Stočių paieška**: paieškos juostoje filtruojama realiuoju laiku, nepaisant didžiųjų/mažųjų raidžių, lietuviškų diakritinių ženklų ir dažnų linksnių galūnių (pvz., įvedus `siauliai` randama `Šiaulių AMS`).
- **Naujausi matavimai**: paspaudus stoties žymeklį, kortelėje apačioje parodomas stoties pavadinimas, naujausia oro temperatūra (`°C`) ir matavimo laikas `Europe/Vilnius` laiko juostoje.

| Prisijungimo langas | Žemėlapis su stotimis |
| :---: | :---: |
| ![Prisijungimo ekranas](docs/screenshots/sign-in-screen.png) | ![Žemėlapio ekranas](docs/screenshots/map-screen.jpg) |

## Paleidimas

1. Klonuokite repozitoriją (`git clone ...`).
2. Atidarykite projektą **Android Studio** aplinkoje.
3. Pasirinkite Android įrenginį arba emuliatorių (Android 8.0 / API 26+) ir paspauskite **Run**.

Papildomų API raktų konfigūruoti nereikia – `app/google-services.json` jau yra projekte, o orų ir žemėlapių šaltiniai raktų nereikalauja.

## Naudojimosi instrukcija

- **Registracija**: prisijungimo lange paspauskite *„Neturite paskyros? Registruotis“*, įveskite el. paštą, slaptažodį (bent 6 simboliai) ir pakartokite jį, tuomet spauskite **Registruotis**.
- **Prisijungimas**: įveskite el. paštą bei slaptažodį ir paspauskite **Prisijungti**.
- **Paieška**: viršutiniame lauke *„Ieškoti stoties…“* įveskite vietovės ar stoties pavadinimą – žemėlapyje liks tik atitinkančios stotys (`×` išvalo paiešką).
- **Stoties peržiūra**: bakstelėkite mėlyną stoties tašką žemėlapyje. Atsidarys kortelė su temperatūra ir matavimo laiku. Kortelę uždarysite paspaudę **Uždaryti** arba tuščią žemėlapio vietą.
- **Atsijungimas**: paspauskite **Atsijungti** viršutiniame dešiniajame kampe – sesija bus išvalyta ir grįšite į prisijungimo langą.

### Testinė paskyra

- **El. paštas:** `test@test.com`
- **Slaptažodis:** `Test123!`

## API užklausų blokavimas neprisijungus (dėstytojui)

Užklausos į `api.meteo.lt` yra blokuojamos duomenų sluoksnio faile [`app/src/main/java/lt/meteomap/app/data/MeteoRepository.kt`](app/src/main/java/lt/meteomap/app/data/MeteoRepository.kt):

- Prieš kiekvieną užklausą (`getStations()`, `getLatestObservation()` ir `executeGet()`) kviečiamas metodas `requireSignedIn()`, kuris tikrina funkciją `isUserSignedIn()` (ji gaunama iš `AuthRepository.isSignedIn` per `MeteoMapApplication.kt`).
- Jei naudotojas neprisijungęs (`firebaseAuth.currentUser == null`), metama `UnauthorizedException` ir `OkHttpClient` net nesukuria bei neišsiunčia tinklo užklausos.
- Papildomai `MainActivity.kt` neatidaro `MapScreen` ir nekviečia `MapViewModel.ensureStationsLoaded()`, kol `authState.isSignedIn` yra `false`.
- Šis elgesys padengtas vienetų testu [`app/src/test/java/lt/meteomap/app/data/MeteoRepositoryTest.kt`](app/src/test/java/lt/meteomap/app/data/MeteoRepositoryTest.kt) (`noRequestIsSentWhenNobodyIsSignedIn`).

## Naudotos technologijos

- **Kalba ir UI:** Kotlin, Jetpack Compose, Material 3, Android ViewModel, Kotlin Coroutines
- **Autentifikacija:** Firebase Authentication (el. paštas / slaptažodis)
- **Žemėlapis:** MapLibre Android SDK
- **Tinklas ir JSON:** OkHttp, `kotlinx.serialization`
- **Testavimas:** JUnit 4, OkHttp MockWebServer, `kotlinx-coroutines-test`

## Duomenų šaltiniai

- **Meteorologiniai duomenys:** `api.meteo.lt` (Lietuvos hidrometeorologijos tarnyba, CC BY-SA 4.0)
- **Žemėlapio pagrindas:** OpenFreeMap © OpenMapTiles, duomenys iš OpenStreetMap
