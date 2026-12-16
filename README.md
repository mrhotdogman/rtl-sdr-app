# RAKEL Monitor

C++-baserad RAKEL-detektor för RTL-SDR (V3/V4) kopplad till en Android-telefon. Inspirerad av appen "RTL-SDR Power Monitor". Mäter effekt i dBm per **25 kHz-kanal** (RAKEL/TETRA:s kanalbredd) och visar styrkan som **4 pluppar**.

## Så fungerar det
- Bandet 380–385 MHz (terminaler/fordonsradior, upplänk) sveps i 1,25 MHz-segment; valfritt 390–395 MHz (basstationer).
- Varje segment FFT-analyseras (4096 punkter, Hann) och effekten summeras per 25 kHz-kanal. Max-hold över korta medelvärden fångar TETRA-bursts (1 slot av 4 per 56,7 ms ram).
- Starkaste kanalen jämförs med brusgolvet (median) och måste ha minst 6 dB SNR.
- Standardtrösklar: plupp 1 ≥ -105, 2 ≥ -95, 3 ≥ -85, 4 ≥ -75 dBm. Hysteres och hålltid ger lugn visning.
- Varje steg uppåt ger egen vibration/ton, allt mer påträngande. Nivå 4 upprepas.
- Autogain sänker förstärkningen vid klippning så att nära fordon inte överstyr.

## Testläge
Simulerar en bil med RAKEL som närmar sig, kör förbi och försvinner (42 s, ny kanal varje varv). Riktiga IQ-sampel genereras och går genom hela kedjan (FFT, autogain, nivåer, varningar). Fungerar utan dongel.

Test på dator:
```
cmake -B build && cmake --build build
./build/rakel_cli --selftest        # förväntat: GODKÄNT
```
Mot riktig dongel via rtl_tcp: `./build/rakel_cli --host 127.0.0.1 --port 1234`

## Android
1. Öppna `android/` i Android Studio (NDK + CMake 3.22 installerat) och bygg.
2. Koppla RTL-SDR via OTG, installera och starta drivrutinsappen "RTL-SDR driver" (marto.rtl_tcp_andro) på port 1234.
3. Starta RAKEL Monitor och tryck STARTA MÄTNING.

Android tillåter bara en app att äga USB-donglen, därför pratar C++-kärnan rtl_tcp mot 127.0.0.1.

## Kalibrering
dBm = dBFS − tunerförstärkning + kalibrering (standard -30 dB, ungefärlig). Justera i Inställningar mot en känd signalkälla. Värdena är relativa varningsnivåer, inte mätinstrumentnoggrannhet. RTL-SDR är bredbandig och kan få intermodulation nära starka sändare.

## Status
- C++-kärnan kompilerad utan varningar; simulatorns självtest godkänt (nivå 1–4 nås stegvis, tillbaka till 0).
- JNI-bryggan syntaxkontrollerad. Kotlin/Compose-appen och Gradle-bygget är **inte byggda eller körda** (ingen Android SDK i min miljö).
- Fråga/lagstiftning: appen avkodar inget innehåll, bara signalnivå. Använd som varningshjälp, inte som säkerhetsfunktion.

## Bygge via GitHub Actions
Lägg projektet i ett GitHub-repo och pusha. Fliken Actions kör `Build`: självtest av kärnan och en debug-APK som laddas ner under "Artifacts" (rakel-monitor-debug-apk). Installera APK:n på telefonen (tillåt okända källor).
