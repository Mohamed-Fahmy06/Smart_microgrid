/*
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 * Click nbfs://nbhost/SystemFileSystem/Templates/Classes/Class.java to edit this template
 */
package src.main.java.com.smartgrid.util;

/**
 *
 * @author hp
 */

import src.main.java.com.smartgrid.model.*;
import java.util.ArrayList;
import java.util.List;

public class DataSeeder {
    public static List<GridNode> createDefaultNeighborhood() {
        List<GridNode> nodes = new ArrayList<>();

        nodes.add(new SolarProducerNode("NODE-101", "Alice (Solar Villa)", 50.0, 45.0, 0.10));
        nodes.add(new SolarProducerNode("NODE-102", "Bob (Eco Roof)", 40.0, 35.0, 0.11));
        nodes.add(new BatteryStorageNode("NODE-103", "Community Tesla Megapack", 120.0, 100.0, 75.0, 15.0));

        ResidentialConsumerNode home1 = new ResidentialConsumerNode("NODE-104", "Charlie Family", 35.0);
        home1.addAppliance(new Appliance("Refrigerator", 0.4, true));
        home1.addAppliance(new Appliance("Central AC", 3.2, false));
        home1.addAppliance(new Appliance("EV Fast Charger", 7.0, false));
        nodes.add(home1);

        ResidentialConsumerNode home2 = new ResidentialConsumerNode("NODE-105", "Diana Apartment", 25.0);
        home2.addAppliance(new Appliance("Medical CPAP & Fridge", 0.6, true));
        home2.addAppliance(new Appliance("Pool Heater", 4.5, false));
        nodes.add(home2);

        return nodes;
    }
}
