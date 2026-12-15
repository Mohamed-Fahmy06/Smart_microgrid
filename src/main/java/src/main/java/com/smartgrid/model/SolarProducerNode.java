/*
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 * Click nbfs://nbhost/SystemFileSystem/Templates/Classes/Class.java to edit this template
 */
package src.main.java.com.smartgrid.model;

/**
 *
 * @author hp
 */

import src.main.java.com.smartgrid.exception.InvalidTelemetryException;
import src.main.java.com.smartgrid.util.IdGenerator;

public class SolarProducerNode extends GridNode implements EnergyTradable {
    private final double panelAreaSqM;
    private double solarIrradiance; // 0.0 to 1.0
    private final double minSellPricePerKwh;
    private final double baseHomeLoadKw;

    public SolarProducerNode(String nodeId, String ownerName, double balance,
                             double panelAreaSqM, double minSellPricePerKwh) {
        super(nodeId, ownerName, balance);
        if (panelAreaSqM <= 0 || minSellPricePerKwh < 0) {
            throw new InvalidTelemetryException("Invalid solar panel parameters.");
        }
        this.nodeType = "SOLAR";
        this.panelAreaSqM = panelAreaSqM;
        this.minSellPricePerKwh = minSellPricePerKwh;
        this.solarIrradiance = 0.8;
        this.baseHomeLoadKw = 1.5;
    }

    public double getPanelAreaSqM() { return panelAreaSqM; }
    public double getSolarIrradiance() { return solarIrradiance; }

    public void setSolarIrradiance(double solarIrradiance) {
        if (solarIrradiance < 0.0 || solarIrradiance > 1.0) {
            throw new InvalidTelemetryException("Irradiance must be between 0.0 and 1.0");
        }
        this.solarIrradiance = solarIrradiance;
    }

    @Override
    public double calculateNetEnergyKw() {
        double generatedKw = panelAreaSqM * 0.20 * solarIrradiance; // 20% panel efficiency
        return Math.round((generatedKw - baseHomeLoadKw) * 100.0) / 100.0;
    }

    @Override
    public void reactToGridStress(double frequencyHz) {
        // Producers stay online to support the grid
    }

    @Override
    public EnergyOrder createOrder(double currentMarketPrice) {
        double netKw = calculateNetEnergyKw();
        if (netKw > 0.2) {
            double askPrice = Math.max(minSellPricePerKwh, currentMarketPrice * 0.95);
            return new EnergyOrder(IdGenerator.nextOrderId(), getNodeId(), OrderType.SELL, netKw, askPrice);
        } else if (netKw < -0.2) {
            return new EnergyOrder(IdGenerator.nextOrderId(), getNodeId(), OrderType.BUY, Math.abs(netKw), currentMarketPrice);
        }
        return null;
    }

    @Override
    public void settleTransaction(double kwh, double totalCost, boolean isBuyer) {
        if (!isBuyer) {
            creditWallet(totalCost);
        }
    }
}