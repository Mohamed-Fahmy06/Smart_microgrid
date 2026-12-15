/*
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 * Click nbfs://nbhost/SystemFileSystem/Templates/Classes/Class.java to edit this template
 */

/**
 *
 * @author hp
 */
package com.smartgrid.service;

import src.main.java.com.smartgrid.exception.InsufficientBalanceException;
import src.main.java.com.smartgrid.model.*;
import src.main.java.com.smartgrid.pattern.*;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;
import src.main.java.com.smartgrid.service.EnergyMarketEngine;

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
}
