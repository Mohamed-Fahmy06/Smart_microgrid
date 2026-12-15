/*
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 * Click nbfs://nbhost/SystemFileSystem/Templates/Classes/Class.java to edit this template
 */
package src.main.java.com.smartgrid.model;

/**
 *
 * @author hp
 */

import java.time.LocalDateTime;

public class EnergyOrder implements Comparable<EnergyOrder> {
    private final String orderId;
    private final String nodeId;
    private final OrderType type;
    private double quantityKwh;
    private final double pricePerKwh;
    private final LocalDateTime timestamp;
    private int ttlHours = 2;

    public EnergyOrder(String orderId, String nodeId, OrderType type, double quantityKwh, double pricePerKwh) {
        this.orderId = orderId;
        this.nodeId = nodeId;
        this.type = type;
        this.quantityKwh = quantityKwh;
        this.pricePerKwh = pricePerKwh;
        this.timestamp = LocalDateTime.now();
    }

    @Override
    public int compareTo(EnergyOrder other) {
        return Double.compare(this.pricePerKwh, other.pricePerKwh);
    }

    public String getOrderId() { return orderId; }
    public String getNodeId() { return nodeId; }
    public OrderType getType() { return type; }
    public double getQuantityKwh() { return quantityKwh; }
    public void setQuantityKwh(double quantityKwh) { this.quantityKwh = quantityKwh; }
    public double getPricePerKwh() { return pricePerKwh; }
    public LocalDateTime getTimestamp() { return timestamp; }
    public int getTtlHours() { return ttlHours; }
    public void decrementTtl() { this.ttlHours--; }
    public boolean isExpired() { return ttlHours <= 0; }
}
