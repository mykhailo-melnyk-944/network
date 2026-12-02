# Instant Message Server s webovým GUI

Bonusová úloha předmětu AP5VS – rozšíření IM serveru z úkolu č. 4 o grafické rozhraní.

Aplikace spouští současně dva servery, které sdílejí **jeden společný chat**:

- **TCP server** s textovým protokolem z úkolu č. 4 – připojení přes PuTTY (Raw) nebo telnet,
- **webový server** s rozhraním v prohlížeči, které s chatem komunikuje přes WebSocket.

Uživatelé z prohlížeče i z PuTTY se navzájem vidí, píší do stejných místností a mohou si posílat soukromé zprávy.

## Požadavky

- **JDK 17** (projekt se překládá pro Javu 17, sestavení vyžaduje nainstalované JDK 17),
- při prvním sestavení připojení k internetu (stáhne se Gradle 9.8.2 a knihovny Spring Boot 4.1),
- volné porty **8080** (web) a **33000** (TCP) – oba lze změnit, viz níže.

## Sestavení

Ve složce `bonus`:

```
gradlew.bat build        (Windows)
./gradlew build          (Linux, macOS)
```

Sestavení spustí i automatické testy. Výsledkem je spustitelný soubor
`build/libs/im-server-gui-0.0.1-SNAPSHOT.jar`.

## Spuštění

```
java -jar build/libs/im-server-gui-0.0.1-SNAPSHOT.jar
```

Případně bez sestavování JAR souboru: `gradlew.bat bootRun`.

Po startu jsou v logu řádky `Tomcat started on port 8080` a `TCP chat server is listening on port 33000`.
Server se ukončí klávesami `Ctrl+C`.

### Parametry

| Parametr | Výchozí hodnota | Význam |
| --- | --- | --- |
| `--server.port` | 8080 | port webového rozhraní |
| `--im.tcp-port` | 33000 | TCP port pro PuTTY a telnet |
| `--im.max-clients` | 50 | maximální počet současně připojených klientů (web i TCP dohromady) |

Stejně jako v úkolu č. 4 lze TCP port a maximální počet klientů zadat i jako první dva argumenty:

```
java -jar build/libs/im-server-gui-0.0.1-SNAPSHOT.jar 33000 10
```

## Webové rozhraní

Po spuštění otevřete v prohlížeči adresu **http://localhost:8080**.
Z jiného zařízení ve stejné síti (např. z mobilu) použijte `http://<IP adresa serveru>:8080`.

## Připojení přes PuTTY

| Nastavení | Hodnota |
| --- | --- |
| Host Name (or IP address) | `localhost` (nebo IP adresa serveru) |
| Port | `33000` |
| Connection type | **Raw** |

Po kliknutí na *Open* vás server vyzve k zadání jména. Funguje i telnet: `telnet localhost 33000`.
Zprávy se v PuTTY zobrazují ve formátu z úkolu č. 4, tedy `[jméno] >> zpráva`. Příchody a odchody
ostatních uživatelů se zobrazí jako `* Anna joined the chat`, `* Anna left the chat` a `* Anna is now Anička`.

## Jak aplikaci používat

1. **Přihlášení** – zadejte jméno bez mezer a klikněte na *Vstoupit*. Obsazené nebo neplatné jméno aplikace
   oznámí a nechá vás zadat jiné. Po přihlášení jste v místnosti `public`.
2. **Psaní zpráv** – zprávu napište do pole dole a odešlete klávesou *Enter* nebo tlačítkem *Odeslat*.
   Zprávu uvidí všichni, kdo jsou s vámi alespoň v jedné místnosti. Nad polem je vždy vidět, komu zpráva půjde.
3. **Místnosti** (panel *Moje místnosti* vlevo)
   - vstup do místnosti: název do pole *Název místnosti* a *Vstoupit* (příkaz `#join`), neexistující místnost se vytvoří,
   - opuštění místnosti: křížek u jejího názvu (příkaz `#leave`),
   - tlačítko `#groups` vypíše vaše místnosti (příkaz `#groups`).
4. **Soukromé zprávy** – klikněte na uživatele v seznamu *Online* nebo na jméno autora zprávy. Pole pro zprávu
   se přepne na *Soukromá zpráva pro …* (příkaz `#sendPrivate`). Tlačítkem *Zrušit* nebo klávesou *Esc* se vrátíte
   k psaní do místností. Soukromé zprávy jsou barevně odlišené.
5. **Změna jména** – klikněte na své jméno vpravo nahoře (příkaz `#setMyName`).
6. **Seznam Online** ukazuje všechny přihlášené uživatele i to, zda jsou připojeni přes web, nebo TCP.
   Šedě jsou zobrazeni uživatelé, se kterými nesdílíte žádnou místnost (vaše zprávy do místností neuvidí).
7. **Systémové zprávy** oznamují příchod, odchod a změnu jména uživatelů, potvrzení příkazů a srozumitelné chyby.
8. **Stav připojení** je vidět vpravo nahoře. Při výpadku serveru se aplikace sama připojuje znovu,
   po obnovení spojení se přihlásí pod stejným jménem a vrátí vás do vašich místností.
9. **Příkazy lze psát i přímo** do pole pro zprávu, stejně jako v PuTTY.
10. Rozhraní funguje i **na mobilu** – panel místností a uživatelů se otevírá tlačítkem vlevo nahoře.

### Příkazy

| Příkaz | Popis |
| --- | --- |
| `#setMyName <jméno>` | změní jméno (bez mezer, musí být unikátní) |
| `#sendPrivate <jméno> <zpráva>` | pošle soukromou zprávu jednomu uživateli |
| `#join <název>` | vstoupí do místnosti, pokud neexistuje, vytvoří ji |
| `#leave <název>` | opustí místnost |
| `#groups` | vypíše vaše místnosti ve formátu `místnost1,místnost2,...` |
| `#users` | vypíše připojené uživatele (rozšíření oproti úkolu č. 4) |

## Architektura

```
src/main/java/utb/fai/im
├── ImServerGuiApplication.java    spuštění aplikace (Spring Boot)
├── ServerSettings.java            TCP port a limit klientů
├── chat                           logika chatu nezávislá na způsobu připojení
│   ├── ChatService.java           příkazy, jména, místnosti a rozesílání zpráv
│   ├── ChatClient.java            společný předek všech klientů (jméno, místnosti)
│   ├── ChatEvent.java             události posílané klientům
│   ├── NoticeCode.java            kódy potvrzení a chyb
│   └── PresenceChange.java        příchod, odchod a změna jména
├── tcp                            server pro PuTTY a telnet
│   ├── TcpChatServer.java         naslouchá na TCP portu
│   ├── TcpChatClient.java         čtení a zápis řádků v UTF-8
│   └── TextProtocol.java          převod událostí na textové řádky z úkolu č. 4
└── web                            WebSocket pro prohlížeč
    ├── WebSocketConfig.java       registrace endpointu /chat
    ├── ChatWebSocketHandler.java  připojení, zprávy a odpojení prohlížečů
    └── WebChatClient.java         posílání událostí ve formátu JSON

src/main/resources/static          webové rozhraní (HTML, CSS a JavaScript bez dalších knihoven)
```

- **Jeden chat pro všechny.** Logika z úkolu č. 4 je přenesena do třídy `ChatService`. TCP klient i klient
  z prohlížeče jsou jen dvě implementace třídy `ChatClient`, proto jsou všichni ve stejném chatu.
- **Protokol.** Prohlížeč posílá přes WebSocket stejné textové řádky jako PuTTY (například `#join projekt`).
  Server odpovídá událostmi ve formátu JSON, např. `{"type":"message","from":"Anna","text":"Ahoj","privateMessage":false}`,
  které rozhraní zobrazí v češtině. TCP klient dostává tytéž události převedené na řádky z úkolu č. 4.
- **Vlákna a bezpečnost.** Seznam klientů a jmen je v `ConcurrentHashMap` (unikátnost jména zajišťuje atomická
  operace `putIfAbsent`), místnosti klienta v `CopyOnWriteArraySet`. Každý TCP klient má vlastní vlákno pro čtení,
  vlastní vlákno pro zápis a frontu odchozích zpráv, takže pomalý klient nezdrží ostatní. Zápis do WebSocketu
  hlídá `ConcurrentWebSocketSessionDecorator`. Seznam uživatelů nese číslo verze, takže prohlížeč vždy zobrazí
  nejnovější stav.
- **Odpojení.** Při odpojení (i nečekaném) se klient odstraní, jeho jméno se uvolní, ostatní dostanou oznámení
  a server běží dál. Překročení limitu klientů server oznámí a spojení slušně ukončí.

## Testy

```
gradlew.bat test
```

- `ChatServiceTest` – jména, místnosti, soukromé zprávy, `#groups`, `#users`, odpojení a limit klientů,
- `TcpAndWebChatIntegrationTest` – spustí celou aplikaci, připojí TCP klienta a klienta přes WebSocket
  a ověří, že si navzájem doručují zprávy včetně soukromých a oznámení o příchodu a odchodu.
