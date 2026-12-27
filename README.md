# Wall-Roamer

**HUN:** [magyar leírás lentebb](#magyarul)

A wallpaper changer for Android tablets and phones that knows where you are. On your home Wi-Fi
it shuffles the pictures of one folder, everywhere else the pictures of another: family moments
at home, landscapes on the road.

![The same tablet at home and away](docs/en/hero.jpg)

## Features

- Two folders of your own pictures: one for home, one for everywhere else
- Several home Wi-Fi networks, also added by typing their names
- Changes when the device goes to sleep, when it wakes up, regularly while in use (5 minutes to 24 hours), or any mix of these
- Random order, and no picture repeats until all of them had their turn
- Leave out pictures one by one, or select all or none at once
- Fill, fit, center, stretch or tile, for a whole folder or for a single picture, with a live preview
- Home screen and lock screen can be switched separately
- Dark and light mode, layouts for tablets and phones
- A notice in the app when a new release is available
- In English and Hungarian, following the language of the system

| At home | Away |
|---|---|
| ![At home](docs/en/home.jpg) | ![Away](docs/en/away.jpg) |

| Pictures of a folder | Settings |
|---|---|
| ![Pictures](docs/en/pictures.jpg) | ![Settings](docs/en/settings.jpg) |

*The pictures above are illustrations of the app with sample photos from [Pexels](https://www.pexels.com).*

## Installation

Needs Android 8.0 or newer. The app is not in the Play Store, so it is installed from a file:

1. On the device, open the [latest release](../../releases/latest) and download `Wall-Roamer-….apk`.
2. Open the downloaded file. If Android asks, allow your browser or file manager to install unknown apps, then go back and tap *Install*.
3. If Play Protect shows a warning, that is because it does not know the app. You can choose to install it anyway.

To update, install the newer APK over the old one. Your settings are kept.

## First steps

1. Open the app and grant what the *Permissions needed* card lists:
   - **Location, all the time:** Android only reveals the name of the Wi-Fi network with this. "All the time" is needed so that it also works after a restart. Location also has to be turned on.
   - **Notifications:** a small, silent notification shows that the app is running.
   - **Battery saving:** allow background use, otherwise the system may stop the app.
2. Choose a folder for *At home* and one for *Away*. Android does not allow choosing the main Download folder itself, but a folder inside it is fine.
3. In *Settings*, add your home Wi-Fi.
4. Turn on *Automatic change*.

## Good to know

- After leaving the home network the app waits about half a minute, so a short dropout does not change the wallpaper.
- Except for *Fill*, a look is made for the way you hold the device. When you turn it, the picture is set again, which can be seen for a moment.
- From Android 12 the system colors may follow the wallpaper, so they can change with it.
- If the changes stop after a while, check the battery settings of the device. Some manufacturers have an extra list of apps that may run in the background.

## Privacy

There is no account, no ads and no tracking. Your pictures, settings and Wi-Fi names stay on the
device, and your location is neither stored nor sent. The app uses the internet for one thing:
it asks GitHub for the number of the latest release.

## Building it yourself

`./gradlew assembleDebug` with JDK 17 and the Android SDK. Written in Kotlin with Jetpack Compose.

To add a language, copy `app/src/main/res/values/strings.xml` to `values-<code>/`, translate the texts,
and add the code to `localeFilters` in `app/build.gradle.kts`.

## License

MIT, see [LICENSE](LICENSE). The app uses AndroidX and Kotlin libraries under the Apache License 2.0.

If you like the app, you can support it on [Ko-fi](https://ko-fi.com/twosix989).

---

# Magyarul

Háttérképváltó androidos tabletre és telefonra, ami tudja, merre jársz. Az otthoni wifin az egyik
mappa képeit váltogatja, mindenhol máshol egy másikét: otthon a családi pillanatokat, úton a tájképeket.

![Ugyanaz a tablet otthon és házon kívül](docs/hu/hero.jpg)

## Mit tud?

- Két mappa a saját képeidből: egy otthonra, egy mindenhova máshova
- Több otthoni wifi hálózat, akár a nevük beírásával is
- Vált, amikor a készülék elalszik, amikor felébred, használat közben rendszeresen (5 perctől 24 óráig), vagy ezek bármelyik keverékében
- Véletlen sorrend, és egy kép sem ismétlődik, amíg mindegyik sorra nem került
- Képek kihagyása egyenként, vagy az összes és az egyik sem kijelölése egyszerre
- Kitöltés, igazítás, középre, nyújtás vagy mozaik, az egész mappára vagy egy-egy képre, élő előnézettel
- A kezdőképernyő és a zárolási képernyő külön kapcsolható
- Sötét és világos mód, tabletre és telefonra szabott elrendezés
- Az app szól, ha új változat jelent meg
- Magyarul és angolul, a rendszer nyelvét követve

| Otthon | Házon kívül |
|---|---|
| ![Otthon](docs/hu/home.jpg) | ![Házon kívül](docs/hu/away.jpg) |

| Egy mappa képei | Beállítások |
|---|---|
| ![Képek](docs/hu/pictures.jpg) | ![Beállítások](docs/hu/settings.jpg) |

*A fenti képek illusztrációk az appról, a [Pexels](https://www.pexels.com) mintafotóival.*

## Telepítés

Android 8.0 vagy újabb kell hozzá. Az app nincs fent a Play Áruházban, ezért fájlból telepíthető:

1. A készüléken nyisd meg a [legfrissebb kiadást](../../releases/latest), és töltsd le a `Wall-Roamer-….apk` fájlt.
2. Nyisd meg a letöltött fájlt. Ha az Android kéri, engedélyezd a böngészőnek vagy a fájlkezelőnek az ismeretlen appok telepítését, aztán lépj vissza, és koppints a *Telepítés* gombra.
3. Ha a Play Protect figyelmeztet, az azért van, mert nem ismeri az appot. Ilyenkor választhatod, hogy mégis telepíted.

Frissítéskor telepítsd az újabb APK-t a régire. A beállításaid megmaradnak.

## Első lépések

1. Nyisd meg az appot, és add meg, amit a *Szükséges engedélyek* kártya felsorol:
   - **Helymeghatározás, mindig:** az Android csak ezzel árulja el a wifi nevét. A "mindig" azért kell, hogy újraindítás után is működjön. A helymeghatározásnak bekapcsolva is kell lennie.
   - **Értesítések:** egy kis, néma értesítés jelzi, hogy az app fut.
   - **Akkumulátor-kímélés:** engedélyezd a háttérben futást, különben a rendszer leállíthatja az appot.
2. Válassz egy mappát az *Otthon* és egyet a *Házon kívül* kártyán. A Letöltések főmappáját az Android nem engedi kiválasztani, de egy benne lévő mappát igen.
3. A *Beállítások* oldalon add hozzá az otthoni wifit.
4. Kapcsold be az *Automatikus cserét*.

## Jó tudni

- Az otthoni hálózatról lecsatlakozva az app kb. fél percet vár, így egy rövid kimaradás miatt nem vált.
- A *Kitöltés* kivételével a megjelenítés ahhoz igazodik, ahogy éppen tartod a készüléket. Elforgatáskor az app újra beállítja a képet, ez egy pillanatra látszhat.
- Android 12-től a rendszer színei a háttérképhez igazodhatnak, ezért vele együtt változhatnak.
- Ha egy idő után nem vált, nézd meg a készülék akkumulátor-beállításait. Egyes gyártóknál külön lista van a háttérben futtatható appokról.

## Adatvédelem

Nincs fiók, reklám és követés. A képeid, a beállításaid és a wifi hálózatok neve a készüléken
maradnak, a helyzetedet az app nem tárolja és nem küldi el. Az internetet egyetlen dologra
használja: megkérdezi a GitHubtól a legfrissebb kiadás számát.

## Licenc

MIT, lásd [LICENSE](LICENSE). Az app AndroidX és Kotlin könyvtárakat használ, Apache License 2.0 alatt.

Ha tetszik az app, a [Ko-fi](https://ko-fi.com/twosix989) oldalon támogathatod.
