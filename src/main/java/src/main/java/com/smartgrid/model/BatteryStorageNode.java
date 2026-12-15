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

public class BatteryStorageNode extends GridNode implements EnergyTradable {
    private final double capacityKwh;
    private double currentChargeKwh;
    private final double maxDischargeRateKw;

    public BatteryStorageNode(String nodeId, String ownerName, double balance,
                              double capacityKwh, double currentChargeKwh, double maxDischargeRateKw) {
        super(nodeId, ownerName, balance);
        if (capacityKwh <= 0 || currentChargeKwh < 0 || currentChargeKwh > capacityKwh) {
            throw new InvalidTelemetryException("Invalid battery storage capacity or charge.");
        }
        this.nodeType = "BATTERY";
        this.capacityKwh = capacityKwh;
        this.currentChargeKwh = currentChargeKwh;
        this.maxDischargeRateKw = maxDischargeRateKw;
    }

    @Override
    public double calculateNetEnergyKw() {
        double chargeRatio = currentChargeKwh / capacityKwh;
        return chargeRatio > 0.5 ? maxDischargeRateKw : -maxDischargeRateKw;
    }

    @Override
    public void reactToGridStress(double frequencyHz) {
        // Automatically ready to discharge during grid stress
    }

    @Override
    public EnergyOrder createOrder(double currentMarketPrice) {
        double chargeRatio = currentChargeKwh / capacityKwh;
        if (chargeRatio > 0.65 && currentMarketPrice >= 0.14) {
            double sellQty = Math.min(maxDischargeRateKw, currentChargeKwh - (capacityKwh * 0.2));
            if (sellQty > 0.5) {
                return new EnergyOrder(IdGenerator.nextOrderId(), getNodeId(), OrderType.SELL, sellQty, currentMarketPrice);
            }
        } else if (chargeRatio < 0.40 && currentMarketPrice <= 0.14) {
            double buyQty = Math.min(maxDischargeRateKw, capacityKwh - currentChargeKwh);
            if (buyQty > 0.5) {
                return new EnergyOrder(IdGenerator.nextOrderId(), getNodeId(), OrderType.BUY, buyQty, currentMarketPrice);
            }
        }
        return null;
    }

    @Override
    public void settleTransaction(double kwh, double totalCost, boolean isBuyer) {
        if (isBuyer) {
            currentChargeKwh = Math.min(capacityKwh, currentChargeKwh + kwh);
        } else {
            currentChargeKwh = Math.max(0, currentChargeKwh - kwh);
            creditWallet(totalCost);
        }
    }

    public double getCurrentChargeKwh() { return currentChargeKwh; }
    public double getCapacityKwh() { return capacityKwh; }
}
