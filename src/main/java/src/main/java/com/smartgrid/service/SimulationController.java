/*
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 * Click nbfs://nbhost/SystemFileSystem/Templates/Classes/Class.java to edit this template
 */
package src.main.java.com.smartgrid.service;

/**
 *
 * @author hp
 */
import src.main.java.com.smartgrid.exception.GridOverloadException;
import src.main.java.com.smartgrid.model.*;
import src.main.java.com.smartgrid.pattern.*;
import src.main.java.com.smartgrid.persistence.Repository;
import src.main.java.com.smartgrid.util.SimulationClock;

import java.util.*;

public class SimulationController {
    private final NeighborhoodSubstation substation;
    private final EnergyMarketEngine marketEngine;
    private final SubstationMonitor monitor;
    private final SimulationClock clock;
    private final TelemetryBuffer<GridNode> telemetryBuffer;
    private final Repository<GridNode, String> nodeRepository;
    private final Repository<TradeRecord, String> tradeRepository;

    public SimulationController(NeighborhoodSubstation substation,
                                EnergyMarketEngine marketEngine,
                                SubstationMonitor monitor,
                                SimulationClock clock,
                                Repository<GridNode, String> nodeRepository,
                                Repository<TradeRecord, String> tradeRepository) {
        this.substation = substation;
        this.marketEngine = marketEngine;
        this.monitor = monitor;
        this.clock = clock;
        this.telemetryBuffer = new TelemetryBuffer<>(24);
        this.nodeRepository = nodeRepository;
        this.tradeRepository = tradeRepository;
    }

    public List<TradeRecord> stepOneHour() throws GridOverloadException {
        clock.advanceHour();
        double irradiance = clock.getCurrentSolarIrradiance();

        Map<String, GridNode> nodeLookup = new HashMap<>();
        for (GridNode node : substation.getConnectedNodes()) {
            nodeLookup.put(node.getNodeId(), node);
            if (node instanceof SolarProducerNode solar) {
                solar.setSolarIrradiance(irradiance);
            }
            if (node instanceof ResidentialConsumerNode home) {
                home.setLoadMultiplier(1.0); // Reset temporary heatwave spike
            }
        }

        double supply = substation.getTotalSupplyKw();
        double demand = substation.getTotalDemandKw();

        if (demand > substation.getMaxCapacityKw()) {
            throw new GridOverloadException("CRITICAL: Demand (" + demand + " kW) exceeds substation capacity!");
        }

        // 1. Check grid frequency & trigger Observer load-shedding if needed
        monitor.evaluateGridHealth(supply, demand);

        // Recalculate demand after brownout shedding
        demand = substation.getTotalDemandKw();
        double marketPrice = marketEngine.getPricingStrategy().calculateMarketPrice(supply, demand);

        // 2. Collect buy/sell orders & record telemetry
        for (GridNode node : substation.getConnectedNodes()) {
            telemetryBuffer.recordReading(node, node.calculateNetEnergyKw());
            if (node instanceof EnergyTradable tradable) {
                marketEngine.submitOrder(tradable.createOrder(marketPrice));
            }
        }

        // 3. Match P2P trades & persist state
        List<TradeRecord> trades = marketEngine.matchOrders(nodeLookup);
        nodeRepository.saveAll(new ArrayList<>(substation.getConnectedNodes()));
        for (TradeRecord trade : trades) {
            tradeRepository.save(trade);
        }

        return trades;
    }

    public void triggerHeatwaveEvent() {
        System.out.println("\n[EVENT] Extreme Heatwave! Residential AC consumption doubled!");
        for (GridNode node : substation.getConnectedNodes()) {
            if (node instanceof ResidentialConsumerNode home) {
                home.setLoadMultiplier(2.0);
            }
        }
        monitor.evaluateGridHealth(substation.getTotalSupplyKw(), substation.getTotalDemandKw());
    }
    
    public void triggerCloudCoverEvent() {
        for (GridNode node : substation.getConnectedNodes()) {
            if (node instanceof SolarProducerNode solar) {
                solar.setSolarIrradiance(0.15); // Drop sunlight to 15%
            }
        }
        monitor.evaluateGridHealth(substation.getTotalSupplyKw(), substation.getTotalDemandKw());
    }

    public void fastForwardToEveningPeak() {
        while (clock.getCurrentHour() != 19) {
            clock.advanceHour();
        }
        for (GridNode node : substation.getConnectedNodes()) {
            if (node instanceof SolarProducerNode solar) {
                solar.setSolarIrradiance(0.0);
            }
        }
        monitor.evaluateGridHealth(substation.getTotalSupplyKw(), substation.getTotalDemandKw());
    }

    public void resetNeighborhood(List<GridNode> defaultNodes) {
        substation.clearNodes();
        marketEngine.clearOrderBook();
        for (GridNode node : defaultNodes) {
            substation.registerNode(node);
            if (node instanceof GridObserver observer) {
                monitor.registerObserver(observer);
            }
        }
        nodeRepository.saveAll(defaultNodes);
        monitor.evaluateGridHealth(substation.getTotalSupplyKw(), substation.getTotalDemandKw());
    }

    public boolean removeNode(String nodeId) {
        GridNode target = substation.getConnectedNodes().stream()
                .filter(n -> n.getNodeId().equals(nodeId))
                .findFirst().orElse(null);
        if (target == null) return false;
        if (target instanceof GridObserver observer) {
            monitor.removeObserver(observer);
        }
        boolean removed = substation.removeNode(nodeId);
        if (removed) {
            nodeRepository.saveAll(new ArrayList<>(substation.getConnectedNodes()));
            monitor.evaluateGridHealth(substation.getTotalSupplyKw(), substation.getTotalDemandKw());
        }
        return removed;
    }

    public NeighborhoodSubstation getSubstation() { return substation; }
    public EnergyMarketEngine getMarketEngine() { return marketEngine; }
    public SubstationMonitor getMonitor() { return monitor; }
    public SimulationClock getClock() { return clock; }
    public TelemetryBuffer<GridNode> getTelemetryBuffer() { return telemetryBuffer; }
    public Repository<TradeRecord, String> getTradeRepository() { return tradeRepository; }
}
