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

public class TradeRecord {
    private final String buyerId;
    private final String sellerId;
    private final double kwhTraded;
    private final double clearingPrice;
    private final double totalCost;
    private final String timestamp;

    public TradeRecord(String buyerId, String sellerId, double kwhTraded, double clearingPrice) {
        this.buyerId = buyerId;
        this.sellerId = sellerId;
        this.kwhTraded = Math.round(kwhTraded * 100.0) / 100.0;
        this.clearingPrice = clearingPrice;
        this.totalCost = Math.round(kwhTraded * clearingPrice * 100.0) / 100.0;
        this.timestamp = LocalDateTime.now().toString();
    }

    public String getBuyerId() { return buyerId; }
    public String getSellerId() { return sellerId; }
    public double getKwhTraded() { return kwhTraded; }
    public double getClearingPrice() { return clearingPrice; }
    public double getTotalCost() { return totalCost; }
    public String getTimestamp() { return timestamp; }

    @Override
    public String toString() {
        return String.format("[%s -> %s] %.2f kWh @ $%.2f/kWh (Total: $%.2f)",
                sellerId, buyerId, kwhTraded, clearingPrice, totalCost);
    }
}
