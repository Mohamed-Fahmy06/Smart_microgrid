# Smart Microgrid & Autonomous P2P Energy Exchange

A Java 17 simulation and desktop control room application for an autonomous neighborhood microgrid with peer-to-peer (P2P) energy trading, dynamic tariff pricing, and automatic brownout load-shedding.

## Key Features

- **Control Room GUI (`MicrogridGuiDashboard`)**:
  - Real-time KPI cards for **Grid Frequency**, **Total Supply**, **Total Demand**, and **Market Price**.
  - **Connected Nodes** table with live search, type filtering (`Solar Producer`, `Battery Bank`, `Residential`), status badges (`ONLINE`, `SHEDDING`, `OFFLINE`), `+ Add Grid Node` dialog (which immediately queues the new node's order in the `PriorityQueue`), and a double-click **Node Inspector** dialog.
  - **Live Order Book (PriorityQueue)** side panel showing active **BUY (Max-Heap)** vs. **SELL (Min-Heap)** bids in real time.
  - **24-Hour Supply vs. Demand** live telemetry trend chart.
  - **Live Activity** feed filterable by `All Events`, `Trades Only`, or `Alerts Only`.
  - Simulation playback (`Step +1h` / shortcut `S`, `Auto-Run` / shortcut `Space` at `1x` / `2x` / `5x` speed) and test scenarios (`Heatwave`, `Cloud Cover`, `Evening Peak`).
- **Autonomous P2P Energy Market (`EnergyMarketEngine`)**:
  - Matches `BUY` and `SELL` `EnergyOrder`s using dual `PriorityQueue`s (highest buyer bid with lowest seller ask).
  - Runtime-switchable `PricingStrategy`:
    - `PeakSurgePricingStrategy`
    - `FlatTariffStrategy`
    - `GreenSubsidyStrategy`
- **Grid Stability & Brownout Protection (`SubstationMonitor`)**:
  - Observer pattern monitoring grid frequency (`Hz`).
  - Automatically sheds non-essential `Sheddable` appliances on `ResidentialConsumerNode`s while keeping essential loads (e.g. refrigerator) online during `CRITICAL_STRESS` (< 49.2 Hz).
- **JSON Persistence (`JsonFileRepository`)**:
  - Persists `GridNode`s and `TradeRecord`s to `data/nodes.json` and `data/trades.json` using Gson.

## Tech Stack

- **Language**: Java 17
- **Build Tool**: Apache Maven
- **UI**: Java Swing / Graphics2D
- **JSON**: Gson 2.11.0
- **Testing**: JUnit 5 (Jupiter 5.11.4)

## Project Structure

```text
smart-microgrid/
├── pom.xml
├── nbactions.xml
├── data/
│   ├── nodes.json
│   └── trades.json
└── src/
    ├── main/java/src/main/java/com/smartgrid/
    │   ├── exception/     # GridException, GridOverloadException, InsufficientBalanceException, InvalidTelemetryException
    │   ├── model/         # GridNode, SolarProducerNode, BatteryStorageNode, ResidentialConsumerNode, Appliance, EnergyOrder, TradeRecord
    │   ├── pattern/       # PricingStrategy implementations, GridObserver, SubstationMonitor, GridStatus
    │   ├── persistence/   # Repository, JsonFileRepository
    │   ├── service/       # SimulationController, EnergyMarketEngine, TelemetryBuffer
    │   ├── ui/            # Main, MicrogridGuiDashboard
    │   └── util/          # DataSeeder, IdGenerator, SimulationClock
    └── test/java/com/smartgrid/service/
        └── MicrogridTest.java
```

## Getting Started

### Run Tests

```bash
mvn test
```

### Build & Run Executable Fat JAR (Windows / No IDE Required)

```bash
mvn package
java -jar target/smart-microgrid-1.0-SNAPSHOT.jar
```

Or open the project in **Apache NetBeans** and run `src.main.java.com.smartgrid.ui.Main`.
