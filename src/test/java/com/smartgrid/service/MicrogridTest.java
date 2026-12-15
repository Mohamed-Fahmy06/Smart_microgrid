/*
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 * Click nbfs://nbhost/SystemFileSystem/Templates/Classes/Class.java to edit this template
 */

/**
 *
 * @author hp
 */
package com.smartgrid.service;

import com.google.gson.reflect.TypeToken;
import org.junit.jupiter.api.io.TempDir;
import src.main.java.com.smartgrid.exception.GridOverloadException;
import src.main.java.com.smartgrid.exception.InsufficientBalanceException;
import src.main.java.com.smartgrid.model.*;
import src.main.java.com.smartgrid.pattern.*;
import src.main.java.com.smartgrid.persistence.JsonFileRepository;
import src.main.java.com.smartgrid.service.EnergyMarketEngine;
import src.main.java.com.smartgrid.service.SimulationController;
import src.main.java.com.smartgrid.service.TelemetryBuffer;
import src.main.java.com.smartgrid.util.SimulationClock;
import org.junit.jupiter.api.Test;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class MicrogridTest {

    @Test
    void testMarketMatchesHighestBuyerWithCheapestSeller() {
        EnergyMarketEngine engine = new EnergyMarketEngine(new FlatTariffStrategy());
        SolarProducerNode seller = new SolarProducerNode("S1", "Solar", 10.0, 50.0, 0.10);
        ResidentialConsumerNode buyer = new ResidentialConsumerNode("B1", "Home", 50.0);

        engine.submitOrder(new EnergyOrder("O1", "S1", OrderType.SELL, 5.0, 0.10));
        engine.submitOrder(new EnergyOrder("O2", "B1", OrderType.BUY, 5.0, 0.20));

        List<TradeRecord> trades = engine.matchOrders(Map.of("S1", seller, "B1", buyer));

        assertEquals(1, trades.size());
        assertEquals(0.15, trades.get(0).getClearingPrice(), 0.001);
        assertEquals(10.75, seller.getWalletBalance(), 0.001);
        assertEquals(49.25, buyer.getWalletBalance(), 0.001);
    }

    @Test
    void testBrownoutObserverShedsOnlyNonEssentialAppliances() {
        SubstationMonitor monitor = new SubstationMonitor();
        ResidentialConsumerNode home = new ResidentialConsumerNode("H1", "Family", 30.0);
        Appliance fridge = new Appliance("Fridge", 0.5, true);
        Appliance evCharger = new Appliance("EV Charger", 7.0, false);

        home.addAppliance(fridge);
        home.addAppliance(evCharger);
        monitor.registerObserver(home);

        // Trigger heavy overload (10 kW supply vs 80 kW demand)
        monitor.evaluateGridHealth(10.0, 80.0);

        assertEquals(GridStatus.CRITICAL_STRESS, monitor.getStatus());
        assertTrue(fridge.isActive(), "Essential fridge must stay ON");
        assertFalse(evCharger.isActive(), "Non-essential EV charger must shed load");
    }

    @Test
    void testInsufficientBalanceThrowsException() {
        ResidentialConsumerNode brokeHome = new ResidentialConsumerNode("H2", "Broke", 1.0);
        assertThrows(InsufficientBalanceException.class, () -> brokeHome.debitWallet(5.0));
    }

    @Test
    void testPricingStrategiesComputeExpectedRates() {
        PricingStrategy flat = new FlatTariffStrategy();
        PricingStrategy peak = new PeakSurgePricingStrategy();
        PricingStrategy green = new GreenSubsidyStrategy();

        assertEquals(0.15, flat.calculateMarketPrice(10.0, 50.0), 0.001);
        assertTrue(peak.calculateMarketPrice(10.0, 50.0) > peak.calculateMarketPrice(50.0, 10.0),
                "Peak surge should charge more during deficit than surplus");
        assertTrue(green.calculateMarketPrice(50.0, 20.0) <= flat.calculateMarketPrice(50.0, 20.0),
                "Green subsidy should discount when renewable supply exceeds demand");
    }

    @Test
    void testGridOverloadThrowsExceptionWhenDemandExceedsCapacity(@TempDir Path tempDir) {
        NeighborhoodSubstation sub = new NeighborhoodSubstation("SUB-1", 10.0);
        ResidentialConsumerNode heavyHome = new ResidentialConsumerNode("H-HEAVY", "Heavy", 100.0);
        heavyHome.addAppliance(new Appliance("Industrial EV", 25.0, true));
        sub.registerNode(heavyHome);

        SimulationController controller = new SimulationController(
                sub,
                new EnergyMarketEngine(new FlatTariffStrategy()),
                new SubstationMonitor(),
                new SimulationClock(),
                new JsonFileRepository<>(tempDir.resolve("nodes.json").toString(), new TypeToken<List<GridNode>>(){}.getType(), GridNode::getNodeId),
                new JsonFileRepository<>(tempDir.resolve("trades.json").toString(), new TypeToken<List<TradeRecord>>(){}.getType(), TradeRecord::getTimestamp)
        );

        assertThrows(GridOverloadException.class, controller::stepOneHour);
    }

    @Test
    void testTelemetryBufferRollingAverage() {
        TelemetryBuffer<GridNode> buffer = new TelemetryBuffer<>(3);
        ResidentialConsumerNode node = new ResidentialConsumerNode("H-BUF", "Test", 20.0);
        buffer.recordReading(node, 10.0);
        buffer.recordReading(node, 20.0);
        buffer.recordReading(node, 30.0);
        assertEquals(20.0, buffer.getRollingAverage("H-BUF"), 0.001);

        // 4th reading evicts 10.0 -> avg of (20, 30, 40) = 30.0
        buffer.recordReading(node, 40.0);
        assertEquals(30.0, buffer.getRollingAverage("H-BUF"), 0.001);
    }

    @Test
    void testJsonRepositoryRoundTrip(@TempDir Path tempDir) {
        Path tradeFile = tempDir.resolve("trades.json");
        JsonFileRepository<TradeRecord, String> repo = new JsonFileRepository<>(
                tradeFile.toString(),
                new TypeToken<List<TradeRecord>>(){}.getType(),
                TradeRecord::getTimestamp
        );
        TradeRecord record = new TradeRecord("B1", "S1", 4.5, 0.16);
        repo.save(record);

        List<TradeRecord> loaded = repo.findAll();
        assertEquals(1, loaded.size());
        assertEquals("B1", loaded.get(0).getBuyerId());
        assertEquals(4.5, loaded.get(0).getKwhTraded(), 0.001);
    }

    @Test
    void testUnmatchedOrdersPersistAcrossHourWithTtl() {
        EnergyMarketEngine engine = new EnergyMarketEngine(new FlatTariffStrategy());
        SolarProducerNode seller = new SolarProducerNode("S1", "Solar", 10.0, 50.0, 0.10);
        ResidentialConsumerNode buyer = new ResidentialConsumerNode("B1", "Home", 50.0);

        // Seller asks $0.30, Buyer bids $0.10 -> no match in hour 1, both stay queued (TTL=2 -> 1)
        engine.submitOrder(new EnergyOrder("O1", "S1", OrderType.SELL, 5.0, 0.30));
        engine.submitOrder(new EnergyOrder("O2", "B1", OrderType.BUY, 5.0, 0.10));

        List<TradeRecord> trades1 = engine.matchOrders(Map.of("S1", seller, "B1", buyer));
        assertTrue(trades1.isEmpty());
        assertEquals(1, engine.getLiveBuyOrders().size(), "Unmatched buy order should persist for 1 more hour");
        assertEquals(1, engine.getLiveSellOrders().size(), "Unmatched sell order should persist for 1 more hour");
    }

    @Test
    void testHysteresisRestoresAppliancesWhenFrequencyRecovers() {
        SubstationMonitor monitor = new SubstationMonitor();
        ResidentialConsumerNode home = new ResidentialConsumerNode("H1", "Family", 30.0);
        Appliance ev = new Appliance("EV Charger", 7.0, false);
        home.addAppliance(ev);
        monitor.registerObserver(home);

        monitor.evaluateGridHealth(10.0, 80.0);
        assertFalse(ev.isActive(), "EV should shed under critical stress");

        monitor.evaluateGridHealth(60.0, 20.0);
        assertEquals(GridStatus.NORMAL, monitor.getStatus());
        assertTrue(ev.isActive(), "EV should restore once frequency >= 49.8 Hz");
    }
}
