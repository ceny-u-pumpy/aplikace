# Ceny u pumpy

Komunitní Android aplikace pro hlášení a prohlížení cen pohonných hmot
u čerpacích stanic v České republice. Ceny zadávají sami uživatelé
přímo u pumpy, ostatní je pak vidí v okolí i na naplánované trase.

> **Stav:** testovací verze 0.10.34. Aplikace se ladí s testery,
> zatím není na Google Play.

## Co aplikace umí

- **Ceny v okolí** – nejbližší čerpací stanice s cenami paliv,
  vzdáleností, otevírací dobou a službami (WC, myčka, kompresor,
  AdBlue, dobíjení EV a další).
- **Ceny na trase** – stanice podél naplánované trasy, seřazené
  podle ceny, kilometru na trase nebo zajížďky.
- **Mapa stanic** – odznaky značek a ceny na mapě, nejlevnější
  stanice ve výřezu zvýrazněná. Mapové dlaždice Powered by Geoapify,
  data © OpenStreetMap contributors.
- **Zadání ceny u pumpy** – ručně, nebo vyfocením cenového totemu.
  Rozpoznané ceny je vždy nutné před uložením zkontrolovat.
- **Komunitní ceny** – odeslané ceny vidí ostatní uživatelé.
  Ověřená cena má přednost před neověřenou, podezřelé ceny se
  označují a jdou nahlásit.
- **Moje hlášení** – přehled vlastních nahlášených cen podle stanic,
  s možností smazat jednotlivou cenu i všechna hlášení ze stanice.
- **Offline databáze** 3 545 čerpacích stanic v ČR přímo v aplikaci,
  hledání podle města, ulice i značky, oblíbené stanice.
- **Android Auto** – nejbližší stanice s cenami na displeji auta
  (zadávání cen zůstává v telefonu; v autě funguje až po instalaci
  z Google Play).

## Pravidla zadávání cen

- Cenu lze zadat jen se zjištěnou polohou a **nejdál 300 m od
  stanice**, přímo u pumpy. Bez povolené polohy cenu zadat nelze.
- **Cena nikdy nesmí být 0.** Zadávejte jen skutečně viděné ceny
  z totemu.
- Focení cenového totemu je **experimentální funkce**. Rozpoznané
  ceny nemusí vždy odpovídat skutečnosti – před uložením je vždy
  zkontrolujte a případně opravte. Fotka totemu se nikdy neposílá
  na server a po potvrzení cen se v telefonu smaže.

## Instalace (testovací verze)

1. Na stránce **Releases** tohoto repozitáře stáhněte nejnovější
   soubor `Ceny-u-pumpy-vX.Y.Z.apk` – nejlépe přímo v prohlížeči
   telefonu (Chrome).
2. Otevřete stažený soubor v prohlížeči a nainstalujte ho.
   Android se zeptá na povolení instalovat aplikace z prohlížeče –
   povolte ho. Play Protect může varovat na neznámou testovací
   aplikaci, instalaci jde potvrdit.
3. Starší stažené kopie APK smažte, ať omylem neotevřete starý
   soubor. Nová verze se instaluje jako aktualizace, data
   v aplikaci zůstanou.
4. Při prvním spuštění projděte úvod, oprávnění a podmínky
   používání. Poloha je potřeba pro nejbližší stanice a zadávání
   cen.

Podrobný návod pro testery je v souboru [TESTOVANI.md](TESTOVANI.md).

## Soukromí a podpora

- Zásady ochrany osobních údajů:
  https://cenyupumpy.aplikacemarek.workers.dev/privacy
- Všechny vlastní údaje (ceny, úpravy stanic, hlášení) jdou smazat
  přímo v aplikaci: Nastavení → Komunita → Smazat všechny moje údaje.
- Podpora: aplikace.marek@gmail.com, nebo záložka **Issues**
  v tomto repozitáři.

## Data

- Stanice: © OpenStreetMap contributors (licence ODbL),
  adresy doplněné z RÚIAN/ČÚZK (CC BY 4.0). Databáze nemusí být
  úplná a číslo popisné může výjimečně patřit sousednímu objektu –
  chybějící údaje jdou doplnit v detailu stanice a odešlou se
  komunitě.
- Odznaky značek jsou vlastní, žádná převzatá loga.
- Komunitní server běží na Cloudflare (Workers + D1).

## Sestavení ze zdrojů

Potřebujete JDK 17, Android SDK (platforma 36, build-tools 36)
a Gradle 8.9+:

```bash
export JAVA_HOME=/cesta/k/jdk17
export ANDROID_HOME=/cesta/k/android-sdk
# local.properties musí obsahovat sdk.dir=/cesta/k/android-sdk
gradle --no-daemon assembleDebug
```

Minimální Android 8.0 (API 26), cílové API 36.

## Licence

Viz soubor [LICENSE](LICENSE) – zatím návrh, konečnou licenci
vybere autor před veřejným vydáním.
