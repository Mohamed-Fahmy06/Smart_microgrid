/*
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 * Click nbfs://nbhost/SystemFileSystem/Templates/Classes/Class.java to edit this template
 */
package src.main.java.com.smartgrid.ui;

/**
 *
 * @author hp
 */


import com.google.gson.reflect.TypeToken;
import src.main.java.com.smartgrid.model.*;
import src.main.java.com.smartgrid.pattern.*;
import src.main.java.com.smartgrid.persistence.*;
import src.main.java.com.smartgrid.service.*;
import src.main.java.com.smartgrid.util.*;

import javax.swing.SwingUtilities;
import java.util.List;

public class Main {
    public static void main(String[] args) {
        Repository<GridNode, String> nodeRepo = new JsonFileRepository<>(
                "data/nodes.json",
                new TypeToken<List<GridNode>>() {}.getType(),
                GridNode::getNodeId
        );

        Repository<TradeRecord, String> tradeRepo = new JsonFileRepository<>(
                "data/trades.json",
                new TypeToken<List<TradeRecord>>() {}.getType(),
                TradeRecord::getTimestamp
        );

        List<GridNode> nodes = nodeRepo.findAll();
        if (nodes.isEmpty()) {
            nodes = DataSeeder.createDefaultNeighborhood();
            nodeRepo.saveAll(nodes);
        }

        NeighborhoodSubstation substation = new NeighborhoodSubstation("SUB-NORTH-01", 150.0);
        SubstationMonitor monitor = new SubstationMonitor();

        for (GridNode node : nodes) {
            substation.registerNode(node);
            if (node instanceof GridObserver observer) {
                monitor.registerObserver(observer);
            }
        }

        EnergyMarketEngine marketEngine = new EnergyMarketEngine(new PeakSurgePricingStrategy());
        SimulationClock clock = new SimulationClock();

        SimulationController controller = new SimulationController(
                substation, marketEngine, monitor, clock, nodeRepo, tradeRepo
        );

        SwingUtilities.invokeLater(() -> {
            MicrogridGuiDashboard gui = new MicrogridGuiDashboard(controller);
            gui.setVisible(true);
        });
    }
}