/*
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 * Click nbfs://nbhost/SystemFileSystem/Templates/Classes/Class.java to edit this template
 */
package src.main.java.com.smartgrid.model;

/**
 *
 * @author hp
 */

import src.main.java.com.smartgrid.pattern.GridObserver;
import src.main.java.com.smartgrid.pattern.GridStatus;
import src.main.java.com.smartgrid.util.IdGenerator;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

public class ResidentialConsumerNode extends GridNode implements EnergyTradable, GridObserver {
    private final List<Appliance> appliances = new ArrayList<>();
    private double loadMultiplier = 1.0;

    public ResidentialConsumerNode(String nodeId, String ownerName, double balance) {
        super(nodeId, ownerName, balance);
        this.nodeType = "RESIDENTIAL";
    }

    public void addAppliance(Appliance appliance) {
        if (appliance != null) {
            appliances.add(appliance);
        }
    }

    public List<Appliance> getAppliances() {
        return Collections.unmodifiableList(appliances);
    }

    public void setLoadMultiplier(double loadMultiplier) {
        this.loadMultiplier = loadMultiplier;
    }

    @Override
    public double calculateNetEnergyKw() {
        double totalDraw = 0.0;
        for (Appliance app : appliances) {
            totalDraw += app.getPowerRatingKw();
        }
        return -Math.round((totalDraw * loadMultiplier) * 100.0) / 100.0; // Negative = consumption
    }

    @Override
    public void reactToGridStress(double frequencyHz) {
        if (frequencyHz < 49.2) {
            double shedTotal = 0.0;
            for (Appliance app : appliances) {
                shedTotal += app.shedLoad();
            }
            if (shedTotal > 0) {
                System.out.printf("  [BROWNOUT PROTECTION] %s shed %.2f kW of non-essential load!%n",
                        getNodeId(), shedTotal);
            }
        } else if (frequencyHz >= 49.8) {
            for (Appliance app : appliances) {
                app.restoreLoad();
            }
        }
    }

    @Override
    public void onGridStressUpdate(double currentFrequencyHz, GridStatus status) {
        reactToGridStress(currentFrequencyHz);
    }

    @Override
    public EnergyOrder createOrder(double currentMarketPrice) {
        double demandKw = Math.abs(calculateNetEnergyKw());
        if (demandKw > 0.1) {
            // Willing to bid slightly above market price to secure electricity
            return new EnergyOrder(IdGenerator.nextOrderId(), getNodeId(), OrderType.BUY, demandKw, currentMarketPrice * 1.1);
        }
        return null;
    }

    @Override
    public void settleTransaction(double kwh, double totalCost, boolean isBuyer) {
        // Wallet already debited by EnergyMarketEngine
    }
}