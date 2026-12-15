/*
 * Click nbfs://nbhost/SystemFileSystem/Templates/Licenses/license-default.txt to change this license
 * Click nbfs://nbhost/SystemFileSystem/Templates/Classes/Class.java to edit this template
 */
package src.main.java.com.smartgrid.service;

/**
 *
 * @author hp
 */ 
import src.main.java.com.smartgrid.exception.InsufficientBalanceException;
import src.main.java.com.smartgrid.model.*;
import src.main.java.com.smartgrid.pattern.PricingStrategy;

import java.util.*;

public class EnergyMarketEngine {
    // Max-Heap for buyers (highest bidder first)
    private final PriorityQueue<EnergyOrder> buyOrders = new PriorityQueue<>(Comparator.reverseOrder());
    // Min-Heap for sellers (cheapest offer first)
    private final PriorityQueue<EnergyOrder> sellOrders = new PriorityQueue<>();
    private List<EnergyOrder> lastBuyBook = List.of();
    private List<EnergyOrder> lastSellBook = List.of();
    private PricingStrategy pricingStrategy;
    private double totalVolumeKwh = 0.0;
    private int totalTradesCleared = 0;
    private double wheelingFeeRate = 0.0;

    public EnergyMarketEngine(PricingStrategy initialStrategy) {
        this.pricingStrategy = initialStrategy;
    }

    public void setPricingStrategy(PricingStrategy pricingStrategy) {
        this.pricingStrategy = pricingStrategy;
    }

    public PricingStrategy getPricingStrategy() {
        return pricingStrategy;
    }

    public void submitOrder(EnergyOrder order) {
        if (order == null || order.getQuantityKwh() <= 0) return;
        if (order.getType() == OrderType.BUY) {
            buyOrders.offer(order);
        } else {
            sellOrders.offer(order);
        }
    }

    public List<EnergyOrder> getLiveBuyOrders() {
        return buyOrders.stream().sorted(Comparator.reverseOrder()).toList();
    }

    public List<EnergyOrder> getLiveSellOrders() {
        return sellOrders.stream().sorted().toList();
    }

    public List<EnergyOrder> getLastBuyBook() {
        return lastBuyBook;
    }

    public double getTotalVolumeKwh() { return totalVolumeKwh; }
    public int getTotalTradesCleared() { return totalTradesCleared; }
    public void setWheelingFeeRate(double rate) { this.wheelingFeeRate = Math.max(0.0, Math.min(0.25, rate)); }
    public double getWheelingFeeRate() { return wheelingFeeRate; }

    public void clearOrderBook() {
        buyOrders.clear();
        sellOrders.clear();
        lastBuyBook = List.of();
        lastSellBook = List.of();
        totalVolumeKwh = 0.0;
        totalTradesCleared = 0;
    }

    public List<EnergyOrder> getLastSellBook() {
        return lastSellBook;
    }

    public List<TradeRecord> matchOrders(Map<String, GridNode> nodeLookup) {
        lastBuyBook = buyOrders.stream()
                .sorted(Comparator.reverseOrder())
                .map(o -> new EnergyOrder(o.getOrderId(), o.getNodeId(), o.getType(), o.getQuantityKwh(), o.getPricePerKwh()))
                .toList();
        lastSellBook = sellOrders.stream()
                .sorted()
                .map(o -> new EnergyOrder(o.getOrderId(), o.getNodeId(), o.getType(), o.getQuantityKwh(), o.getPricePerKwh()))
                .toList();

        List<TradeRecord> executedTrades = new ArrayList<>();

        while (!buyOrders.isEmpty() && !sellOrders.isEmpty()) {
            EnergyOrder topBuyer = buyOrders.peek();
            EnergyOrder topSeller = sellOrders.peek();

            // Stop matching if highest buyer won't pay lowest seller's price
            if (topBuyer.getPricePerKwh() < topSeller.getPricePerKwh()) {
                break;
            }

            double clearingPrice = Math.round(((topBuyer.getPricePerKwh() + topSeller.getPricePerKwh()) / 2.0) * 100.0) / 100.0;
            double tradeQty = Math.min(topBuyer.getQuantityKwh(), topSeller.getQuantityKwh());
            double totalCost = tradeQty * clearingPrice;

            GridNode buyerNode = nodeLookup.get(topBuyer.getNodeId());
            GridNode sellerNode = nodeLookup.get(topSeller.getNodeId());

            try {
                if (buyerNode != null && sellerNode != null) {
                    buyerNode.debitWallet(totalCost);
                    double sellerProceeds = totalCost * (1.0 - wheelingFeeRate);
                    if (buyerNode instanceof EnergyTradable tradableBuyer) {
                        tradableBuyer.settleTransaction(tradeQty, totalCost, true);
                    }
                    if (sellerNode instanceof EnergyTradable tradableSeller) {
                        tradableSeller.settleTransaction(tradeQty, sellerProceeds, false);
                    }
                    totalVolumeKwh += tradeQty;
                    totalTradesCleared++;
                    executedTrades.add(new TradeRecord(buyerNode.getNodeId(), sellerNode.getNodeId(), tradeQty, clearingPrice));
                }

                // Update remaining quantities
                topBuyer.setQuantityKwh(topBuyer.getQuantityKwh() - tradeQty);
                topSeller.setQuantityKwh(topSeller.getQuantityKwh() - tradeQty);

                if (topBuyer.getQuantityKwh() <= 0.01) buyOrders.poll();
                if (topSeller.getQuantityKwh() <= 0.01) sellOrders.poll();

            } catch (InsufficientBalanceException e) {
                System.out.println("  [MARKET REJECT] " + e.getMessage());
                buyOrders.poll(); // Remove broke buyer from queue
            }
        }

        // Persist unmatched orders across hours until their TTL expires
        retainActiveOrders(buyOrders);
        retainActiveOrders(sellOrders);
        return executedTrades;
    }

    private void retainActiveOrders(PriorityQueue<EnergyOrder> queue) {
        List<EnergyOrder> retained = new ArrayList<>();
        while (!queue.isEmpty()) {
            EnergyOrder order = queue.poll();
            order.decrementTtl();
            if (!order.isExpired() && order.getQuantityKwh() > 0.01) {
                retained.add(order);
            }
        }
        queue.addAll(retained);
    }
}