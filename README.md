# AP5VS – Programování síťových aplikací

Řešení úkolů z předmětu AP5VS (UTB FAI). Každý úkol je samostatný Gradle projekt ve vlastní složce.

| Složka | Úkol | Popis | Technologie | Body |
| --- | --- | --- | --- | --- |
| [cv2](./cv2) | Úkol 2 – Telnet klient | Klient pro textovou komunikaci se serverem přes TCP | Java, sockety | 4 |
| [cv3](./cv3) | Úkol 3 – Server | TCP server, který vrací přijaté zprávy klientům | Java, sockety | 4 |
| [cv4](./cv4) | Úkol 4 – Instant Message Server | Chat server se jmény, místnostmi a soukromými zprávami | Java, sockety, vlákna | 11 |
| [cv5](./cv5) | Úkol 5 – Web Crawler | Vícevláknový crawler s omezením hloubky a četností slov | Java, JSoup | 13 |
| [cv6](./cv6) | Úkol 6 – RESTful API Server | REST API pro správu uživatelů s validací a vyhledáváním | Spring Boot, JPA, PostgreSQL | 9 |
| [cv7](./cv7) | Úkol 7 – SOAP webová služba | SOAP služba pro správu knih a autorů | Spring Web Services, JAXB, JPA, PostgreSQL | 11 |
| [cv8](./cv8) | Úkol 8 – MQTT klient | Klient pro monitorování vlhkosti půdy a řízení závlahy | Java, Eclipse Paho MQTT | 9 |
| [bonus](./bonus) | Bonusová úloha | IM server z úkolu 4 s webovým rozhraním přes WebSocket | Spring Boot, WebSocket, HTML/CSS/JS | – |

Podrobné zadání a návod ke spuštění je v souboru `README.md` v každé složce.

## Požadavky

- JDK 17
- připojení k internetu při prvním sestavení (Gradle wrapper stáhne Gradle a knihovny)
- úkoly 6 a 7 používají databázi PostgreSQL (Neon), připojení je v `src/main/resources/application.properties`

## Sestavení a testy

Ve složce daného úkolu:

```
./gradlew build          (Linux, macOS)
gradlew.bat build        (Windows)
```

Automatizované hodnocení nástrojem NATT (úkoly 2–8) se spouští skriptem v každé složce:

```
./run_local_test.sh      (Linux, macOS)
run_local_test.bat       (Windows)
```

Výsledek testování je v souboru `test_report.html`.

## CI

GitHub Actions ([github-ci.yml](./.github/workflows/github-ci.yml)) při každém pushi do větve `main`
sestaví úkoly 2–8 a spustí jejich testy NATT. Report z každého běhu se ukládá jako artefakt `test-report-<složka>`.
